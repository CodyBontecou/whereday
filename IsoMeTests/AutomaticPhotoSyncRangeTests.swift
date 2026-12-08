import XCTest
import SwiftData
@testable import IsoMe

@MainActor
final class AutomaticPhotoSyncRangeTests: XCTestCase {
    func testNewUserRangeCoversOnboardingHeatmapWindow() throws {
        let schema = Schema([Visit.self, LocationPoint.self, RecordingSession.self, PhotoMoment.self, SavedPlace.self, CountryStay.self])
        let container = try ModelContainer(for: schema, configurations: ModelConfiguration(isStoredInMemoryOnly: true))
        let model = LocationViewModel(modelContext: container.mainContext, locationManager: makeIsolatedLocationManager())
        let calendar = Calendar.current
        let now = Date()

        let range = model.automaticPhotoSyncRange(referenceDate: now)
        let oldestHeatmapDay = calendar.date(
            byAdding: .day, value: -(PhotoDayHistogram.dayCount - 1), to: calendar.startOfDay(for: now)
        )!
        XCTAssertLessThanOrEqual(range.lowerBound, oldestHeatmapDay)
        XCTAssertGreaterThanOrEqual(range.upperBound, now)
    }
}
