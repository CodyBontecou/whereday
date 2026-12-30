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

    private func confirmation(_ action: RecordingLinkAction, recording: Bool, canTrack: Bool = true,
                              _ authorization: CLAuthorizationStatus) -> RecordingConfirmation {
        RecordingConfirmation(action: action, isRecording: recording, canTrack: canTrack, authorization: authorization)
    }

    func testStartLinkWithPermissionGrantedAndDenied() {
        XCTAssertEqual(confirmation(.start, recording: false, .authorizedAlways), .start)
        XCTAssertEqual(confirmation(.start, recording: false, .authorizedWhenInUse), .start)
        // Confirming asks for access, like Start on the map.
        XCTAssertEqual(confirmation(.start, recording: false, .notDetermined), .start)
        XCTAssertEqual(confirmation(.start, recording: false, .denied), .locationOff)
        XCTAssertEqual(confirmation(.start, recording: false, .restricted), .locationOff)
        XCTAssertEqual(confirmation(.start, recording: true, .authorizedAlways), .alreadyRecording)
        // The plan comes first: confirming shows the plans.
        XCTAssertEqual(confirmation(.start, recording: false, canTrack: false, .denied), .start)
    }

    func testStopLinkWithPermissionGrantedAndDenied() {
        XCTAssertEqual(confirmation(.stop, recording: true, .authorizedAlways), .stop)
        XCTAssertEqual(confirmation(.stop, recording: true, .denied), .stop)
        XCTAssertEqual(confirmation(.stop, recording: false, .authorizedAlways), .alreadyStopped)
        XCTAssertEqual(confirmation(.stop, recording: false, .denied), .alreadyStopped)
    }

    // MARK: - Publishing

    func testManagerPublishesRecordingStoppedAndInterrupted() throws {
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
        manager.syncDataToWatch()
        XCTAssertEqual(RecordingWidgetSnapshot.load(from: defaults), .init(isRecording: true, startedAt: start))

        // Location turned off in Settings: nothing is recorded, although tracking resumes once it's back.
        manager.authorizationStatus = .denied
        manager.publishRecordingWidgetSnapshot()
        XCTAssertEqual(RecordingWidgetSnapshot.load(from: defaults), .stopped)

        manager.authorizationStatus = .authorizedAlways
        manager.publishRecordingWidgetSnapshot()
        XCTAssertEqual(RecordingWidgetSnapshot.load(from: defaults)?.isRecording, true)
        manager.stopTracking()
        XCTAssertEqual(RecordingWidgetSnapshot.load(from: defaults), .stopped)
    }
}
