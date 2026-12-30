import Foundation

struct MileageReportOptions: Equatable {
    enum Format: String, CaseIterable {
        case csv
        case json
    }

    /// Inclusive start, exclusive end. nil means unbounded.
    var startDate: Date?
    var endDate: Date?
    var vehicleID: UUID?
    /// Classifications to include. Unclassified trips are included by default so they show up as unreviewed.
    var classifications: Set<TripClassification> = Set(TripClassification.allCases)
    var reviewedOnly = false
    var includeExcludedTrips = false
    var customRatePerMileUSD: Double?
    var format: Format = .csv

    /// Options for one calendar year in `calendar`'s time zone.
    static func taxYear(_ year: Int, calendar: Calendar = .current) -> MileageReportOptions {
        var options = MileageReportOptions()
        options.startDate = calendar.date(from: DateComponents(year: year, month: 1, day: 1))
        options.endDate = calendar.date(from: DateComponents(year: year + 1, month: 1, day: 1))
        return options
    }
}
