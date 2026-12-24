import Foundation
import SwiftData

/// Why a run stopped. Each has a RECENT RUNS line and a fix (docs/cloud/myself-destination.md).
enum MyselfRunFailure: String, Codable, Equatable, Sendable {
    case signedOut, disconnected, wrongApp, storageFull, planInactive, appPlanInactive, consentRequired, historyLimit, network, unreadable

    init(_ error: MyselfUploadError) {
        switch error {
        case .signedOut: self = .signedOut
        case .disconnected: self = .disconnected
        case .wrongApp: self = .wrongApp
        case .storageFull: self = .storageFull
        case .planInactive: self = .planInactive
        case .appPlanInactive: self = .appPlanInactive
        case .consentRequired: self = .consentRequired
        case .historyLimit: self = .historyLimit
        case .transport: self = .network
        case .tooLarge, .unexpected: self = .unreadable
        }
    }

    /// Fixed by connecting again from the phone.
    var needsSignIn: Bool { self == .signedOut || self == .disconnected || self == .wrongApp }
}

/// One RECENT RUNS entry. Health-free: counts and dates only.
struct MyselfRun: Codable, Equatable, Identifiable, Sendable {
    enum Kind: String, Codable, Sendable { case scheduled, manual, backfill }

    let id: UUID
    let finishedAt: Date
    let kind: Kind
    /// Records in the files the server accepted this run.
    let sentRecords: Int
    /// Local days those files cover, newest first.
    let days: [String]
    /// Days skipped because myself.md already had the same file.
    let alreadyThere: Int
    let failure: MyselfRunFailure?
    let fixURL: URL?

    var succeeded: Bool { failure == nil }
}

/// What the sender remembers between runs, in the app's defaults. No records, no credential.
struct MyselfSendState: Codable, Equatable, Sendable {
    struct Sent: Codable, Equatable, Sendable {
        let sha256: String
        let complete: Bool
    }

    /// Last accepted file per "kind|day".
    var sent: [String: Sent] = [:]
    /// The newest local day the last successful run covered; the next run starts there, so missed days catch up.
    var coveredThrough: String?
    var lastSuccessAt: Date?
    /// "Also send history from": oldest day to send, and the next (newest unsent) day, while history is still going out.
    var backfillFrom: String?
    var backfillNext: String?
    var runs: [MyselfRun] = []

    static let maximumRuns = 20

    static func key(_ kind: MyselfArtifactKind, _ day: String) -> String { "\(kind.rawValue)|\(day)" }

    /// A file needs sending unless the same bytes already went out with at least this completeness.
    func needsSending(_ artifact: MyselfArtifact, complete: Bool) -> Bool {
        guard let previous = sent[Self.key(artifact.kind, artifact.ownerDate)] else { return true }
        return previous.sha256 != artifact.sha256 || (complete && !previous.complete)
    }

    mutating func record(_ run: MyselfRun) {
        runs.insert(run, at: 0)
        if runs.count > Self.maximumRuns { runs.removeLast(runs.count - Self.maximumRuns) }
    }
}

/// Persists `MyselfSendState`. Separate from the credential so "stop sending" can clear both.
struct MyselfSendStateStore: Sendable {
    let key: String
    static let standard = MyselfSendStateStore(key: "myselfmd.sendState.v1")

    func load(_ defaults: UserDefaults = .standard) -> MyselfSendState {
        defaults.data(forKey: key).flatMap { try? JSONDecoder().decode(MyselfSendState.self, from: $0) } ?? MyselfSendState()
    }

    func save(_ state: MyselfSendState, _ defaults: UserDefaults = .standard) {
        if let data = try? JSONEncoder().encode(state) { defaults.set(data, forKey: key) }
    }

    func clear(_ defaults: UserDefaults = .standard) { defaults.removeObject(forKey: key) }
}

/// Where the sender reads records. The app reads SwiftData; tests pass fixed records.
protocol MyselfRecordSource: Sendable {
    /// Artifacts for one local day (visits, then points), empty when the day has no records.
    func artifacts(day: String, timeZone: TimeZone) async throws -> [MyselfArtifact]
    /// Local days whose visits were edited after `date` (a rename, a correction, a confirmation), plus the start days of
    /// stays still open or ended since that day began (a stay is in its start day's file).
    func editedDays(since date: Date, timeZone: TimeZone) async throws -> Set<String>
    /// Local days that have records between `from` and `through` (inclusive), for history backfill.
    func recordedDays(from: String, through: String, timeZone: TimeZone) async throws -> [String]
}

/// Uploads changed days to myself.md. One request at a time, newest day first (app API §3).
struct MyselfSender: Sendable {
    typealias Upload = @Sendable (MyselfArtifact, MyselfCompleteness, MyselfUploadPurpose) async throws -> MyselfUploadOutcome
    typealias Known = @Sendable ([MyselfArtifact]) async throws -> [Bool]
    typealias Sleep = @Sendable (TimeInterval) async -> Void
    /// Sends the current purchase again (`PUT /v1/connection/purchase`); true when the server took it.
    typealias RefreshPurchase = @Sendable () async -> Bool

    let source: MyselfRecordSource
    let upload: Upload
    let known: Known
    var timeZone: TimeZone = .current
    var retryDelays: [TimeInterval] = [2, 8]
    var refreshPurchase: RefreshPurchase = { false }
    /// The fix for a day older than the plan keeps (`history_limit`): myself.md's apps page.
    var historyLimitFixURL: URL?
    var sleep: Sleep = { seconds in try? await Task.sleep(nanoseconds: UInt64(seconds * 1_000_000_000)) }

    /// Days a regular run sends: every day since the last covered one through today (catching up missed days), plus days
    /// edited since the last success. Newest first.
    func runDays(state: MyselfSendState, now: Date) async throws -> [String] {
        let calendar = MyselfArtifactBuilder.gregorian(timeZone)
        let today = MyselfArtifactBuilder.dayString(now, calendar: calendar)
        var days: Set<String> = [today]
        if let start = state.coveredThrough.flatMap({ MyselfArtifactBuilder.interval(of: $0, timeZone: timeZone)?.start }) {
            var cursor = start
            while cursor <= now {
                days.insert(MyselfArtifactBuilder.dayString(cursor, calendar: calendar))
                guard let next = calendar.date(byAdding: .day, value: 1, to: cursor) else { break }
                cursor = next
            }
        }
        if let since = state.lastSuccessAt {
            days.formUnion(try await source.editedDays(since: since, timeZone: timeZone).filter { $0 <= today })
        }
        return days.sorted(by: >)
    }

    /// A scheduled or manual run. Records the run in `state` and returns it.
    @discardableResult
    func run(_ kind: MyselfRun.Kind, state: inout MyselfSendState, now: Date = Date()) async -> MyselfRun {
        let today = MyselfArtifactBuilder.dayString(now, calendar: MyselfArtifactBuilder.gregorian(timeZone))
        let purpose: MyselfUploadPurpose = kind == .manual ? .manual : .scheduled
        let result: MyselfRun
        do {
            let days = try await runDays(state: state, now: now)
            result = await send(days: days, today: today, purpose: purpose, kind: kind, state: &state, now: now).run
        } catch {
            result = MyselfRun(id: UUID(), finishedAt: now, kind: kind, sentRecords: 0, days: [], alreadyThere: 0, failure: .unreadable, fixURL: nil)
        }
        if result.succeeded {
            state.coveredThrough = today
            state.lastSuccessAt = now
        }
        state.record(result)
        return result
    }

    /// Continues "Also send history" from where it stopped. Does nothing when no backfill is pending.
    /// `earliestDate` is the oldest day the myself.md plan keeps (`backfill.earliest_date`); history stops there.
    @discardableResult
    func backfill(state: inout MyselfSendState, now: Date = Date(), maximumDays: Int = .max, earliestDate: String? = nil) async -> MyselfRun? {
        if let earliestDate, let from = state.backfillFrom, from < earliestDate { state.backfillFrom = earliestDate }
        guard let from = state.backfillFrom, let next = state.backfillNext, from <= next else {
            state.backfillFrom = nil
            state.backfillNext = nil
            return nil
        }
        let today = MyselfArtifactBuilder.dayString(now, calendar: MyselfArtifactBuilder.gregorian(timeZone))
        let days: [String]
        do {
            days = Array(try await source.recordedDays(from: from, through: next, timeZone: timeZone).sorted(by: >).prefix(maximumDays))
        } catch {
            let run = MyselfRun(id: UUID(), finishedAt: now, kind: .backfill, sentRecords: 0, days: [], alreadyThere: 0, failure: .unreadable, fixURL: nil)
            state.record(run)
            return run
        }
        let (run, finished) = await send(days: days, today: today, purpose: .backfill, kind: .backfill, state: &state, now: now)
        // Progress is kept per day, so an interrupted backfill resumes below the last finished day.
        if let last = finished.last { state.backfillNext = Self.dayBefore(last, timeZone: timeZone) }
        if run.succeeded && days.count < maximumDays {
            state.backfillFrom = nil
            state.backfillNext = nil
        }
        state.record(run)
        return run
    }

    private func send(days: [String], today: String, purpose: MyselfUploadPurpose, kind: MyselfRun.Kind,
                      state: inout MyselfSendState, now: Date) async -> (run: MyselfRun, finished: [String]) {
        var sentRecords = 0
        var sentDays: [String] = []
        var alreadyThere = 0
        var askedKnown = !state.sent.isEmpty
        var finished: [String] = []
        var refreshedPurchase = false
        func finish(_ failure: MyselfRunFailure?, fixURL: URL? = nil) -> (run: MyselfRun, finished: [String]) {
            (MyselfRun(id: UUID(), finishedAt: now, kind: kind, sentRecords: sentRecords, days: sentDays, alreadyThere: alreadyThere, failure: failure, fixURL: fixURL), finished)
        }
        for day in days {
            let complete = day < today
            let artifacts: [MyselfArtifact]
            do {
                artifacts = try await source.artifacts(day: day, timeZone: timeZone).filter { state.needsSending($0, complete: complete) }
            } catch {
                return finish(.unreadable)
            }
            var pending = artifacts
            // After a reinstall or a reconnect the app has no memory of what it sent; ask once per run instead of re-sending.
            if !askedKnown, !pending.isEmpty {
                askedKnown = true
                if let answers = try? await known(pending) {
                    for (artifact, isKnown) in zip(pending, answers) where isKnown {
                        state.sent[MyselfSendState.key(artifact.kind, artifact.ownerDate)] = .init(sha256: artifact.sha256, complete: complete)
                    }
                    let knownCount = answers.filter { $0 }.count
                    alreadyThere += knownCount
                    pending = zip(pending, answers).filter { !$0.1 }.map(\.0)
                }
            }
            var dayHadUpload = false
            for artifact in pending {
                do {
                    let completeness: MyselfCompleteness = complete ? .complete : .partialToday
                    let outcome: MyselfUploadOutcome
                    do {
                        outcome = try await uploadWithRetry(artifact, completeness: completeness, purpose: purpose)
                    } catch MyselfUploadError.appPlanInactive where !refreshedPurchase {
                        // A renewal or restore the server hasn't seen yet: send the purchase once, then try again.
                        refreshedPurchase = true
                        guard await refreshPurchase() else { throw MyselfUploadError.appPlanInactive }
                        outcome = try await uploadWithRetry(artifact, completeness: completeness, purpose: purpose)
                    }
                    switch outcome {
                    case .accepted:
                        state.sent[MyselfSendState.key(artifact.kind, artifact.ownerDate)] = .init(sha256: artifact.sha256, complete: complete)
                        sentRecords += artifact.recordCount
                        dayHadUpload = true
                    case .rejected:
                        // A file the server can't read won't get better by retrying now; the next run tries again.
                        return finish(.unreadable)
                    }
                } catch let error as MyselfUploadError {
                    if case .historyLimit(let url) = error {
                        // Older than the plan keeps: never retried (app API §3). Remembered like a sent file, so only an
                        // edit to that day tries it again, and history stops here.
                        state.sent[MyselfSendState.key(artifact.kind, artifact.ownerDate)] = .init(sha256: artifact.sha256, complete: complete)
                        if purpose == .backfill { state.backfillFrom = nil; state.backfillNext = nil }
                        return finish(.historyLimit, fixURL: url ?? historyLimitFixURL)
                    }
                    if case .storageFull(let url) = error { return finish(.storageFull, fixURL: url) }
                    if case .planInactive(let url) = error { return finish(.planInactive, fixURL: url) }
                    if case .consentRequired(let url) = error { return finish(.consentRequired, fixURL: url) }
                    return finish(MyselfRunFailure(error))
                } catch {
                    return finish(.network)
                }
            }
            if dayHadUpload { sentDays.append(day) }
            finished.append(day)
        }
        return finish(nil)
    }

    private func uploadWithRetry(_ artifact: MyselfArtifact, completeness: MyselfCompleteness, purpose: MyselfUploadPurpose) async throws -> MyselfUploadOutcome {
        var attempt = 0
        while true {
            do {
                let outcome = try await upload(artifact, completeness, purpose)
                if case .rejected("transient") = outcome, attempt < retryDelays.count {
                    await sleep(retryDelays[attempt]); attempt += 1; continue
                }
                return outcome
            } catch MyselfUploadError.transport(let retryAfter) where attempt < retryDelays.count {
                await sleep(min(retryAfter ?? retryDelays[attempt], 60))
                attempt += 1
            }
        }
    }

    static func dayBefore(_ day: String, timeZone: TimeZone) -> String {
        let calendar = MyselfArtifactBuilder.gregorian(timeZone)
        guard let start = MyselfArtifactBuilder.interval(of: day, timeZone: timeZone)?.start,
              let previous = calendar.date(byAdding: .day, value: -1, to: start) else { return day }
        return MyselfArtifactBuilder.dayString(previous, calendar: calendar)
    }
}

/// Reads records from the app's SwiftData store on a background context.
struct SwiftDataMyselfRecordSource: MyselfRecordSource {
    let container: ModelContainer

    func artifacts(day: String, timeZone: TimeZone) async throws -> [MyselfArtifact] {
        guard let interval = MyselfArtifactBuilder.interval(of: day, timeZone: timeZone) else { return [] }
        let context = ModelContext(container)
        let start = interval.start, end = interval.end
        let visits = try context.fetch(FetchDescriptor<Visit>(predicate: #Predicate { $0.arrivedAt >= start && $0.arrivedAt < end }))
        let points = try context.fetch(FetchDescriptor<LocationPoint>(predicate: #Predicate { $0.timestamp >= start && $0.timestamp < end }))
        let places = visits.isEmpty ? [] : try context.fetch(FetchDescriptor<SavedPlace>())
        return try MyselfArtifactBuilder.artifacts(visits: visits, points: points, places: places, days: [day], timeZone: timeZone)
    }

    func editedDays(since date: Date, timeZone: TimeZone) async throws -> Set<String> {
        let context = ModelContext(container)
        let calendar = MyselfArtifactBuilder.gregorian(timeZone)
        // A stay lives in its start day's file, so a stay that is still open, or ended on or after the day of the last
        // send, sends its start day again (unchanged files don't go out). Departures can be recorded late with an
        // earlier time, hence the day, not the instant.
        let dayStart = calendar.startOfDay(for: date)
        let edited = try context.fetch(FetchDescriptor<Visit>(predicate: #Predicate { visit in
            (visit.updatedAt != nil && visit.updatedAt! > date) || visit.departedAt == nil || visit.departedAt! >= dayStart
        }))
        return Set(edited.map { MyselfArtifactBuilder.dayString($0.arrivedAt, calendar: calendar) })
    }

    func recordedDays(from: String, through: String, timeZone: TimeZone) async throws -> [String] {
        guard let start = MyselfArtifactBuilder.interval(of: from, timeZone: timeZone)?.start,
              let end = MyselfArtifactBuilder.interval(of: through, timeZone: timeZone)?.end else { return [] }
        let context = ModelContext(container)
        let calendar = MyselfArtifactBuilder.gregorian(timeZone)
        var days = Set<String>()
        var visits = FetchDescriptor<Visit>(predicate: #Predicate { $0.arrivedAt >= start && $0.arrivedAt < end })
        visits.propertiesToFetch = [\.arrivedAt]
        for visit in try context.fetch(visits) { days.insert(MyselfArtifactBuilder.dayString(visit.arrivedAt, calendar: calendar)) }
        var points = FetchDescriptor<LocationPoint>(predicate: #Predicate { $0.timestamp >= start && $0.timestamp < end })
        points.propertiesToFetch = [\.timestamp]
        // Points are many; walk them in batches so a long history doesn't load at once.
        points.fetchLimit = 5000
        var offset = 0
        while true {
            points.fetchOffset = offset
            let batch = try context.fetch(points)
            for point in batch { days.insert(MyselfArtifactBuilder.dayString(point.timestamp, calendar: calendar)) }
            if batch.count < 5000 { break }
            offset += batch.count
        }
        return days.sorted(by: >)
    }
}
