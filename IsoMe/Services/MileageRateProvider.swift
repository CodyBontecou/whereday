import Foundation

/// Cents-per-mile rates for estimating a deduction. A built-in, date-aware table plus a custom override.
/// The table is a convenience for recordkeeping, not tax advice: rates change, so check the current
/// published rate and use the custom override when it differs.
struct MileageRateProvider: Equatable {
    struct Rate: Equatable {
        var perMileUSD: Double
        /// Shown in reports, for example "Built-in business rate table, 2025" or "Custom rate".
        var source: String
        var isCustom: Bool
    }

    /// Standard business rate per mile (USD) by calendar year.
    static let builtInBusinessRates: [Int: Double] = [
        2023: 0.655,
        2024: 0.67,
        2025: 0.70,
        2026: 0.725
    ]

    var customRatePerMileUSD: Double?
    var calendar: Calendar = .init(identifier: .gregorian)

    init(customRatePerMileUSD: Double? = nil) {
        if let custom = customRatePerMileUSD, custom >= 0 {
            self.customRatePerMileUSD = custom
        }
    }

    /// The rate for a trip on `date`. Years past the table use its latest year (flagged in `source`);
    /// years before it have no built-in rate, so nil unless a custom rate is set.
    func rate(on date: Date, timeZone: TimeZone = .current) -> Rate? {
        if let custom = customRatePerMileUSD {
            return Rate(perMileUSD: custom, source: "Custom rate", isCustom: true)
        }
        var cal = calendar
        cal.timeZone = timeZone
        let year = cal.component(.year, from: date)
        if let rate = Self.builtInBusinessRates[year] {
            return Rate(perMileUSD: rate, source: "Built-in business rate table, \(year)", isCustom: false)
        }
        if let latest = Self.builtInBusinessRates.keys.max(), year > latest, let rate = Self.builtInBusinessRates[latest] {
            return Rate(perMileUSD: rate, source: "Built-in business rate table, \(latest) (latest available)", isCustom: false)
        }
        return nil
    }

    /// Estimated deduction in USD, rounded to cents.
    static func deduction(miles: Double, ratePerMileUSD: Double) -> Double {
        (miles * ratePerMileUSD * 100).rounded() / 100
    }
}
