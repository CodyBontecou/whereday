import Foundation
import CoreLocation

// Pure logic behind the map home, kept free of SwiftUI and SwiftData so it can be tested directly.

// MARK: - Route legs coloured by destination

/// A stay the route can lead to, reduced to what colouring needs.
struct RouteStay: Equatable {
    /// The place's name as the day dial uses it (Home inside a saved Home).
    let key: String
    let arrival: Date
    /// Nil while the stay is still going on.
    let departure: Date?
}

/// A run of consecutive path points drawn in one ink.
///
/// Legs share their boundary point (`endIndex` of one is `startIndex` of the next) so the drawn route has no gaps.
struct RouteLeg: Equatable {
    let startIndex: Int
    let endIndex: Int
    /// The place this stretch leads to (or is spent at); nil after the last stay, where the destination is unknown.
    let destinationKey: String?
    /// True while moving between stays; false for points recorded during a stay.
    let isMove: Bool
}

enum RouteLegPlanner {
    /// Where a moment of the route belongs: the stay it falls inside, otherwise the next stay it leads to.
    static func destination(at time: Date, stays: [RouteStay], now: Date) -> (key: String?, isMove: Bool) {
        let sorted = stays.sorted { $0.arrival < $1.arrival }
        if let inside = sorted.last(where: { $0.arrival <= time && ($0.departure ?? now) >= time }) {
            return (inside.key, false)
        }
        if let next = sorted.first(where: { $0.arrival > time }) {
            return (next.key, true)
        }
        return (nil, true)
    }

    /// Splits time-ordered points into legs, each coloured by the visit it leads to.
    ///
    /// Each stretch between two points takes the destination of its later point: leaving a stay it is already
    /// heading to the next one, and arriving it belongs to the stay it reaches.
    static func legs(pointTimes: [Date], stays: [RouteStay], now: Date) -> [RouteLeg] {
        guard pointTimes.count >= 2 else { return [] }
        let destinations = pointTimes.map { destination(at: $0, stays: stays, now: now) }

        var legs: [RouteLeg] = []
        for index in 1..<pointTimes.count {
            let key = destinations[index].key
            let isMove = destinations[index].isMove || destinations[index - 1].isMove
            if let last = legs.last, last.destinationKey == key, last.isMove == isMove, last.endIndex == index - 1 {
                legs[legs.count - 1] = RouteLeg(startIndex: last.startIndex, endIndex: index, destinationKey: key, isMove: isMove)
            } else {
                legs.append(RouteLeg(startIndex: index - 1, endIndex: index, destinationKey: key, isMove: isMove))
            }
        }
        return legs
    }

    /// The leg a point index belongs to (the later leg at a shared boundary).
    static func legIndex(containing pointIndex: Int, in legs: [RouteLeg]) -> Int? {
        legs.lastIndex { $0.startIndex <= pointIndex && pointIndex <= $0.endIndex }
    }

    /// A stretch of the route that lies in a single leg.
    struct LegRun: Equatable {
        /// Index into the legs; nil where no leg covers the step.
        let legIndex: Int?
        let startIndex: Int
        let endIndex: Int
    }

    /// Splits the stretch of points `startIndex...endIndex` where it crosses from one leg into the next, so each run
    /// can take its own leg's ink. Neighbouring runs share their boundary point, so the line stays continuous.
    /// A road-matched route merges every unmatched stretch into one long segment; without this split the whole
    /// day took the ink of the first leg.
    static func legRuns(from startIndex: Int, to endIndex: Int, in legs: [RouteLeg]) -> [LegRun] {
        guard endIndex > startIndex else { return [] }
        var runs: [LegRun] = []
        for step in startIndex..<endIndex {
            // The step step→step+1 belongs to the leg it starts in, the later one at a shared boundary.
            let leg = legs.firstIndex { $0.startIndex <= step && step < $0.endIndex }
            if let last = runs.last, last.legIndex == leg {
                runs[runs.count - 1] = LegRun(legIndex: leg, startIndex: last.startIndex, endIndex: step + 1)
            } else {
                runs.append(LegRun(legIndex: leg, startIndex: step, endIndex: step + 1))
            }
        }
        return runs
    }

    /// Which move legs get a departure time chip: the longest ones at least `minimumMeters` long, in route order.
    static func mainLegIndices(_ legs: [RouteLeg], distances: [Double], minimumMeters: Double = 300, limit: Int = 4) -> [Int] {
        guard legs.count == distances.count else { return [] }
        return legs.indices
            .filter { legs[$0].isMove && distances[$0] >= minimumMeters }
            .sorted { distances[$0] > distances[$1] }
            .prefix(limit)
            .sorted()
    }
}

// MARK: - Movements as arcs

/// A stop the day's movements run between, reduced to what the arcs need.
struct MovementStop: Equatable {
    let key: String
    let arrival: Date
    /// Nil while the stay is still going on.
    let departure: Date?
    let latitude: Double
    let longitude: Double

    var coordinate: CLLocationCoordinate2D { CLLocationCoordinate2D(latitude: latitude, longitude: longitude) }
}

/// One trip between two stops (or from or to a recorded end of the day), drawn by default as an arc.
struct RouteMovement: Equatable, Identifiable {
    /// The stop it leaves; nil when the day starts on the move.
    let originKey: String?
    /// The stop it reaches; nil while still on the way after the last stop.
    let destinationKey: String?
    let originLatitude: Double
    let originLongitude: Double
    let destinationLatitude: Double
    let destinationLongitude: Double
    let departure: Date
    let arrival: Date
    /// The path points recorded during the trip; nil when none were.
    let pointRange: ClosedRange<Int>?
    /// The points its full route is drawn through: those recorded during the trip, widened to reach its stops
    /// (see `MovementArcPlanner.routeRange`), so the route runs into and out of them. Nil with fewer than two points.
    let routeRange: ClosedRange<Int>?
    /// The recorded distance, or the straight line when too few points were recorded.
    let distanceMeters: Double

    /// Stable within a day, so a movement shown in full stays shown while the route refreshes.
    var id: String { "\(departure.timeIntervalSinceReferenceDate)-\(arrival.timeIntervalSinceReferenceDate)" }
    var duration: TimeInterval { max(0, arrival.timeIntervalSince(departure)) }
    var origin: CLLocationCoordinate2D { CLLocationCoordinate2D(latitude: originLatitude, longitude: originLongitude) }
    var destination: CLLocationCoordinate2D {
        CLLocationCoordinate2D(latitude: destinationLatitude, longitude: destinationLongitude)
    }
}

/// Turns a day's stops and points into movements, and a movement into the arc the map draws.
///
/// Arcs only need the stops and one pass over the points, so the default map draws a handful of short
/// lines however much GPS the day holds; the full route is built only when asked for.
enum MovementArcPlanner {
    /// Trips shorter than this, both as the crow flies and as recorded, are GPS drift around a stop.
    static let minimumStraightMeters: Double = 100
    static let minimumRecordedMeters: Double = 250

    /// Movements in time order: between consecutive stops, before the first stop when the day starts on the
    /// move, and after the last one when the latest point is away from it.
    static func movements(stops: [MovementStop], points: [DayPathSample], now: Date) -> [RouteMovement] {
        let stops = stops.sorted { $0.arrival < $1.arrival }
        var movements: [RouteMovement] = []

        func append(originKey: String?, from origin: CLLocationCoordinate2D, destinationKey: String?,
                    to destination: CLLocationCoordinate2D, departure: Date, arrival: Date,
                    originStop: MovementStop? = nil, destinationStop: MovementStop? = nil) {
            guard arrival >= departure else { return }
            let range = pointRange(in: points, from: departure, to: arrival)
            let straight = distance(origin, destination)
            let recorded = range.map { recordedDistance(points, in: $0) } ?? 0
            guard straight >= minimumStraightMeters || recorded >= minimumRecordedMeters else { return }
            movements.append(RouteMovement(
                originKey: originKey, destinationKey: destinationKey,
                originLatitude: origin.latitude, originLongitude: origin.longitude,
                destinationLatitude: destination.latitude, destinationLongitude: destination.longitude,
                departure: departure, arrival: arrival, pointRange: range,
                routeRange: routeRange(in: points, from: departure, to: arrival,
                                       origin: originStop.map { ($0.coordinate, $0.arrival) },
                                       destination: destinationStop.map { ($0.coordinate, $0.departure ?? now) }),
                distanceMeters: max(recorded, straight)
            ))
        }

        guard let firstStop = stops.first else {
            // No stops: the whole record is one trip from its first point to its latest.
            if let first = points.first, let last = points.last, points.count >= 2 {
                append(originKey: nil, from: first.coordinate, destinationKey: nil, to: last.coordinate,
                       departure: first.timestamp, arrival: last.timestamp)
            }
            return movements
        }

        if let first = points.first, first.timestamp < firstStop.arrival {
            append(originKey: nil, from: first.coordinate, destinationKey: firstStop.key, to: firstStop.coordinate,
                   departure: first.timestamp, arrival: firstStop.arrival, destinationStop: firstStop)
        }

        for (origin, destination) in zip(stops, stops.dropFirst()) {
            // A stay without a departure that another follows ended when the next began.
            let departure = min(origin.departure ?? destination.arrival, destination.arrival)
            append(originKey: origin.key, from: origin.coordinate, destinationKey: destination.key,
                   to: destination.coordinate, departure: departure, arrival: destination.arrival,
                   originStop: origin, destinationStop: destination)
        }

        if let lastStop = stops.last, let departure = lastStop.departure, departure <= now,
           let last = points.last, last.timestamp > departure {
            append(originKey: lastStop.key, from: lastStop.coordinate, destinationKey: nil, to: last.coordinate,
                   departure: departure, arrival: last.timestamp, originStop: lastStop)
        }
        return movements
    }

    /// Indices of the time-ordered points recorded from `start` through `end`, found by binary search.
    static func pointRange(in points: [DayPathSample], from start: Date, to end: Date) -> ClosedRange<Int>? {
        let lower = firstIndex(in: points) { $0.timestamp >= start }
        let upper = firstIndex(in: points) { $0.timestamp > end } - 1
        guard lower <= upper, lower < points.count, upper >= 0 else { return nil }
        return lower...upper
    }

    /// A route counts as having reached a stop within this distance of it.
    static let stopReachMeters: Double = 150

    /// `pointRange` widened by one point on each side (clamped), which also spans a trip with no points of its own
    /// when there are points before and after it. A stop's recorded arrival or departure can be off from the GPS,
    /// so with a stop given the range keeps going back (to `origin`) or on (to `destination`) until it reaches
    /// within `stopReachMeters` of it, but never into the time before that stop began or after it ended.
    static func routeRange(in points: [DayPathSample], from start: Date, to end: Date,
                           origin: (coordinate: CLLocationCoordinate2D, since: Date)? = nil,
                           destination: (coordinate: CLLocationCoordinate2D, until: Date)? = nil) -> ClosedRange<Int>? {
        guard !points.isEmpty else { return nil }
        var lower = max(firstIndex(in: points) { $0.timestamp >= start } - 1, 0)
        var upper = min(firstIndex(in: points) { $0.timestamp > end }, points.count - 1)
        if let origin {
            while lower > 0, points[lower - 1].timestamp >= origin.since,
                  distance(points[lower].coordinate, origin.coordinate) > stopReachMeters {
                lower -= 1
            }
        }
        if let destination {
            while upper < points.count - 1, points[upper + 1].timestamp <= destination.until,
                  distance(points[upper].coordinate, destination.coordinate) > stopReachMeters {
                upper += 1
            }
        }
        guard lower < upper else { return nil }
        return lower...upper
    }

    /// Whether a drawn route piece covering points `startIndex...endIndex` runs along any of `ranges`.
    /// A piece that only touches a range at one end point (the stay on the far side of a stop) does not.
    static func pieceOverlaps(startIndex: Int, endIndex: Int, ranges: [ClosedRange<Int>]) -> Bool {
        ranges.contains { startIndex < $0.upperBound && endIndex > $0.lowerBound }
    }

    /// The first index where `isAfter` turns true in a list ordered so that it does once and stays true.
    private static func firstIndex(in points: [DayPathSample], where isAfter: (DayPathSample) -> Bool) -> Int {
        var low = 0
        var high = points.count
        while low < high {
            let mid = (low + high) / 2
            if isAfter(points[mid]) { high = mid } else { low = mid + 1 }
        }
        return low
    }

    private static func recordedDistance(_ points: [DayPathSample], in range: ClosedRange<Int>) -> Double {
        guard range.count >= 2 else { return 0 }
        var total: Double = 0
        for index in range.dropFirst() {
            total += distance(points[index - 1].coordinate, points[index].coordinate)
        }
        return total
    }

    static func distance(_ a: CLLocationCoordinate2D, _ b: CLLocationCoordinate2D) -> Double {
        CLLocation(latitude: a.latitude, longitude: a.longitude)
            .distance(from: CLLocation(latitude: b.latitude, longitude: b.longitude))
    }

    /// A gentle curve from `origin` to `destination`, bowed to the left of the direction of travel so a trip
    /// there and back draws two arcs instead of one line. `bend` is the bow's height as a share of the length.
    static func arc(from origin: CLLocationCoordinate2D, to destination: CLLocationCoordinate2D,
                    bend: Double = 0.18, segments: Int = 32) -> [CLLocationCoordinate2D] {
        var toLongitude = destination.longitude
        // Cross the antimeridian the short way.
        if toLongitude - origin.longitude > 180 { toLongitude -= 360 }
        if toLongitude - origin.longitude < -180 { toLongitude += 360 }

        // A local flat projection: longitude shrinks by the cosine of the latitude.
        let scale = max(cos((origin.latitude + destination.latitude) / 2 * .pi / 180), 0.01)
        let x0 = origin.longitude * scale, y0 = origin.latitude
        let x1 = toLongitude * scale, y1 = destination.latitude
        let dx = x1 - x0, dy = y1 - y0
        guard dx != 0 || dy != 0 else { return [origin, destination] }
        // The control point sits beside the midpoint, at twice the bow's height (a quadratic peaks halfway).
        let cx = (x0 + x1) / 2 - dy * bend * 2
        let cy = (y0 + y1) / 2 + dx * bend * 2

        let steps = max(segments, 2)
        return (0...steps).map { step in
            let t = Double(step) / Double(steps)
            let u = 1 - t
            let x = u * u * x0 + 2 * u * t * cx + t * t * x1
            let y = u * u * y0 + 2 * u * t * cy + t * t * y1
            var longitude = x / scale
            if longitude > 180 { longitude -= 360 }
            if longitude < -180 { longitude += 360 }
            return CLLocationCoordinate2D(latitude: min(max(y, -90), 90), longitude: longitude)
        }
    }

    /// Which movements get a stats chip: the longest `limit`, in time order, plus any shown in full.
    static func labelledMovementIDs(_ movements: [RouteMovement], expanded: Set<String>, limit: Int = 6) -> [String] {
        let longest = Set(movements.sorted { $0.distanceMeters > $1.distanceMeters }.prefix(limit).map(\.id))
        return movements.map(\.id).filter { longest.contains($0) || expanded.contains($0) }
    }
}

extension DayPathSample {
    var coordinate: CLLocationCoordinate2D { CLLocationCoordinate2D(latitude: latitude, longitude: longitude) }
}

// MARK: - Several days at once

struct DayVisitSample: Equatable {
    let placeKey: String
    let arrivedAt: Date
}

struct DayPathSample: Equatable {
    let timestamp: Date
    let latitude: Double
    let longitude: Double
}

/// One day of a multi-day range, as its chip and the summary card describe it.
struct DaySummary: Identifiable, Equatable {
    let day: Date
    let distanceMeters: Double
    let placeCount: Int
    let visitCount: Int

    var id: Date { day }
    var hasRecord: Bool { distanceMeters > 0 || visitCount > 0 || placeCount > 0 }
}

/// What a range needs to count each day's places the way Today does (`DayStayPlanner`): every visit
/// overlapping the range (`index` unique), its non-outlier points, Today's Home, and now.
struct DayStayInput {
    var visits: [DayStayVisit]
    var points: [DayStayPoint]
    var home: DayStayHome?
    var now: Date
}

struct RangeSummary: Equatable {
    let days: [DaySummary]
    /// On how many days of the range each place was visited.
    let placeDayCounts: [String: Int]
    /// Legs that cross midnight between two of the range's fixes (`DayDistances.crossings`). No day chip counts
    /// them, as Today starts fresh at midnight, but the range total does, as the weekly recap does.
    var crossingMeters: Double = 0

    /// The days' distances plus the legs across midnight: `DayDistances.totalMeters`.
    var totalDistanceMeters: Double { days.reduce(0) { $0 + $1.distanceMeters } + crossingMeters }
    var totalVisits: Int { days.reduce(0) { $0 + $1.visitCount } }
    var longestDayMeters: Double { days.map(\.distanceMeters).max() ?? 0 }

    /// The day highlighted when the range opens: the latest with anything recorded.
    var defaultSelectedDay: Date? {
        days.last(where: \.hasRecord)?.day ?? days.last?.day
    }
}

enum MultiDayAggregator {
    /// Ranges up to this many days list every day, recorded or not; longer ones list only recorded days.
    static let maximumContinuousDays = 31

    /// - Parameter stays: when given, each day's place count (and the days a place counts on) comes from
    ///   `DayStayPlanner.dayStays`, as Today and the day sheet count it: a stay that began the evening
    ///   before counts on the following day too, and Home's stretch before the first stop counts. Without
    ///   it, places are the distinct `placeKey`s of the visits that arrived that day.
    /// - Parameter distances: each day's distance, from every stored fix in the range (`DayDistance`, as Today
    ///   counts it). Without it, distance comes from `points` by the same rules.
    static func summarize(
        visits: [DayVisitSample],
        points: [DayPathSample],
        range: ClosedRange<Date>,
        stays: DayStayInput? = nil,
        distances: DayDistances? = nil,
        calendar: Calendar = .current
    ) -> RangeSummary {
        var visitsByDay: [Date: [DayVisitSample]] = [:]
        for visit in visits {
            visitsByDay[calendar.startOfDay(for: visit.arrivedAt), default: []].append(visit)
        }

        // Each day's distance is Today's for that day; legs across midnight go to the range total only.
        let dayDistances = distances ?? DayDistance.distances(
            points.map { DistanceFix(timestamp: $0.timestamp, latitude: $0.latitude, longitude: $0.longitude) },
            calendar: calendar)
        let distanceByDay = dayDistances.days

        var recordedDays = Set(visitsByDay.keys).union(distanceByDay.keys)
        let stayBuckets = stays.map { dayBuckets($0, calendar: calendar) }
        if let stayBuckets { recordedDays.formUnion(stayBuckets.visits.keys) }
        let days = dayList(range: range, recordedDays: recordedDays, calendar: calendar)

        var placeNamesByDay: [Date: [String]] = [:]
        if let stays, let stayBuckets {
            for day in days {
                let nextMidnight = calendar.date(byAdding: .day, value: 1, to: day) ?? day.addingTimeInterval(86_400)
                let plans = DayStayPlanner.dayStays(
                    visits: stayBuckets.visits[day] ?? [], points: stayBuckets.points[day] ?? [],
                    dayStart: day, nextMidnight: nextMidnight, now: stays.now, home: stays.home)
                placeNamesByDay[day] = DayStayPlanner.placeNames(plans)
            }
        } else {
            for (day, samples) in visitsByDay {
                placeNamesByDay[day] = DayStayPlanner.distinctNames(samples.map(\.placeKey))
            }
        }

        var placeDays: [String: Set<Date>] = [:]
        for (day, names) in placeNamesByDay {
            for name in names { placeDays[name, default: []].insert(day) }
        }

        let summaries = days.map { day in
            DaySummary(
                day: day,
                distanceMeters: distanceByDay[day] ?? 0,
                placeCount: placeNamesByDay[day]?.count ?? 0,
                visitCount: visitsByDay[day]?.count ?? 0
            )
        }
        let listed = Set(days)
        let crossing = dayDistances.crossings.filter { listed.contains($0.key) }.values.reduce(0, +)
        return RangeSummary(days: summaries, placeDayCounts: placeDays.mapValues(\.count), crossingMeters: crossing)
    }

    /// Each visit under every local day it overlaps (an open one up to now), and each point under its day,
    /// so a long range plans each day from its own records only.
    private static func dayBuckets(_ input: DayStayInput, calendar: Calendar)
        -> (visits: [Date: [DayStayVisit]], points: [Date: [DayStayPoint]]) {
        var visits: [Date: [DayStayVisit]] = [:]
        for visit in input.visits {
            let end = min(visit.departedAt ?? input.now, input.now)
            var day = calendar.startOfDay(for: visit.arrivedAt)
            // A stay that ends exactly at midnight doesn't reach the next day.
            let lastDay = calendar.startOfDay(for: max(end.addingTimeInterval(-1), visit.arrivedAt))
            while day <= lastDay {
                visits[day, default: []].append(visit)
                guard let next = calendar.date(byAdding: .day, value: 1, to: day) else { break }
                day = next
            }
        }
        let points = Dictionary(grouping: input.points) { calendar.startOfDay(for: $0.timestamp) }
        return (visits, points)
    }

    /// Every day of a short range, or the recorded days of a long one ("All" can span years).
    static func dayList(range: ClosedRange<Date>, recordedDays: Set<Date>, calendar: Calendar = .current) -> [Date] {
        let last = calendar.startOfDay(for: range.upperBound)
        let first: Date
        if range.lowerBound == .distantPast {
            first = recordedDays.min() ?? last
        } else {
            first = calendar.startOfDay(for: range.lowerBound)
        }
        let span = (calendar.dateComponents([.day], from: first, to: last).day ?? 0) + 1
        guard span <= maximumContinuousDays else {
            return recordedDays.filter { $0 >= first && $0 <= last }.sorted()
        }
        return (0..<max(1, span)).compactMap { calendar.date(byAdding: .day, value: $0, to: first) }
    }

    /// Count bubbles grow with the number of days a place was visited, within readable bounds.
    static func bubbleDiameter(dayCount: Int, maximumDayCount: Int) -> Double {
        guard maximumDayCount > 1 else { return 24 }
        let fraction = Double(max(1, dayCount) - 1) / Double(maximumDayCount - 1)
        return 22 + fraction * 22
    }

    /// Thins one day's path for the faint multi-day layer: at most `limit` points, first and last kept.
    static func thinned<T>(_ items: [T], limit: Int) -> [T] {
        guard items.count > limit, limit >= 2 else { return items }
        let step = Double(items.count - 1) / Double(limit - 1)
        return (0..<limit).map { items[Int((Double($0) * step).rounded())] }
    }
}

// MARK: - Replay

/// Replay speeds: 1× plays a minute of the record each second, 10× ten minutes, 60× an hour.
enum ReplaySpeed: Int, CaseIterable, Identifiable {
    case one = 1, ten = 10, sixty = 60

    var id: Int { rawValue }
    var label: String { "\(rawValue)×" }
    /// Recorded seconds that pass per second of playback.
    var recordedSecondsPerSecond: TimeInterval { Double(rawValue) * 60 }
}

/// The replay playhead: where it is, whether it is running, and how fast.
struct ReplayClock: Equatable {
    var domain: ClosedRange<Date>
    var time: Date
    var isPlaying = false
    var speed: ReplaySpeed = .ten

    init(domain: ClosedRange<Date>, time: Date? = nil, speed: ReplaySpeed = .ten) {
        self.domain = domain
        self.time = min(max(time ?? domain.lowerBound, domain.lowerBound), domain.upperBound)
        self.speed = speed
    }

    var progress: Double {
        let span = domain.upperBound.timeIntervalSince(domain.lowerBound)
        guard span > 0 else { return 1 }
        return min(max(time.timeIntervalSince(domain.lowerBound) / span, 0), 1)
    }

    var isAtEnd: Bool { time >= domain.upperBound }

    /// Starts playing, from the beginning if the playhead had reached the end.
    mutating func play() {
        if isAtEnd { time = domain.lowerBound }
        isPlaying = true
    }

    mutating func pause() { isPlaying = false }

    mutating func togglePlayback() {
        isPlaying ? pause() : play()
    }

    /// Moves the playhead by wall-clock time at the current speed; stops at the end.
    mutating func advance(byWallSeconds seconds: TimeInterval) {
        guard isPlaying, seconds > 0 else { return }
        time = min(time.addingTimeInterval(seconds * speed.recordedSecondsPerSecond), domain.upperBound)
        if isAtEnd { isPlaying = false }
    }

    /// Dragging the playhead pauses playback.
    mutating func scrub(to date: Date) {
        isPlaying = false
        time = min(max(date, domain.lowerBound), domain.upperBound)
    }

    mutating func scrub(toFraction fraction: Double) {
        let span = domain.upperBound.timeIntervalSince(domain.lowerBound)
        scrub(to: domain.lowerBound.addingTimeInterval(span * min(max(fraction, 0), 1)))
    }

    /// With Reduce Motion, Play jumps to the next stop instead of animating: the next arrival after the playhead,
    /// or the end of the range.
    static func jumpTarget(after time: Date, arrivals: [Date], domain: ClosedRange<Date>) -> Date {
        arrivals.sorted().first { $0 > time.addingTimeInterval(1) && domain.contains($0) } ?? domain.upperBound
    }
}

// MARK: - Layer settings

/// Every map layer switch and where it is kept. The older keys are reused as they were.
enum MapLayerPreferences {
    static let visitsKey = "mapLayer.visits"
    static let travelPathKey = "mapLayer.travelPath"
    static let pointMarkersKey = "mapLayer.gpsPoints"
    static let startEndKey = "mapLayer.startEnd"
    static let sessionPathKey = "mapLayer.liveSession"
    static let snapToRoadsKey = "snapTravelPathToRoads"
    static let straightGapsKey = "showStraightLinePathSegments"
    static let photosKey = "showPhotoMarkers" // LocationViewModel.showPhotoMarkersKey
    static let photoImagesKey = PhotoMapMarkerStyle.imagesKey
    static let photoDotsKey = PhotoMapMarkerStyle.dotsKey
    static let suggestionsKey = "showVisitSuggestions" // LocationViewModel.showVisitSuggestionsKey
    static let showOutliersKey = "showOutliers"
    /// Off: each movement is an arc from stop to stop. On: the full recorded route.
    static let fullRoutesKey = "mapLayer.fullRoutes"

    /// Defaults match the old map, except GPS points: the map home starts uncluttered and Replay shows them.
    static let defaults: [String: Bool] = [
        visitsKey: true,
        travelPathKey: true,
        pointMarkersKey: false,
        startEndKey: true,
        sessionPathKey: false,
        snapToRoadsKey: true,
        straightGapsKey: false,
        photosKey: false,
        photoImagesKey: true,
        photoDotsKey: false,
        suggestionsKey: false,
        showOutliersKey: false,
        fullRoutesKey: false
    ]

    static func value(for key: String, in defaults: UserDefaults = .standard) -> Bool {
        if defaults.object(forKey: key) == nil { return Self.defaults[key] ?? false }
        return defaults.bool(forKey: key)
    }
}

/// The Photos layer's segmented choice, stored in the two older switches.
enum PhotoMarkerDisplay: String, CaseIterable, Identifiable {
    case images, pins, dots

    var id: String { rawValue }

    /// Dots override the images switch without changing it, as before.
    init(showsImages: Bool, showsDots: Bool) {
        if showsDots { self = .dots } else { self = showsImages ? .images : .pins }
    }

    var showsImages: Bool { self == .images }
    var showsDots: Bool { self == .dots }

    /// The images switch keeps its last value when dots are chosen, so turning dots off restores it.
    func storedFlags(previousImages: Bool) -> (images: Bool, dots: Bool) {
        switch self {
        case .images: (true, false)
        case .pins: (false, false)
        case .dots: (previousImages, true)
        }
    }
}
