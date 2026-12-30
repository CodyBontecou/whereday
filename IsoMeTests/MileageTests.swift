import XCTest
import SwiftData
@testable import IsoMe

final class MileageTests: XCTestCase {
    private let t0 = Date(timeIntervalSince1970: 1_750_000_000) // 2025-06

    // MARK: Models

    func testTripDefaultsAreUnclassifiedAndNeedReview() {
        let trip = Trip(startedAt: t0)
        XCTAssertEqual(trip.classification, .unclassified)
        XCTAssertEqual(trip.reviewStatus, .needsReview)
        XCTAssertFalse(trip.excludeFromReports)
        XCTAssertEqual(trip.source, .manualSession)
    }

    func testClassifyMarksReviewedAndManualDistanceWins() {
        let trip = Trip(startedAt: t0, distanceMeters: 1000)
        trip.classify(as: .business, now: t0)
        XCTAssertEqual(trip.reviewStatus, .reviewed)
        XCTAssertEqual(trip.classifiedAt, t0)
        XCTAssertTrue(trip.isMissingBusinessPurpose)
        trip.businessPurpose = "  Client visit "
        XCTAssertFalse(trip.isMissingBusinessPurpose)
        XCTAssertEqual(trip.effectiveDistanceMeters, 1000)
        trip.manualDistanceMeters = 5000
        XCTAssertEqual(trip.effectiveDistanceMeters, 5000)
        trip.classify(as: .unclassified)
        XCTAssertEqual(trip.reviewStatus, .needsReview)
    }

    func testDefaultVehicleUniquenessAndArchive() {
        let a = Vehicle(name: "Truck", isDefault: true, now: t0)
        let b = Vehicle(name: "Car", now: t0.addingTimeInterval(1))
        let all = [a, b]
        Vehicle.setDefault(b, among: all)
        XCTAssertEqual(all.filter(\.isDefault).count, 1)
        XCTAssertTrue(b.isDefault)
        Vehicle.archive(b, among: all)
        XCTAssertTrue(b.isArchived)
        XCTAssertTrue(a.isDefault)
        XCTAssertEqual(all.filter(\.isDefault).count, 1)
    }

    func testPlateKeepsOnlyLastFour() {
        XCTAssertEqual(Vehicle(name: "x", licensePlateLast4: "ABC1234").licensePlateLast4, "1234")
    }

    func testTripPersistsAndVehicleSnapshotSurvivesRename() throws {
        let container = try ModelContainer(for: AppModelStore.schema, configurations: ModelConfiguration(isStoredInMemoryOnly: true))
        let context = ModelContext(container)
        let vehicle = Vehicle(name: "Old name")
        let trip = Trip(startedAt: t0)
        trip.assign(vehicle)
        trip.classify(as: .personal)
        let point = LocationPoint(latitude: 1, longitude: 1, timestamp: t0, horizontalAccuracy: 5)
        point.tripID = trip.id
        context.insert(vehicle); context.insert(trip); context.insert(point)
        try context.save()
        vehicle.name = "New name"
        let fetched = try context.fetch(FetchDescriptor<Trip>())
        XCTAssertEqual(fetched.first?.classification, .personal)
        XCTAssertEqual(fetched.first?.vehicleNameSnapshot, "Old name")
        XCTAssertEqual(try context.fetch(FetchDescriptor<LocationPoint>()).first?.tripID, trip.id)
        XCTAssertNil(LocationPoint(latitude: 0, longitude: 0, timestamp: t0, horizontalAccuracy: 5).tripID)
    }

    @MainActor
    func testStoreWrittenBeforeTripAndVehicleOpensWithDataIntact() throws {
        let directory = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: directory) }
        let url = directory.appendingPathComponent("legacy.store")
        let pointID = UUID()
        // The app's schema as it was before Trip and Vehicle.
        let old = Schema([Visit.self, LocationPoint.self, RecordingSession.self, PhotoMoment.self,
                          SavedPlace.self, WatchVisitCommandReceipt.self, CountryStay.self])
        try autoreleasepool {
            let container = try ModelContainer(for: old, configurations: ModelConfiguration(schema: old, url: url))
            let context = ModelContext(container)
            context.insert(LocationPoint(id: pointID, latitude: 12.5, longitude: 34.5, timestamp: t0, horizontalAccuracy: 7))
            try context.save()
        }
        let container = try ModelContainer(for: AppModelStore.schema, configurations: ModelConfiguration(schema: AppModelStore.schema, url: url))
        let context = ModelContext(container)
        let points = try context.fetch(FetchDescriptor<LocationPoint>())
        XCTAssertEqual(points.count, 1)
        XCTAssertEqual(points.first?.id, pointID)
        XCTAssertEqual(points.first?.latitude, 12.5)
        XCTAssertNil(points.first?.tripID)
        XCTAssertTrue(try context.fetch(FetchDescriptor<Trip>()).isEmpty)
        context.insert(Trip(startedAt: t0))
        try context.save()
        XCTAssertEqual(try context.fetch(FetchDescriptor<Trip>()).count, 1)
    }

    // MARK: Distance

    private func sample(_ lonOffsetDegrees: Double, _ seconds: TimeInterval, accuracy: Double = 5) -> MileageDistanceCalculator.Sample {
        .init(latitude: 40, longitude: -100 + lonOffsetDegrees, timestamp: t0.addingTimeInterval(seconds), horizontalAccuracy: accuracy)
    }

    func testDistanceSumsCleanSamples() {
        // 0.001 degrees of longitude at 40N is about 85 m.
        let r = MileageDistanceCalculator.calculate([sample(0, 0), sample(0.001, 10), sample(0.002, 20)])
        XCTAssertEqual(r.distanceMeters, 170, accuracy: 3)
        XCTAssertEqual(r.rawDistanceMeters, r.distanceMeters, accuracy: 0.001)
        XCTAssertEqual(r.droppedPointCount, 0)
    }

    func testPoorAccuracyAndInvalidAreDropped() {
        let r = MileageDistanceCalculator.calculate([sample(0, 0), sample(0.5, 10, accuracy: 500), sample(0.001, 20), sample(0.9, 30, accuracy: -1)])
        XCTAssertEqual(r.distanceMeters, 85, accuracy: 2)
        XCTAssertEqual(r.droppedPointCount, 2)
        XCTAssertGreaterThan(r.rawDistanceMeters, r.distanceMeters)
    }

    func testImpossibleSpeedJumpIsDroppedAndRouteContinues() {
        // Jump of ~42 km in 1 s, then back on route.
        let r = MileageDistanceCalculator.calculate([sample(0, 0), sample(0.5, 5), sample(0.001, 10), sample(0.002, 20)])
        XCTAssertEqual(r.droppedPointCount, 1)
        XCTAssertEqual(r.distanceMeters, 170, accuracy: 3)
    }

    func testGapIsNotCounted() {
        let r = MileageDistanceCalculator.calculate([sample(0, 0), sample(0.001, 10), sample(0.2, 2000), sample(0.201, 2010)])
        XCTAssertEqual(r.gapCount, 1)
        XCTAssertEqual(r.distanceMeters, 170, accuracy: 3)
    }

    func testUnsortedInputAndEmpty() {
        let r = MileageDistanceCalculator.calculate([sample(0.001, 10), sample(0, 0)])
        XCTAssertEqual(r.distanceMeters, 85, accuracy: 2)
        XCTAssertEqual(MileageDistanceCalculator.calculate([]).distanceMeters, 0)
    }

    // MARK: Rates

    func testRateByDateAndOverride() {
        let utc = TimeZone(identifier: "UTC")!
        let date = { (y: Int) in Calendar(identifier: .gregorian).date(from: DateComponents(timeZone: utc, year: y, month: 6, day: 1))! }
        let p = MileageRateProvider()
        XCTAssertEqual(p.rate(on: date(2024), timeZone: utc)?.perMileUSD, 0.67)
        XCTAssertEqual(p.rate(on: date(2025), timeZone: utc)?.perMileUSD, 0.70)
        XCTAssertTrue(p.rate(on: date(2040), timeZone: utc)?.source.contains("latest available") ?? false)
        XCTAssertNil(p.rate(on: date(2010), timeZone: utc))
        let custom = MileageRateProvider(customRatePerMileUSD: 0.5).rate(on: date(2010), timeZone: utc)
        XCTAssertEqual(custom?.perMileUSD, 0.5)
        XCTAssertEqual(custom?.isCustom, true)
        XCTAssertEqual(MileageRateProvider.deduction(miles: 10.005, ratePerMileUSD: 0.7), 7.0)
    }

    // MARK: Report

    private func makeTrips() -> [Trip] {
        let biz = Trip(startedAt: t0, endedAt: t0.addingTimeInterval(600), timezoneIdentifier: "UTC", distanceMeters: 16_093.44)
        biz.classify(as: .business)
        biz.businessPurpose = "Client, \"Acme\""
        biz.vehicleNameSnapshot = "Truck"
        let missing = Trip(startedAt: t0.addingTimeInterval(3600), timezoneIdentifier: "UTC", distanceMeters: 1609.344)
        missing.classify(as: .business)
        missing.vehicleNameSnapshot = "Truck"
        let personal = Trip(startedAt: t0.addingTimeInterval(7200), timezoneIdentifier: "UTC", distanceMeters: 3218.688, manualDistanceMeters: 8046.72)
        personal.classify(as: .personal)
        let open = Trip(startedAt: t0.addingTimeInterval(9000), timezoneIdentifier: "UTC", distanceMeters: 1609.344)
        let hidden = Trip(startedAt: t0.addingTimeInterval(9100), timezoneIdentifier: "UTC", distanceMeters: 1609.344)
        hidden.excludeFromReports = true
        let lastYear = Trip(startedAt: t0.addingTimeInterval(-86400 * 400), timezoneIdentifier: "UTC", distanceMeters: 1609.344)
        return [personal, biz, missing, open, hidden, lastYear]
    }

    func testReportTotalsAndDeduction() {
        let report = MileageReportService.report(for: makeTrips(), options: .taxYear(2025, calendar: utcCalendar))
        let s = report.summary
        XCTAssertEqual(s.tripCount, 4)
        XCTAssertEqual(s.businessMiles, 11.0)
        XCTAssertEqual(s.personalMiles, 5.0)
        XCTAssertEqual(s.unclassifiedMiles, 1.0)
        XCTAssertEqual(s.reviewedBusinessTrips, 2)
        XCTAssertEqual(s.businessTripsMissingPurpose, 1)
        XCTAssertEqual(s.estimatedDeductionUSD, 7.70) // 11 mi * $0.70
        XCTAssertEqual(s.byVehicle.first { $0.vehicle == "Truck" }?.businessMiles, 11.0)
        XCTAssertEqual(report.rows.first?.classification, "business")
    }

    func testReportFilters() {
        var o = MileageReportOptions()
        o.classifications = [.business]
        XCTAssertEqual(MileageReportService.report(for: makeTrips(), options: o).rows.count, 2)
        o = MileageReportOptions()
        o.reviewedOnly = true
        XCTAssertEqual(MileageReportService.report(for: makeTrips(), options: o).rows.count, 3)
        o = MileageReportOptions()
        XCTAssertEqual(MileageReportService.report(for: makeTrips(), options: o).rows.count, 5)
        o.includeExcludedTrips = true
        XCTAssertEqual(MileageReportService.report(for: makeTrips(), options: o).rows.count, 6)
    }

    func testCSVSchemaIsStableEscapedAndHasDisclaimer() {
        let csv = MileageReportService.csv(for: makeTrips(), options: .taxYear(2025, calendar: utcCalendar))
        let lines = csv.split(separator: "\n").map(String.init)
        XCTAssertEqual(lines[0], "trip_id,date,start_time,end_time,origin_name,origin_address,destination_name,destination_address,classification,business_purpose,vehicle,distance_miles,rate_per_mile_usd,deduction_usd,review_status,source,notes,start_odometer_miles,end_odometer_miles")
        XCTAssertTrue(csv.contains("\"Client, \"\"Acme\"\"\""))
        XCTAssertTrue(csv.contains(",10.00,0.700,7.00,reviewed,manualSession,"))
        XCTAssertTrue(lines.contains { $0.hasPrefix("# Disclaimer:") && $0.contains("not tax, legal, or accounting advice") })
        XCTAssertFalse(csv.localizedCaseInsensitiveContains("IRS compliant"))
    }

    func testCSVNeutralisesSpreadsheetFormulas() {
        let t = Trip(startedAt: t0, timezoneIdentifier: "UTC")
        t.notes = "=HYPERLINK(\"x\")"
        let csv = MileageReportService.csv(for: [t], options: MileageReportOptions())
        XCTAssertTrue(csv.contains("'=HYPERLINK"))
    }

    func testCSVNeutralisesLeadingTabAndCarriageReturn() {
        let tab = Trip(startedAt: t0, timezoneIdentifier: "UTC")
        tab.notes = "\t=1+1"
        let cr = Trip(startedAt: t0.addingTimeInterval(1), timezoneIdentifier: "UTC")
        cr.notes = "\r=1+1"
        let csv = MileageReportService.csv(for: [tab, cr], options: MileageReportOptions())
        XCTAssertTrue(csv.contains("'\t=1+1"))
        XCTAssertTrue(csv.contains("\"'\r=1+1\""))
    }

    func testJSONContainsDisclaimerAndSummary() throws {
        var o = MileageReportOptions.taxYear(2025, calendar: utcCalendar)
        o.format = .json
        let data = try MileageReportService.export(trips: makeTrips(), options: o)
        let obj = try XCTUnwrap(JSONSerialization.jsonObject(with: data) as? [String: Any])
        XCTAssertEqual(obj["disclaimer"] as? String, MileageReportService.disclaimer)
        XCTAssertEqual((obj["trips"] as? [Any])?.count, 4)
        XCTAssertEqual((obj["summary"] as? [String: Any])?["business_miles"] as? Double, 11.0)
    }

    func testBadDistancesAreClampedAndJSONStillEncodes() throws {
        let trip = Trip(startedAt: t0, timezoneIdentifier: "UTC", distanceMeters: .nan)
        XCTAssertEqual(trip.effectiveDistanceMeters, 0)
        trip.manualDistanceMeters = -500
        XCTAssertEqual(trip.effectiveDistanceMeters, 0)
        trip.manualDistanceMeters = .infinity
        XCTAssertEqual(trip.effectiveDistanceMeters, 0)
        var o = MileageReportOptions()
        o.format = .json
        XCTAssertNoThrow(try MileageReportService.export(trips: [trip], options: o))
    }

    func testBusinessTripWithoutAnyRateHasNoDeduction() {
        // 2010 predates the built-in table and no custom rate is set.
        let old = Trip(startedAt: Date(timeIntervalSince1970: 1_275_000_000), timezoneIdentifier: "UTC", distanceMeters: 16_093.44)
        old.classify(as: .business)
        old.businessPurpose = "Site visit"
        let report = MileageReportService.report(for: [old], options: MileageReportOptions())
        XCTAssertEqual(report.summary.businessMiles, 10.0)
        XCTAssertEqual(report.summary.estimatedDeductionUSD, 0)
        XCTAssertNil(report.rows.first?.deductionUSD)
        XCTAssertTrue(MileageReportService.csv(for: report).contains(",10.00,,,reviewed,"))
        var custom = MileageReportOptions()
        custom.customRatePerMileUSD = 0.5
        XCTAssertEqual(MileageReportService.report(for: [old], options: custom).summary.estimatedDeductionUSD, 5.0)
    }

    func testTaxYearBoundariesAreStartInclusiveEndExclusive() {
        let opts = MileageReportOptions.taxYear(2025, calendar: utcCalendar)
        let start = try! XCTUnwrap(opts.startDate), end = try! XCTUnwrap(opts.endDate)
        let first = Trip(startedAt: start, timezoneIdentifier: "UTC")
        let justBefore = Trip(startedAt: start.addingTimeInterval(-1), timezoneIdentifier: "UTC")
        let atEnd = Trip(startedAt: end, timezoneIdentifier: "UTC")
        let rows = MileageReportService.report(for: [first, justBefore, atEnd], options: opts).rows
        XCTAssertEqual(rows.map(\.tripID), [first.id.uuidString])
    }

    func testEmptyReportStillHasHeaderDisclaimerAndValidJSON() throws {
        let csv = MileageReportService.csv(for: [], options: MileageReportOptions())
        XCTAssertTrue(csv.hasPrefix("trip_id,"))
        XCTAssertTrue(csv.contains("# Disclaimer:"))
        var o = MileageReportOptions()
        o.format = .json
        let obj = try XCTUnwrap(JSONSerialization.jsonObject(with: MileageReportService.export(trips: [], options: o)) as? [String: Any])
        XCTAssertEqual((obj["trips"] as? [Any])?.count, 0)
    }

    private var utcCalendar: Calendar {
        var c = Calendar(identifier: .gregorian)
        c.timeZone = TimeZone(identifier: "UTC")!
        return c
    }
}
