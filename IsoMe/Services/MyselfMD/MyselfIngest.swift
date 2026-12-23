import Foundation

/// How a day's artifact is marked: past days are complete; today is a finalized partial that its complete upload replaces.
enum MyselfCompleteness: Equatable, Sendable {
    case complete
    case partialToday

    fileprivate func json(ownerDate: String) -> [String: Any] {
        switch self {
        case .complete: ["type": "complete"]
        case .partialToday: ["type": "partial", "finalized": true, "covered_owner_dates": [ownerDate]]
        }
    }
}

/// Why a request was sent, for the server's cost accounting (`Myselfmd-Upload`). It doesn't change processing.
enum MyselfUploadPurpose: String, Sendable {
    case scheduled, manual, backfill
}

/// `POST /v1/ingest` framing: one `\n`-terminated `myselfmd.app_data_ingest` v1 manifest line, then the artifact bytes.
enum MyselfIngestRequest {
    static let contentType = "application/x-healthmd-agent-data-ingest"
    static let maximumArtifactBytes = 64 * 1024 * 1024

    /// Exactly the v1 fields; an extra or zero `record_count` would be rejected as `manifest_incomplete`.
    static func manifest(for artifact: MyselfArtifact, completeness: MyselfCompleteness) -> [String: Any] {
        var manifest: [String: Any] = [
            "schema": "myselfmd.app_data_ingest",
            "schema_version": 1,
            "artifact_kind": artifact.kind.rawValue,
            "platform": "apple",
            "artifact_schema": artifact.kind.artifactSchema,
            "artifact_schema_version": MyselfArtifactBuilder.schemaVersion,
            "owner_date": artifact.ownerDate,
            "physical_format": "json",
            "media_type": "application/json",
            "byte_count": artifact.bytes.count,
            "sha256": artifact.sha256,
            "completeness": completeness.json(ownerDate: artifact.ownerDate),
        ]
        if artifact.recordCount >= 1 { manifest["record_count"] = artifact.recordCount }
        return manifest
    }

    static func body(for artifact: MyselfArtifact, completeness: MyselfCompleteness) throws -> Data {
        guard !artifact.bytes.isEmpty, artifact.bytes.count <= maximumArtifactBytes else { throw MyselfUploadError.tooLarge }
        var line = try JSONSerialization.data(withJSONObject: manifest(for: artifact, completeness: completeness), options: [.sortedKeys, .withoutEscapingSlashes])
        line.append(0x0A)
        line.append(artifact.bytes)
        return line
    }

    static func urlRequest(base: URL, credential: String, artifact: MyselfArtifact, completeness: MyselfCompleteness, purpose: MyselfUploadPurpose) throws -> URLRequest {
        var request = URLRequest(url: base.appendingPathComponent("v1/ingest"))
        request.httpMethod = "POST"
        request.setValue("Bearer \(credential)", forHTTPHeaderField: "Authorization")
        request.setValue(contentType, forHTTPHeaderField: "Content-Type")
        request.setValue(purpose.rawValue, forHTTPHeaderField: "Myselfmd-Upload")
        request.httpBody = try body(for: artifact, completeness: completeness)
        return request
    }
}

/// What a single upload came to. A repeat of bytes the server already has gets the same receipt, so "already there"
/// counts come from the app's own sent-hash store and `/v1/ingest/known`, not from the receipt.
enum MyselfUploadOutcome: Equatable, Sendable {
    case accepted
    /// Rejected receipt (`truncated`, `transient`, `checksum_invalid`, `manifest_incomplete`).
    case rejected(code: String)
}

/// Failures that stop a run. Each maps to a RECENT RUNS line and a fix (docs/cloud/myself-destination.md).
enum MyselfUploadError: Error, Equatable, Sendable {
    case signedOut
    case disconnected
    case wrongApp
    case storageFull(fixURL: URL?)
    /// The person's myself.md plan ended (`quota_exceeded` / `plan_inactive`).
    case planInactive(fixURL: URL?)
    /// Whereday's own paid plan ended on the server's records (`app_plan_inactive`): refresh the purchase proof.
    case appPlanInactive
    /// A child whose guardian hasn't approved myself.md yet (`consent_required`); `fix_url` is the family page.
    case consentRequired(fixURL: URL?)
    /// A day older than the myself.md plan keeps (`history_limit`); `fix_url` is the apps page.
    case historyLimit(fixURL: URL?)
    /// Network trouble, `429` or a server error: retried with backoff, then left for the next run.
    case transport(retryAfter: TimeInterval?)
    case tooLarge
    case unexpected(status: Int)

    /// 401/403 are never retried automatically; the person has to act.
    var needsPerson: Bool {
        switch self {
        case .signedOut, .disconnected, .wrongApp, .storageFull, .planInactive, .appPlanInactive, .consentRequired, .historyLimit: true
        case .transport, .tooLarge, .unexpected: false
        }
    }
}

enum MyselfIngestResponse {
    /// Reads a `/v1/ingest` response. Receipts are HTTP 200 `healthmd.agent_ingest_response` v1 bodies.
    static func outcome(status: Int, headers: [AnyHashable: Any], body: Data) throws -> MyselfUploadOutcome {
        if status == 200 {
            guard let json = try? JSONSerialization.jsonObject(with: body) as? [String: Any],
                  json["schema"] as? String == "healthmd.agent_ingest_response" else {
                throw MyselfUploadError.unexpected(status: status)
            }
            switch json["outcome"] as? String {
            case "accepted":
                return .accepted
            case "rejected":
                let code = (json["rejection"] as? [String: Any])?["code"] as? String ?? "unknown"
                return .rejected(code: code)
            default:
                throw MyselfUploadError.unexpected(status: status)
            }
        }
        throw transportError(status: status, headers: headers, body: body)
    }

    /// Maps 401/403/429/5xx bodies (`myselfmd.transport_error`) to run failures. Apps key off `error`; `reason` refines it.
    static func transportError(status: Int, headers: [AnyHashable: Any], body: Data) -> MyselfUploadError {
        let json = (try? JSONSerialization.jsonObject(with: body)) as? [String: Any]
        let error = json?["error"] as? String
        let reason = json?["reason"] as? String
        let fixURL = (json?["fix_url"] as? String).flatMap(URL.init(string:)).flatMap { $0.scheme == "https" ? $0 : nil }
        switch (status, error) {
        case (401, _), (_, "unauthorized"):
            switch reason {
            case "disconnected": return .disconnected
            case "wrong_app": return .wrongApp
            default: return .signedOut
            }
        case (_, "consent_required"):
            return .consentRequired(fixURL: fixURL)
        case (_, "history_limit"):
            return .historyLimit(fixURL: fixURL)
        case (403, _), (_, "quota_exceeded"):
            switch reason {
            case "plan_inactive": return .planInactive(fixURL: fixURL)
            case "app_plan_inactive": return .appPlanInactive
            default: return .storageFull(fixURL: fixURL)
            }
        case (413, _):
            return .tooLarge
        case (429, _), (500..., _), (408, _):
            return .transport(retryAfter: retryAfter(headers))
        default:
            return .unexpected(status: status)
        }
    }

    private static func retryAfter(_ headers: [AnyHashable: Any]) -> TimeInterval? {
        let value = headers.first { ($0.key as? String)?.caseInsensitiveCompare("Retry-After") == .orderedSame }?.value as? String
        return value.flatMap(TimeInterval.init)
    }
}
