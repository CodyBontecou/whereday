import XCTest
import SwiftData
@testable import IsoMe

@MainActor
final class JournalBackupTests: XCTestCase {
    private let time = Date(timeIntervalSince1970: 1_780_000_000)

    private func container() throws -> ModelContainer {
        try ModelContainer(for: Visit.self, LocationPoint.self, RecordingSession.self,
                           SavedPlace.self, PhotoMoment.self, CountryStay.self,
                           configurations: ModelConfiguration(isStoredInMemoryOnly: true))
    }

    /// A different number of each record type, so swapped counts can't pass.
    private func seed(_ context: ModelContext) throws {
        context.insert(Visit(latitude: 37.7, longitude: -122.4, arrivedAt: time, departedAt: time.addingTimeInterval(600)))
        for i in 0..<2 {
            context.insert(LocationPoint(latitude: 37.7, longitude: -122.4, timestamp: time.addingTimeInterval(Double(i)), horizontalAccuracy: 5))
        }
        for i in 0..<3 {
            let start = time.addingTimeInterval(Double(i) * 1_000)
            context.insert(RecordingSession(startedAt: start, endedAt: start.addingTimeInterval(900)))
        }
        for i in 0..<4 { context.insert(SavedPlace(name: "Place \(i)", latitude: 0, longitude: 0)) }
        for i in 0..<5 {
            context.insert(PhotoMoment(assetLocalIdentifier: "photo-\(i)", takenAt: time, latitude: 37.7, longitude: -122.4,
                                       coordinateSource: .photoGPS, lastSyncedAt: time))
        }
        for i in 0..<6 { context.insert(CountryStay(countryCode: "JP", firstDay: "2026-04-0\(i + 1)", lastDay: "2026-04-0\(i + 1)")) }
        try context.save()
    }

    private let seeded = WheredayBackup.Counts(visits: 1, points: 2, recordingSessions: 3, savedPlaces: 4, photoMoments: 5, countryStays: 6)

    private func temporaryDirectory() -> URL {
        FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString, isDirectory: true)
    }

    private func model(_ service: JournalBackupService, directory: URL) -> JournalBackupModel {
        JournalBackupModel(loadCounts: { try await service.counts() },
                           make: { try await service.makeBackup(directory: directory, progress: $0) })
    }

    func testBackupRestoresIntoAnEmptyStoreWithEqualCounts() async throws {
        let source = try container()
        try seed(source.mainContext)
        let service = JournalBackupService(container: source)
        let shown = try await service.counts()
        XCTAssertEqual(shown, seeded)

        let backup = try await service.makeBackup()
        defer { backup.removeFiles() }
        XCTAssertEqual(backup.files.map(\.lastPathComponent), ["Whereday Backup.json"]) // Android writes the same name.
        XCTAssertEqual(backup.counts, seeded)
        XCTAssertGreaterThan(backup.byteCount, 0)

        let target = try container()
        let importer = TimelineImportService(container: target)
        let preview = try await importer.preview(urls: backup.files)
        _ = try await importer.commit(preview, options: ImportOptions())
        let restored = try await JournalBackupService(container: target).counts()
        XCTAssertEqual(restored, seeded)
    }

    func testEmptyJournalMakesAValidEmptyBackup() async throws {
        let directory = temporaryDirectory()
        let model = model(JournalBackupService(container: try container()), directory: directory)
        await model.refreshCounts()
        XCTAssertEqual(model.counts, WheredayBackup.Counts())
        await model.create()?.value
        guard case .ready(let backup) = model.phase else { return XCTFail("Expected a backup, got \(model.phase)") }
        let decoded = try WheredayBackupService.decode(Data(contentsOf: XCTUnwrap(backup.files.first)))
        XCTAssertEqual(decoded.recordCount, 0)
        // Closing the screen deletes the temporary files.
        model.reset()
        XCTAssertFalse(FileManager.default.fileExists(atPath: directory.path))
    }

    func testFullDiskLeavesNoFileAndSaysWhy() async throws {
        let source = try container()
        try seed(source.mainContext)
        let directory = temporaryDirectory()
        let service = JournalBackupService(container: source) { data, url in
            try data.prefix(10).write(to: url) // The disk fills up partway through the file.
            throw CocoaError(.fileWriteOutOfSpace)
        }
        let model = model(service, directory: directory)
        await model.create()?.value
        guard case .failed(let message, _) = model.phase else { return XCTFail("Expected a failure, got \(model.phase)") }
        XCTAssertEqual(message, JournalBackupService.message(for: CocoaError(.fileWriteOutOfSpace)))
        XCTAssertNotEqual(message, JournalBackupService.message(for: CocoaError(.fileWriteNoPermission)))
        XCTAssertFalse(FileManager.default.fileExists(atPath: directory.path))
    }

    func testFailureOnALaterPartRemovesTheEarlierParts() throws {
        let source = try container()
        try seed(source.mainContext)
        let directory = temporaryDirectory()
        var written = 0
        XCTAssertThrowsError(try WheredayBackupService.writeFiles(
            WheredayBackupService.snapshot(context: source.mainContext), directory: directory, maximumRecords: 6,
            write: { data, url in
                if written == 1 { throw CocoaError(.fileWriteUnknown) }
                try data.write(to: url)
                written += 1
            }))
        XCTAssertEqual(written, 1)
        XCTAssertFalse(FileManager.default.fileExists(atPath: directory.path))
    }

    func testCancelWhileWritingLeavesNoFileAndReturnsToTheStart() async throws {
        let source = try container()
        try seed(source.mainContext)
        let directory = temporaryDirectory()
        let writing = expectation(description: "The backup file is being written")
        let resume = DispatchSemaphore(value: 0)
        let service = JournalBackupService(container: source) { data, url in
            try data.write(to: url)
            writing.fulfill()
            resume.wait()
        }
        let model = model(service, directory: directory)
        let task = try XCTUnwrap(model.create())
        await fulfillment(of: [writing], timeout: 10)
        XCTAssertTrue(model.isWorking)
        model.reset()
        resume.signal()
        await task.value
        guard case .idle = model.phase else { return XCTFail("Expected idle, got \(model.phase)") }
        XCTAssertFalse(FileManager.default.fileExists(atPath: directory.path))
    }

    func testOutOfSpaceIsFoundInUnderlyingErrors() {
        let full = NSError(domain: NSPOSIXErrorDomain, code: Int(ENOSPC))
        let wrapped = NSError(domain: NSCocoaErrorDomain, code: CocoaError.fileWriteUnknown.rawValue, userInfo: [NSUnderlyingErrorKey: full])
        XCTAssertTrue(JournalBackupService.isOutOfSpace(wrapped))
        XCTAssertFalse(JournalBackupService.isOutOfSpace(CocoaError(.fileWriteNoPermission)))
    }

    func testReadingReportsEveryRecord() throws {
        let source = try container()
        try seed(source.mainContext)
        var reported: [Int] = []
        _ = try WheredayBackupService.snapshot(context: source.mainContext) { reported.append($0) }
        XCTAssertEqual(reported.first, 0)
        XCTAssertEqual(reported.last, seeded.total)
    }
}
