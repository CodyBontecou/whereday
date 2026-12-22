import CoreLocation
import CryptoKit
import Foundation

/// The two Whereday artifact kinds sent to myself.md. Field lists: docs/cloud/myself-destination.md.
enum MyselfArtifactKind: String, CaseIterable, Codable, Sendable {
    case visits = "whereday_visits_daily"
    case points = "whereday_points_daily"

    var artifactSchema: String {
        switch self {
        case .visits: "whereday.visits"
        case .points: "whereday.points"
        }
    }
}

/// One day's artifact: the exact bytes that are uploaded, and what the manifest says about them.
struct MyselfArtifact: Equatable, Sendable {
    let kind: MyselfArtifactKind
    /// Local day, `YYYY-MM-DD`.
    let ownerDate: String
    let bytes: Data
    let recordCount: Int

    var sha256: String { SHA256.hash(data: bytes).map { String(format: "%02x", $0) }.joined() }
}

/// Builds the fixed "myself.md records" artifacts. Same records in, same bytes out: keys are sorted, there is no
/// export timestamp, and the per-export field toggles of the Archive don't apply.
enum MyselfArtifactBuilder {
    static let schemaVersion = 1

    /// Artifacts for every local day in `days` that has records, visits before points within a day.
    static func artifacts(
        visits: [Visit],
        points: [LocationPoint],
        places: [SavedPlace],
        days: Set<String>? = nil,
        timeZone: TimeZone = .current
    ) throws -> [MyselfArtifact] {
        let calendar = gregorian(timeZone)
        let visitsByDay = Dictionary(grouping: visits) { dayString($0.arrivedAt, calendar: calendar) }
        let pointsByDay = Dictionary(grouping: points) { dayString($0.timestamp, calendar: calendar) }
        let allDays = Set(visitsByDay.keys).union(pointsByDay.keys).filter { days?.contains($0) ?? true }
        var result: [MyselfArtifact] = []
        for day in allDays.sorted() {
            if let dayVisits = visitsByDay[day], !dayVisits.isEmpty {
                result.append(try visitsArtifact(day: day, visits: dayVisits, places: places, timeZone: timeZone))
            }
            if let dayPoints = pointsByDay[day], !dayPoints.isEmpty {
                result.append(try pointsArtifact(day: day, points: dayPoints, timeZone: timeZone))
            }
        }
        return result
    }

    static func visitsArtifact(day: String, visits: [Visit], places: [SavedPlace], timeZone: TimeZone) throws -> MyselfArtifact {
        let ordered = visits.sorted { ($0.arrivedAt, $0.id.uuidString) < ($1.arrivedAt, $1.id.uuidString) }
        var usedPlaces: [UUID: SavedPlace] = [:]
        let records = ordered.map { visit -> VisitRecord in
            let place = PhotoVisitClusterer.savedPlace(for: visit.coordinate, in: places)
            if let place { usedPlaces[place.id] = place }
            return VisitRecord(visit, placeID: place?.id)
        }
        let placeRecords = usedPlaces.values
            .sorted { $0.id.uuidString < $1.id.uuidString }
            .map(PlaceRecord.init)
        let file = VisitsFile(
            schema: MyselfArtifactKind.visits.artifactSchema,
            schemaVersion: schemaVersion,
            date: day,
            timezone: timeZone.identifier,
            places: placeRecords,
            visits: records
        )
        return MyselfArtifact(kind: .visits, ownerDate: day, bytes: try encode(file), recordCount: records.count)
    }

    static func pointsArtifact(day: String, points: [LocationPoint], timeZone: TimeZone) throws -> MyselfArtifact {
        let ordered = points.sorted { ($0.timestamp, $0.id.uuidString) < ($1.timestamp, $1.id.uuidString) }
        let range = ordered.first.flatMap { first in
            ordered.last.map { last in
                DateRange(
                    earliest: time(first.timestamp),
                    latest: time(last.timestamp),
                    durationSeconds: last.timestamp.timeIntervalSince(first.timestamp)
                )
            }
        }
        let file = PointsFile(
            schema: MyselfArtifactKind.points.artifactSchema,
            schemaVersion: schemaVersion,
            date: day,
            timezone: timeZone.identifier,
            totalPoints: ordered.count,
            dateRange: range,
            points: ordered.map(PointRecord.init)
        )
        return MyselfArtifact(kind: .points, ownerDate: day, bytes: try encode(file), recordCount: ordered.count)
    }

    // MARK: - Days

    static func gregorian(_ timeZone: TimeZone) -> Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = timeZone
        return calendar
    }

    static func dayString(_ date: Date, calendar: Calendar) -> String {
        let parts = calendar.dateComponents([.year, .month, .day], from: date)
        return String(format: "%04d-%02d-%02d", parts.year ?? 0, parts.month ?? 0, parts.day ?? 0)
    }

    /// The start and end of a local day string, for fetching its records.
    static func interval(of day: String, timeZone: TimeZone) -> DateInterval? {
        let parts = day.split(separator: "-").compactMap { Int($0) }
        guard parts.count == 3 else { return nil }
        let calendar = gregorian(timeZone)
        guard let start = calendar.date(from: DateComponents(year: parts[0], month: parts[1], day: parts[2])),
              let end = calendar.date(byAdding: .day, value: 1, to: start) else { return nil }
        return DateInterval(start: start, end: end)
    }

    // MARK: - Encoding

    private static let timeFormatter: ISO8601DateFormatter = {
        let formatter = ISO8601DateFormatter()
        formatter.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        formatter.timeZone = TimeZone(identifier: "UTC")
        return formatter
    }()

    static func time(_ date: Date) -> String { timeFormatter.string(from: date) }

    private static func encode<T: Encodable>(_ value: T) throws -> Data {
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.sortedKeys, .withoutEscapingSlashes]
        return try encoder.encode(value)
    }

    // MARK: - Records

    private struct VisitsFile: Encodable {
        let schema: String
        let schemaVersion: Int
        let date: String
        let timezone: String
        let places: [PlaceRecord]
        let visits: [VisitRecord]

        enum CodingKeys: String, CodingKey {
            case schema, date, timezone, places, visits
            case schemaVersion = "schema_version"
        }
    }

    private struct PlaceRecord: Encodable {
        let id: String
        let name: String
        let kind: String?
        let latitude: Double
        let longitude: Double
        let radiusMeters: Double

        init(_ place: SavedPlace) {
            id = place.id.uuidString.lowercased()
            name = place.normalizedName
            kind = place.kind?.rawValue
            latitude = place.latitude
            longitude = place.longitude
            radiusMeters = place.radiusMeters
        }

        enum CodingKeys: String, CodingKey {
            case id, name, kind, latitude, longitude
            case radiusMeters = "radius_meters"
        }
    }

    private struct VisitRecord: Encodable {
        let id: String
        let placeID: String?
        let latitude: Double
        let longitude: Double
        let arrivedAt: String
        let departedAt: String?
        let durationMinutes: Double?
        let locationName: String?
        let address: String?
        let notes: String?
        let source: String
        let confirmationStatus: String
        let confirmedAt: String?
        let updatedAt: String?
        let originalLatitude: Double?
        let originalLongitude: Double?
        let originalLocationName: String?
        let originalAddress: String?
        let detectedLatitude: Double?
        let detectedLongitude: Double?
        let detectedLocationName: String?
        let detectedAddress: String?
        let placeSource: String?
        let placeDistanceMeters: Double?

        init(_ visit: Visit, placeID: UUID?) {
            id = visit.id.uuidString.lowercased()
            self.placeID = placeID?.uuidString.lowercased()
            latitude = visit.latitude
            longitude = visit.longitude
            arrivedAt = MyselfArtifactBuilder.time(visit.arrivedAt)
            departedAt = visit.departedAt.map(MyselfArtifactBuilder.time)
            durationMinutes = visit.durationMinutes
            locationName = visit.exportLocationName
            address = visit.address
            notes = visit.notes
            source = visit.source.rawValue
            confirmationStatus = visit.confirmationStatus.rawValue
            confirmedAt = visit.confirmedAt.map(MyselfArtifactBuilder.time)
            updatedAt = visit.updatedAt.map(MyselfArtifactBuilder.time)
            originalLatitude = visit.originalLatitude
            originalLongitude = visit.originalLongitude
            originalLocationName = visit.originalLocationName
            originalAddress = visit.originalAddress
            detectedLatitude = visit.detectedLatitude
            detectedLongitude = visit.detectedLongitude
            detectedLocationName = visit.detectedLocationName
            detectedAddress = visit.detectedAddress
            placeSource = visit.placeSource?.rawValue
            placeDistanceMeters = visit.placeDistanceMeters
        }

        enum CodingKeys: String, CodingKey {
            case id, latitude, longitude, arrivedAt, departedAt, durationMinutes, locationName, address, notes, source
            case confirmationStatus, confirmedAt, updatedAt, originalLatitude, originalLongitude, originalLocationName
            case originalAddress, detectedLatitude, detectedLongitude, detectedLocationName, detectedAddress
            case placeSource, placeDistanceMeters
            case placeID = "place_id"
        }
    }

    private struct PointsFile: Encodable {
        let schema: String
        let schemaVersion: Int
        let date: String
        let timezone: String
        let totalPoints: Int
        let dateRange: DateRange?
        let points: [PointRecord]

        enum CodingKeys: String, CodingKey {
            case schema, date, timezone, totalPoints, dateRange, points
            case schemaVersion = "schema_version"
        }
    }

    private struct DateRange: Encodable {
        let earliest: String
        let latest: String
        let durationSeconds: Double
    }

    private struct PointRecord: Encodable {
        let latitude: Double
        let longitude: Double
        let timestamp: String
        let timestampUnix: Double
        let altitude: Double?
        let speed: Double?
        let horizontalAccuracy: Double
        let isOutlier: Bool

        init(_ point: LocationPoint) {
            latitude = point.latitude
            longitude = point.longitude
            timestamp = MyselfArtifactBuilder.time(point.timestamp)
            timestampUnix = point.timestamp.timeIntervalSince1970
            altitude = point.altitude
            speed = point.speed
            horizontalAccuracy = point.horizontalAccuracy
            isOutlier = point.isOutlier
        }
    }
}
