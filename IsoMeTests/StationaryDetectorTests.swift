import XCTest
import CoreLocation
@testable import IsoMe

/// "Save battery when still" (#182): when a recording phone counts as still, when it moves again,
/// and which resting strategy its location access allows.
@MainActor
final class StationaryDetectorTests: XCTestCase {

    private let start = Date(timeIntervalSince1970: 1_800_000_000)
    private let origin = CLLocationCoordinate2D(latitude: 37.7749, longitude: -122.4194)

    /// A fix `north` metres north of the origin, `t` seconds after `start`.
    private func fix(t: TimeInterval, north: Double = 0, accuracy: CLLocationAccuracy = 5) -> CLLocation {
        let metresPerDegree = 111_320.0
        return CLLocation(
            coordinate: CLLocationCoordinate2D(latitude: origin.latitude + north / metresPerDegree, longitude: origin.longitude),
            altitude: 0,
            horizontalAccuracy: accuracy,
            verticalAccuracy: 5,
            timestamp: start.addingTimeInterval(t)
        )
    }

    private var dwell: TimeInterval { StationaryPolicy.dwell }

    private func movedDistance(_ event: StationaryDetector.Event?) -> CLLocationDistance? {
        guard case .movedAway(let distance)? = event else { return nil }
        return distance
    }

    // MARK: - Becoming still

    func testRestsAfterStayingWithinTheRadiusForTheDwell() {
        var detector = StationaryDetector()
        XCTAssertNil(detector.process([fix(t: 0), fix(t: 60, north: 20), fix(t: 120, north: -30)]))
        XCTAssertEqual(detector.stationaryDueDate, start.addingTimeInterval(dwell))

        XCTAssertFalse(detector.evaluate(at: start.addingTimeInterval(dwell - 1)))
        XCTAssertTrue(detector.evaluate(at: start.addingTimeInterval(dwell)))
        XCTAssertTrue(detector.isStationary)
        XCTAssertNil(detector.stationaryDueDate, "No new check is due while resting")
    }

    func testNoFixesNeededOnceTheStayHasStarted() {
        // A still phone with a 5 m distance filter reports nothing; the timer alone decides.
        var detector = StationaryDetector()
        _ = detector.process([fix(t: 0)])
        XCTAssertTrue(detector.evaluate(at: start.addingTimeInterval(dwell + 3600)))
    }

    func testMovingRestartsTheStay() {
        var detector = StationaryDetector()
        _ = detector.process([fix(t: 0), fix(t: 200, north: 80)])
        XCTAssertFalse(detector.evaluate(at: start.addingTimeInterval(dwell)),
                       "Moving 80 m at 200 s restarts the clock")
        XCTAssertEqual(detector.stationaryDueDate, start.addingTimeInterval(200 + dwell))
    }

    func testWalkingNeverRests() {
        var detector = StationaryDetector()
        for step in 0..<30 {
            _ = detector.process([fix(t: Double(step) * 30, north: Double(step) * 60)])
            XCTAssertFalse(detector.evaluate(at: start.addingTimeInterval(Double(step) * 30)))
        }
    }

    func testIndoorDriftWithinItsUncertaintyStaysStill() {
        var detector = StationaryDetector()
        _ = detector.process([fix(t: 0, accuracy: 10), fix(t: 120, north: 70, accuracy: 80)])
        XCTAssertTrue(detector.evaluate(at: start.addingTimeInterval(dwell)),
                      "A ±80 m fix 70 m away is drift, not movement")
    }

    func testUnusableFixesNeitherStartNorResetTheStay() {
        var detector = StationaryDetector()
        _ = detector.process([fix(t: 0, accuracy: 500)])
        XCTAssertNil(detector.anchor)
        _ = detector.process([fix(t: 10), fix(t: 100, north: 900, accuracy: 1_000), fix(t: 110, accuracy: -1)])
        XCTAssertEqual(detector.stationaryDueDate, start.addingTimeInterval(10 + dwell))
    }

    // MARK: - Moving again

    private func restingDetector() -> StationaryDetector {
        var detector = StationaryDetector()
        _ = detector.process([fix(t: 0)])
        XCTAssertTrue(detector.evaluate(at: start.addingTimeInterval(dwell)))
        return detector
    }

    func testFixClearOfTheSpotWakesTheGPS() {
        var detector = restingDetector()
        XCTAssertEqual(movedDistance(detector.process([fix(t: dwell + 60, north: 250, accuracy: 30)])) ?? -1, 250, accuracy: 3)
        XCTAssertFalse(detector.isStationary)
        XCTAssertEqual(detector.anchor?.timestamp, start.addingTimeInterval(dwell + 60),
                       "The fix that woke the GPS starts the next stay")
    }

    func testRoughSignificantChangeFixWithinItsUncertaintyKeepsResting() {
        var detector = restingDetector()
        XCTAssertNil(detector.process([fix(t: dwell + 600, north: 300, accuracy: 1_000)]))
        XCTAssertTrue(detector.isStationary)
    }

    func testRoughFixFarAwayWakesTheGPS() {
        var detector = restingDetector()
        XCTAssertEqual(movedDistance(detector.process([fix(t: dwell + 600, north: 2_000, accuracy: 1_000)])) ?? -1, 2_000, accuracy: 10)
        XCTAssertNil(detector.anchor, "A rough fix can't start the next stay")
    }

    func testSmallDriftWhileRestingKeepsResting() {
        var detector = restingDetector()
        XCTAssertNil(detector.process([fix(t: dwell + 60, north: 60, accuracy: 10)]))
        XCTAssertTrue(detector.isStationary)
    }

    func testGeofenceExitStartsAFreshStay() {
        var detector = restingDetector()
        detector.markMoving()
        XCTAssertFalse(detector.isStationary)
        XCTAssertNil(detector.anchor)
        XCTAssertNil(detector.stationaryDueDate)
    }

    func testRestoreAfterRelaunchKeepsResting() {
        var detector = StationaryDetector()
        let record = StationaryAnchorRecord(fix(t: 0, north: 10, accuracy: 12))
        detector.restore(anchor: record.location)
        XCTAssertTrue(detector.isStationary)
        XCTAssertNil(detector.process([fix(t: 3600, north: 30)]))
        XCTAssertEqual(movedDistance(detector.process([fix(t: 3700, north: 400)])) ?? -1, 390, accuracy: 3)
    }

    func testAnchorRecordRoundTripsThroughDefaults() {
        let defaults = makeIsolatedDefaults()
        XCTAssertNil(StationaryAnchorRecord.load(from: defaults))
        let record = StationaryAnchorRecord(fix(t: 42, north: 10, accuracy: 12))
        record.save(to: defaults)
        XCTAssertEqual(StationaryAnchorRecord.load(from: defaults), record)
        XCTAssertEqual(record.location.timestamp, start.addingTimeInterval(42))
        StationaryAnchorRecord.clear(from: defaults)
        XCTAssertNil(StationaryAnchorRecord.load(from: defaults))
    }

    // MARK: - Strategy

    func testAlwaysAccessUsesAGeofence() {
        XCTAssertEqual(StationaryStrategy.preferred(authorization: .authorizedAlways, regionMonitoringAvailable: true),
                       .geofence)
    }

    func testWhileUsingAccessKeepsCoarseUpdates() {
        // No new permission: without Always, iOS can't monitor regions or restart updates from the background.
        XCTAssertEqual(StationaryStrategy.preferred(authorization: .authorizedWhenInUse, regionMonitoringAvailable: true),
                       .coarseUpdates)
        XCTAssertEqual(StationaryStrategy.preferred(authorization: .authorizedAlways, regionMonitoringAvailable: false),
                       .coarseUpdates)
    }

    // MARK: - Setting

    func testSettingIsOffByDefaultAndPersists() {
        let defaults = makeIsolatedDefaults()
        let manager = makeIsolatedLocationManager(defaults: defaults)
        XCTAssertFalse(manager.isAdaptiveTrackingEnabled)
        XCTAssertFalse(manager.isResting)

        manager.setAdaptiveTrackingEnabled(true)
        XCTAssertTrue(defaults.bool(forKey: StationaryPolicy.enabledKey))
        XCTAssertTrue(makeIsolatedLocationManager(defaults: defaults).isAdaptiveTrackingEnabled)

        manager.setAdaptiveTrackingEnabled(false)
        XCTAssertFalse(makeIsolatedLocationManager(defaults: defaults).isAdaptiveTrackingEnabled)
    }

    func testStopTrackingLeavesNoRestBehind() {
        let defaults = makeIsolatedDefaults()
        StationaryAnchorRecord(fix(t: 0)).save(to: defaults)
        let manager = makeIsolatedLocationManager(defaults: defaults)
        manager.setAdaptiveTrackingEnabled(true)
        manager.stopTracking()
        XCTAssertFalse(manager.isResting)
        XCTAssertNil(manager.restingSince)
        XCTAssertNil(StationaryAnchorRecord.load(from: defaults))
    }
}
