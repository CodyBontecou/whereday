import CoreLocation
import SwiftData
import XCTest
@testable import IsoMe

@MainActor
final class RecordingWidgetTests: XCTestCase {
    private let now = Date(timeIntervalSince1970: 1_800_000_000)

    // MARK: - Timeline entries

    func testTimelineWhileRecordingCountsFromTheStartAndOffersStop() throws {
        let start = now.addingTimeInterval(-5_400)
        let timeline = RecordingEntry.timeline(snapshot: .init(isRecording: true, startedAt: start), now: now)
        XCTAssertEqual(timeline.entries.count, 1)
        let entry = try XCTUnwrap(timeline.entries.first)
        XCTAssertEqual(entry.date, now)
        XCTAssertEqual(entry.state, .recording(since: start))
        XCTAssertEqual(entry.action, .stop)
    }

    func testTimelineWhileStoppedOffersStart() throws {
        let entry = try XCTUnwrap(RecordingEntry.timeline(snapshot: .stopped, now: now).entries.first)
        XCTAssertEqual(entry.state, .stopped)
        XCTAssertEqual(entry.action, .start)
    }

    func testTimelineWithoutDataIsNeutralAndOnlyOpensTheApp() throws {
        let defaults = makeIsolatedDefaults()
        let missing = RecordingWidgetSnapshot.load(from: defaults)
        XCTAssertNil(missing)
        let entry = try XCTUnwrap(RecordingEntry.timeline(snapshot: missing, now: now).entries.first)
        XCTAssertEqual(entry.state, .unknown)
        XCTAssertNil(entry.action)

        defaults.set(Data("not json".utf8), forKey: RecordingWidgetSnapshot.userDefaultsKey)
        XCTAssertNil(RecordingWidgetSnapshot.load(from: defaults))
    }

    func testAStartInTheFutureNeverCountsDown() {
        let entry = RecordingEntry(date: now, snapshot: .init(isRecording: true, startedAt: now.addingTimeInterval(60)))
        XCTAssertEqual(entry.state, .recording(since: now))
        XCTAssertEqual(RecordingEntry(date: now, snapshot: .init(isRecording: true, startedAt: nil)).state, .recording(since: nil))
    }

    // MARK: - Link and confirmation

    func testLinksRoundTripAndRejectAnythingElse() throws {
        for action in [RecordingLinkAction.start, .stop] {
            XCTAssertEqual(RecordingLinkAction(url: try XCTUnwrap(action.url)), action)
        }
        XCTAssertEqual(RecordingLinkAction.start.url?.absoluteString, "whereday://recording/start")
        XCTAssertEqual(RecordingLinkAction.stop.url?.absoluteString, "whereday://recording/stop")
        for other in ["whereday://stop", "whereday://recording", "whereday://recording/toggle", "whereday://recording/start/now", "whereday://atlas/start"] {
            XCTAssertNil(RecordingLinkAction(url: try XCTUnwrap(URL(string: other))), other)
        }
    }

    private func confirmation(_ action: RecordingLinkAction, _ state: LocationManager.RecordingState, canTrack: Bool = true,
                              _ authorization: CLAuthorizationStatus) -> RecordingConfirmation {
        RecordingConfirmation(action: action, state: state, canTrack: canTrack, authorization: authorization)
    }

    func testStartLinkWithPermissionGrantedAndDenied() {
        XCTAssertEqual(confirmation(.start, .stopped, .authorizedAlways), .start)
        XCTAssertEqual(confirmation(.start, .stopped, .authorizedWhenInUse), .start)
        // Confirming asks for access, like Start on the map.
        XCTAssertEqual(confirmation(.start, .stopped, .notDetermined), .start)
        XCTAssertEqual(confirmation(.start, .stopped, .denied), .locationOff)
        XCTAssertEqual(confirmation(.start, .stopped, .restricted), .locationOff)
        XCTAssertEqual(confirmation(.start, .recording, .authorizedAlways), .alreadyRecording)
        XCTAssertEqual(confirmation(.start, .interrupted, .denied), .locationOff)
        XCTAssertEqual(confirmation(.start, .interrupted, .restricted), .locationOff)
        XCTAssertEqual(confirmation(.start, .interrupted, .notDetermined), .start)
        // The plan comes first: confirming shows the plans.
        XCTAssertEqual(confirmation(.start, .stopped, canTrack: false, .denied), .start)
    }

    func testStopLinkWithPermissionGrantedAndDenied() {
        XCTAssertEqual(confirmation(.stop, .recording, .authorizedAlways), .stop)
        // Ends the open session, so it doesn't resume when location is allowed again.
        XCTAssertEqual(confirmation(.stop, .interrupted, .denied), .stop)
        XCTAssertEqual(confirmation(.stop, .stopped, .authorizedAlways), .alreadyStopped)
        XCTAssertEqual(confirmation(.stop, .stopped, .denied), .alreadyStopped)
    }

    // MARK: - Publishing

    /// Core Location's answer to "is location allowed", for the manager's own permission callback.
    private final class StubCoreLocationManager: CLLocationManager {
        var status = CLAuthorizationStatus.authorizedAlways
        override var authorizationStatus: CLAuthorizationStatus { status }
        override var accuracyAuthorization: CLAccuracyAuthorization { .fullAccuracy }
    }

    private struct Fixture {
        let defaults: UserDefaults
        let manager: LocationManager
        let container: ModelContainer
        let start: Date
        let coreLocation: StubCoreLocationManager

        var snapshot: RecordingWidgetSnapshot? { .load(from: defaults) }
        @MainActor var sessions: [RecordingSession] {
            get throws { try container.mainContext.fetch(FetchDescriptor<RecordingSession>()) }
        }
        @MainActor func outcome(of action: RecordingLinkAction) -> RecordingConfirmation {
            RecordingConfirmation(action: action, manager: manager, canTrack: true)
        }
        /// What tapping the widget leads to, going by what the widget shows.
        @MainActor func widgetTap() throws -> RecordingConfirmation {
            outcome(of: try XCTUnwrap(RecordingEntry(date: Date(), snapshot: snapshot).action))
        }
    }

    /// Recording with one saved point.
    private func makeRecording() throws -> Fixture {
        let defaults = makeIsolatedDefaults()
        let manager = makeIsolatedLocationManager(defaults: defaults)
        manager.isLiveActivityEnabled = false
        let container = try ModelContainer(
            for: Visit.self, LocationPoint.self, RecordingSession.self, PhotoMoment.self, SavedPlace.self,
            configurations: ModelConfiguration(isStoredInMemoryOnly: true))
        manager.setModelContext(container.mainContext)
        XCTAssertEqual(RecordingWidgetSnapshot.load(from: defaults), .stopped)

        let start = now.addingTimeInterval(-60)
        manager.authorizationStatus = .authorizedAlways
        manager.isTrackingEnabled = true
        manager.trackingStartTime = start
        manager.reconcileRecordingSessions()
        container.mainContext.insert(LocationPoint(latitude: 1, longitude: 2, timestamp: start, horizontalAccuracy: 5))
        try container.mainContext.save()
        manager.syncDataToWatch()
        return Fixture(defaults: defaults, manager: manager, container: container, start: start,
                       coreLocation: StubCoreLocationManager())
    }

    private func changePermission(_ fixture: Fixture, to status: CLAuthorizationStatus) async {
        fixture.coreLocation.status = status
        fixture.manager.locationManagerDidChangeAuthorization(fixture.coreLocation)
        for _ in 0..<1_000 where fixture.manager.authorizationStatus != status { await Task.yield() }
        XCTAssertEqual(fixture.manager.authorizationStatus, status)
    }

    func testPublishesRecordingThenStopped() throws {
        let fixture = try makeRecording()
        XCTAssertEqual(fixture.snapshot, .init(isRecording: true, startedAt: fixture.start))
        XCTAssertEqual(try fixture.widgetTap(), .stop)
        XCTAssertEqual(fixture.outcome(of: .start), .alreadyRecording)

        fixture.manager.stopTracking()
        XCTAssertEqual(fixture.snapshot, .stopped)
        XCTAssertEqual(try fixture.widgetTap(), .start)
        XCTAssertEqual(fixture.outcome(of: .stop), .alreadyStopped)
    }

    func testLocationRevokedWhileRecordingShowsStartWhichLeadsToSettings() async throws {
        for status in [CLAuthorizationStatus.denied, .restricted] {
            let fixture = try makeRecording()
            await changePermission(fixture, to: status)
            XCTAssertEqual(fixture.manager.recordingState, .interrupted)
            XCTAssertEqual(fixture.snapshot, .stopped)
            XCTAssertEqual(try fixture.widgetTap(), .locationOff)

            // Nothing recorded so far is lost, and the session is still open.
            XCTAssertEqual(try fixture.container.mainContext.fetchCount(FetchDescriptor<LocationPoint>()), 1)
            XCTAssertEqual(try fixture.sessions.map(\.endedAt), [nil])
        }
    }

    func testPermissionRestoredAfterRevocationShowsTheSameRecordingAgain() async throws {
        let fixture = try makeRecording()
        let session = try XCTUnwrap(try fixture.sessions.first?.id)
        await changePermission(fixture, to: .denied)
        await changePermission(fixture, to: .authorizedAlways)
        XCTAssertEqual(fixture.manager.recordingState, .recording)
        XCTAssertEqual(fixture.snapshot, .init(isRecording: true, startedAt: fixture.start))
        XCTAssertEqual(try fixture.widgetTap(), .stop)
        XCTAssertEqual(fixture.outcome(of: .start), .alreadyRecording)
        XCTAssertEqual(try fixture.sessions.map(\.id), [session])
        XCTAssertEqual(try fixture.container.mainContext.fetchCount(FetchDescriptor<LocationPoint>()), 1)
        fixture.manager.stopTracking()
    }

    func testStoppingWhileRevokedDoesNotResumeWhenPermissionReturns() async throws {
        let fixture = try makeRecording()
        await changePermission(fixture, to: .denied)
        // A widget that hasn't redrawn yet still offers Stop.
        XCTAssertEqual(fixture.outcome(of: .stop), .stop)
        fixture.manager.stopTracking()
        XCTAssertEqual(try fixture.sessions.filter { $0.endedAt == nil }.count, 0)
        await changePermission(fixture, to: .authorizedAlways)
        XCTAssertEqual(fixture.manager.recordingState, .stopped)
        XCTAssertEqual(fixture.snapshot, .stopped)
        XCTAssertEqual(try fixture.widgetTap(), .start)
        XCTAssertEqual(try fixture.container.mainContext.fetchCount(FetchDescriptor<LocationPoint>()), 1)
    }
}
