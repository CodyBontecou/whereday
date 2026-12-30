import Foundation
import Observation
import SwiftData

/// A finished backup waiting to be shared or saved. The files live in their own temporary directory.
struct JournalBackup: Sendable {
    let directory: URL
    let files: [URL]
    let counts: WheredayBackup.Counts
    let byteCount: Int64

    func removeFiles() {
        try? FileManager.default.removeItem(at: directory)
    }
}

enum JournalBackupProgress: Sendable, Equatable {
    case reading(completed: Int, total: Int)
    case writing
}

/// Makes the complete backup for Back up journal and for Clear all data's "Export everything first".
/// The actor owns its context, so reading and encoding a large journal never blocks the interface.
actor JournalBackupService {
    typealias FileWriter = @Sendable (Data, URL) throws -> Void

    private let container: ModelContainer
    private let write: FileWriter

    init(container: ModelContainer, write: @escaping FileWriter = { try $0.write(to: $1, options: .atomic) }) {
        self.container = container
        self.write = write
    }

    func counts() throws -> WheredayBackup.Counts {
        try WheredayBackupService.counts(context: ModelContext(container))
    }

    /// Creates `directory` and returns the files in it. A failure or cancellation removes the directory.
    func makeBackup(
        directory: URL = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString, isDirectory: true),
        progress: @Sendable (JournalBackupProgress) -> Void = { _ in }
    ) throws -> JournalBackup {
        let context = ModelContext(container)
        let total = try WheredayBackupService.counts(context: context).total
        let backup = try WheredayBackupService.snapshot(context: context) {
            progress(.reading(completed: $0, total: max(total, $0)))
        }
        progress(.writing)
        let files = try WheredayBackupService.writeFiles(backup, directory: directory, write: write)
        let byteCount = files.reduce(Int64(0)) { sum, file in
            sum + Int64((try? file.resourceValues(forKeys: [.fileSizeKey]).fileSize) ?? 0)
        }
        return JournalBackup(directory: directory, files: files, counts: backup.counts, byteCount: byteCount)
    }

    /// What the person reads when a backup fails.
    static func message(for error: Error) -> String {
        if isOutOfSpace(error) {
            return String(localized: "This iPhone doesn't have enough free space for the backup. Free up some space and try again.")
        }
        return String(localized: "The backup couldn't be created. Try again.")
    }

    static func isOutOfSpace(_ error: Error) -> Bool {
        let error = error as NSError
        if error.domain == NSCocoaErrorDomain, error.code == CocoaError.fileWriteOutOfSpace.rawValue { return true }
        if error.domain == NSPOSIXErrorDomain, [Int(ENOSPC), Int(EDQUOT)].contains(error.code) { return true }
        return (error.userInfo[NSUnderlyingErrorKey] as? Error).map(isOutOfSpace) ?? false
    }
}

/// State of one Back up journal screen. It owns the temporary files and removes them when the screen closes.
@MainActor
@Observable
final class JournalBackupModel {
    enum Phase {
        case idle
        case working(JournalBackupProgress)
        case ready(JournalBackup)
        case failed(message: String, detail: String)
    }

    typealias Maker = @MainActor (@escaping @Sendable (JournalBackupProgress) -> Void) async throws -> JournalBackup

    private(set) var phase: Phase = .idle
    private(set) var counts: WheredayBackup.Counts?

    @ObservationIgnored private let loadCounts: @MainActor () async throws -> WheredayBackup.Counts
    @ObservationIgnored private let make: Maker
    @ObservationIgnored private var task: Task<Void, Never>?
    /// Work from an earlier attempt must not touch the current phase.
    @ObservationIgnored private var attempt = 0

    init(loadCounts: @escaping @MainActor () async throws -> WheredayBackup.Counts, make: @escaping Maker) {
        self.loadCounts = loadCounts
        self.make = make
    }

    convenience init(viewModel: LocationViewModel) {
        self.init(loadCounts: { try await viewModel.backupCounts() },
                  make: { try await viewModel.makeBackup(progress: $0) })
    }

    var isWorking: Bool {
        if case .working = phase { return true }
        return false
    }

    func refreshCounts() async {
        guard let latest = try? await loadCounts() else { return }
        // A finished backup shows what the file holds, not what was recorded since.
        if case .ready = phase { return }
        counts = latest
    }

    @discardableResult
    func create() -> Task<Void, Never>? {
        guard !isWorking else { return task }
        reset()
        let current = attempt
        phase = .working(.reading(completed: 0, total: counts?.total ?? 0))
        let task = Task {
            do {
                let backup = try await make { progress in
                    Task { @MainActor [weak self] in self?.update(progress, attempt: current) }
                }
                guard current == attempt else {
                    backup.removeFiles()
                    return
                }
                counts = backup.counts
                phase = .ready(backup)
                LogManager.shared.info("Created journal backup · \(backup.counts.total) records", category: .export)
            } catch {
                guard current == attempt else { return }
                if error is CancellationError {
                    phase = .idle
                    return
                }
                LogManager.shared.error("Backup failed · \(error.localizedDescription)", category: .export)
                phase = .failed(message: JournalBackupService.message(for: error), detail: error.localizedDescription)
            }
        }
        self.task = task
        return task
    }

    /// Cancels running work, or deletes a finished backup's temporary files.
    func reset() {
        attempt += 1
        task?.cancel()
        task = nil
        if case .ready(let backup) = phase { backup.removeFiles() }
        phase = .idle
    }

    private func update(_ progress: JournalBackupProgress, attempt: Int) {
        guard attempt == self.attempt, case .working(let shown) = phase else { return }
        // Posts can land out of order; progress only moves forward.
        switch (shown, progress) {
        case (.writing, _): return
        case (.reading(let old, _), .reading(let new, _)) where new < old: return
        default: phase = .working(progress)
        }
    }
}
