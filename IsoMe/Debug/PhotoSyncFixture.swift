#if DEBUG
import Foundation

/// QA fixture for the onboarding "Match photos to places" check (--photo-sync-fixture).
///
/// Behaves like a fresh install on every launch (empty in-memory store, cleared preferences),
/// and stands in for the Photos library with five synthetic geotagged photos from the last
/// weeks. The stand-in replaces only the PHAsset reads: Photos access is still asked for
/// and granted through the real flow, and the date range, sync, storage and map code run
/// as in production. Used because a simulator's Photos service (assetsd) is not always
/// available to add real photos with `simctl addmedia`.
enum PhotoSyncFixture {
    static var isEnabled: Bool {
        ProcessInfo.processInfo.arguments.contains("--photo-sync-fixture")
    }

    /// (days ago, latitude, longitude): spread apart so each stays its own pin.
    static let photos: [(daysAgo: Int, latitude: Double, longitude: Double)] = [
        (2, 37.7749, -122.4194),
        (6, 37.8044, -122.2712),
        (11, 37.3349, -122.0090),
        (17, 37.4419, -122.1430),
        (24, 37.9735, -122.5311)
    ]

    static func resetStateIfRequested() {
        guard isEnabled, let domain = Bundle.main.bundleIdentifier else { return }
        UserDefaults.standard.removePersistentDomain(forName: domain)
    }

    static func identifier(daysAgo: Int) -> String { "photo-sync-fixture-\(daysAgo)" }

    /// Noon of each fixture day.
    static func metadata(today: Date = Date(), calendar: Calendar = .current) -> [PhotoAssetLibraryMetadata] {
        let start = calendar.startOfDay(for: today)
        return photos.compactMap { photo in
            guard let day = calendar.date(byAdding: .day, value: -photo.daysAgo, to: start),
                  let takenAt = calendar.date(byAdding: .hour, value: 12, to: day) else { return nil }
            return PhotoAssetLibraryMetadata(
                assetLocalIdentifier: identifier(daysAgo: photo.daysAgo),
                takenAt: takenAt,
                latitude: photo.latitude,
                longitude: photo.longitude
            )
        }
    }

    static func metadata(in range: ClosedRange<Date>) -> [PhotoAssetLibraryMetadata] {
        metadata().filter { range.contains($0.takenAt) }
    }
}
#endif
