import Foundation

// Synthetic transport models only. Renderers and Visit duration calculation are extracted verbatim.
struct RawValue {let rawValue: String}
struct Visit {
    let id = UUID(uuidString: "8E0C7C1D-3E1B-4C33-9A41-6D3C1B2A0001")!
    let latitude: Double, longitude: Double
    let arrivedAt: Date, departedAt: Date?
    let exportLocationName: String?, address: String?, notes: String?
    let source: RawValue, confirmationStatus: RawValue
    let confirmedAt: Date?, updatedAt: Date?
    let originalLatitude: Double?, originalLongitude: Double?, originalLocationName: String?, originalAddress: String?
    let detectedLatitude: Double?, detectedLongitude: Double?, detectedLocationName: String?, detectedAddress: String?
    let placeSource: RawValue?, placeDistanceMeters: Double?
    // ACTUAL_VISIT_DURATION
}
struct LocationPoint {
    let latitude: Double, longitude: Double
    let timestamp: Date
    let horizontalAccuracy: Double, altitude: Double?, speed: Double?
    let isOutlier: Bool
}
struct ExportOptions {
    var includeVisitCoordinates = true, includeVisitDuration = true, includeVisitLocationName = true
    var includeVisitAddress = true, includeVisitNotes = true
    var includePointAltitude = true, includePointSpeed = true, includePointAccuracy = true, includePointOutlierFlag = true
}
let iso = ISO8601DateFormatter()
iso.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
func date(_ value: Any?) -> Date? { (value as? String).flatMap { iso.date(from: $0) } }
func number(_ row: [String: Any], _ key: String) -> Double? { (row[key] as? NSNumber)?.doubleValue }
let data = try Data(contentsOf: URL(fileURLWithPath: CommandLine.arguments[1]))
let cases = try JSONSerialization.jsonObject(with: data) as! [[String: Any]]
NSTimeZone.default = TimeZone(identifier:cases.first?["zone"] as? String ?? "America/Puerto_Rico")!
let output = try cases.map { input -> [String: Any] in
    var result = input
    let flags = input["options"] as! [String: Bool]
    var options = ExportOptions()
    options.includeVisitCoordinates = flags["visitCoordinates"]!
    options.includeVisitDuration = flags["visitDuration"]!
    options.includeVisitLocationName = flags["visitName"]!
    options.includeVisitAddress = flags["visitAddress"]!
    options.includeVisitNotes = flags["visitNotes"]!
    options.includePointAltitude = flags["pointAltitude"]!
    options.includePointSpeed = flags["pointSpeed"]!
    options.includePointAccuracy = flags["pointAccuracy"]!
    options.includePointOutlierFlag = flags["pointOutlier"]!
    let visits = (input["visits"] as! [[String: Any]]).map { row in
        Visit(latitude: number(row, "latitude")!, longitude: number(row, "longitude")!,
              arrivedAt: date(row["arrivedAt"])!, departedAt: date(row["departedAt"]),
              exportLocationName: row["name"] as? String, address: row["address"] as? String, notes: row["notes"] as? String,
              source: RawValue(rawValue: row["source"] as? String ?? "automatic"), confirmationStatus: RawValue(rawValue: row["confirmation"] as? String ?? "unconfirmed"),
              confirmedAt: date(row["confirmedAt"]), updatedAt: date(row["updatedAt"]),
              originalLatitude: number(row,"originalLatitude"), originalLongitude: number(row,"originalLongitude"), originalLocationName: row["originalName"] as? String, originalAddress: row["originalAddress"] as? String,
              detectedLatitude: number(row,"detectedLatitude"), detectedLongitude: number(row,"detectedLongitude"), detectedLocationName: row["detectedName"] as? String, detectedAddress: row["detectedAddress"] as? String,
              placeSource: (row["placeSource"] as? String).map {RawValue(rawValue:$0)}, placeDistanceMeters: number(row,"placeDistanceMeters"))
    }
    let points = (input["points"] as! [[String: Any]]).map { row in
        LocationPoint(latitude: number(row, "latitude")!, longitude: number(row, "longitude")!,
                      timestamp: date(row["time"])!, horizontalAccuracy: number(row, "accuracy")!,
                      altitude: number(row, "altitude"), speed: number(row, "speed"), isOutlier: row["outlier"] as! Bool)
    }
    result["locale"] = Locale.current.identifier
    result["zone"] = NSTimeZone.default.identifier
    let rendered: Data
    switch (input["kind"] as! String, input["format"] as! String) {
    case ("visits","json"): rendered = try ExportService.exportToJSON(visits:visits,options:options)
    case ("points","json"): rendered = try ExportService.exportLocationPointsToJSON(points:points,options:options)
    case (_,"json"): rendered = try ExportService.exportCombinedToJSON(visits:visits,points:points,options:options)
    case ("visits","csv"): rendered = ExportService.exportToCSV(visits:visits,options:options)
    case ("points","csv"): rendered = ExportService.exportLocationPointsToCSV(points:points,options:options)
    case (_,"csv"): rendered = ExportService.exportCombinedToCSV(visits:visits,points:points,options:options)
    case ("visits","markdown"): rendered = ExportService.exportToMarkdown(visits:visits,options:options)
    case ("points","markdown"): rendered = ExportService.exportLocationPointsToMarkdown(points:points,options:options)
    default: rendered = ExportService.exportCombinedToMarkdown(visits:visits,points:points,options:options)
    }
    result["text"] = String(data: rendered, encoding: .utf8)!
    return result
}
FileHandle.standardOutput.write(try JSONSerialization.data(withJSONObject: output, options: [.sortedKeys]))
