import XCTest
@testable import IsoMe

final class VisitInferenceServiceTests: XCTestCase {
    private let start = Date(timeIntervalSince1970: 1_577_836_800)

    private func point(_ minute: Double, _ lat: Double = 37.7, _ lon: Double = -122.4, accuracy: Double = 10) -> ImportedLocationPoint {
        ImportedLocationPoint(latitude: lat, longitude: lon, timestamp: start.addingTimeInterval(minute * 60),
                              altitude: nil, speed: nil, horizontalAccuracy: accuracy, isOutlier: false)
    }

    func testStationaryPointsBecomeOneVisit() {
        let visits = VisitInferenceService.infer(from: (0...6).map { point(Double($0) * 5) })
        XCTAssertEqual(visits.count, 1)
        XCTAssertEqual(visits[0].arrivedAt, start)
        XCTAssertEqual(visits[0].departedAt, start.addingTimeInterval(30 * 60))
    }

    func testMovingPointsProduceNoVisit() {
        let moving = (0...10).map { point(Double($0) * 5, 37.7 + Double($0) * 0.005) }
        XCTAssertTrue(VisitInferenceService.infer(from: moving).isEmpty)
    }

    func testSparseAndShortDwellsAreDiscarded() {
        XCTAssertTrue(VisitInferenceService.infer(from: [point(0), point(60), point(120)]).isEmpty)
        XCTAssertTrue(VisitInferenceService.infer(from: [point(0), point(3), point(6)]).isEmpty)
    }

    func testClustersSplitByLongGapMergeWhenWithinMergeGap() {
        // Two stays at the same place with a 20 min gap: split by maximumGap (10 min), rejoined by mergeGap (30 min).
        let points = (0...3).map { point(Double($0) * 5) } + (0...3).map { point(35 + Double($0) * 5) }
        let options = VisitInferenceService.Options(maximumGap: 10 * 60, mergeGap: 30 * 60)
        let visits = VisitInferenceService.infer(from: points, options: options)
        XCTAssertEqual(visits.count, 1)
        XCTAssertEqual(visits[0].arrivedAt, start)
        XCTAssertEqual(visits[0].departedAt, start.addingTimeInterval(50 * 60))
        // Without the merge allowance they stay two visits (each 15 min).
        let separate = VisitInferenceService.infer(from: points, options: .init(maximumGap: 10 * 60, mergeGap: 5 * 60))
        XCTAssertEqual(separate.count, 2)
    }

    func testTeleportSpikeDoesNotSplitVisit() {
        var points = (0...6).map { point(Double($0) * 5) }
        points[3] = point(15, 38.7, -121.4)
        XCTAssertEqual(VisitInferenceService.infer(from: points).count, 1)
    }

    func testPoorAccuracyPointsAreIgnored() {
        XCTAssertTrue(VisitInferenceService.infer(from: (0...6).map { point(Double($0) * 5, accuracy: 500) }).isEmpty)
    }
}
