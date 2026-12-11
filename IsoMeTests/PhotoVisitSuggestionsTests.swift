import XCTest
@testable import IsoMe

@MainActor
final class PhotoVisitSuggestionsTests: XCTestCase {
    private let base = Date(timeIntervalSince1970: 1_800_000_000)
    private var counter = 0

    private func photo(_ minutes: Double, lat: Double = 48.8584, lon: Double = 2.2945, gps: Bool = true) -> PhotoAssetLibraryMetadata {
        counter += 1
        return PhotoAssetLibraryMetadata(
            assetLocalIdentifier: "a\(counter)",
            takenAt: base.addingTimeInterval(minutes * 60),
            latitude: gps ? lat : nil,
            longitude: gps ? lon : nil
        )
    }

    func testPhotosAtOnePlaceBecomeOneVisitWithMargin() {
        let result = PhotoVisitClusterer.suggestions(from: [photo(0), photo(20), photo(40)])
        XCTAssertEqual(result.count, 1)
        XCTAssertEqual(result[0].arrivedAt, base)
        XCTAssertEqual(result[0].departedAt, base.addingTimeInterval(45 * 60))
        XCTAssertEqual(result[0].photoCount, 3)
    }

    func testPlacesApartAreSeparateVisits() {
        let result = PhotoVisitClusterer.suggestions(from: [
            photo(0), photo(30),
            photo(300, lat: 48.9, lon: 2.4), photo(340, lat: 48.9, lon: 2.4),
        ])
        XCTAssertEqual(result.count, 2)
    }

    func testLongGapSplitsSamePlace() {
        let result = PhotoVisitClusterer.suggestions(from: [photo(0), photo(30), photo(400), photo(430)])
        XCTAssertEqual(result.count, 2)
    }

    func testSinglePhotoAndBurstAreNotVisits() {
        XCTAssertTrue(PhotoVisitClusterer.suggestions(from: [photo(0)]).isEmpty)
        XCTAssertTrue(PhotoVisitClusterer.suggestions(from: [photo(0), photo(1)]).isEmpty)
    }

    func testPhotosWithoutGPSAreIgnored() {
        XCTAssertTrue(PhotoVisitClusterer.suggestions(from: [photo(0, gps: false), photo(30, gps: false)]).isEmpty)
    }

    func testInputOrderDoesNotMatter() {
        let result = PhotoVisitClusterer.suggestions(from: [photo(40), photo(0), photo(20)])
        XCTAssertEqual(result.first?.arrivedAt, base)
    }

    func testDepartureDoesNotRunIntoNextVisit() {
        let result = PhotoVisitClusterer.suggestions(from: [
            photo(0), photo(30),
            photo(33, lat: 48.9, lon: 2.4), photo(60, lat: 48.9, lon: 2.4),
        ])
        XCTAssertEqual(result.count, 2)
        XCTAssertEqual(result[0].departedAt, base.addingTimeInterval(33 * 60))
    }

    func testRecordedVisitsWinOnOverlap() {
        let suggestions = PhotoVisitClusterer.suggestions(from: [photo(0), photo(30), photo(600), photo(640)])
        XCTAssertEqual(suggestions.count, 2)
        let kept = PhotoVisitClusterer.removingOverlaps(
            suggestions,
            with: [(arrivedAt: base.addingTimeInterval(10 * 60), departedAt: base.addingTimeInterval(20 * 60))]
        )
        XCTAssertEqual(kept.count, 1)
        XCTAssertEqual(kept[0].arrivedAt, base.addingTimeInterval(600 * 60))
        let openEnded = PhotoVisitClusterer.removingOverlaps(suggestions, with: [(arrivedAt: base.addingTimeInterval(-60), departedAt: nil)])
        XCTAssertTrue(openEnded.isEmpty)
    }

    func testDismissalsPersistAndIdIsStable() {
        let defaults = makeIsolatedDefaults()
        let first = PhotoVisitClusterer.suggestions(from: [photo(0), photo(30)])[0]
        let again = PhotoVisitClusterer.suggestions(from: [photo(0), photo(30)])[0]
        XCTAssertEqual(first.id, again.id)
        PhotoVisitDismissals.dismiss(first.id, defaults: defaults)
        XCTAssertTrue(PhotoVisitDismissals.load(defaults: defaults).contains(again.id))
    }

    func testRangeStartsAtTwelveWeeksAndExtends() {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "UTC")!
        let today = base
        let first = PhotoVisitSuggestionRange.range(extensions: 0, today: today, calendar: calendar)
        let second = PhotoVisitSuggestionRange.range(extensions: 1, today: today, calendar: calendar)
        XCTAssertEqual(first.lowerBound, PhotoDayHistogram.startDate(today: today, calendar: calendar))
        XCTAssertEqual(calendar.dateComponents([.day], from: second.lowerBound, to: first.lowerBound).day, 84)
    }
}
