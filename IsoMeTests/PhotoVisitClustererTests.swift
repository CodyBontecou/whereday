import XCTest
@testable import IsoMe

final class PhotoVisitClustererTests: XCTestCase {
    private let base = Date(timeIntervalSince1970: 1_700_000_000)

    private func photo(_ minutes: Double, lat: Double = 40.0, lon: Double = -70.0) -> PhotoAssetMetadata {
        PhotoAssetMetadata(
            assetLocalIdentifier: UUID().uuidString, takenAt: base.addingTimeInterval(minutes * 60),
            latitude: lat, longitude: lon, coordinateSource: .photoGPS
        )
    }

    func testNearbyPhotosFormOneVisitWithMargin() {
        let result = PhotoVisitClusterer.cluster([photo(30), photo(0), photo(10, lat: 40.0005)])
        XCTAssertEqual(result.count, 1)
        XCTAssertEqual(result[0].photoCount, 3)
        XCTAssertEqual(result[0].arrivedAt, base.addingTimeInterval(-PhotoVisitClusterer.margin))
        XCTAssertEqual(result[0].departedAt, base.addingTimeInterval(30 * 60 + PhotoVisitClusterer.margin))
    }

    func testDistantPhotosSplitAndSinglePhotosAreDropped() {
        let result = PhotoVisitClusterer.cluster([photo(0), photo(5), photo(10, lat: 41.0), photo(15, lat: 41.0), photo(20, lat: 42.0)])
        XCTAssertEqual(result.count, 2)
    }

    func testLongGapSplitsSamePlace() {
        let result = PhotoVisitClusterer.cluster([photo(0), photo(5), photo(600), photo(605)])
        XCTAssertEqual(result.count, 2)
    }

    func testRecordedVisitsAndDismissalsWin() {
        let suggestions = PhotoVisitClusterer.cluster([photo(0), photo(5), photo(600), photo(605)])
        let existing = [(arrivedAt: base.addingTimeInterval(-3600), departedAt: Optional(base.addingTimeInterval(3600)))]
        let kept = PhotoVisitClusterer.removingOverlaps(suggestions, existing: existing)
        XCTAssertEqual(kept.count, 1)
        XCTAssertTrue(PhotoVisitClusterer.removingOverlaps(kept, existing: [], dismissed: [kept[0].id]).isEmpty)
    }

    func testRangeStartsAtTwelveWeeksAndExtends() {
        let now = Date()
        let twelve = PhotoVisitSuggestionRange.dates(weeks: 12, now: now)
        let twentyFour = PhotoVisitSuggestionRange.dates(weeks: 24, now: now)
        XCTAssertLessThanOrEqual(twelve.lowerBound, Calendar.current.date(byAdding: .day, value: -(PhotoDayHistogram.dayCount - 1), to: Calendar.current.startOfDay(for: now))!)
        XCTAssertLessThan(twentyFour.lowerBound, twelve.lowerBound)
    }
}
