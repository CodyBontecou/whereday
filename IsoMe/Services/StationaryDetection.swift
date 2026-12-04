import Foundation
import CoreLocation

/// Thresholds for "Save battery when still" (adaptive tracking, #182).
///
/// While recording, Whereday keeps continuous location updates running. With adaptive tracking on,
/// once every fix has stayed within `stillRadius` of one spot for `dwell`, the GPS rests: continuous
/// updates stop and iOS watches a geofence (`geofenceRadius`) around the spot instead, alongside the
/// visit and significant-change monitoring that run for the whole recording. Leaving the geofence, a
/// significant-change fix clear of the spot, or a visit departure brings high-accuracy updates back.
enum StationaryPolicy {
    static let enabledKey = "adaptiveStationaryTracking"
    /// Off unless the person turns it on: the first metres after leaving can land a little later.
    static let defaultEnabled = false

    /// Fixes within this distance of the spot (or within their own uncertainty) count as staying put.
    static let stillRadius: CLLocationDistance = 50
    /// How long the phone has to stay put before the GPS rests.
    static let dwell: TimeInterval = 5 * 60
    /// The geofence around the spot. iOS doesn't report exits reliably for much smaller regions.
    static let geofenceRadius: CLLocationDistance = 100
    /// A fix this far from the spot, and clear of its own uncertainty, means the phone is moving again.
    static let movedDistance: CLLocationDistance = 100
    /// Fixes rougher than this neither start nor reset the stay (same cut-off as saving a point).
    static let maximumUsableAccuracy: CLLocationAccuracy = 100
    /// Region identifier, so a geofence left over from an earlier launch can be found and removed.
    static let regionIdentifier = "whereday.stationary"
    /// Accuracy while resting without a geofence (While Using access): Wi-Fi and cell positioning only.
    static let restingAccuracy: CLLocationAccuracy = kCLLocationAccuracyHundredMeters
}

/// How the GPS rests once the phone is still.
enum StationaryStrategy: Equatable, Sendable {
    /// Always access: stop continuous updates and let a geofence, significant-change and visit
    /// monitoring wake the app when it moves. The app may be suspended meanwhile.
    case geofence
    /// While Using access can't monitor regions or restart updates from the background, so updates
    /// keep running (which keeps the app alive) at Wi-Fi/cell accuracy with a wide distance filter.
    case coarseUpdates

    static func preferred(authorization: CLAuthorizationStatus, regionMonitoringAvailable: Bool) -> StationaryStrategy {
        authorization == .authorizedAlways && regionMonitoringAvailable ? .geofence : .coarseUpdates
    }
}

/// Decides when the phone has stayed put long enough to rest the GPS, and when it has moved again.
/// Pure value type so the rules can be unit tested without Core Location.
struct StationaryDetector {
    /// Where the current stay began: the first fix of the run that stayed within `stillRadius`.
    private(set) var anchor: CLLocation?
    /// True while the GPS is resting.
    private(set) var isStationary = false

    mutating func reset() {
        anchor = nil
        isStationary = false
    }

    /// Restores a stay from an earlier launch (the app was relaunched while resting).
    mutating func restore(anchor: CLLocation) {
        self.anchor = anchor
        isStationary = true
    }

    /// When the current stay becomes long enough to rest the GPS. nil while resting or without a fix.
    var stationaryDueDate: Date? {
        guard !isStationary, let anchor else { return nil }
        return anchor.timestamp.addingTimeInterval(StationaryPolicy.dwell)
    }

    enum Event: Equatable {
        /// The phone moved clear of the spot while the GPS was resting.
        case movedAway(CLLocationDistance)
    }

    /// Feeds delivered fixes in order. Returns `.movedAway` once, the moment a resting phone moves.
    mutating func process(_ locations: [CLLocation]) -> Event? {
        var event: Event?
        for location in locations {
            if let moved = process(location) { event = moved }
        }
        return event
    }

    private mutating func process(_ location: CLLocation) -> Event? {
        let accuracy = location.horizontalAccuracy
        guard accuracy >= 0 else { return nil }

        if isStationary {
            guard let anchor else { return nil }
            // Significant-change fixes can be rough. Only count them once they're clear of their uncertainty.
            let distance = location.distance(from: anchor)
            guard distance > StationaryPolicy.movedDistance, distance > accuracy else { return nil }
            isStationary = false
            self.anchor = location.horizontalAccuracy <= StationaryPolicy.maximumUsableAccuracy ? location : nil
            return .movedAway(distance)
        }

        guard accuracy <= StationaryPolicy.maximumUsableAccuracy else { return nil }
        guard let anchor else {
            self.anchor = location
            return nil
        }
        // GPS drifts indoors; a fix only leaves the spot once it's clear of its own uncertainty too.
        if location.distance(from: anchor) > max(StationaryPolicy.stillRadius, accuracy) {
            self.anchor = location
        }
        return nil
    }

    /// Checks the stay at `date` (no fix needed: a still phone with a distance filter reports nothing).
    /// Returns true when the GPS should start resting now.
    mutating func evaluate(at date: Date) -> Bool {
        guard let due = stationaryDueDate, date >= due else { return false }
        isStationary = true
        return true
    }

    /// Leaves the resting state without a fix, e.g. a visit departure or a geofence exit.
    /// The next fix starts a new stay.
    mutating func markMoving() {
        isStationary = false
        anchor = nil
    }
}

/// The resting spot, persisted so a relaunch while resting doesn't power the GPS back up for nothing.
struct StationaryAnchorRecord: Codable, Equatable {
    static let defaultsKey = "stationaryAnchor.v1"

    var latitude: Double
    var longitude: Double
    var horizontalAccuracy: Double
    var since: Date

    init(_ location: CLLocation) {
        latitude = location.coordinate.latitude
        longitude = location.coordinate.longitude
        horizontalAccuracy = location.horizontalAccuracy
        since = location.timestamp
    }

    var location: CLLocation {
        CLLocation(
            coordinate: CLLocationCoordinate2D(latitude: latitude, longitude: longitude),
            altitude: 0,
            horizontalAccuracy: horizontalAccuracy,
            verticalAccuracy: -1,
            timestamp: since
        )
    }

    static func load(from defaults: UserDefaults) -> StationaryAnchorRecord? {
        defaults.data(forKey: defaultsKey).flatMap { try? JSONDecoder().decode(Self.self, from: $0) }
    }

    func save(to defaults: UserDefaults) {
        if let data = try? JSONEncoder().encode(self) {
            defaults.set(data, forKey: Self.defaultsKey)
        }
    }

    static func clear(from defaults: UserDefaults) {
        defaults.removeObject(forKey: defaultsKey)
    }
}
