import Foundation
import SwiftData

enum TripClassification: String, CaseIterable, Codable {
    case unclassified
    case business
    case personal
}

enum TripReviewStatus: String, CaseIterable, Codable {
    case needsReview
    case reviewed
    case autoClassified
}

enum TripSource: String, CaseIterable, Codable {
    case manualSession
    case autoDrive
    case historicalBackfill
    case imported
}

/// A drive recorded for Mileage Mode. Points link to a trip by `LocationPoint.tripID`
/// (a scalar ID, not a relationship) so a trip with thousands of points stays cheap.
/// Nothing is ever classified as business automatically: new trips are unclassified and need review.
@Model
final class Trip {
    var id: UUID
    var startedAt: Date
    var endedAt: Date?
    var timezoneIdentifier: String

    var startLatitude: Double?
    var startLongitude: Double?
    var endLatitude: Double?
    var endLongitude: Double?
    var startName: String?
    var startAddress: String?
    var endName: String?
    var endAddress: String?

    /// Filtered GPS distance (see `MileageDistanceCalculator`).
    var distanceMeters: Double
    /// Unfiltered GPS distance, kept so the filtering can be re-run.
    var rawDistanceMeters: Double
    /// A person's own distance (for example from the odometer); wins over `distanceMeters`.
    var manualDistanceMeters: Double?
    var pointCount: Int

    var classificationRaw: String
    var reviewStatusRaw: String
    var businessPurpose: String?
    var notes: String?

    var vehicleID: UUID?
    /// The vehicle's name when the trip was tagged, so archiving or renaming a vehicle keeps history.
    var vehicleNameSnapshot: String?
    var sourceRaw: String

    var classifiedAt: Date?
    var createdAt: Date
    var updatedAt: Date

    var startOdometerMiles: Double?
    var endOdometerMiles: Double?
    var excludeFromReports: Bool

    init(
        id: UUID = UUID(),
        startedAt: Date,
        endedAt: Date? = nil,
        timezoneIdentifier: String = TimeZone.current.identifier,
        distanceMeters: Double = 0,
        rawDistanceMeters: Double = 0,
        manualDistanceMeters: Double? = nil,
        pointCount: Int = 0,
        classification: TripClassification = .unclassified,
        reviewStatus: TripReviewStatus = .needsReview,
        businessPurpose: String? = nil,
        notes: String? = nil,
        vehicleID: UUID? = nil,
        vehicleNameSnapshot: String? = nil,
        source: TripSource = .manualSession,
        now: Date = Date()
    ) {
        self.id = id
        self.startedAt = startedAt
        self.endedAt = endedAt
        self.timezoneIdentifier = timezoneIdentifier
        self.distanceMeters = distanceMeters
        self.rawDistanceMeters = rawDistanceMeters
        self.manualDistanceMeters = manualDistanceMeters
        self.pointCount = pointCount
        self.classificationRaw = classification.rawValue
        self.reviewStatusRaw = reviewStatus.rawValue
        self.businessPurpose = businessPurpose
        self.notes = notes
        self.vehicleID = vehicleID
        self.vehicleNameSnapshot = vehicleNameSnapshot
        self.sourceRaw = source.rawValue
        self.createdAt = now
        self.updatedAt = now
        self.excludeFromReports = false
    }

    var classification: TripClassification {
        get { TripClassification(rawValue: classificationRaw) ?? .unclassified }
        set { classificationRaw = newValue.rawValue }
    }

    var reviewStatus: TripReviewStatus {
        get { TripReviewStatus(rawValue: reviewStatusRaw) ?? .needsReview }
        set { reviewStatusRaw = newValue.rawValue }
    }

    var source: TripSource {
        get { TripSource(rawValue: sourceRaw) ?? .manualSession }
        set { sourceRaw = newValue.rawValue }
    }

    /// The distance reports use: the manual override when set, otherwise the filtered GPS distance.
    /// Never negative or non-finite, so a bad stored value can't corrupt totals or break JSON output.
    var effectiveDistanceMeters: Double {
        let value = manualDistanceMeters ?? distanceMeters
        return value.isFinite ? max(0, value) : 0
    }

    var trimmedBusinessPurpose: String? {
        let trimmed = businessPurpose?.trimmingCharacters(in: .whitespacesAndNewlines)
        return (trimmed?.isEmpty ?? true) ? nil : trimmed
    }

    var isMissingBusinessPurpose: Bool {
        classification == .business && trimmedBusinessPurpose == nil
    }

    /// Sets the classification, stamps `classifiedAt` and marks the trip reviewed (a person chose it).
    func classify(as newValue: TripClassification, now: Date = Date()) {
        classification = newValue
        classifiedAt = newValue == .unclassified ? nil : now
        reviewStatus = newValue == .unclassified ? .needsReview : .reviewed
        updatedAt = now
    }

    func assign(_ vehicle: Vehicle?, now: Date = Date()) {
        vehicleID = vehicle?.id
        vehicleNameSnapshot = vehicle?.name
        updatedAt = now
    }
}
