import Foundation
import SwiftData
import CoreLocation

@Model
final class RecordingSession {
    var id: UUID
    var startedAt: Date
    var endedAt: Date?
    var customName: String?
    var notes: String?
    /// Every GPS fix delivered while recording, before accuracy filtering. nil for sessions
    /// recorded before this was counted; the route screen then shows only the kept count.
    var receivedLocationCount: Int?
    /// The distance filter in metres that was active when this session was recorded.
    var distanceFilterMeters: Double?
    /// `RouteSamplingMode` raw value active when recorded. nil for sessions recorded before
    /// time-based sampling existed, which were always distance-based.
    var routeSamplingModeRawValue: String?
    /// Seconds between route points when recorded in a time-based mode.
    var routeSampleIntervalSeconds: Double?
    /// `TravelMode` raw value chosen for this outing. nil means it is inferred from GPS speed.
    var travelModeRawValue: String?
    /// `TravelModeSource` raw value: who set `travelModeRawValue`. Only stored modes have a source,
    /// so automatic inference never writes here and can never overwrite a person's choice.
    var travelModeSourceRawValue: String?
    /// true when this session only exists because a mode was chosen for an inferred outing. It still
    /// reads and exports as inferred, and choosing Automatic again removes it (unless it was named or
    /// given notes), returning the outing to inference. nil for recorded sessions.
    var savedFromInferredOuting: Bool?

    init(
        id: UUID = UUID(),
        startedAt: Date,
        endedAt: Date? = nil,
        customName: String? = nil,
        notes: String? = nil,
        receivedLocationCount: Int? = nil,
        distanceFilterMeters: Double? = nil,
        routeSamplingModeRawValue: String? = nil,
        routeSampleIntervalSeconds: Double? = nil,
        travelModeRawValue: String? = nil,
        travelModeSourceRawValue: String? = nil
    ) {
        self.id = id
        self.startedAt = startedAt
        self.endedAt = endedAt
        self.customName = customName
        self.notes = notes
        self.receivedLocationCount = receivedLocationCount
        self.distanceFilterMeters = distanceFilterMeters
        self.routeSamplingModeRawValue = routeSamplingModeRawValue
        self.routeSampleIntervalSeconds = routeSampleIntervalSeconds
        self.travelModeRawValue = travelModeRawValue
        self.travelModeSourceRawValue = travelModeSourceRawValue
    }

    /// The mode the person chose, or the default mode applied when it was recorded.
    var storedTravelMode: TravelMode? {
        travelModeRawValue.flatMap(TravelMode.init(rawValue:))
    }

    var travelModeSource: TravelModeSource? {
        guard storedTravelMode != nil else { return nil }
        return travelModeSourceRawValue.flatMap(TravelModeSource.init(rawValue:)) ?? .manual
    }

    /// Sets the mode by hand; nil returns the outing to automatic detection.
    func setManualTravelMode(_ mode: TravelMode?) {
        travelModeRawValue = mode?.rawValue
        travelModeSourceRawValue = mode == nil ? nil : TravelModeSource.manual.rawValue
    }

    /// Gives a newly recorded outing the default mode from Settings, unless it already has one.
    func applyDefaultTravelMode(_ preference: TravelModePreference) {
        guard travelModeRawValue == nil, let mode = preference.mode else { return }
        travelModeRawValue = mode.rawValue
        travelModeSourceRawValue = TravelModeSource.defaultSetting.rawValue
    }

    /// Adds fixes delivered by Core Location, counted before any are discarded.
    func recordReceivedLocations(_ count: Int) {
        guard count > 0 else { return }
        receivedLocationCount = (receivedLocationCount ?? 0) + count
    }

    var isActive: Bool {
        endedAt == nil
    }

    var normalizedCustomName: String? {
        guard let trimmed = customName?.trimmingCharacters(in: .whitespacesAndNewlines), !trimmed.isEmpty else {
            return nil
        }
        return trimmed
    }

    func displayName(defaultName: String) -> String {
        normalizedCustomName ?? defaultName
    }
}

extension TravelMode {
    /// The mode of a move between two stays, from its points' moving speed. Time spent stopped
    /// inside the move (at lights, or before the next stay was detected) doesn't drag it toward walking.
    /// Points too far apart to measure moving time fall back to the whole span.
    static func inferMove(points: [LocationPoint], distanceMeters: Double, spanning seconds: TimeInterval) -> TravelMode? {
        guard distanceMeters > 0 else { return nil }
        let metrics = RouteMetrics(points: points, distanceMeters: distanceMeters)
        if metrics.movingTime > 0 { return metrics.inferredTravelMode }
        return infer(meters: distanceMeters, seconds: seconds)
    }
}

/// The modes stored on outings, by the span each covers, so moves between stays and the map's
/// status lines show a mode the person picked (or their default) instead of re-guessing it.
struct StoredTravelModeLookup {
    private struct Span {
        let start: Date
        /// nil while the outing is still recording; it then runs to the moment asked about.
        let end: Date?
        let mode: TravelMode

        func end(now: Date) -> Date { max(start, end ?? now) }
    }

    private let spans: [Span]

    /// With `now`, outings still recording end there; without it they stay open, so one lookup can be
    /// kept and asked at any later moment.
    init(sessions: [RecordingSession], now: Date? = nil) {
        spans = sessions.compactMap { session in
            guard let mode = session.storedTravelMode else { return nil }
            let end = session.endedAt ?? now
            return Span(start: session.startedAt, end: end.map { max(session.startedAt, $0) }, mode: mode)
        }
    }

    var isEmpty: Bool { spans.isEmpty }

    /// The stored mode of the outing covering most of a stretch, when it covers at least half of it.
    /// A zero-length stretch (one moment) takes the mode of an outing that contains it.
    func mode(from start: Date, to end: Date, now: Date = Date()) -> TravelMode? {
        let length = end.timeIntervalSince(start)
        guard length > 0 else {
            return spans.last { $0.start <= start && start <= $0.end(now: now) }?.mode
        }
        let best = spans
            .map { span in (span, min(span.end(now: now), end).timeIntervalSince(max(span.start, start))) }
            .filter { $0.1 > 0 }
            .max { $0.1 < $1.1 }
        guard let best, best.1 >= length / 2 else { return nil }
        return best.0.mode
    }
}

/// Keeps one `StoredTravelModeLookup` until the outings it was built from are reloaded, so a screen
/// that asks on every frame (the map's status line while scrubbing) doesn't rebuild it each time.
final class StoredTravelModeLookupCache {
    private var revision: Int?
    private var lookup = StoredTravelModeLookup(sessions: [])
    private(set) var buildCount = 0

    /// The lookup for `revision`, rebuilt from `sessions` only when the revision changes.
    func lookup(revision: Int, sessions: () -> [RecordingSession]) -> StoredTravelModeLookup {
        if self.revision != revision {
            lookup = StoredTravelModeLookup(sessions: sessions())
            self.revision = revision
            buildCount += 1
        }
        return lookup
    }
}

/// Holds a summary's inferred travel mode once computed; shared by copies of the same summary.
final class InferredTravelModeCache: @unchecked Sendable {
    private let lock = NSLock()
    private var computed: TravelMode??
    private(set) var computeCount = 0

    func value(_ compute: () -> TravelMode?) -> TravelMode? {
        lock.lock()
        defer { lock.unlock() }
        if let computed { return computed }
        let mode = compute()
        computed = .some(mode)
        computeCount += 1
        return mode
    }
}

/// Who set an outing's stored travel mode.
enum TravelModeSource: String, Codable, Sendable {
    /// Picked on the outing; nothing else changes it.
    case manual
    /// The default mode from Settings, applied when the outing started.
    case defaultSetting
}

/// The default mode for new outings: Automatic keeps inferring it from GPS speed.
enum TravelModePreference: Hashable, Sendable {
    case automatic
    case fixed(TravelMode)

    static let storageKey = "defaultTravelMode"
    static let automaticRawValue = "automatic"

    init(rawValue: String) {
        self = TravelMode(rawValue: rawValue).map(TravelModePreference.fixed) ?? .automatic
    }

    var rawValue: String {
        mode?.rawValue ?? Self.automaticRawValue
    }

    var mode: TravelMode? {
        if case .fixed(let mode) = self { return mode }
        return nil
    }

    static var allCases: [TravelModePreference] {
        [.automatic] + TravelMode.allCases.map(TravelModePreference.fixed)
    }

    static func stored(in defaults: UserDefaults = .standard) -> TravelModePreference {
        TravelModePreference(rawValue: defaults.string(forKey: storageKey) ?? automaticRawValue)
    }

    var label: String {
        mode?.label ?? String(localized: "Automatic")
    }
}

struct RecordingSessionSummary: Identifiable {
    let id: String
    let storedSession: RecordingSession?
    let sequenceNumber: Int
    let startedAt: Date
    let endedAt: Date?
    let points: [LocationPoint]
    let isInferred: Bool
    let isActive: Bool
    let now: Date
    /// A daily presentation of a recording; never a separately deletable outing.
    var dayRange: Range<Date>? = nil
    /// Points never change on a summary, so its inferred mode is computed once: list rows read it for
    /// every title render, and a full moving-speed pass over a long outing is not free.
    private let inferredTravelModeCache = InferredTravelModeCache()

    var title: String {
        storedSession?.displayName(defaultName: defaultTitle) ?? defaultTitle
    }

    var defaultTitle: String {
        String(localized: "Outing \(sequenceNumber)")
    }

    /// What the person sees: their own name for the outing, or a descriptive automatic title.
    /// Stored names and `title` (used by exports and intents) are left as they are.
    func displayTitle(visits: [Visit]) -> String {
        storedSession?.normalizedCustomName ?? automaticTitle(visits: visits)
    }

    /// "Morning ride to Ferry Building": part of day, travel mode, and the stay it ended at when known.
    /// Pass `travelMode` when a screen has already resolved it, to skip inferring it again.
    func automaticTitle(visits: [Visit], calendar: Calendar = .current, travelMode resolved: TravelMode? = nil) -> String {
        let part = Self.partOfDay(for: startedAt, calendar: calendar)
        let noun = Self.travelNoun(for: resolved ?? travelMode)
        if let destination = destinationVisit(in: visits)?.displayName, !destination.isEmpty {
            return String(localized: "\(part) \(noun) to \(destination)")
        }
        return String(localized: "\(part) \(noun)")
    }

    /// The stay the outing ended at: one that began near the end, close to the last fix.
    func destinationVisit(in visits: [Visit]) -> Visit? {
        guard !isActive, let end = distancePoints.last else { return nil }
        let endDate = effectiveEndDate
        let endLocation = CLLocation(latitude: end.latitude, longitude: end.longitude)
        return visits
            .filter { visit in
                abs(visit.arrivedAt.timeIntervalSince(endDate)) <= 20 * 60 &&
                CLLocation(latitude: visit.latitude, longitude: visit.longitude).distance(from: endLocation) <= 300
            }
            .min { abs($0.arrivedAt.timeIntervalSince(endDate)) < abs($1.arrivedAt.timeIntervalSince(endDate)) }
    }

    static func partOfDay(for date: Date, calendar: Calendar = .current) -> String {
        switch calendar.component(.hour, from: date) {
        case 5..<12: return String(localized: "Morning", comment: "Part of day in an automatic outing title")
        case 12..<17: return String(localized: "Afternoon", comment: "Part of day in an automatic outing title")
        case 17..<21: return String(localized: "Evening", comment: "Part of day in an automatic outing title")
        default: return String(localized: "Night", comment: "Part of day in an automatic outing title")
        }
    }

    static func travelNoun(for mode: TravelMode?) -> String {
        switch mode {
        case .walk: return String(localized: "walk", comment: "Travel noun in an automatic outing title")
        case .run: return String(localized: "run", comment: "Travel noun in an automatic outing title")
        case .bike: return String(localized: "ride", comment: "Travel noun in an automatic outing title")
        case .drive: return String(localized: "drive", comment: "Travel noun in an automatic outing title")
        case .transit, .fly, .other, nil: return String(localized: "trip", comment: "Travel noun in an automatic outing title")
        }
    }

    /// Keep daily points, duration and title context inside a half-open local day.
    /// The stored session stays intact and can be opened explicitly as a complete outing.
    func clipped(to range: Range<Date>) -> RecordingSessionSummary? {
        let start = max(startedAt, range.lowerBound)
        let end = min(endedAt ?? (isActive ? now : effectiveEndDate), range.upperBound, now)
        let dailyPoints = points.filter { range.contains($0.timestamp) && $0.timestamp <= now }
        guard start < end || (start == end && range.contains(startedAt) && !dailyPoints.isEmpty) else { return nil }
        let live = isActive && range.contains(now)
        return RecordingSessionSummary(
            id: "day-\(range.lowerBound.timeIntervalSince1970)-\(id)",
            storedSession: storedSession, sequenceNumber: sequenceNumber,
            startedAt: start, endedAt: live ? nil : end, points: dailyPoints,
            isInferred: isInferred, isActive: live, now: now, dayRange: range
        )
    }

    var effectiveEndDate: Date {
        if let dayRange, isActive { return min(now, dayRange.upperBound) }
        let fallback = points.last?.timestamp ?? now
        return max(startedAt, endedAt ?? fallback)
    }

    var dateRange: ClosedRange<Date> {
        // Existing map/export APIs accept closed ranges. For a daily slice, use the
        // preceding representable instant so next midnight belongs only to the next day.
        let end = dayRange.map {
            min(effectiveEndDate, Date(timeIntervalSinceReferenceDate: $0.upperBound.timeIntervalSinceReferenceDate.nextDown))
        } ?? effectiveEndDate
        return startedAt...max(startedAt, end)
    }

    var duration: TimeInterval {
        max(0, effectiveEndDate.timeIntervalSince(startedAt))
    }

    var distanceMeters: Double {
        RecordingSessionBuilder.totalDistance(in: distancePoints)
    }

    /// The outing's mode: the one stored on it (chosen by hand or from the default), else inferred.
    var travelMode: TravelMode? {
        storedSession?.storedTravelMode ?? inferredTravelMode
    }

    /// The same resolution as `travelMode`, reusing metrics a screen has already computed.
    func travelMode(using metrics: RouteMetrics?) -> TravelMode? {
        storedSession?.storedTravelMode ?? metrics?.inferredTravelMode
    }

    /// Whether choosing a mode can be saved for this outing. Inferred outings are saved as a stored
    /// outing over the same span the first time a mode is chosen; a live one is still growing.
    var canEditTravelMode: Bool {
        storedSession != nil || (isInferred && !isActive && endedAt != nil)
    }

    /// This outing backed by `stored`: the session saved for it when a mode was first chosen.
    /// Edits and deletes need it, or they act on the inferred outing and miss the saved session.
    func backed(by stored: RecordingSession) -> RecordingSessionSummary {
        RecordingSessionSummary(
            id: id, storedSession: stored, sequenceNumber: sequenceNumber,
            startedAt: startedAt, endedAt: endedAt, points: points,
            isInferred: isInferred, isActive: isActive, now: now, dayRange: dayRange
        )
    }

    /// Whether the person picked this outing's mode by hand.
    var hasManualTravelMode: Bool {
        storedSession?.travelModeSource == .manual
    }

    /// How many times this summary (and its copies) computed the inferred mode; for tests.
    var inferredTravelModeComputations: Int { inferredTravelModeCache.computeCount }

    /// The mode estimated from GPS alone, from moving time rather than the outing's whole span.
    var inferredTravelMode: TravelMode? {
        inferredTravelModeCache.value {
            RouteMetrics(points: distancePoints, distanceMeters: distanceMeters).inferredTravelMode
        }
    }

    var averageSpeedMetersPerSecond: Double? {
        guard duration > 0, distanceMeters > 0 else { return nil }
        return distanceMeters / duration
    }

    var pointCount: Int {
        points.count
    }

    var outlierCount: Int {
        points.filter(\.isOutlier).count
    }

    var distancePoints: [LocationPoint] {
        let filtered = points.filter { !$0.isOutlier }
        return filtered.isEmpty ? points : filtered
    }

    var startPoint: LocationPoint? {
        points.first
    }

    var endPoint: LocationPoint? {
        points.last
    }

    var formattedTimeRange: String {
        let dateFormatter = DateFormatter()
        dateFormatter.dateStyle = .medium
        dateFormatter.timeStyle = .none

        let timeFormatter = DateFormatter()
        timeFormatter.dateStyle = .none
        timeFormatter.timeStyle = .short

        let date = dateFormatter.string(from: startedAt)
        let start = timeFormatter.string(from: startedAt)

        if isActive {
            return String(localized: "\(date) • \(start) – now")
        }

        let end = timeFormatter.string(from: effectiveEndDate)
        if Calendar.current.isDate(startedAt, inSameDayAs: effectiveEndDate) {
            return "\(date) • \(start) – \(end)"
        }

        return "\(date) • \(start) – \(effectiveEndDate.formatted(date: .abbreviated, time: .shortened))"
    }

    var accessibilityValue: String {
        var parts = [
            formattedTimeRange,
            String(localized: "Duration \(RecordingSessionFormatter.duration(duration))"),
            String(localized: "Distance \(DistanceFormatter.format(meters: distanceMeters, usesMetric: true))"),
            pointCount == 1
                ? String(localized: "1 point")
                : String(localized: "\(pointCount) points")
        ]

        if isActive {
            parts.append(String(localized: "Currently recording"))
        }

        if isInferred {
            parts.append(String(localized: "Inferred from a gap in location points"))
        }

        return parts.joined(separator: ". ")
    }
}

/// Ride statistics derived from a session's GPS points (artboard "Route").
struct RouteMetrics {
    /// A speed sample: the average speed over one time bucket of the route.
    struct SpeedSample: Identifiable {
        let date: Date
        let metersPerSecond: Double
        /// True when no interval between fixes is centred in this bucket, so its speed is borrowed from
        /// the interval that spans it. Such buckets draw the chart but are no extra evidence of speed.
        let isFilled: Bool
        var id: Date { date }
    }

    /// Below this speed a stretch counts as stopped, not moving (≈1.8 km/h).
    static let movingSpeedThreshold: Double = 0.5
    /// Longer intervals between fixes are tracking gaps and never count as moving time.
    static let maximumMovingInterval: TimeInterval = 10 * 60
    /// Altitude changes smaller than this are treated as GPS noise when summing climb.
    static let climbHysteresisMeters: Double = 2

    let distanceMeters: Double
    let movingTime: TimeInterval
    let climbMeters: Double?
    let speedSamples: [SpeedSample]
    let topSpeedMetersPerSecond: Double?
    let medianAccuracyMeters: Double?

    init(points: [LocationPoint], distanceMeters: Double? = nil) {
        let ordered = points.sorted { $0.timestamp < $1.timestamp }
        self.distanceMeters = distanceMeters ?? RecordingSessionBuilder.totalDistance(in: ordered)

        var moving: TimeInterval = 0
        if ordered.count > 1 {
            for index in 1..<ordered.count {
                let interval = ordered[index].timestamp.timeIntervalSince(ordered[index - 1].timestamp)
                guard interval > 0, interval <= Self.maximumMovingInterval else { continue }
                let speed = ordered[index - 1].distance(to: ordered[index]) / interval
                if speed > Self.movingSpeedThreshold { moving += interval }
            }
        }
        movingTime = moving

        climbMeters = Self.climb(in: ordered)
        speedSamples = Self.speedSamples(for: ordered)
        topSpeedMetersPerSecond = speedSamples.map(\.metersPerSecond).max().flatMap { $0 > 0 ? $0 : nil }

        let accuracies = ordered.map(\.horizontalAccuracy).filter { $0 >= 0 && $0.isFinite }.sorted()
        medianAccuracyMeters = accuracies.isEmpty ? nil : accuracies[accuracies.count / 2]
    }

    var averageMovingSpeed: Double? {
        guard movingTime > 0, distanceMeters > 0 else { return nil }
        return distanceMeters / movingTime
    }

    /// Bucket speeds above this rule out walking, running and cycling (≈45 km/h).
    static let motorizedSpeedThreshold: Double = 12.5
    /// How many speed buckets must exceed `motorizedSpeedThreshold` before a slow average reads as a drive.
    /// One GPS jump out and back touches at most two buckets; a short fast descent on a bike stays under this.
    static let minimumMotorizedBuckets = 3
    /// ...and the share of all buckets they must make up, so a long ride with one fast stretch stays a ride.
    static let minimumMotorizedShare = 0.1

    /// The mode estimated from moving speed. A walk to the car followed by a drive averages out at
    /// cycling speed, so speed sustained over several buckets that no one walks, runs or cycles at
    /// reads as a drive.
    var inferredTravelMode: TravelMode? {
        let mode = TravelMode.infer(meters: distanceMeters, seconds: movingTime)
        switch mode {
        case .walk, .run, .bike:
            return hasSustainedMotorizedSpeed ? .drive : mode
        default:
            return mode
        }
    }

    /// Whether enough of the route was covered faster than anyone walks, runs or cycles.
    var hasSustainedMotorizedSpeed: Bool {
        guard !speedSamples.isEmpty else { return false }
        let fast = speedSamples.filter { !$0.isFilled && $0.metersPerSecond > Self.motorizedSpeedThreshold }.count
        return fast >= Self.minimumMotorizedBuckets
            && Double(fast) / Double(speedSamples.count) >= Self.minimumMotorizedShare
    }

    /// Sum of rises in a moving-average-smoothed altitude profile, with hysteresis.
    private static func climb(in points: [LocationPoint]) -> Double? {
        let altitudes = points.compactMap(\.altitude).filter(\.isFinite)
        guard altitudes.count >= 3 else { return nil }
        let window = 2
        let smoothed = altitudes.indices.map { index -> Double in
            let lower = max(0, index - window)
            let upper = min(altitudes.count - 1, index + window)
            let slice = altitudes[lower...upper]
            return slice.reduce(0, +) / Double(slice.count)
        }
        var total: Double = 0
        var anchor = smoothed[0]
        for altitude in smoothed.dropFirst() {
            let delta = altitude - anchor
            if delta >= climbHysteresisMeters {
                total += delta
                anchor = altitude
            } else if delta <= -climbHysteresisMeters {
                anchor = altitude
            }
        }
        return total
    }

    /// Average speed per time bucket, so single-fix spikes don't dominate the chart. When fixes are further
    /// apart than a bucket, the buckets in between take the speed of the interval that spans them: they are
    /// not stops.
    private static func speedSamples(for points: [LocationPoint]) -> [SpeedSample] {
        guard let first = points.first, let last = points.last, points.count > 1 else { return [] }
        let duration = last.timestamp.timeIntervalSince(first.timestamp)
        guard duration > 0 else { return [] }
        let bucketLength = max(15, duration / 48)
        let bucketCount = max(1, Int((duration / bucketLength).rounded(.up)))
        var distances = Array(repeating: 0.0, count: bucketCount)
        var times = Array(repeating: 0.0, count: bucketCount)
        for index in 1..<points.count {
            let previous = points[index - 1]
            let current = points[index]
            let interval = current.timestamp.timeIntervalSince(previous.timestamp)
            guard interval > 0 else { continue }
            let midpoint = previous.timestamp.addingTimeInterval(interval / 2).timeIntervalSince(first.timestamp)
            let bucket = min(bucketCount - 1, max(0, Int(midpoint / bucketLength)))
            distances[bucket] += previous.distance(to: current)
            times[bucket] += interval
        }
        var next = 1
        return (0..<bucketCount).map { bucket in
            let center = (Double(bucket) + 0.5) * bucketLength
            let isFilled = times[bucket] <= 0
            let speed: Double
            if isFilled {
                // The last bucket can be centred past the final fix; it belongs to the last interval.
                while next < points.count - 1, points[next].timestamp.timeIntervalSince(first.timestamp) < center { next += 1 }
                let interval = points[next].timestamp.timeIntervalSince(points[next - 1].timestamp)
                speed = interval > 0 ? points[next - 1].distance(to: points[next]) / interval : 0
            } else {
                speed = distances[bucket] / times[bucket]
            }
            return SpeedSample(date: first.timestamp.addingTimeInterval(center), metersPerSecond: speed, isFilled: isFilled)
        }
    }
}

enum RecordingSessionSort: String, CaseIterable, Identifiable {
    case newest
    case oldest
    case longest
    case distance
    case points

    var id: String { rawValue }

    var label: String {
        switch self {
        case .newest: return String(localized: "Newest")
        case .oldest: return String(localized: "Oldest")
        case .longest: return String(localized: "Longest")
        case .distance: return String(localized: "Distance")
        case .points: return String(localized: "Points")
        }
    }

    var accessibilityLabel: String {
        switch self {
        case .newest: return String(localized: "Newest first")
        case .oldest: return String(localized: "Oldest first")
        case .longest: return String(localized: "Longest duration first")
        case .distance: return String(localized: "Longest distance first")
        case .points: return String(localized: "Most points first")
        }
    }

    func sorted(_ sessions: [RecordingSessionSummary]) -> [RecordingSessionSummary] {
        switch self {
        case .newest:
            return sessions.sorted { lhs, rhs in
                if lhs.startedAt == rhs.startedAt { return lhs.sequenceNumber > rhs.sequenceNumber }
                return lhs.startedAt > rhs.startedAt
            }
        case .oldest:
            return sessions.sorted { lhs, rhs in
                if lhs.startedAt == rhs.startedAt { return lhs.sequenceNumber < rhs.sequenceNumber }
                return lhs.startedAt < rhs.startedAt
            }
        case .longest:
            return sessions.sorted { lhs, rhs in
                if lhs.duration == rhs.duration { return lhs.startedAt > rhs.startedAt }
                return lhs.duration > rhs.duration
            }
        case .distance:
            return sessions.sorted { lhs, rhs in
                if lhs.distanceMeters == rhs.distanceMeters { return lhs.startedAt > rhs.startedAt }
                return lhs.distanceMeters > rhs.distanceMeters
            }
        case .points:
            return sessions.sorted { lhs, rhs in
                if lhs.pointCount == rhs.pointCount { return lhs.startedAt > rhs.startedAt }
                return lhs.pointCount > rhs.pointCount
            }
        }
    }
}

enum RecordingSessionGapPreset: String, CaseIterable, Identifiable {
    case fifteenMinutes
    case thirtyMinutes
    case oneHour
    case twoHours
    case fourHours

    var id: String { rawValue }

    var seconds: TimeInterval {
        switch self {
        case .fifteenMinutes: return 15 * 60
        case .thirtyMinutes: return 30 * 60
        case .oneHour: return 60 * 60
        case .twoHours: return 2 * 60 * 60
        case .fourHours: return 4 * 60 * 60
        }
    }

    var label: String {
        switch self {
        case .fifteenMinutes: return String(localized: "15m gaps")
        case .thirtyMinutes: return String(localized: "30m gaps")
        case .oneHour: return String(localized: "1h gaps")
        case .twoHours: return String(localized: "2h gaps")
        case .fourHours: return String(localized: "4h gaps")
        }
    }

    var settingsLabel: String {
        switch self {
        case .fifteenMinutes: return String(localized: "15 minutes")
        case .thirtyMinutes: return String(localized: "30 minutes")
        case .oneHour: return String(localized: "1 hour")
        case .twoHours: return String(localized: "2 hours")
        case .fourHours: return String(localized: "4 hours")
        }
    }
}

enum RecordingSessionMinimumDurationPreset: String, CaseIterable, Identifiable {
    case none
    case fiveMinutes
    case fifteenMinutes
    case thirtyMinutes
    case oneHour

    var id: String { rawValue }

    var seconds: TimeInterval {
        switch self {
        case .none: return 0
        case .fiveMinutes: return 5 * 60
        case .fifteenMinutes: return 15 * 60
        case .thirtyMinutes: return 30 * 60
        case .oneHour: return 60 * 60
        }
    }

    var label: String {
        switch self {
        case .none: return String(localized: "No minimum")
        case .fiveMinutes: return String(localized: "5 minutes")
        case .fifteenMinutes: return String(localized: "15 minutes")
        case .thirtyMinutes: return String(localized: "30 minutes")
        case .oneHour: return String(localized: "1 hour")
        }
    }
}

enum RecordingSessionMinimumPointCountPreset: Int, CaseIterable, Identifiable {
    case one = 1
    case two = 2
    case three = 3
    case five = 5
    case ten = 10

    var id: Int { rawValue }

    var label: String {
        rawValue == 1 ? String(localized: "1+ point") : String(localized: "\(rawValue)+ points")
    }
}

struct RecordingSessionInferenceConfiguration: Equatable {
    static let includesInferredSessionsKey = "inferredOutings.includeInferredSessions"
    static let gapPresetKey = "inferredOutings.gapPreset"
    static let minimumDurationPresetKey = "inferredOutings.minimumDurationPreset"
    static let minimumPointCountKey = "inferredOutings.minimumPointCount"

    static let defaultIncludesInferredSessions = true
    static let defaultGapPreset = RecordingSessionGapPreset.thirtyMinutes
    static let defaultMinimumDurationPreset = RecordingSessionMinimumDurationPreset.none
    static let defaultMinimumPointCountPreset = RecordingSessionMinimumPointCountPreset.one

    static let `default` = RecordingSessionInferenceConfiguration(
        includesInferredSessions: defaultIncludesInferredSessions,
        gapThreshold: defaultGapPreset.seconds,
        minimumDuration: defaultMinimumDurationPreset.seconds,
        minimumPointCount: defaultMinimumPointCountPreset.rawValue
    )

    let includesInferredSessions: Bool
    let gapThreshold: TimeInterval
    let minimumDuration: TimeInterval
    let minimumPointCount: Int

    init(
        includesInferredSessions: Bool = defaultIncludesInferredSessions,
        gapThreshold: TimeInterval = defaultGapPreset.seconds,
        minimumDuration: TimeInterval = defaultMinimumDurationPreset.seconds,
        minimumPointCount: Int = defaultMinimumPointCountPreset.rawValue
    ) {
        self.includesInferredSessions = includesInferredSessions
        self.gapThreshold = max(1, gapThreshold)
        self.minimumDuration = max(0, minimumDuration)
        self.minimumPointCount = max(1, minimumPointCount)
    }

    static func legacy(gapThreshold: TimeInterval) -> RecordingSessionInferenceConfiguration {
        RecordingSessionInferenceConfiguration(
            includesInferredSessions: true,
            gapThreshold: gapThreshold,
            minimumDuration: 0,
            minimumPointCount: 1
        )
    }

    static func stored(in defaults: UserDefaults = .standard) -> RecordingSessionInferenceConfiguration {
        let includesInferredSessions: Bool
        if defaults.object(forKey: includesInferredSessionsKey) == nil {
            includesInferredSessions = defaultIncludesInferredSessions
        } else {
            includesInferredSessions = defaults.bool(forKey: includesInferredSessionsKey)
        }

        let gapPreset = RecordingSessionGapPreset(
            rawValue: defaults.string(forKey: gapPresetKey) ?? defaultGapPreset.rawValue
        ) ?? defaultGapPreset
        let minimumDurationPreset = RecordingSessionMinimumDurationPreset(
            rawValue: defaults.string(forKey: minimumDurationPresetKey) ?? defaultMinimumDurationPreset.rawValue
        ) ?? defaultMinimumDurationPreset
        let minimumPointCount: Int
        if defaults.object(forKey: minimumPointCountKey) == nil {
            minimumPointCount = defaultMinimumPointCountPreset.rawValue
        } else {
            minimumPointCount = max(1, defaults.integer(forKey: minimumPointCountKey))
        }

        return RecordingSessionInferenceConfiguration(
            includesInferredSessions: includesInferredSessions,
            gapThreshold: gapPreset.seconds,
            minimumDuration: minimumDurationPreset.seconds,
            minimumPointCount: minimumPointCount
        )
    }

    func shouldIncludeInferredChunk(_ chunk: [LocationPoint], isActive: Bool) -> Bool {
        guard includesInferredSessions, !chunk.isEmpty else { return false }
        if isActive { return true }
        guard chunk.count >= minimumPointCount else { return false }
        guard minimumDuration > 0,
              let first = chunk.first,
              let last = chunk.last else {
            return true
        }
        return last.timestamp.timeIntervalSince(first.timestamp) >= minimumDuration
    }
}

enum RecordingSessionFormatter {
    static func duration(_ interval: TimeInterval) -> String {
        let totalSeconds = max(0, Int(interval.rounded()))
        let hours = totalSeconds / 3600
        let minutes = (totalSeconds % 3600) / 60
        let seconds = totalSeconds % 60

        if hours > 0 {
            if minutes == 0 { return String(localized: "\(hours)h") }
            return String(localized: "\(hours)h \(minutes)m")
        }

        if minutes > 0 {
            return String(localized: "\(minutes)m")
        }

        return String(localized: "\(seconds)s")
    }

    static func clockDuration(_ interval: TimeInterval) -> String {
        let totalSeconds = max(0, Int(interval.rounded()))
        let hours = totalSeconds / 3600
        let minutes = (totalSeconds % 3600) / 60
        let seconds = totalSeconds % 60

        if hours > 0 {
            return String(format: "%d:%02d:%02d", hours, minutes, seconds)
        }

        return String(format: "%d:%02d", minutes, seconds)
    }
}

enum RecordingSessionBuilder {
    static let defaultGapThreshold: TimeInterval = 30 * 60

    static func summaries(
        storedSessions: [RecordingSession],
        points: [LocationPoint],
        activeTrackingStart: Date?,
        gapThreshold: TimeInterval = defaultGapThreshold,
        inferenceConfiguration: RecordingSessionInferenceConfiguration? = nil,
        now: Date = Date()
    ) -> [RecordingSessionSummary] {
        let resolvedInferenceConfiguration = inferenceConfiguration ?? .legacy(gapThreshold: gapThreshold)
        let orderedPoints = points.sorted { $0.timestamp < $1.timestamp }
        let orderedStoredSessions = storedSessions.sorted { lhs, rhs in
            if lhs.startedAt == rhs.startedAt { return lhs.id.uuidString < rhs.id.uuidString }
            return lhs.startedAt < rhs.startedAt
        }

        var consumedPointIDs = Set<UUID>()
        var pending: [PendingSessionSummary] = []

        for storedSession in orderedStoredSessions {
            let endDate = storedSession.endedAt ?? now
            let startIndex = firstPointIndex(in: orderedPoints, notBefore: storedSession.startedAt)
            let endIndex = firstPointIndex(in: orderedPoints, after: endDate)
            let sessionPoints = startIndex < endIndex ? Array(orderedPoints[startIndex..<endIndex]) : []
            sessionPoints.forEach { consumedPointIDs.insert($0.id) }

            pending.append(PendingSessionSummary(
                id: "stored-\(storedSession.id.uuidString)",
                storedSession: storedSession,
                startedAt: storedSession.startedAt,
                endedAt: storedSession.endedAt,
                points: sessionPoints,
                isInferred: storedSession.savedFromInferredOuting == true,
                isActive: storedSession.endedAt == nil
            ))
        }

        if resolvedInferenceConfiguration.includesInferredSessions {
            let remainingPoints = consumedPointIDs.isEmpty
                ? orderedPoints
                : orderedPoints.filter { !consumedPointIDs.contains($0.id) }
            let inferredChunks = inferredPointChunks(
                from: remainingPoints,
                activeTrackingStart: activeTrackingStart,
                gapThreshold: resolvedInferenceConfiguration.gapThreshold
            )

            for chunk in inferredChunks {
                guard let first = chunk.first, let last = chunk.last else { continue }
                let containsActiveTrackingStart = activeTrackingStart.map { activeStart in
                    first.timestamp >= activeStart || (first.timestamp < activeStart && last.timestamp >= activeStart)
                } ?? false
                guard resolvedInferenceConfiguration.shouldIncludeInferredChunk(
                    chunk,
                    isActive: containsActiveTrackingStart
                ) else { continue }

                pending.append(PendingSessionSummary(
                    id: "inferred-\(first.id.uuidString)-\(last.id.uuidString)-\(chunk.count)",
                    storedSession: nil,
                    startedAt: first.timestamp,
                    endedAt: containsActiveTrackingStart ? nil : last.timestamp,
                    points: chunk,
                    isInferred: true,
                    isActive: containsActiveTrackingStart
                ))
            }
        }

        let chronological = pending.sorted { lhs, rhs in
            if lhs.startedAt == rhs.startedAt { return lhs.id < rhs.id }
            return lhs.startedAt < rhs.startedAt
        }

        return chronological.enumerated().map { offset, item in
            RecordingSessionSummary(
                id: item.id,
                storedSession: item.storedSession,
                sequenceNumber: offset + 1,
                startedAt: item.startedAt,
                endedAt: item.endedAt,
                points: item.points,
                isInferred: item.isInferred,
                isActive: item.isActive,
                now: now
            )
        }
    }

    static func inferredPointChunks(
        from points: [LocationPoint],
        activeTrackingStart: Date? = nil,
        gapThreshold: TimeInterval = defaultGapThreshold
    ) -> [[LocationPoint]] {
        let sortedPoints = points.sorted { $0.timestamp < $1.timestamp }
        guard !sortedPoints.isEmpty else { return [] }

        var chunks: [[LocationPoint]] = []
        var currentChunk: [LocationPoint] = []
        currentChunk.reserveCapacity(sortedPoints.count)

        for point in sortedPoints {
            if let previous = currentChunk.last,
               shouldStartNewChunk(
                   previous: previous,
                   current: point,
                   activeTrackingStart: activeTrackingStart,
                   gapThreshold: gapThreshold
               ) {
                chunks.append(currentChunk)
                currentChunk = [point]
            } else {
                currentChunk.append(point)
            }
        }

        if !currentChunk.isEmpty {
            chunks.append(currentChunk)
        }

        return chunks
    }

    static func totalDistance(in points: [LocationPoint]) -> Double {
        guard points.count > 1 else { return 0 }
        var total: Double = 0
        for index in 1..<points.count {
            total += points[index - 1].distance(to: points[index])
        }
        return total
    }

    private static func shouldStartNewChunk(
        previous: LocationPoint,
        current: LocationPoint,
        activeTrackingStart: Date?,
        gapThreshold: TimeInterval
    ) -> Bool {
        if let activeTrackingStart,
           previous.timestamp < activeTrackingStart,
           current.timestamp >= activeTrackingStart {
            return true
        }

        return current.timestamp.timeIntervalSince(previous.timestamp) > gapThreshold
    }

    private static func firstPointIndex(in points: [LocationPoint], notBefore date: Date) -> Int {
        var lowerBound = 0
        var upperBound = points.count
        while lowerBound < upperBound {
            let midpoint = (lowerBound + upperBound) / 2
            if points[midpoint].timestamp < date {
                lowerBound = midpoint + 1
            } else {
                upperBound = midpoint
            }
        }
        return lowerBound
    }

    private static func firstPointIndex(in points: [LocationPoint], after date: Date) -> Int {
        var lowerBound = 0
        var upperBound = points.count
        while lowerBound < upperBound {
            let midpoint = (lowerBound + upperBound) / 2
            if points[midpoint].timestamp <= date {
                lowerBound = midpoint + 1
            } else {
                upperBound = midpoint
            }
        }
        return lowerBound
    }

    private struct PendingSessionSummary {
        let id: String
        let storedSession: RecordingSession?
        let startedAt: Date
        let endedAt: Date?
        let points: [LocationPoint]
        let isInferred: Bool
        let isActive: Bool
    }
}

extension RecordingSession {
    static var preview: RecordingSession {
        RecordingSession(
            startedAt: Date().addingTimeInterval(-2 * 3600),
            endedAt: Date().addingTimeInterval(-20 * 60),
            customName: "Morning Errands"
        )
    }
}
