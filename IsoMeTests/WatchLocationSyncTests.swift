import CoreLocation
import XCTest
#if canImport(IsoMe)
@testable import IsoMe
#else
@testable import WatchSyncTesting
#endif

final class WatchLocationSyncTests: XCTestCase {
    private let start = Date(timeIntervalSince1970: 1_800_000_000)
    private let sessionID = UUID()

    @MainActor
    func testRecordingControlsConvergeAfterConcurrentOfflineStartAndStop() throws {
        let aDefaults = UserDefaults(suiteName: "recording-control-test.\(UUID())")!
        let bDefaults = UserDefaults(suiteName: "recording-control-test.\(UUID())")!
        defer {
            aDefaults.removeObject(forKey: "sharedRecordingControl.v1")
            bDefaults.removeObject(forKey: "sharedRecordingControl.v1")
        }
        let a = SharedRecordingControl(defaults: aDefaults, enablesTransport: false)
        let b = SharedRecordingControl(defaults: bDefaults, enablesTransport: false)
        a.apply = { _ in true }
        b.apply = { _ in true }
        a.publish(isRecording: true, sessionID: sessionID, startedAt: start)
        b.publish(isRecording: false, sessionID: sessionID, startedAt: start)
        let startMessage = [SharedRecordingControl.messageKey: try JSONEncoder().encode(a.intent!)]
        let stopMessage = [SharedRecordingControl.messageKey: try JSONEncoder().encode(b.intent!)]
        a.receive(stopMessage)
        b.receive(startMessage)
        XCTAssertEqual(a.intent, b.intent)
        XCTAssertEqual(a.intent?.isRecording, false)
        // A later intentional start supersedes the resolved offline stop.
        a.publish(isRecording: true, sessionID: UUID(), startedAt: start)
        let ack = b.receive([SharedRecordingControl.messageKey: try JSONEncoder().encode(a.intent!)])
        a.receive(ack)
        XCTAssertEqual(a.intent, b.intent)
        XCTAssertFalse(a.isWaitingForPeer)
    }

    @MainActor
    func testRecordingControlPersistsPendingIntentAndOnlyAcknowledgesSuccessfulApplication() throws {
        let defaults = UserDefaults(suiteName: "recording-control-test.\(UUID())")!
        defer { defaults.removeObject(forKey: "sharedRecordingControl.v1") }
        let incoming = SharedRecordingIntent(revision: 8, origin: UUID(), sessionID: sessionID,
            startedAt: start, changedAt: start, isRecording: true)
        let message = [SharedRecordingControl.messageKey: try JSONEncoder().encode(incoming)]
        let first = SharedRecordingControl(defaults: defaults, enablesTransport: false)
        first.apply = { _ in false }
        XCTAssertTrue(first.receive(message).isEmpty)
        let restored = SharedRecordingControl(defaults: defaults, enablesTransport: false)
        var applications = 0
        restored.apply = { command in
            XCTAssertEqual(command.sessionID, self.sessionID)
            applications += 1
            return true
        }
        let ack = restored.receive(message)
        XCTAssertNotNil(ack[SharedRecordingControl.ackKey])
        restored.receive(message)
        XCTAssertEqual(applications, 1, "Duplicate deliveries must not restart recording")
        XCTAssertEqual(restored.intent, incoming)
        restored.publish(isRecording: false, sessionID: sessionID, startedAt: start)
        XCTAssertEqual(restored.intent?.revision, 9)
        restored.receive(ack)
        XCTAssertTrue(restored.isWaitingForPeer, "An old acknowledgement cannot clear a newer stop")
    }

    func testRecordingIntentTieBreakIsStableWithoutWallClockOrdering() {
        let low = UUID(uuidString: "00000000-0000-0000-0000-000000000001")!
        let high = UUID(uuidString: "00000000-0000-0000-0000-000000000002")!
        let a = SharedRecordingIntent(revision: 1, origin: low, sessionID: sessionID,
            startedAt: start, changedAt: start.addingTimeInterval(1000), isRecording: true)
        var b = a
        b.origin = high
        b.changedAt = start.addingTimeInterval(-1000)
        XCTAssertTrue(b.supersedes(a))
        XCTAssertFalse(a.supersedes(b))
        b.isRecording = false
        XCTAssertTrue(b.supersedes(a))
        b.revision = 0
        XCTAssertFalse(b.supersedes(a))
    }

    func testRecordedPlacesSurviveRelaunchAndEncodeForPhone() throws {
        var state = WatchLocationSyncState(deviceID: UUID())
        XCTAssertFalse(state.recordPoint(point(seconds: 0)))
        // The pending stay survives a relaunch before it lasts long enough.
        state = try JSONDecoder().decode(WatchLocationSyncState.self, from: JSONEncoder().encode(state))
        XCTAssertFalse(state.recordPoint(point(seconds: 10, latitude: 35.00001)))
        XCTAssertTrue(state.recordPoint(point(seconds: 360)))
        XCTAssertTrue(state.recordPoint(point(seconds: 420, latitude: 35.002)))
        let restored = try JSONDecoder().decode(
            WatchLocationSyncState.self, from: JSONEncoder().encode(state)
        )
        let payload = WatchLocationSyncPayload(
            deviceID: restored.deviceID, sequence: 1, isTrackingEnabled: true,
            activeSessionID: sessionID, sessions: [], points: restored.points,
            visits: restored.visits
        )
        let received = try JSONDecoder().decode(
            WatchLocationSyncPayload.self, from: JSONEncoder().encode(payload)
        )
        XCTAssertEqual(received.visits.count, 1)
        XCTAssertEqual(received.visits[0].arrivedAt, start)
        XCTAssertEqual(received.visits[0].departedAt, start.addingTimeInterval(420))
        XCTAssertEqual(received.points.count, 4)
    }

    func testArrivalAckDoesNotDiscardDepartureRecordedInFlight() throws {
        var state = WatchLocationSyncState(deviceID: UUID())
        state.recordPoint(point(seconds: 0))
        state.recordPoint(point(seconds: 360))
        let arrival = transfer(state, sequence: 1)
        state.pendingTransfers.append(arrival)
        state.recordPoint(point(seconds: 420, latitude: 35.002))
        let closedVisit = state.visits[0]
        state.acknowledge(arrival)
        XCTAssertEqual(state.visits.count, 1)
        XCTAssertEqual(state.visits[0], closedVisit)
        XCTAssertEqual(state.points.count, 1)

        // Retry after a process restart and acknowledge the departure snapshot.
        state = try JSONDecoder().decode(WatchLocationSyncState.self, from: JSONEncoder().encode(state))
        let departure = transfer(state, sequence: 2)
        state.pendingTransfers.append(departure)
        state.acknowledge(departure)
        XCTAssertTrue(state.visits.isEmpty)
        XCTAssertTrue(state.points.isEmpty)
    }

    func testStopClosesVisitAndOldSessionAckPreservesEndUpdate() {
        var state = WatchLocationSyncState(deviceID: UUID())
        state.sessions = [.init(id: sessionID, startedAt: start, endedAt: nil)]
        state.recordPoint(point(seconds: 0))
        state.recordPoint(point(seconds: 360))
        let arrival = transfer(state, sequence: 1)
        state.endVisit(at: start.addingTimeInterval(400))
        state.sessions[0].endedAt = start.addingTimeInterval(400)
        state.acknowledge(arrival)
        XCTAssertEqual(state.visits[0].departedAt, start.addingTimeInterval(400))
        XCTAssertEqual(state.sessions.count, 1)
        state.acknowledge(transfer(state, sequence: 2))
        XCTAssertTrue(state.visits.isEmpty)
        XCTAssertTrue(state.sessions.isEmpty)
    }

    func testOutOfOrderAcknowledgementsKeepOtherTransferSnapshots() {
        var state = WatchLocationSyncState(deviceID: UUID())
        state.recordPoint(point(seconds: 0))
        state.recordPoint(point(seconds: 360))
        let first = transfer(state, sequence: 1)
        state.recordPoint(point(seconds: 420, latitude: 35.002))
        let second = transfer(state, sequence: 2)
        state.pendingTransfers = [first, second]
        state.acknowledge(second)
        XCTAssertEqual(state.pendingTransfers.map(\.sequence), [1])
        state.acknowledge(first)
        XCTAssertTrue(state.pendingTransfers.isEmpty)
        XCTAssertTrue(state.visits.isEmpty)
        XCTAssertEqual(state.lastAckedSequence, 2)
    }

    func testLegacyQueueDecodesAndResendsWithoutDeletingUnacknowledgedVisits() throws {
        let json = """
        {"deviceID":"00000000-0000-0000-0000-000000000001",
         "pendingTransfers":[{"sequence":1,"sessionIDs":[],"pointIDs":[],"visitIDs":[],"createdAt":0}]}
        """
        var state = try JSONDecoder().decode(WatchLocationSyncState.self, from: Data(json.utf8))
        state.recordPoint(point(seconds: 0))
        state.recordPoint(point(seconds: 360))
        state.endVisit(at: start.addingTimeInterval(400))
        state.acknowledge(state.pendingTransfers[0])
        XCTAssertEqual(state.visits.count, 1)
        XCTAssertEqual(state.points.count, 2)
    }

    func testOlderLocationCannotCloseVisitBeforeArrival() {
        var state = WatchLocationSyncState(deviceID: UUID())
        state.recordPoint(point(seconds: 0))
        state.recordPoint(point(seconds: 360))
        XCTAssertFalse(state.recordPoint(point(seconds: -60, latitude: 35.002)))
        XCTAssertEqual(state.visits.count, 1)
        XCTAssertNil(state.visits[0].departedAt)
    }

    func testUpgradeRecoversVisitsFromLegacyQueuedPointsOnce() throws {
        var state = WatchLocationSyncState(deviceID: UUID())
        state.points = [point(seconds: 0), point(seconds: 360), point(seconds: 420, latitude: 35.002),
                        point(seconds: 1000, latitude: 35.002)]
        var json = try XCTUnwrap(JSONSerialization.jsonObject(with: JSONEncoder().encode(state)) as? [String: Any])
        json.removeValue(forKey: "visitRecordingVersion")
        let recovered = try JSONDecoder().decode(
            WatchLocationSyncState.self, from: JSONSerialization.data(withJSONObject: json)
        )
        XCTAssertEqual(recovered.visits.count, 2)
        XCTAssertEqual(recovered.points.count, 4)
        XCTAssertEqual(recovered.visits[0].departedAt, start.addingTimeInterval(420))
        XCTAssertEqual(recovered.visits[1].departedAt, start.addingTimeInterval(1000))
        let restored = try JSONDecoder().decode(WatchLocationSyncState.self, from: JSONEncoder().encode(recovered))
        XCTAssertEqual(restored.visits, recovered.visits)
    }

    func testModernQueueDoesNotRecreateVisitsFromRemainingBatchedPoints() throws {
        var state = WatchLocationSyncState(deviceID: UUID())
        state.recordPoint(point(seconds: 0))
        state.recordPoint(point(seconds: 360))
        state.endVisit(at: start.addingTimeInterval(400))
        var firstBatch = transfer(state, sequence: 1)
        // Simulate a payload whose visit is included but whose point is in a later batch.
        firstBatch.pointIDs = []
        state.acknowledge(firstBatch)
        XCTAssertTrue(state.visits.isEmpty)
        XCTAssertEqual(state.points.count, 2)
        let restored = try JSONDecoder().decode(WatchLocationSyncState.self, from: JSONEncoder().encode(state))
        XCTAssertTrue(restored.visits.isEmpty)
    }

    // MARK: - #620 false stops

    private func walk(_ state: inout WatchLocationSyncState, from: Double, to: Double, step: Double = 10) {
        // ~1.4 m/s northwards, a fix every `step` seconds.
        for t in stride(from: from, through: to, by: step) {
            state.recordPoint(point(seconds: t, latitude: 35 + t * 1.4 / 111_000))
        }
    }

    func testSteadyMovementProducesNoVisitsAndKeepsEveryPoint() {
        var state = WatchLocationSyncState(deviceID: UUID())
        walk(&state, from: 0, to: 600)
        XCTAssertTrue(state.visits.isEmpty)
        XCTAssertEqual(state.points.count, 61)
        state.endVisit(at: start.addingTimeInterval(600))
        XCTAssertTrue(state.visits.isEmpty, "a recording that ends while moving leaves no 0-minute visit")
        XCTAssertEqual(state.points.count, 61)
    }

    func testMoveStayMoveProducesExactlyOneVisitWithCorrectTimes() {
        var state = WatchLocationSyncState(deviceID: UUID())
        walk(&state, from: 0, to: 300)
        let stopLatitude = 35 + 300 * 1.4 / 111_000
        // Stay put for 8 minutes with GPS jitter of a few metres.
        for t in stride(from: 310.0, through: 780, by: 10) {
            let jitter = (Int(t) / 10 % 2 == 0 ? 1 : -1) * 0.00003
            state.recordPoint(point(seconds: t, latitude: stopLatitude + jitter))
        }
        XCTAssertEqual(state.visits.count, 1, "jitter during the stay does not split it")
        XCTAssertNil(state.visits[0].departedAt)
        walk2(&state, latitude: stopLatitude, from: 790, to: 1200)
        state.endVisit(at: start.addingTimeInterval(1200))
        XCTAssertEqual(state.visits.count, 1)
        // The stop began at t=300; the arrival is within one 50 m settle step of it.
        XCTAssertGreaterThanOrEqual(state.visits[0].arrivedAt, start.addingTimeInterval(260))
        XCTAssertLessThanOrEqual(state.visits[0].arrivedAt, start.addingTimeInterval(300))
        let departure = state.visits[0].departedAt ?? .distantPast
        XCTAssertGreaterThan(departure, start.addingTimeInterval(780))
        XCTAssertLessThan(departure, start.addingTimeInterval(900))
        XCTAssertEqual(state.points.count, 31 + 48 + 42)
    }

    private func walk2(_ state: inout WatchLocationSyncState, latitude: Double, from: Double, to: Double) {
        for t in stride(from: from, through: to, by: 10) {
            state.recordPoint(point(seconds: t, latitude: latitude + (t - from + 10) * 1.4 / 111_000))
        }
    }

    func testStayShorterThanMinimumIsNotAVisit() {
        var state = WatchLocationSyncState(deviceID: UUID())
        state.recordPoint(point(seconds: 0))
        state.recordPoint(point(seconds: 120))
        state.endVisit(at: start.addingTimeInterval(200))
        XCTAssertTrue(state.visits.isEmpty)
    }

    func testStayEndedByStoppingBeforeAnotherPointStillCounts() {
        var state = WatchLocationSyncState(deviceID: UUID())
        state.recordPoint(point(seconds: 0))
        state.recordPoint(point(seconds: 200))
        state.endVisit(at: start.addingTimeInterval(400))
        XCTAssertEqual(state.visits.count, 1)
        XCTAssertEqual(state.visits[0].departedAt, start.addingTimeInterval(400))
    }

    private func point(seconds: TimeInterval, latitude: Double = 35) -> WatchLocationSyncPoint {
        WatchLocationSyncPoint(
            id: UUID(), sessionID: sessionID, latitude: latitude, longitude: 139,
            timestamp: start.addingTimeInterval(seconds), altitude: nil, speed: nil,
            horizontalAccuracy: 5
        )
    }

    private func transfer(_ state: WatchLocationSyncState, sequence: Int) -> WatchLocationPendingTransfer {
        WatchLocationPendingTransfer(
            sequence: sequence, sessionIDs: Set(state.sessions.map(\.id)),
            pointIDs: Set(state.points.map(\.id)), visitIDs: Set(state.visits.map(\.id)),
            createdAt: start, visits: state.visits,
            endedSessionIDs: Set(state.sessions.filter { $0.endedAt != nil }.map(\.id))
        )
    }
}

#if canImport(IsoMe)
import SwiftData

@MainActor
final class WatchLocationSyncImportTests: XCTestCase {
    private func snapshotData() throws -> Data {
        let url = try XCTUnwrap(Bundle(for: Self.self).url(
            forResource: "watch-offline-route", withExtension: "json", subdirectory: "Fixtures"
        ))
        return try Data(contentsOf: url)
    }

    private func snapshotContainer() throws -> ModelContainer {
        let schema = Schema([Visit.self, LocationPoint.self, RecordingSession.self,
                             PhotoMoment.self, SavedPlace.self, CountryStay.self])
        return try ModelContainer(for: schema, configurations: ModelConfiguration(isStoredInMemoryOnly: true))
    }

    func testOfflineWatchSnapshotReplaysAllBatchesAndSurvivesLostAck() throws {
        var queue = try JSONDecoder().decode(WatchLocationSyncState.self, from: snapshotData())
        let container = try snapshotContainer()
        let receiver = WatchLocationSyncReceiver()
        receiver.configure(modelContainer: container, activatesConnectivity: false)
        let first = try XCTUnwrap(queue.makePayload())
        XCTAssertEqual(first.points.count, 500)
        queue.registerTransfer(first)
        let wireData = try JSONEncoder().encode(first)
        let firstAck = try XCTUnwrap(receiver.importPayloadData(wireData))
        XCTAssertTrue(firstAck.succeeded)
        XCTAssertEqual(firstAck.importedPointCount, 500)
        XCTAssertEqual(firstAck.importedVisitCount, 2)

        // A valid export can still be incomplete while the Watch has another
        // batch pending. Exercise the real receiver-to-export handoff.
        func checkGPXExport(count: Int, name: String) throws {
            let points = try container.mainContext.fetch(FetchDescriptor<LocationPoint>())
            var options = ExportOptions()
            options.dataKind = .points
            options.format = .gpx
            let rendered = try ExportService.render(visits: [], points: points, options: options)
            XCTAssertTrue(rendered.fileName.hasSuffix(".gpx"))
            let xml = try XCTUnwrap(String(data: rendered.data, encoding: .utf8))
            XCTAssertEqual(xml.components(separatedBy: "<trkpt ").count - 1, count)
            XCTAssertFalse(xml.contains("<wpt "))
            let attachment = XCTAttachment(data: rendered.data, uniformTypeIdentifier: "com.topografix.gpx")
            attachment.name = name
            attachment.lifetime = .keepAlways
            add(attachment)
        }
        try checkGPXExport(count: 500, name: "synthetic-watch-first-batch.gpx")

        // The phone saved the batch, but its acknowledgement was lost. Restart
        // the Watch from its persisted queue and deliver the same data again.
        queue = try JSONDecoder().decode(WatchLocationSyncState.self, from: JSONEncoder().encode(queue))
        let retryAck = try XCTUnwrap(receiver.importPayloadData(wireData))
        XCTAssertTrue(retryAck.succeeded)
        XCTAssertEqual(retryAck.importedPointCount, 0)
        XCTAssertEqual(retryAck.importedVisitCount, 0)
        let transfer = try XCTUnwrap(queue.pendingTransfers.first)
        queue.acknowledge(transfer)
        XCTAssertTrue(queue.needsFollowup(after: transfer))
        // An ended session must remain queued until its final point batch arrives.
        XCTAssertEqual(queue.sessions.count, 1)
        XCTAssertEqual(queue.points.count, 3)

        let last = try XCTUnwrap(queue.makePayload())
        queue.registerTransfer(last)
        XCTAssertTrue(try XCTUnwrap(receiver.importPayloadData(JSONEncoder().encode(last))).succeeded)
        queue.acknowledge(try XCTUnwrap(queue.pendingTransfers.first))
        XCTAssertTrue(queue.points.isEmpty)
        XCTAssertTrue(queue.visits.isEmpty)
        XCTAssertTrue(queue.sessions.isEmpty)
        XCTAssertNil(queue.makePayload())
        XCTAssertEqual(try container.mainContext.fetchCount(FetchDescriptor<LocationPoint>()), 503)
        XCTAssertEqual(try container.mainContext.fetchCount(FetchDescriptor<Visit>()), 2)
        XCTAssertEqual(try container.mainContext.fetchCount(FetchDescriptor<RecordingSession>()), 1)

        // Delayed durable delivery after the queue drained is still idempotent.
        XCTAssertTrue(try XCTUnwrap(receiver.importPayloadData(wireData)).succeeded)
        XCTAssertEqual(try container.mainContext.fetchCount(FetchDescriptor<LocationPoint>()), 503)
        try checkGPXExport(count: 503, name: "synthetic-watch-complete.gpx")
    }

    func testOversizedOfflineWatchPayloadUsesFileTransportAndPreservesReplay() throws {
        let queue = try JSONDecoder().decode(WatchLocationSyncState.self, from: snapshotData())
        let payload = try XCTUnwrap(queue.makePayload())
        let data = try JSONEncoder().encode(payload)
        XCTAssertGreaterThan(data.count, WatchLocationSyncTransport.inlinePayloadByteLimit)
        XCTAssertNil(WatchLocationSyncTransport.inlinePayload(data))
        let directory = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: directory) }
        let file = try WatchLocationSyncTransport.writePayloadFile(data, directory: directory)
        let metadata = [WatchLocationSyncTransport.payloadFileMetadataKey: true]
        let received = try XCTUnwrap(WatchLocationSyncTransport.readPayloadFile(file, metadata: metadata))
        XCTAssertEqual(received, data)
        // The callback may return and its file disappear before actor-bound import.
        try FileManager.default.removeItem(at: file)
        let container = try snapshotContainer()
        let receiver = WatchLocationSyncReceiver()
        receiver.configure(modelContainer: container, activatesConnectivity: false)
        let ack = try XCTUnwrap(receiver.importPayloadData(received))
        XCTAssertTrue(ack.succeeded)
        XCTAssertEqual(ack.importedPointCount, 500)
        XCTAssertEqual(ack.importedVisitCount, 2)
        let retry = try XCTUnwrap(receiver.importPayloadData(received))
        XCTAssertTrue(retry.succeeded)
        XCTAssertEqual(retry.importedPointCount, 0)
        XCTAssertEqual(retry.importedVisitCount, 0)
    }

    func testWatchRouteInlineBoundaryAndUnrelatedFiles() throws {
        XCTAssertNotNil(WatchLocationSyncTransport.inlinePayload(Data(count: 48 * 1024)))
        XCTAssertNil(WatchLocationSyncTransport.inlinePayload(Data(count: 48 * 1024 + 1)))
        let missing = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        XCTAssertNil(try WatchLocationSyncTransport.readPayloadFile(missing, metadata: nil))
        XCTAssertThrowsError(try WatchLocationSyncTransport.readPayloadFile(missing, metadata: [WatchLocationSyncTransport.payloadFileMetadataKey: true]))
    }

    func testSnapshotRejectedBeforePhoneReadyCanRetryWithoutDataLoss() throws {
        var queue = try JSONDecoder().decode(WatchLocationSyncState.self, from: snapshotData())
        let payload = try XCTUnwrap(queue.makePayload())
        queue.registerTransfer(payload)
        let receiver = WatchLocationSyncReceiver()
        let data = try JSONEncoder().encode(payload)
        XCTAssertFalse(try XCTUnwrap(receiver.importPayloadData(data)).succeeded)
        XCTAssertEqual(queue.points.count, 503)
        let container = try snapshotContainer()
        receiver.configure(modelContainer: container, activatesConnectivity: false)
        XCTAssertTrue(try XCTUnwrap(receiver.importPayloadData(data)).succeeded)
        XCTAssertEqual(try container.mainContext.fetchCount(FetchDescriptor<LocationPoint>()), 500)
    }

    func testLegacyWatchSnapshotRecoversMissingVisitsAndImportsThem() throws {
        var json = try XCTUnwrap(JSONSerialization.jsonObject(with: snapshotData()) as? [String: Any])
        json.removeValue(forKey: "visits")
        json.removeValue(forKey: "visitRecordingVersion")
        let queue = try JSONDecoder().decode(WatchLocationSyncState.self, from: JSONSerialization.data(withJSONObject: json))
        XCTAssertEqual(queue.visits.count, 2)
        let receiver = WatchLocationSyncReceiver()
        let container = try snapshotContainer()
        receiver.configure(modelContainer: container, activatesConnectivity: false)
        // 1.7.13 appended route points but never populated visits. Recreate that
        // wire payload first: the phone receives points but shows no places.
        let legacyPayload = WatchLocationSyncPayload(
            deviceID: queue.deviceID, sequence: 1, isTrackingEnabled: false,
            activeSessionID: nil, sessions: queue.sessions, points: queue.points
        )
        XCTAssertTrue(try XCTUnwrap(receiver.importPayloadData(JSONEncoder().encode(legacyPayload))).succeeded)
        XCTAssertEqual(try container.mainContext.fetchCount(FetchDescriptor<Visit>()), 0)
        XCTAssertEqual(try container.mainContext.fetchCount(FetchDescriptor<LocationPoint>()), 503)

        // An upgraded Watch decodes its still-queued points, reconstructs visits,
        // and resends. Existing phone points must not be duplicated.
        let payload = try XCTUnwrap(queue.makePayload())
        XCTAssertTrue(try XCTUnwrap(receiver.importPayloadData(JSONEncoder().encode(payload))).succeeded)
        XCTAssertEqual(try container.mainContext.fetchCount(FetchDescriptor<Visit>()), 2)
        XCTAssertEqual(try container.mainContext.fetchCount(FetchDescriptor<LocationPoint>()), 503)
    }

    func testInvalidWireDataDoesNotImportAnything() throws {
        let receiver = WatchLocationSyncReceiver()
        let container = try snapshotContainer()
        receiver.configure(modelContainer: container, activatesConnectivity: false)
        XCTAssertNil(receiver.importPayloadData(Data("invalid".utf8)))
        var payload = try XCTUnwrap(JSONDecoder().decode(WatchLocationSyncState.self, from: snapshotData()).makePayload())
        payload.version = 999
        XCTAssertFalse(try XCTUnwrap(receiver.importPayloadData(JSONEncoder().encode(payload))).succeeded)
        XCTAssertEqual(try container.mainContext.fetchCount(FetchDescriptor<LocationPoint>()), 0)
    }

    func testSessionOnlyCompletionRefreshesPhoneWithoutNewPointsOrVisits() throws {
        let schema = Schema([Visit.self, LocationPoint.self, RecordingSession.self,
                             PhotoMoment.self, SavedPlace.self, CountryStay.self])
        let container = try ModelContainer(for: schema, configurations: ModelConfiguration(isStoredInMemoryOnly: true))
        let receiver = WatchLocationSyncReceiver()
        receiver.configure(modelContainer: container, activatesConnectivity: false)
        let start = Date(timeIntervalSince1970: 1_800_000_000)
        let sessionID = UUID()
        var payload = WatchLocationSyncPayload(
            deviceID: UUID(), sequence: 1, isTrackingEnabled: true,
            activeSessionID: sessionID,
            sessions: [.init(id: sessionID, startedAt: start, endedAt: nil)], points: []
        )
        XCTAssertTrue(receiver.importPayload(payload).succeeded)
        // The point/visit batches were already delivered; stopping only changes the session.
        payload.sequence = 2
        payload.isTrackingEnabled = false
        payload.activeSessionID = nil
        payload.sessions[0].endedAt = start.addingTimeInterval(60)
        let refreshed = expectation(forNotification: .watchLocationDataImported, object: nil)
        let ack = receiver.importPayload(payload)
        XCTAssertTrue(ack.succeeded)
        XCTAssertEqual(ack.importedSessionCount, 0)
        wait(for: [refreshed], timeout: 1)
        let session = try XCTUnwrap(container.mainContext.fetch(FetchDescriptor<RecordingSession>()).first)
        XCTAssertEqual(session.endedAt, start.addingTimeInterval(60))
    }

    func testWatchPlacesImportOnceAndDepartureRefreshesTimeline() throws {
        let schema = Schema([Visit.self, LocationPoint.self, RecordingSession.self,
                             PhotoMoment.self, SavedPlace.self, CountryStay.self])
        let container = try ModelContainer(for: schema, configurations: ModelConfiguration(isStoredInMemoryOnly: true))
        let receiver = WatchLocationSyncReceiver()
        receiver.configure(modelContainer: container, activatesConnectivity: false)
        var queue = WatchLocationSyncState(deviceID: UUID())
        let start = Date(timeIntervalSince1970: 1_800_000_000)
        let sessionID = UUID()
        for seconds in [0.0, 360] {
            queue.recordPoint(.init(id: UUID(), sessionID: sessionID, latitude: 35,
                                    longitude: 139, timestamp: start.addingTimeInterval(seconds), altitude: nil,
                                    speed: nil, horizontalAccuracy: 5))
        }
        func payload(sequence: Int, includePoints: Bool) -> WatchLocationSyncPayload {
            WatchLocationSyncPayload(deviceID: queue.deviceID, sequence: sequence,
                                     isTrackingEnabled: true, activeSessionID: sessionID,
                                     sessions: [], points: includePoints ? queue.points : [],
                                     visits: queue.visits)
        }
        let arrival = payload(sequence: 1, includePoints: true)
        XCTAssertTrue(receiver.importPayload(arrival).succeeded)
        XCTAssertEqual(receiver.importPayload(arrival).importedVisitCount, 0)
        XCTAssertEqual(try container.mainContext.fetchCount(FetchDescriptor<Visit>()), 1)
        XCTAssertEqual(try container.mainContext.fetchCount(FetchDescriptor<LocationPoint>()), 2)

        queue.endVisit(at: start.addingTimeInterval(600))
        let refreshed = expectation(forNotification: .watchLocationDataImported, object: nil)
        let departure = payload(sequence: 2, includePoints: false)
        XCTAssertTrue(receiver.importPayload(departure).succeeded)
        wait(for: [refreshed], timeout: 1)
        let visit = try XCTUnwrap(container.mainContext.fetch(FetchDescriptor<Visit>()).first)
        XCTAssertEqual(visit.id, queue.visits[0].id)
        XCTAssertEqual(visit.departedAt, start.addingTimeInterval(600))

        // A delayed arrival payload must not reopen a completed visit.
        XCTAssertTrue(receiver.importPayload(arrival).succeeded)
        XCTAssertEqual(visit.departedAt, start.addingTimeInterval(600))
        XCTAssertEqual(try container.mainContext.fetchCount(FetchDescriptor<Visit>()), 1)
    }

    // MARK: - #620 false stops from an older Watch

    private func oldWatchPayload(stops: [WatchLocationSyncVisit], sequence: Int = 1) -> WatchLocationSyncPayload {
        WatchLocationSyncPayload(deviceID: UUID(), sequence: sequence, isTrackingEnabled: true,
                                 activeSessionID: nil, sessions: [], points: [], visits: stops)
    }

    private func stop(at seconds: Double, minutes: Double?) -> WatchLocationSyncVisit {
        let start = Date(timeIntervalSince1970: 1_800_000_000).addingTimeInterval(seconds)
        return WatchLocationSyncVisit(id: UUID(), latitude: 35 + seconds / 100_000, longitude: 139,
                                      arrivedAt: start, departedAt: minutes.map { start.addingTimeInterval($0 * 60) },
                                      horizontalAccuracy: 5)
    }

    func testImportSkipsClosedStopsShorterThanMinimumStay() throws {
        let container = try snapshotContainer()
        let receiver = WatchLocationSyncReceiver()
        receiver.configure(modelContainer: container, activatesConnectivity: false)
        let falseStops = (0..<8).map { stop(at: Double($0) * 20, minutes: 0) }
        let real = stop(at: 1000, minutes: 12)
        let ack = receiver.importPayload(oldWatchPayload(stops: falseStops + [real]))
        XCTAssertTrue(ack.succeeded)
        XCTAssertEqual(ack.importedVisitCount, 1)
        let visits = try container.mainContext.fetch(FetchDescriptor<Visit>())
        XCTAssertEqual(visits.map(\.id), [real.id])
    }

    func testOldWatchArrivalThenShortDeparturePurgesTheStopAndRedeliveryDoesNotRecreateIt() throws {
        let container = try snapshotContainer()
        let receiver = WatchLocationSyncReceiver()
        receiver.configure(modelContainer: container, activatesConnectivity: false)
        var falseStop = stop(at: 0, minutes: nil)
        XCTAssertEqual(receiver.importPayload(oldWatchPayload(stops: [falseStop])).importedVisitCount, 1)
        falseStop.departedAt = falseStop.arrivedAt.addingTimeInterval(30)
        XCTAssertTrue(receiver.importPayload(oldWatchPayload(stops: [falseStop], sequence: 2)).succeeded)
        XCTAssertEqual(try container.mainContext.fetchCount(FetchDescriptor<Visit>()), 0)
        XCTAssertTrue(receiver.importPayload(oldWatchPayload(stops: [falseStop], sequence: 2)).succeeded)
        XCTAssertEqual(try container.mainContext.fetchCount(FetchDescriptor<Visit>()), 0)
    }

    func testCleanupRemovesOnlyUntouchedShortWatchVisitsAndIsRepeatable() throws {
        let container = try snapshotContainer()
        let context = container.mainContext
        func watchVisit(_ seconds: Double, minutes: Double?) -> Visit {
            let dto = stop(at: seconds, minutes: minutes)
            let visit = Visit(id: dto.id, latitude: dto.latitude, longitude: dto.longitude,
                              arrivedAt: dto.arrivedAt, departedAt: dto.departedAt)
            visit.recordedOnWatch = true
            context.insert(visit)
            return visit
        }
        let removable = watchVisit(0, minutes: 0)
        let named = watchVisit(100, minutes: 1); named.customName = "Cafe"
        let noted = watchVisit(200, minutes: 1); noted.notes = "keep"
        let confirmed = watchVisit(300, minutes: 1); confirmed.confirmationStatus = .confirmed
        let saved = watchVisit(400, minutes: 1); saved.placeSource = .userEntered
        let manual = watchVisit(500, minutes: 1); manual.source = .manual
        let long = watchVisit(600, minutes: 10)
        let open = watchVisit(700, minutes: nil)
        let phone = Visit(latitude: 35, longitude: 139, arrivedAt: Date(timeIntervalSince1970: 1_800_000_000),
                          departedAt: Date(timeIntervalSince1970: 1_800_000_030))
        context.insert(phone)
        context.insert(LocationPoint(latitude: 35, longitude: 139, timestamp: removable.arrivedAt, horizontalAccuracy: 5))
        try context.save()

        XCTAssertEqual(try WatchFalseStopCleanup.falseStops(in: context).map(\.id), [removable.id])
        XCTAssertEqual(try WatchFalseStopCleanup.remove(in: context), 1)
        XCTAssertEqual(try WatchFalseStopCleanup.remove(in: context), 0)
        let left = Set(try context.fetch(FetchDescriptor<Visit>()).map(\.id))
        XCTAssertEqual(left, Set([named, noted, confirmed, saved, manual, long, open, phone].map(\.id)))
        XCTAssertEqual(try context.fetchCount(FetchDescriptor<LocationPoint>()), 1)
    }
}
#endif
