import UserNotifications
import XCTest
@testable import IsoMe

@MainActor
final class TrackingClosedAlertTests: XCTestCase {
    func testOnByDefaultAndOnlyWhileRecording() {
        let defaults = makeIsolatedDefaults()
        XCTAssertTrue(TrackingClosedAlert.shouldSend(isRecording: true, defaults: defaults))
        XCTAssertFalse(TrackingClosedAlert.shouldSend(isRecording: false, defaults: defaults))
    }

    func testTurnedOffInSettings() {
        let defaults = makeIsolatedDefaults()
        defaults.set(false, forKey: TrackingClosedAlert.enabledKey)
        XCTAssertFalse(TrackingClosedAlert.shouldSend(isRecording: true, defaults: defaults))
    }

    func testAsksPermissionOnlyInTheOpenAppWithTheAlertOn() {
        let defaults = makeIsolatedDefaults()
        XCTAssertTrue(TrackingClosedAlert.shouldAskPermission(isAppActive: true, defaults: defaults))
        XCTAssertFalse(TrackingClosedAlert.shouldAskPermission(isAppActive: false, defaults: defaults))
        defaults.set(false, forKey: TrackingClosedAlert.enabledKey)
        XCTAssertFalse(TrackingClosedAlert.shouldAskPermission(isAppActive: true, defaults: defaults))
    }

    func testRequestFiresOnceAfterTheProcessEnds() throws {
        let request = TrackingClosedAlert.makeRequest()
        XCTAssertEqual(request.identifier, TrackingClosedAlert.requestIdentifier)
        XCTAssertFalse(request.content.title.isEmpty)
        XCTAssertFalse(request.content.body.isEmpty)
        let trigger = try XCTUnwrap(request.trigger as? UNTimeIntervalNotificationTrigger)
        XCTAssertFalse(trigger.repeats)
        XCTAssertLessThanOrEqual(trigger.timeInterval, 5)
    }
}
