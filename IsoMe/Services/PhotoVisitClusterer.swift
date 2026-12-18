import Foundation
import CoreLocation

/// A place the user probably stayed at, inferred from geotagged photos. Never stored until accepted.
struct SuggestedPhotoVisit: Identifiable, Equatable {
    var id: String { "\(Int(arrivedAt.timeIntervalSince1970))-\(Int(latitude * 1000))-\(Int(longitude * 1000))" }
    let latitude: Double
    let longitude: Double
    let arrivedAt: Date
    let departedAt: Date
    let photoCount: Int

    var coordinate: CLLocationCoordinate2D {
        CLLocationCoordinate2D(latitude: latitude, longitude: longitude)
    }
}

/// Groups geotagged photos into suggested visits. Pure and on-device.
enum PhotoVisitClusterer {
    static let radius: CLLocationDistance = 150
    /// A gap this long between photos at one place starts a new visit.
    static let maxGap: TimeInterval = 3 * 3600
    /// Added before the first and after the last photo.
    static let margin: TimeInterval = 5 * 60
    static let minimumPhotos = 2

    static func cluster(_ photos: [PhotoAssetMetadata]) -> [SuggestedPhotoVisit] {
        struct Group {
            var photos: [PhotoAssetMetadata]
            var lat: Double
            var lon: Double
        }
        var results: [SuggestedPhotoVisit] = []
        var current: Group?

        func flush() {
            guard let group = current, group.photos.count >= minimumPhotos,
                  let first = group.photos.first, let last = group.photos.last else {
                current = nil
                return
            }
            results.append(SuggestedPhotoVisit(
                latitude: group.lat, longitude: group.lon,
                arrivedAt: first.takenAt.addingTimeInterval(-margin),
                departedAt: last.takenAt.addingTimeInterval(margin),
                photoCount: group.photos.count
            ))
            current = nil
        }

        for photo in photos.sorted(by: { $0.takenAt < $1.takenAt }) {
            if var group = current,
               let last = group.photos.last,
               photo.takenAt.timeIntervalSince(last.takenAt) <= maxGap,
               CLLocation(latitude: group.lat, longitude: group.lon)
                   .distance(from: CLLocation(latitude: photo.latitude, longitude: photo.longitude)) <= radius {
                let n = Double(group.photos.count)
                group.lat = (group.lat * n + photo.latitude) / (n + 1)
                group.lon = (group.lon * n + photo.longitude) / (n + 1)
                group.photos.append(photo)
                current = group
            } else {
                flush()
                current = Group(photos: [photo], lat: photo.latitude, lon: photo.longitude)
            }
        }
        flush()
        return results
    }

    /// Recorded and imported visits always win: drop suggestions that overlap any stored visit.
    static func removingOverlaps(
        _ suggestions: [SuggestedPhotoVisit],
        existing: [(arrivedAt: Date, departedAt: Date?)],
        dismissed: Set<String> = []
    ) -> [SuggestedPhotoVisit] {
        suggestions.filter { suggestion in
            guard !dismissed.contains(suggestion.id) else { return false }
            return !existing.contains { visit in
                visit.arrivedAt < suggestion.departedAt && (visit.departedAt ?? .distantFuture) > suggestion.arrivedAt
            }
        }
    }
}

extension PhotoVisitClusterer {
    /// The saved place whose radius holds the coordinate, nearest first; nil falls back to geocoding.
    static func savedPlace(for coordinate: CLLocationCoordinate2D, in places: [SavedPlace]) -> SavedPlace? {
        places
            .filter { $0.contains(coordinate) }
            .min { $0.distanceMeters(to: coordinate) < $1.distanceMeters(to: coordinate) }
    }
}
