#if DEBUG
import Foundation
import SwiftData

/// QA fixture for the "Suggested from photos" sheet (--photo-visit-fixture).
///
/// Every launch behaves like a fresh install that finished onboarding: empty in-memory store,
/// cleared preferences, four saved places, no recorded visits. Stands in for the Photos library
/// with synthetic geotagged photos at those places (three in the last 12 weeks, one about 14
/// weeks ago), and for Photos access: granted by default, denied with --photo-visit-fixture-denied.
/// Only the PHAsset reads and the access state are replaced; clustering, naming, accepting and
/// dismissing run as in production.
enum PhotoVisitFixture {
    static var isEnabled: Bool {
        ProcessInfo.processInfo.arguments.contains("--photo-visit-fixture")
    }

    static var deniesAccess: Bool {
        isEnabled && ProcessInfo.processInfo.arguments.contains("--photo-visit-fixture-denied")
    }

    struct Place {
        let name: String
        let latitude: Double
        let longitude: Double
        let daysAgo: Int
        /// Minutes after 10:00 of each photo.
        let minutes: [Int]
    }

    static let places: [Place] = [
        Place(name: "Sample Cafe", latitude: 37.7749, longitude: -122.4194, daysAgo: 1, minutes: [0, 20, 40]),
        Place(name: "Sample Library", latitude: 37.8044, longitude: -122.2712, daysAgo: 3, minutes: [0, 30]),
        Place(name: "Sample Park", latitude: 37.3349, longitude: -122.0090, daysAgo: 9, minutes: [0, 30]),
        Place(name: "Sample Museum", latitude: 37.4419, longitude: -122.1430, daysAgo: 100, minutes: [0, 30]),
    ]

    static func resetStateIfRequested() {
        guard isEnabled, let domain = Bundle.main.bundleIdentifier else { return }
        UserDefaults.standard.removePersistentDomain(forName: domain)
        let defaults = UserDefaults.standard
        defaults.set(true, forKey: "hasCompletedOnboarding")
        defaults.set(false, forKey: "isTrackingEnabled")
        defaults.set(true, forKey: "discordPromoDismissed")
    }

    @MainActor
    static func seedIfRequested(in context: ModelContext) {
        guard isEnabled else { return }
        for place in places {
            context.insert(SavedPlace(name: place.name, latitude: place.latitude, longitude: place.longitude))
        }
        try? context.save()
    }

    static func metadata(today: Date = Date(), calendar: Calendar = .current) -> [PhotoAssetLibraryMetadata] {
        let start = calendar.startOfDay(for: today)
        return places.flatMap { place -> [PhotoAssetLibraryMetadata] in
            guard let day = calendar.date(byAdding: .day, value: -place.daysAgo, to: start) else { return [] }
            return place.minutes.compactMap { minutes in
                guard let takenAt = calendar.date(byAdding: .minute, value: 10 * 60 + minutes, to: day) else { return nil }
                return PhotoAssetLibraryMetadata(
                    assetLocalIdentifier: "photo-visit-fixture-\(place.daysAgo)-\(minutes)",
                    takenAt: takenAt,
                    latitude: place.latitude,
                    longitude: place.longitude
                )
            }
        }
    }

    static func metadata(in range: ClosedRange<Date>) -> [PhotoAssetLibraryMetadata] {
        metadata().filter { range.contains($0.takenAt) }
    }
}
#endif
