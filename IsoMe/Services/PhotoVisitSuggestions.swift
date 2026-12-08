import Foundation
import CoreLocation
import SwiftData

/// A stay inferred from geotagged photos. Never stored until the person accepts it.
struct PhotoVisitSuggestion: Identifiable, Equatable {
    let latitude: Double
    let longitude: Double
    let arrivedAt: Date
    let departedAt: Date
    let photoCount: Int

    var coordinate: CLLocationCoordinate2D {
        CLLocationCoordinate2D(latitude: latitude, longitude: longitude)
    }

    /// Stable across recomputation so a dismissal sticks.
    var id: String {
        let lat = (latitude * 1000).rounded() / 1000
        let lon = (longitude * 1000).rounded() / 1000
        return "\(Int(arrivedAt.timeIntervalSince1970))-\(lat)-\(lon)"
    }
}

/// Pure clustering of geotagged photos into suggested visits.
enum PhotoVisitClusterer {
    static let radiusMeters: CLLocationDistance = 150
    /// A longer silence than this starts a new visit, even at the same place.
    static let maxGap: TimeInterval = 2 * 60 * 60
    static let minimumPhotos = 2
    static let minimumSpan: TimeInterval = 5 * 60
    static let departureMargin: TimeInterval = 5 * 60

    private struct Cluster {
        var latSum = 0.0
        var lonSum = 0.0
        var count = 0
        var first: Date
        var last: Date

        var center: CLLocation { CLLocation(latitude: latSum / Double(count), longitude: lonSum / Double(count)) }
    }

    /// Photos without their own GPS are ignored: only photo GPS is used here.
    static func suggestions(from photos: [PhotoAssetLibraryMetadata]) -> [PhotoVisitSuggestion] {
        let located = photos
            .compactMap { photo -> (Date, CLLocation)? in
                guard let coordinate = photo.photoGPSCoordinate else { return nil }
                return (photo.takenAt, CLLocation(latitude: coordinate.latitude, longitude: coordinate.longitude))
            }
            .sorted { $0.0 < $1.0 }

        var clusters: [Cluster] = []
        var current: Cluster?
        for (date, location) in located {
            if var open = current,
               date.timeIntervalSince(open.last) <= maxGap,
               open.center.distance(from: location) <= radiusMeters {
                open.latSum += location.coordinate.latitude
                open.lonSum += location.coordinate.longitude
                open.count += 1
                open.last = date
                current = open
            } else {
                if let open = current { clusters.append(open) }
                current = Cluster(
                    latSum: location.coordinate.latitude, lonSum: location.coordinate.longitude,
                    count: 1, first: date, last: date
                )
            }
        }
        if let open = current { clusters.append(open) }

        let kept = clusters.filter { $0.count >= minimumPhotos && $0.last.timeIntervalSince($0.first) >= minimumSpan }
        return kept.enumerated().map { index, cluster in
            var departure = cluster.last.addingTimeInterval(departureMargin)
            if index + 1 < kept.count { departure = min(departure, max(kept[index + 1].first, cluster.last)) }
            return PhotoVisitSuggestion(
                latitude: cluster.latSum / Double(cluster.count),
                longitude: cluster.lonSum / Double(cluster.count),
                arrivedAt: cluster.first,
                departedAt: departure,
                photoCount: cluster.count
            )
        }
    }

    /// Recorded and imported visits always win: drop any suggestion that overlaps one.
    /// An open-ended visit is treated as still running.
    static func removingOverlaps(
        _ suggestions: [PhotoVisitSuggestion],
        with visits: [(arrivedAt: Date, departedAt: Date?)]
    ) -> [PhotoVisitSuggestion] {
        suggestions.filter { suggestion in
            !visits.contains { visit in
                visit.arrivedAt < suggestion.departedAt && (visit.departedAt ?? .distantFuture) > suggestion.arrivedAt
            }
        }
    }
}

/// Suggestions the person dismissed, kept on device.
enum PhotoVisitDismissals {
    static let key = "dismissedPhotoVisitSuggestions"

    static func load(defaults: UserDefaults = .standard) -> Set<String> {
        Set(defaults.stringArray(forKey: key) ?? [])
    }

    static func dismiss(_ id: String, defaults: UserDefaults = .standard) {
        var ids = load(defaults: defaults)
        ids.insert(id)
        defaults.set(Array(ids).sorted(), forKey: key)
    }
}

/// The range suggestions cover: the onboarding heatmap's 12 weeks, extended 12 weeks at a time.
enum PhotoVisitSuggestionRange {
    static let stepDays = PhotoDayHistogram.dayCount

    static func range(extensions: Int, today: Date, calendar: Calendar = .current) -> ClosedRange<Date> {
        let days = stepDays * (1 + max(0, extensions))
        let start = PhotoDayHistogram.startDate(today: today, calendar: calendar, dayCount: days)
        return start...today
    }
}
