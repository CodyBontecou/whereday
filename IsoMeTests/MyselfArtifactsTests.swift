import XCTest
@testable import IsoMe

/// Synthetic data only. Checks the myself.md records format (docs/cloud/myself-destination.md) and ingest framing.
final class MyselfArtifactsTests: XCTestCase {
    private let berlin = TimeZone(identifier: "Europe/Berlin")!

    private func date(_ iso: String) -> Date { ISO8601DateFormatter().date(from: iso)! }
    private func json(_ data: Data) -> [String: Any] { try! JSONSerialization.jsonObject(with: data) as! [String: Any] }

    private func cafe() -> SavedPlace {
        SavedPlace(id: UUID(uuidString: "5B0C8A0E-2F4E-4C55-9A61-3D1B0F6E8A10")!, name: " Corner Café ", latitude: 52.5003, longitude: 13.4211, radiusMeters: 150, kind: .cafe)
    }

    private func visit(_ id: String, arrived: String, departed: String?, lat: Double = 52.50031, lon: Double = 13.42108) -> Visit {
        let visit = Visit(latitude: lat, longitude: lon, arrivedAt: date(arrived), departedAt: departed.map(date), locationName: "Corner Café")
        visit.id = UUID(uuidString: id)!
        return visit
    }

    func testVisitsArtifactHasTheAgreedEnvelopeAndPlaceLinks() throws {
        let inside = visit("9F2D6A40-7C1E-4F0B-8E2A-6B5C4D3E2F10", arrived: "2026-12-20T08:15:00Z", departed: "2026-12-20T09:02:00Z")
        let elsewhere = visit("1A2B3C4D-0000-4000-8000-000000000001", arrived: "2026-12-20T12:00:00Z", departed: nil, lat: 48.1, lon: 11.5)
        let artifacts = try MyselfArtifactBuilder.artifacts(visits: [elsewhere, inside], points: [], places: [cafe()], timeZone: berlin)
        XCTAssertEqual(artifacts.map(\.kind), [.visits])
        let artifact = try XCTUnwrap(artifacts.first)
        XCTAssertEqual(artifact.ownerDate, "2026-12-20")
        XCTAssertEqual(artifact.recordCount, 2)

        let file = json(artifact.bytes)
        XCTAssertEqual(file["schema"] as? String, "whereday.visits")
        XCTAssertEqual(file["schema_version"] as? Int, 1)
        XCTAssertEqual(file["date"] as? String, "2026-12-20")
        XCTAssertEqual(file["timezone"] as? String, "Europe/Berlin")
        XCTAssertNil(file["exportDate"], "an export timestamp would change the bytes of an unchanged day")

        let places = try XCTUnwrap(file["places"] as? [[String: Any]])
        XCTAssertEqual(places.count, 1)
        XCTAssertEqual(places[0]["id"] as? String, "5b0c8a0e-2f4e-4c55-9a61-3d1b0f6e8a10")
        XCTAssertEqual(places[0]["name"] as? String, "Corner Café")
        XCTAssertEqual(places[0]["kind"] as? String, "cafe")
        XCTAssertEqual(places[0]["radius_meters"] as? Double, 150)

        let visits = try XCTUnwrap(file["visits"] as? [[String: Any]])
        XCTAssertEqual(visits.map { $0["id"] as? String }, ["9f2d6a40-7c1e-4f0b-8e2a-6b5c4d3e2f10", "1a2b3c4d-0000-4000-8000-000000000001"], "oldest arrival first")
        XCTAssertEqual(visits[0]["place_id"] as? String, "5b0c8a0e-2f4e-4c55-9a61-3d1b0f6e8a10")
        XCTAssertEqual(visits[0]["arrivedAt"] as? String, "2026-12-20T08:15:00.000Z")
        XCTAssertEqual(visits[0]["durationMinutes"] as? Double, 47)
        XCTAssertEqual(visits[0]["source"] as? String, "automatic")
        XCTAssertNil(visits[1]["place_id"])
        XCTAssertNil(visits[1]["departedAt"], "ongoing visits omit departure instead of writing null")
        XCTAssertFalse(String(decoding: artifact.bytes, as: UTF8.self).contains("null"))
    }

    func testSameRecordsGiveTheSameBytes() throws {
        let make = { try MyselfArtifactBuilder.artifacts(visits: [self.visit("9F2D6A40-7C1E-4F0B-8E2A-6B5C4D3E2F10", arrived: "2026-12-20T08:15:00Z", departed: "2026-12-20T09:02:00Z")],
                                                         points: [], places: [self.cafe()], timeZone: self.berlin) }
        let first = try make(), second = try make()
        XCTAssertEqual(first, second)
        XCTAssertEqual(first[0].sha256.count, 64)
    }

    func testDaysFollowTheLocalTimeZoneAndVisitsStayOnTheirStartDay() throws {
        // 23:30 UTC on Dec 19 is 00:30 on Dec 20 in Berlin.
        let lateVisit = visit("9F2D6A40-7C1E-4F0B-8E2A-6B5C4D3E2F10", arrived: "2026-12-19T23:30:00Z", departed: "2026-12-20T02:00:00Z")
        let points = [
            LocationPoint(latitude: 52.5, longitude: 13.4, timestamp: date("2026-12-19T22:59:00Z"), horizontalAccuracy: 5),
            LocationPoint(latitude: 52.5, longitude: 13.4, timestamp: date("2026-12-19T23:01:00Z"), horizontalAccuracy: 5),
        ]
        let artifacts = try MyselfArtifactBuilder.artifacts(visits: [lateVisit], points: points, places: [], timeZone: berlin)
        XCTAssertEqual(artifacts.map { "\($0.ownerDate) \($0.kind.rawValue)" },
                       ["2026-12-19 whereday_points_daily", "2026-12-20 whereday_visits_daily", "2026-12-20 whereday_points_daily"])
        let onlyLast = try MyselfArtifactBuilder.artifacts(visits: [lateVisit], points: points, places: [], days: ["2026-12-19"], timeZone: berlin)
        XCTAssertEqual(onlyLast.map(\.ownerDate), ["2026-12-19"])
    }

    func testPointsArtifactKeepsTheExportFields() throws {
        let point = LocationPoint(latitude: 52.5, longitude: 13.4, timestamp: date("2026-12-20T10:00:00Z"), altitude: 34, speed: 1.5, horizontalAccuracy: 6)
        let artifact = try MyselfArtifactBuilder.pointsArtifact(day: "2026-12-20", points: [point], timeZone: berlin)
        let file = json(artifact.bytes)
        XCTAssertEqual(file["schema"] as? String, "whereday.points")
        XCTAssertEqual(file["totalPoints"] as? Int, 1)
        let first = try XCTUnwrap((file["points"] as? [[String: Any]])?.first)
        XCTAssertEqual(first["timestamp"] as? String, "2026-12-20T10:00:00.000Z")
        XCTAssertEqual(first["altitude"] as? Double, 34)
        XCTAssertEqual(first["horizontalAccuracy"] as? Double, 6)
        XCTAssertEqual(first["isOutlier"] as? Bool, false)
    }

    func testIngestBodyIsOneManifestLineThenTheExactBytes() throws {
        let artifact = MyselfArtifact(kind: .points, ownerDate: "2026-12-22", bytes: Data("{\"a\":1}".utf8), recordCount: 1)
        let body = try MyselfIngestRequest.body(for: artifact, completeness: .partialToday)
        let newline = try XCTUnwrap(body.firstIndex(of: 0x0A))
        XCTAssertEqual(body[(newline + 1)...], artifact.bytes)
        let manifest = json(body[..<newline])
        XCTAssertEqual(manifest["schema"] as? String, "myselfmd.app_data_ingest")
        XCTAssertEqual(manifest["artifact_kind"] as? String, "whereday_points_daily")
        XCTAssertEqual(manifest["artifact_schema"] as? String, "whereday.points")
        XCTAssertEqual(manifest["platform"] as? String, "apple")
        XCTAssertEqual(manifest["byte_count"] as? Int, 7)
        XCTAssertEqual(manifest["sha256"] as? String, artifact.sha256)
        XCTAssertEqual(manifest["record_count"] as? Int, 1)
        let empty = MyselfIngestRequest.manifest(for: MyselfArtifact(kind: .points, ownerDate: "2026-12-22", bytes: Data("{}".utf8), recordCount: 0), completeness: .complete)
        XCTAssertNil(empty["record_count"], "record_count must be >= 1 or absent")
        let completeness = try XCTUnwrap(manifest["completeness"] as? [String: Any])
        XCTAssertEqual(completeness["type"] as? String, "partial")
        XCTAssertEqual(completeness["finalized"] as? Bool, true)
        XCTAssertEqual(completeness["covered_owner_dates"] as? [String], ["2026-12-22"])

        let request = try MyselfIngestRequest.urlRequest(base: URL(string: "https://myself.example")!, credential: "mup_x", artifact: artifact, completeness: .complete, purpose: .backfill)
        XCTAssertEqual(request.url?.absoluteString, "https://myself.example/v1/ingest")
        XCTAssertEqual(request.value(forHTTPHeaderField: "Content-Type"), "application/x-healthmd-agent-data-ingest")
        XCTAssertEqual(request.value(forHTTPHeaderField: "Myselfmd-Upload"), "backfill")
        XCTAssertEqual(request.value(forHTTPHeaderField: "Authorization"), "Bearer mup_x")
    }

    func testReceiptsAndTransportErrorsMapToRunResults() throws {
        let accepted = Data(#"{"schema":"healthmd.agent_ingest_response","schema_version":1,"outcome":"accepted","stored":{"revision_id":"d"}}"#.utf8)
        XCTAssertEqual(try MyselfIngestResponse.outcome(status: 200, headers: [:], body: accepted), .accepted)
        let rejected = Data(#"{"schema":"healthmd.agent_ingest_response","schema_version":1,"outcome":"rejected","rejection":{"code":"checksum_invalid"}}"#.utf8)
        XCTAssertEqual(try MyselfIngestResponse.outcome(status: 200, headers: [:], body: rejected), .rejected(code: "checksum_invalid"))

        func error(_ status: Int, _ body: String, headers: [AnyHashable: Any] = [:]) -> MyselfUploadError {
            MyselfIngestResponse.transportError(status: status, headers: headers, body: Data(body.utf8))
        }
        XCTAssertEqual(error(401, #"{"error":"unauthorized","reason":"signed_out"}"#), .signedOut)
        XCTAssertEqual(error(401, #"{"error":"unauthorized","reason":"disconnected"}"#), .disconnected)
        XCTAssertEqual(error(401, #"{"error":"unauthorized","reason":"wrong_app"}"#), .wrongApp)
        XCTAssertEqual(error(401, ""), .signedOut)
        XCTAssertEqual(error(403, #"{"error":"quota_exceeded","reason":"storage_full","fix_url":"https://myself.md/cloud/apps"}"#), .storageFull(fixURL: URL(string: "https://myself.md/cloud/apps")))
        XCTAssertEqual(error(403, #"{"error":"quota_exceeded","reason":"plan_inactive","fix_url":"javascript:alert(1)"}"#), .planInactive(fixURL: nil))
        XCTAssertEqual(error(429, "", headers: ["Retry-After": "30"]), .transport(retryAfter: 30))
        XCTAssertEqual(error(503, ""), .transport(retryAfter: nil))
        XCTAssertTrue(MyselfUploadError.signedOut.needsPerson)
        XCTAssertFalse(MyselfUploadError.transport(retryAfter: nil).needsPerson)
    }

    func testOnlyWellFormedCredentialsAreKept() {
        XCTAssertTrue(MyselfCredentialStore.isWellFormed("mup_" + String(repeating: "a", count: 43)))
        XCTAssertFalse(MyselfCredentialStore.isWellFormed("mup_" + String(repeating: "a", count: 42)))
        XCTAssertFalse(MyselfCredentialStore.isWellFormed("Bearer x"))
    }

    func testStatusDecodesTheDocumentedBody() throws {
        let body = Data(#"""
        {"connection":{"id":"c_1","app":"whereday","device_name":"iPhone","profile_name":"Whereday daily","last_upload_at":"2026-12-22T07:00:12Z","idle_expires_at":"2027-01-21T07:00:12Z"},
         "account":{"display_name":"Sam Rivera","email":"s•••@example.com"},"plan":{"tier":"included","source_app":"health_md","active":true},
         "app_purchase":{"verified":true,"expires_at":null},"storage":{"used_bytes":10,"quota_bytes":100,"available_bytes":90},
         "backfill":{"earliest_date":null},"sharing":null,"open_url":"https://myself.md/cloud/apps"}
        """#.utf8)
        let status = try MyselfClient.decoder.decode(MyselfConnectionStatus.self, from: body)
        XCTAssertEqual(status.account?.displayName, "Sam Rivera")
        XCTAssertEqual(status.plan?.sourceApp, "health_md")
        XCTAssertEqual(status.storage?.availableBytes, 90)
        XCTAssertNil(status.backfill?.earliestDate)
        XCTAssertNotNil(status.connection?.lastUploadAt)
    }
}
