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

    func testAdjacentClustersMerge() {
        var points = (0...3).map { point(Double($0) * 5) }
        points += (0...3).map { point(25 + Double($0) * 5, 37.7005) } // ~55 m away, 10 min later
        XCTAssertEqual(VisitInferenceService.infer(from: points, options: .init(radius: 30, maximumGap: 3600)).count, 2)
        XCTAssertEqual(VisitInferenceService.infer(from: points).count, 1)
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
