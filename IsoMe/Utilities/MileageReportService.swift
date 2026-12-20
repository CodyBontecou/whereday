import Foundation

/// Builds mileage reports (CSV and JSON) from trips. Pure: callers fetch the trips.
enum MileageReportService {
    static let disclaimer = "Mileage estimates are generated from GPS data and may differ from your vehicle odometer. Classifications, rates, and deduction estimates are for recordkeeping only and are not tax, legal, or accounting advice. Review every trip and consult a qualified tax professional. Tax rules and mileage rates can change."

    static let csvColumns = [
        "trip_id", "date", "start_time", "end_time", "origin_name", "origin_address",
        "destination_name", "destination_address", "classification", "business_purpose",
        "vehicle", "distance_miles", "rate_per_mile_usd", "deduction_usd", "review_status",
        "source", "notes", "start_odometer_miles", "end_odometer_miles"
    ]

    static let metersPerMile = 1609.344

    struct Row: Equatable {
        var tripID: String
        var date: String
        var startTime: String
        var endTime: String
        var originName: String
        var originAddress: String
        var destinationName: String
        var destinationAddress: String
        var classification: String
        var businessPurpose: String
        var vehicle: String
        var distanceMiles: Double
        var ratePerMileUSD: Double?
        var deductionUSD: Double?
        var reviewStatus: String
        var source: String
        var notes: String
        var startOdometerMiles: Double?
        var endOdometerMiles: Double?
        var missingPurpose: Bool
    }

    struct VehicleTotal: Equatable {
        var vehicle: String
        var businessMiles: Double
        var personalMiles: Double
        var unclassifiedMiles: Double
    }

    struct Summary: Equatable {
        var tripCount: Int
        var businessMiles: Double
        var personalMiles: Double
        var unclassifiedMiles: Double
        var reviewedBusinessTrips: Int
        var businessTripsMissingPurpose: Int
        var estimatedDeductionUSD: Double
        var rateSources: [String]
        var byVehicle: [VehicleTotal]
    }

    struct Report: Equatable {
        var rows: [Row]
        var summary: Summary
        var disclaimer: String
    }

    static func filter(_ trips: [Trip], options: MileageReportOptions) -> [Trip] {
        trips.filter { trip in
            if trip.excludeFromReports && !options.includeExcludedTrips { return false }
            if let start = options.startDate, trip.startedAt < start { return false }
            if let end = options.endDate, trip.startedAt >= end { return false }
            if let vehicleID = options.vehicleID, trip.vehicleID != vehicleID { return false }
            if !options.classifications.contains(trip.classification) { return false }
            if options.reviewedOnly && trip.reviewStatus == .needsReview { return false }
            return true
        }
        .sorted { ($0.startedAt, $0.id.uuidString) < ($1.startedAt, $1.id.uuidString) }
    }

    static func report(for trips: [Trip], options: MileageReportOptions) -> Report {
        let provider = MileageRateProvider(customRatePerMileUSD: options.customRatePerMileUSD)
        let selected = filter(trips, options: options)

        var rows: [Row] = []
        var business = 0.0, personal = 0.0, unclassified = 0.0
        var reviewedBusiness = 0, missingPurpose = 0
        var deduction = 0.0
        var sources: [String] = []
        var vehicles: [String: VehicleTotal] = [:]

        for trip in selected {
            let zone = TimeZone(identifier: trip.timezoneIdentifier) ?? .current
            let miles = trip.effectiveDistanceMeters / metersPerMile
            let isBusiness = trip.classification == .business

            var rate: MileageRateProvider.Rate?
            var tripDeduction: Double?
            if isBusiness, let found = provider.rate(on: trip.startedAt, timeZone: zone) {
                rate = found
                tripDeduction = MileageRateProvider.deduction(miles: miles, ratePerMileUSD: found.perMileUSD)
                deduction += tripDeduction ?? 0
                if !sources.contains(found.source) { sources.append(found.source) }
            }

            let vehicleName = trip.vehicleNameSnapshot ?? ""
            var total = vehicles[vehicleName] ?? VehicleTotal(vehicle: vehicleName, businessMiles: 0, personalMiles: 0, unclassifiedMiles: 0)
            switch trip.classification {
            case .business:
                business += miles; total.businessMiles += miles
                if trip.reviewStatus == .reviewed { reviewedBusiness += 1 }
                if trip.isMissingBusinessPurpose { missingPurpose += 1 }
            case .personal:
                personal += miles; total.personalMiles += miles
            case .unclassified:
                unclassified += miles; total.unclassifiedMiles += miles
            }
            vehicles[vehicleName] = total

            rows.append(Row(
                tripID: trip.id.uuidString,
                date: format(trip.startedAt, "yyyy-MM-dd", zone),
                startTime: format(trip.startedAt, "HH:mm", zone),
                endTime: trip.endedAt.map { format($0, "HH:mm", zone) } ?? "",
                originName: trip.startName ?? "",
                originAddress: trip.startAddress ?? "",
                destinationName: trip.endName ?? "",
                destinationAddress: trip.endAddress ?? "",
                classification: trip.classification.rawValue,
                businessPurpose: trip.trimmedBusinessPurpose ?? "",
                vehicle: vehicleName,
                distanceMiles: round2(miles),
                ratePerMileUSD: rate?.perMileUSD,
                deductionUSD: tripDeduction,
                reviewStatus: trip.reviewStatus.rawValue,
                source: trip.source.rawValue,
                notes: trip.notes ?? "",
                startOdometerMiles: trip.startOdometerMiles,
                endOdometerMiles: trip.endOdometerMiles,
                missingPurpose: trip.isMissingBusinessPurpose
            ))
        }

        let summary = Summary(
            tripCount: rows.count,
            businessMiles: round2(business),
            personalMiles: round2(personal),
            unclassifiedMiles: round2(unclassified),
            reviewedBusinessTrips: reviewedBusiness,
            businessTripsMissingPurpose: missingPurpose,
            estimatedDeductionUSD: round2(deduction),
            rateSources: sources,
            byVehicle: vehicles.values
                .map { VehicleTotal(vehicle: $0.vehicle, businessMiles: round2($0.businessMiles),
                                    personalMiles: round2($0.personalMiles), unclassifiedMiles: round2($0.unclassifiedMiles)) }
                .sorted { $0.vehicle < $1.vehicle }
        )
        return Report(rows: rows, summary: summary, disclaimer: disclaimer)
    }

    // MARK: CSV

    static func csv(for report: Report) -> String {
        var lines = [csvColumns.joined(separator: ",")]
        for row in report.rows {
            let fields: [String] = [
                row.tripID, row.date, row.startTime, row.endTime, row.originName, row.originAddress,
                row.destinationName, row.destinationAddress, row.classification, row.businessPurpose,
                row.vehicle, number(row.distanceMiles), row.ratePerMileUSD.map { String(format: "%.3f", $0) } ?? "",
                row.deductionUSD.map { String(format: "%.2f", $0) } ?? "", row.reviewStatus, row.source, row.notes,
                row.startOdometerMiles.map(number) ?? "", row.endOdometerMiles.map(number) ?? ""
            ]
            lines.append(fields.map(escape).joined(separator: ","))
        }
        // Footer: commented lines after the data rows.
        lines.append("# Disclaimer: \(report.disclaimer)")
        if !report.summary.rateSources.isEmpty {
            lines.append("# Rate source: \(report.summary.rateSources.joined(separator: "; "))")
        }
        return lines.joined(separator: "\n") + "\n"
    }

    static func csv(for trips: [Trip], options: MileageReportOptions) -> String {
        csv(for: report(for: trips, options: options))
    }

    // MARK: JSON

    static func json(for report: Report, generatedAt: Date = Date()) throws -> Data {
        let s = report.summary
        let object: [String: Any] = [
            "disclaimer": report.disclaimer,
            "generated_at": ISO8601DateFormatter().string(from: generatedAt),
            "rate_sources": s.rateSources,
            "summary": [
                "trip_count": s.tripCount,
                "business_miles": s.businessMiles,
                "personal_miles": s.personalMiles,
                "unclassified_miles": s.unclassifiedMiles,
                "reviewed_business_trips": s.reviewedBusinessTrips,
                "business_trips_missing_purpose": s.businessTripsMissingPurpose,
                "estimated_deduction_usd": s.estimatedDeductionUSD,
                "by_vehicle": s.byVehicle.map {
                    ["vehicle": $0.vehicle, "business_miles": $0.businessMiles,
                     "personal_miles": $0.personalMiles, "unclassified_miles": $0.unclassifiedMiles] as [String: Any]
                }
            ] as [String: Any],
            "trips": report.rows.map { row -> [String: Any] in
                var d: [String: Any] = [
                    "trip_id": row.tripID, "date": row.date, "start_time": row.startTime, "end_time": row.endTime,
                    "origin_name": row.originName, "origin_address": row.originAddress,
                    "destination_name": row.destinationName, "destination_address": row.destinationAddress,
                    "classification": row.classification, "business_purpose": row.businessPurpose,
                    "vehicle": row.vehicle, "distance_miles": row.distanceMiles,
                    "review_status": row.reviewStatus, "source": row.source, "notes": row.notes,
                    "missing_business_purpose": row.missingPurpose
                ]
                d["rate_per_mile_usd"] = row.ratePerMileUSD ?? NSNull()
                d["deduction_usd"] = row.deductionUSD ?? NSNull()
                d["start_odometer_miles"] = row.startOdometerMiles ?? NSNull()
                d["end_odometer_miles"] = row.endOdometerMiles ?? NSNull()
                return d
            }
        ]
        return try JSONSerialization.data(withJSONObject: object, options: [.prettyPrinted, .sortedKeys])
    }

    static func export(trips: [Trip], options: MileageReportOptions) throws -> Data {
        let built = report(for: trips, options: options)
        switch options.format {
        case .csv: return Data(csv(for: built).utf8)
        case .json: return try json(for: built)
        }
    }

    // MARK: Helpers

    private static func format(_ date: Date, _ pattern: String, _ zone: TimeZone) -> String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.calendar = Calendar(identifier: .gregorian)
        f.timeZone = zone
        f.dateFormat = pattern
        return f.string(from: date)
    }

    private static func round2(_ v: Double) -> Double { (v * 100).rounded() / 100 }

    private static func number(_ v: Double) -> String { String(format: "%.2f", v) }

    private static func escape(_ field: String) -> String {
        // Leading =,+,-,@, tab or CR would run as a formula in spreadsheets; prefix a quote to keep user text inert.
        var value = field
        if let first = value.first, "=+-@\t\r".contains(first), Double(value) == nil {
            value = "'" + value
        }
        guard value.contains(where: { $0 == "," || $0 == "\"" || $0 == "\n" || $0 == "\r" }) else { return value }
        return "\"" + value.replacingOccurrences(of: "\"", with: "\"\"") + "\""
    }
}
