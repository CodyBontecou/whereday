import XCTest
import SwiftData
@testable import IsoMe

/// Synthetic records only. Covers "only what's new", catching up, today as partial, failures and history backfill.
final class MyselfSenderTests: XCTestCase {
    private let utc = TimeZone(identifier: "UTC")!

    private final class Source: MyselfRecordSource, @unchecked Sendable {
        var content: [String: String] = [:]
        var edited: Set<String> = []
        func artifacts(day: String, timeZone: TimeZone) async throws -> [MyselfArtifact] {
            guard let body = content[day] else { return [] }
            return [MyselfArtifact(kind: .points, ownerDate: day, bytes: Data(body.utf8), recordCount: 2)]
        }
        func editedDays(since date: Date, timeZone: TimeZone) async throws -> Set<String> { edited }
        func recordedDays(from: String, through: String, timeZone: TimeZone) async throws -> [String] {
            content.keys.filter { $0 >= from && $0 <= through }.sorted(by: >)
        }
    }

    private final class Server: @unchecked Sendable {
        var uploads: [(day: String, completeness: MyselfCompleteness, purpose: MyselfUploadPurpose)] = []
        var failures: [String: MyselfUploadError] = [:]
        var known: Set<String> = []
        var knownCalls = 0
    }

    private func sender(_ source: Source, _ server: Server) -> MyselfSender {
        var sender = MyselfSender(
            source: source,
            upload: { artifact, completeness, purpose in
                if let error = server.failures[artifact.ownerDate] { throw error }
                server.uploads.append((artifact.ownerDate, completeness, purpose))
                return .accepted
            },
            known: { artifacts in server.knownCalls += 1; return artifacts.map { server.known.contains($0.ownerDate) } }
        )
        sender.timeZone = utc
        sender.sleep = { _ in }
        return sender
    }

    private func at(_ iso: String) -> Date { ISO8601DateFormatter().date(from: iso)! }

    func testOnlyNewOrChangedDaysGoOutAndTodayIsPartial() async {
        let source = Source(); let server = Server()
        source.content = ["2026-12-21": "a", "2026-12-22": "b"]
        var state = MyselfSendState(coveredThrough: "2026-12-21")
        let first = await sender(source, server).run(.scheduled, state: &state, now: at("2026-12-22T20:00:00Z"))
        XCTAssertTrue(first.succeeded)
        XCTAssertEqual(server.uploads.map(\.day), ["2026-12-22", "2026-12-21"], "newest day first")
        XCTAssertEqual(server.uploads.map(\.completeness), [.partialToday, .complete])
        XCTAssertEqual(first.sentRecords, 4)
        XCTAssertEqual(state.coveredThrough, "2026-12-22")

        // Nothing changed: nothing is sent.
        server.uploads = []
        let second = await sender(source, server).run(.manual, state: &state, now: at("2026-12-22T21:00:00Z"))
        XCTAssertTrue(server.uploads.isEmpty)
        XCTAssertEqual(second.sentRecords, 0)

        // After midnight yesterday's same bytes go again as complete, replacing the partial; edits resend older days.
        source.edited = ["2026-12-21"]
        source.content["2026-12-21"] = "a2"
        let third = await sender(source, server).run(.scheduled, state: &state, now: at("2026-12-23T07:00:00Z"))
        XCTAssertEqual(server.uploads.map(\.day), ["2026-12-22", "2026-12-21"])
        XCTAssertEqual(server.uploads.map(\.completeness), [.complete, .complete])
        XCTAssertEqual(third.days, ["2026-12-22", "2026-12-21"])
    }

    func testMissedDaysCatchUpAtTheNextRun() async {
        let source = Source(); let server = Server()
        source.content = ["2026-12-18": "x", "2026-12-19": "y", "2026-12-20": "z"]
        var state = MyselfSendState(sent: ["whereday_points_daily|2026-12-17": .init(sha256: "s", complete: true)], coveredThrough: "2026-12-17")
        await sender(source, server).run(.scheduled, state: &state, now: at("2026-12-20T09:00:00Z"))
        XCTAssertEqual(server.uploads.map(\.day), ["2026-12-20", "2026-12-19", "2026-12-18"])
    }

    func testSignedOutStopsTheRunAndKeepsTheDaysForLater() async {
        let source = Source(); let server = Server()
        source.content = ["2026-12-21": "a", "2026-12-22": "b"]
        server.failures["2026-12-21"] = .signedOut
        var state = MyselfSendState(sent: ["x": .init(sha256: "s", complete: true)], coveredThrough: "2026-12-21")
        let run = await sender(source, server).run(.scheduled, state: &state, now: at("2026-12-22T20:00:00Z"))
        XCTAssertEqual(run.failure, .signedOut)
        XCTAssertEqual(state.coveredThrough, "2026-12-21", "a failed run doesn't advance, so the next one retries")
        XCTAssertNil(state.sent["whereday_points_daily|2026-12-21"])
        XCTAssertEqual(state.runs.first, run)
    }

    func testStorageFullKeepsTheFixLink() async {
        let source = Source(); let server = Server()
        source.content = ["2026-12-22": "b"]
        let fix = URL(string: "https://myself.md/cloud/apps")!
        server.failures["2026-12-22"] = .storageFull(fixURL: fix)
        var state = MyselfSendState(sent: ["x": .init(sha256: "s", complete: true)])
        let run = await sender(source, server).run(.scheduled, state: &state, now: at("2026-12-22T20:00:00Z"))
        XCTAssertEqual(run.failure, .storageFull)
        XCTAssertEqual(run.fixURL, fix)
    }

    func testRetryableFailuresAreRetriedThenReported() async {
        let source = Source(); let server = Server()
        source.content = ["2026-12-22": "b"]
        server.failures["2026-12-22"] = .transport(retryAfter: 1)
        var state = MyselfSendState(sent: ["x": .init(sha256: "s", complete: true)])
        var attempts = 0
        var counting = sender(source, server)
        let inner = counting.upload
        counting = MyselfSender(source: source, upload: { a, c, p in attempts += 1; return try await inner(a, c, p) }, known: counting.known, timeZone: utc, retryDelays: [1, 1], sleep: { _ in })
        let run = await counting.run(.scheduled, state: &state, now: at("2026-12-22T20:00:00Z"))
        XCTAssertEqual(attempts, 3)
        XCTAssertEqual(run.failure, .network)
    }

    func testAfterReconnectKnownFilesAreNotSentAgain() async {
        let source = Source(); let server = Server()
        source.content = ["2026-12-22": "b"]
        server.known = ["2026-12-22"]
        var state = MyselfSendState()
        let run = await sender(source, server).run(.scheduled, state: &state, now: at("2026-12-22T20:00:00Z"))
        XCTAssertTrue(server.uploads.isEmpty)
        XCTAssertEqual(run.alreadyThere, 1)
        XCTAssertEqual(server.knownCalls, 1)
    }

    func testHistoryBackfillGoesNewestFirstAndResumes() async {
        let source = Source(); let server = Server()
        source.content = ["2026-11-01": "1", "2026-11-15": "2", "2026-12-01": "3", "2026-12-22": "today"]
        var state = MyselfSendState(sent: ["x": .init(sha256: "s", complete: true)], backfillFrom: "2026-11-01", backfillNext: "2026-12-21")
        let partial = await sender(source, server).backfill(state: &state, now: at("2026-12-22T20:00:00Z"), maximumDays: 2)
        XCTAssertEqual(server.uploads.map(\.day), ["2026-12-01", "2026-11-15"])
        XCTAssertEqual(server.uploads.map(\.purpose), [.backfill, .backfill])
        XCTAssertEqual(partial?.kind, .backfill)
        XCTAssertEqual(state.backfillNext, "2026-11-14")

        server.uploads = []
        await sender(source, server).backfill(state: &state, now: at("2026-12-22T21:00:00Z"))
        XCTAssertEqual(server.uploads.map(\.day), ["2026-11-01"])
        XCTAssertNil(state.backfillFrom, "history is done")
        let none = await sender(source, server).backfill(state: &state)
        XCTAssertNil(none)
    }

    func testHistoryStopsAtTheOldestDayThePlanKeeps() async {
        let source = Source(); let server = Server()
        source.content = ["2025-11-01": "old", "2026-01-10": "1", "2026-12-01": "2"]
        var state = MyselfSendState(sent: ["x": .init(sha256: "s", complete: true)], backfillFrom: "2025-01-01", backfillNext: "2026-12-21")
        let run = await sender(source, server).backfill(state: &state, now: at("2026-12-22T20:00:00Z"), earliestDate: "2025-12-22")
        XCTAssertEqual(server.uploads.map(\.day), ["2026-12-01", "2026-01-10"])
        XCTAssertNil(run?.failure)
        XCTAssertNil(state.backfillFrom, "history is done")
    }

    func testHistoryLimitStopsTheRunWithoutRetrying() async {
        let source = Source(); let server = Server()
        source.content = ["2026-12-01": "2", "2025-11-01": "old"]
        let apps = URL(string: "https://myself.md/cloud/apps")!
        server.failures["2025-11-01"] = MyselfIngestResponse.transportError(status: 403, headers: [:], body: Data(#"{"error":"history_limit","reason":"history_limit","fix_url":"https://myself.md/cloud/apps"}"#.utf8))
        var state = MyselfSendState(sent: ["x": .init(sha256: "s", complete: true)], backfillFrom: "2025-01-01", backfillNext: "2026-12-21")
        var attempts = 0
        let base = sender(source, server)
        let counting = MyselfSender(source: source, upload: { a, c, p in attempts += 1; return try await base.upload(a, c, p) }, known: base.known, timeZone: utc, retryDelays: [1, 1], sleep: { _ in })
        let run = await counting.backfill(state: &state, now: at("2026-12-22T20:00:00Z"))
        XCTAssertEqual(run?.failure, .historyLimit)
        XCTAssertEqual(run?.fixURL, apps)
        XCTAssertEqual(attempts, 2, "the old day is tried once, not retried")
        XCTAssertNil(state.backfillFrom, "history stops")
        XCTAssertFalse(state.needsSending(MyselfArtifact(kind: .points, ownerDate: "2025-11-01", bytes: Data("old".utf8), recordCount: 2), complete: true))
        XCTAssertEqual(MyselfRunText.failureLine(.historyLimit), "Not sent: older than the history your myself.md plan keeps")
    }

    @MainActor
    func testAStayOverSeveralDaysSendsItsStartDayAgainWhenItEnds() async throws {
        let container = try ModelContainer(for: Visit.self, LocationPoint.self, RecordingSession.self,
                                           SavedPlace.self, PhotoMoment.self, CountryStay.self,
                                           configurations: ModelConfiguration(isStoredInMemoryOnly: true))
        let trip = Visit(latitude: 48.85, longitude: 2.35, arrivedAt: at("2026-12-15T10:00:00Z"))
        let earlier = Visit(latitude: 48.86, longitude: 2.34, arrivedAt: at("2026-12-10T10:00:00Z"), departedAt: at("2026-12-10T11:00:00Z"))
        container.mainContext.insert(trip)
        container.mainContext.insert(earlier)
        try container.mainContext.save()
        let source = SwiftDataMyselfRecordSource(container: container)
        let lastSend = at("2026-12-21T11:00:00Z")
        let open = try await source.editedDays(since: lastSend, timeZone: utc)
        XCTAssertEqual(open, ["2026-12-15"], "still open")
        // Ended before the last send's instant but on its day: a late departure still sends the start day again.
        trip.departedAt = at("2026-12-21T05:00:00Z")
        try container.mainContext.save()
        let ended = try await source.editedDays(since: lastSend, timeZone: utc)
        XCTAssertEqual(ended, ["2026-12-15"])
        let later = try await source.editedDays(since: at("2026-12-22T11:00:00Z"), timeZone: utc)
        XCTAssertEqual(later, [])
    }

    func testRunHistoryKeepsTheLatestTwenty() {
        var state = MyselfSendState()
        for i in 0..<25 {
            state.record(MyselfRun(id: UUID(), finishedAt: Date(timeIntervalSince1970: Double(i)), kind: .scheduled, sentRecords: i, days: [], alreadyThere: 0, failure: nil, fixURL: nil))
        }
        XCTAssertEqual(state.runs.count, 20)
        XCTAssertEqual(state.runs.first?.sentRecords, 24)
    }

    func testAuthorizeURLCarriesPKCEAndTheRegisteredClient() throws {
        let endpoints = MyselfOAuth.Endpoints(authorization: URL(string: "https://myself.md/auth/authorize")!, token: URL(string: "https://myself.md/auth/token")!)
        let pkce = MyselfOAuth.PKCE(verifier: "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk")
        XCTAssertEqual(pkce.challenge, "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", "RFC 7636 appendix B")
        let url = MyselfOAuth.authorizationURL(endpoints: endpoints, pkce: pkce, state: "st", provider: .apple)
        let items = Dictionary(uniqueKeysWithValues: (URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems ?? []).map { ($0.name, $0.value ?? "") })
        XCTAssertEqual(items["client_id"], "whereday-phone")
        XCTAssertEqual(items["redirect_uri"], "whereday://myself-md/oauth")
        XCTAssertEqual(items["scope"], "myselfmd.connect")
        XCTAssertEqual(items["resource"], "https://myself.md/v1")
        XCTAssertEqual(items["code_challenge_method"], "S256")
        XCTAssertEqual(items["kc_idp_hint"], "apple")
        XCTAssertNil(items["provider"])

        XCTAssertEqual(try MyselfOAuth.code(from: URL(string: "whereday://myself-md/oauth?code=abc&state=st")!, expectedState: "st"), "abc")
        XCTAssertThrowsError(try MyselfOAuth.code(from: URL(string: "whereday://myself-md/oauth?code=abc&state=other")!, expectedState: "st"))
        XCTAssertThrowsError(try MyselfOAuth.code(from: URL(string: "whereday://myself-md/oauth?error=access_denied&state=st")!, expectedState: "st")) {
            XCTAssertEqual($0 as? MyselfOAuth.Failure, .canceled)
        }
    }

    func testRunTextSaysWhatHappenedWithoutRecords() {
        func run(sent: Int, already: Int = 0, failure: MyselfRunFailure? = nil) -> MyselfRun {
            MyselfRun(id: UUID(), finishedAt: Date(), kind: .manual, sentRecords: sent, days: [], alreadyThere: already, failure: failure, fixURL: nil)
        }
        XCTAssertEqual(MyselfRunText.summary(run(sent: 412)), "Sent 412 new records")
        XCTAssertEqual(MyselfRunText.summary(run(sent: 0, already: 3)), "Up to date. myself.md already had these days.")
        XCTAssertEqual(MyselfRunText.summary(run(sent: 0)), "Up to date. Nothing new to send.")
        XCTAssertEqual(MyselfRunText.summary(run(sent: 0, failure: .signedOut)), "Not sent: signed out of myself.md")
        XCTAssertNotNil(MyselfRunText.fixTitle(.storageFull))
        XCTAssertNil(MyselfRunText.fixTitle(.network))
        XCTAssertTrue(MyselfRunFailure.wrongApp.needsSignIn)
        XCTAssertFalse(MyselfRunFailure.storageFull.needsSignIn)
    }

    @MainActor
    func testDailyExportSendsToMyselfOnlyWhenChosenAndConnected() throws {
        let suite = "MyselfScheduleTests-\(UUID().uuidString)"
        let defaults = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { defaults.removePersistentDomain(forName: suite) }
        let credentials = MyselfCredentialStore(service: "md.myself.whereday.tests.\(UUID().uuidString)")
        defer { credentials.delete() }
        var state = MyselfSendState()
        state.backfillFrom = "2026-10-27"
        state.backfillNext = "2026-11-30"
        MyselfSendStateStore.standard.save(state, defaults)

        defaults.set(ArchiveDestination.myself.rawValue, forKey: ObsidianVaultStore.destinationDefaultsKey)
        let signedOut = MyselfConnection(credentials: credentials, defaults: defaults)
        XCTAssertFalse(signedOut.isScheduledDestination, "not connected: the daily export keeps writing files")
        XCTAssertEqual(signedOut.historyFrom, "2026-10-27")
        XCTAssertTrue(signedOut.historyPending)

        XCTAssertTrue(credentials.write("mup_" + String(repeating: "A", count: 43)))
        XCTAssertTrue(MyselfConnection(credentials: credentials, defaults: defaults).isScheduledDestination)
        defaults.set(ArchiveDestination.files.rawValue, forKey: ObsidianVaultStore.destinationDefaultsKey)
        XCTAssertFalse(MyselfConnection(credentials: credentials, defaults: defaults).isScheduledDestination)
    }

    func testProductionServerIsTheDefault() {
        XCTAssertEqual(MyselfClient.server, MyselfClient.production)
        XCTAssertEqual(MyselfOAuth.issuer.absoluteString, "https://myself.md/auth/realms/myselfmd")
        XCTAssertEqual(MyselfOAuth.resource, "https://myself.md/v1")
    }

    func testStagingTestPurchaseEncoding() throws {
        let data = try JSONEncoder().encode(MyselfConnectRequest.Purchase.stagingTest)
        let json = try XCTUnwrap(JSONSerialization.jsonObject(with: data) as? [String: Any])
        XCTAssertEqual(json["store"] as? String, "test")
        XCTAssertEqual(json["product_id"] as? String, "com.bontecou.isome.lifetime.individual")
        XCTAssertTrue(json["expires_at"] is NSNull)
        XCTAssertFalse(MyselfClient.isStaging)
    }

    func testPurchaseRefreshBodyWrapsTheProof() throws {
        let body = try MyselfClient.refreshBody(.stagingTest)
        XCTAssertEqual(String(decoding: body, as: UTF8.self),
                       #"{"purchase":{"expires_at":null,"product_id":"com.bontecou.isome.lifetime.individual","reference":"whereday-ios-debug","store":"test"}}"#)
    }

    func testStagingSubscriptionEncoding() throws {
        let body = try MyselfClient.refreshBody(.stagingSubscription(reference: "whereday-ios-debug", expiresAt: 1_766_000_000_000))
        XCTAssertEqual(String(decoding: body, as: UTF8.self),
                       #"{"purchase":{"expires_at":1766000000000,"product_id":"com.bontecou.isome.individual.weekly","reference":"whereday-ios-debug","store":"test"}}"#)
        XCTAssertFalse(MyselfClient.stagingPlanEnded)
    }

    func testConsentAndAppPlanErrorsAreTheirOwnFailures() {
        let family = URL(string: "https://myself.md/cloud/family")!
        XCTAssertEqual(MyselfIngestResponse.transportError(status: 403, headers: [:], body: Data(#"{"error":"consent_required","reason":"guardian_consent_required","fix_url":"https://myself.md/cloud/family"}"#.utf8)), .consentRequired(fixURL: family))
        XCTAssertEqual(MyselfIngestResponse.transportError(status: 403, headers: [:], body: Data(#"{"error":"quota_exceeded","reason":"app_plan_inactive"}"#.utf8)), .appPlanInactive)
        XCTAssertEqual(MyselfIngestResponse.transportError(status: 403, headers: [:], body: Data(#"{"error":"quota_exceeded","reason":"plan_inactive"}"#.utf8)), .planInactive(fixURL: nil))
        XCTAssertEqual(MyselfRunFailure(.consentRequired(fixURL: family)), .consentRequired)
        XCTAssertEqual(MyselfRunText.failureLine(.consentRequired), "Not sent: a parent or guardian needs to approve myself.md")
    }

    func testAppPlanInactiveRefreshesThePurchaseOnceThenRetries() async {
        let source = Source(); let server = Server()
        source.content = ["2026-12-21": "a", "2026-12-22": "b"]
        server.failures["2026-12-22"] = .appPlanInactive
        var refreshes = 0
        var renewed = sender(source, server)
        renewed.refreshPurchase = { refreshes += 1; server.failures = [:]; return true }
        var state = MyselfSendState(sent: ["x": .init(sha256: "s", complete: true)], coveredThrough: "2026-12-21")
        let run = await renewed.run(.scheduled, state: &state, now: at("2026-12-22T20:00:00Z"))
        XCTAssertTrue(run.succeeded)
        XCTAssertEqual(refreshes, 1)
        XCTAssertEqual(server.uploads.map(\.day), ["2026-12-22", "2026-12-21"])

        // No current purchase: the run fails with RESTORE PURCHASE and doesn't loop.
        server.uploads = []
        source.content["2026-12-22"] = "b2"
        server.failures["2026-12-22"] = .appPlanInactive
        var lapsed = sender(source, server)
        lapsed.refreshPurchase = { refreshes += 1; return false }
        let failed = await lapsed.run(.manual, state: &state, now: at("2026-12-22T21:00:00Z"))
        XCTAssertEqual(failed.failure, .appPlanInactive)
        XCTAssertEqual(refreshes, 2)
        XCTAssertEqual(MyselfRunText.fixTitle(.appPlanInactive), "RESTORE PURCHASE")
    }
}
