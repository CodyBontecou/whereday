import XCTest
@testable import IsoMe

final class AutoStartPolicyTests: XCTestCase {
    private let now = Date(timeIntervalSince1970: 1_800_000_000)
    private var settings: AutoStartSettings { var s = AutoStartSettings(); s.smartStartEnabled = true; return s }
    private let perms = AutoStartPermissions(hasAlwaysLocation: true, motionAuthorized: true)
    private let idle = AutoStartState(isTracking: false)
    private let driving = AutoStartSignal(activity: .automotive, confidence: 0.9, movementMeters: 500)

    private func eval(_ s: AutoStartSettings? = nil, _ p: AutoStartPermissions? = nil,
                      _ sig: AutoStartSignal? = nil, _ st: AutoStartState? = nil) -> AutoStartDecision {
        AutoStartPolicy.evaluate(settings: s ?? settings, permissions: p ?? perms,
                                 signal: sig ?? driving, state: st ?? idle, now: now)
    }

    func testDefaultsAreOff() {
        XCTAssertFalse(AutoStartSettings().smartStartEnabled)
        XCTAssertEqual(eval(AutoStartSettings()), .suppress(.disabled))
    }

    func testStartsOnConfidentDriving() {
        guard case .start(.smartMotion, _) = eval() else { return XCTFail() }
    }

    func testMissingPermissions() {
        XCTAssertEqual(eval(nil, AutoStartPermissions(hasAlwaysLocation: false, motionAuthorized: true)), .suppress(.missingAlwaysLocation))
        XCTAssertEqual(eval(nil, AutoStartPermissions(hasAlwaysLocation: true, motionAuthorized: false)), .suppress(.missingMotion))
        XCTAssertEqual(eval(nil, AutoStartPermissions(hasAlwaysLocation: true, motionAuthorized: true, canTrack: false)), .suppress(.notAllowedToTrack))
    }

    func testLocationWakeDoesNotNeedMotion() {
        var sig = driving; sig.source = .significantLocationChange
        guard case .start(.significantLocationChange, _) = eval(nil, AutoStartPermissions(hasAlwaysLocation: true, motionAuthorized: false), sig) else { return XCTFail() }
    }

    func testLowConfidence() {
        var sig = driving; sig.confidence = 0.5
        XCTAssertEqual(eval(nil, nil, sig), .suppress(.lowConfidence))
    }

    func testMovementThreshold() {
        var sig = driving; sig.movementMeters = 50
        XCTAssertEqual(eval(nil, nil, sig), .suppress(.insufficientMovement))
    }

    func testActivityToggles() {
        var s = settings; s.driving = false
        XCTAssertEqual(eval(s), .suppress(.activityNotEnabled))
        var walk = driving; walk.activity = .walking
        s = settings; s.walkingRunning = false
        XCTAssertEqual(eval(s, nil, walk), .suppress(.activityNotEnabled))
        var bike = driving; bike.activity = .cycling
        guard case .start = eval(nil, nil, bike) else { return XCTFail() }
        var still = driving; still.activity = .stationary
        XCTAssertEqual(eval(nil, nil, still), .suppress(.activityNotEnabled))
    }

    func testManualStopCooldown() {
        var st = idle; st.lastManualStopAt = now.addingTimeInterval(-60)
        XCTAssertEqual(eval(nil, nil, nil, st), .suppress(.manualStopCooldown))
        st.lastManualStopAt = now.addingTimeInterval(-3_600)
        guard case .start = eval(nil, nil, nil, st) else { return XCTFail() }
    }

    func testAutoStartCooldown() {
        var st = idle; st.lastAutoStartAt = now.addingTimeInterval(-60)
        XCTAssertEqual(eval(nil, nil, nil, st), .suppress(.autoStartCooldown))
    }

    func testAlreadyTrackingIsNoop() {
        let st = AutoStartState(isTracking: true, trackingStartSource: .manual)
        guard case .noop = eval(nil, nil, nil, st) else { return XCTFail() }
    }

    func testStationaryStopOnlyForSmartSessionsWhenEnabled() {
        var still = AutoStartSignal(activity: .stationary, confidence: 0.9, movementMeters: 0, duration: 900)
        var s = settings
        let auto = AutoStartState(isTracking: true, trackingStartSource: .smartMotion)
        guard case .noop = eval(s, nil, still, auto) else { return XCTFail() }
        s.stationaryStopAfter = 600
        guard case .stop = eval(s, nil, still, auto) else { return XCTFail() }
        still.duration = 100
        guard case .noop = eval(s, nil, still, auto) else { return XCTFail() }
        still.duration = 900
        for src in [TrackingStartSource.manual, .shortcut, .carPlayShortcut, .workoutShortcut] {
            guard case .noop = eval(s, nil, still, AutoStartState(isTracking: true, trackingStartSource: src)) else { return XCTFail("\(src)") }
        }
    }

    func testDisabledStillBeatsTracking() {
        XCTAssertEqual(eval(AutoStartSettings(), nil, nil, AutoStartState(isTracking: true, trackingStartSource: .smartMotion)), .suppress(.disabled))
    }
}
