import Foundation
import Security

/// The myself.md upload credential (`mup_…`), kept only in this device's Keychain. Never in backups, logs or analytics.
struct MyselfCredentialStore: Sendable {
    let service: String
    static let standard = MyselfCredentialStore(service: "md.myself.whereday")
    private let account = "upload-credential"

    func read() -> String? {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne,
        ]
        var result: AnyObject?
        guard SecItemCopyMatching(query as CFDictionary, &result) == errSecSuccess,
              let data = result as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }

    /// Background runs upload after the first unlock, so the item is `AfterFirstUnlockThisDeviceOnly`.
    @discardableResult
    func write(_ credential: String) -> Bool {
        delete()
        guard let data = credential.data(using: .utf8) else { return false }
        let item: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
            kSecAttrAccessible as String: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
            kSecValueData as String: data,
        ]
        return SecItemAdd(item as CFDictionary, nil) == errSecSuccess
    }

    func delete() {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
        ]
        SecItemDelete(query as CFDictionary)
    }

    /// Only well-formed credentials are accepted from the server: `mup_` and 43 base64url characters.
    static func isWellFormed(_ credential: String) -> Bool {
        credential.range(of: #"^mup_[A-Za-z0-9_-]{43}$"#, options: .regularExpression) != nil
    }
}

/// Connection status from `GET /v1/connection` (health-free).
struct MyselfConnectionStatus: Decodable, Equatable, Sendable {
    struct Connection: Decodable, Equatable, Sendable {
        let id: String
        let deviceName: String?
        let profileName: String?
        let lastUploadAt: Date?
        enum CodingKeys: String, CodingKey {
            case id
            case deviceName = "device_name"
            case profileName = "profile_name"
            case lastUploadAt = "last_upload_at"
        }
    }
    struct Account: Decodable, Equatable, Sendable {
        let displayName: String?
        let email: String?
        enum CodingKeys: String, CodingKey {
            case email
            case displayName = "display_name"
        }
    }
    struct Plan: Decodable, Equatable, Sendable {
        let tier: String
        let sourceApp: String?
        let active: Bool
        enum CodingKeys: String, CodingKey {
            case tier, active
            case sourceApp = "source_app"
        }
    }
    struct Storage: Decodable, Equatable, Sendable {
        let usedBytes: Int64
        let quotaBytes: Int64
        let availableBytes: Int64
        enum CodingKeys: String, CodingKey {
            case usedBytes = "used_bytes"
            case quotaBytes = "quota_bytes"
            case availableBytes = "available_bytes"
        }
    }
    struct Backfill: Decodable, Equatable, Sendable {
        let earliestDate: String?
        enum CodingKeys: String, CodingKey { case earliestDate = "earliest_date" }
    }

    let connection: Connection?
    let account: Account?
    let plan: Plan?
    let storage: Storage?
    let backfill: Backfill?
    let openURL: URL?

    enum CodingKeys: String, CodingKey {
        case connection, account, plan, storage, backfill
        case openURL = "open_url"
    }
}

/// What `POST /v1/connections` needs besides the access token.
struct MyselfConnectRequest: Encodable, Sendable {
    struct Device: Encodable, Sendable { let id: String; let name: String; let platform: String }
    struct Profile: Encodable, Sendable { let id: String; let name: String; let schedule: String }
    enum Purchase: Encodable, Sendable {
        case appStore(signedTransaction: String)
        /// Staging only (myself.md docs/cloud/staging.md); production refuses it.
        case stagingTest
        /// Staging tests only: a weekly test subscription ending at `expiresAt` (epoch milliseconds), to end the Whereday
        /// plan on staging. Staging refuses one that has already ended.
        case stagingSubscription(reference: String, expiresAt: Int64)

        func encode(to encoder: Encoder) throws {
            var container = encoder.container(keyedBy: CodingKeys.self)
            switch self {
            case .appStore(let jws):
                try container.encode("app_store", forKey: .store)
                try container.encode(jws, forKey: .signedTransaction)
            case .stagingTest:
                try container.encode("test", forKey: .store)
                try container.encode("com.bontecou.isome.lifetime.individual", forKey: .productID)
                try container.encode("whereday-ios-debug", forKey: .reference)
                try container.encodeNil(forKey: .expiresAt)
            case .stagingSubscription(let reference, let expiresAt):
                try container.encode("test", forKey: .store)
                try container.encode("com.bontecou.isome.individual.weekly", forKey: .productID)
                try container.encode(reference, forKey: .reference)
                try container.encode(expiresAt, forKey: .expiresAt)
            }
        }
        enum CodingKeys: String, CodingKey {
            case store, reference
            case signedTransaction = "signed_transaction"
            case productID = "product_id"
            case expiresAt = "expires_at"
        }
    }

    let app = "whereday"
    let device: Device
    let profile: Profile
    let purchase: Purchase
}

enum MyselfConnectError: Error, Equatable, Sendable {
    /// `402`: no current Whereday purchase, or it belongs to another myself.md account.
    case purchaseRequired
    /// The 10-minute access token expired before connecting; sign in again.
    case signInExpired
    /// A child whose guardian hasn't approved myself.md (403 `consent_required`).
    case consentRequired
    case rejected(status: Int)
    case malformedResponse
}

/// Calls the myself.md app API (myself.md `docs/cloud/app-api.md`). Holds no state; the credential is passed in.
struct MyselfClient: Sendable {
    static let production = URL(string: "https://myself.md")!

    /// The server this build talks to. Debug builds can point at a synthetic-data staging server with the launch
    /// argument `-myselfmd.server https://…` (or `http://localhost:…`); release builds always use production.
    /// A Debug build pointed at a staging server: no Apple/Google sign-in there, and purchases are test purchases.
    static var isStaging: Bool { server != production }

    /// Debug staging tests only: launch argument `-myselfmd.planEnded YES` ends the Whereday test plan on staging, so
    /// sending fails with "your Whereday plan isn't active" (see `MyselfConnection.syncStagingPurchase`).
    static var stagingPlanEnded: Bool {
        #if DEBUG
        return isStaging && UserDefaults.standard.bool(forKey: "myselfmd.planEnded")
        #else
        return false
        #endif
    }

    static var server: URL {
        #if DEBUG
        if let raw = UserDefaults.standard.string(forKey: "myselfmd.server"), let url = URL(string: raw),
           url.scheme == "https" || (url.scheme == "http" && url.host == "localhost") {
            return url
        }
        #endif
        return production
    }

    let base: URL
    let session: URLSession

    init(base: URL = MyselfClient.server, session: URLSession = .shared) {
        self.base = base
        self.session = session
    }

    func connect(accessToken: String, request body: MyselfConnectRequest) async throws -> (credential: String, status: MyselfConnectionStatus?) {
        var request = URLRequest(url: base.appendingPathComponent("v1/connections"))
        request.httpMethod = "POST"
        request.setValue("Bearer \(accessToken)", forHTTPHeaderField: "Authorization")
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.httpBody = try JSONEncoder().encode(body)
        let (data, response) = try await session.data(for: request)
        let status = (response as? HTTPURLResponse)?.statusCode ?? 0
        switch status {
        case 200, 201:
            guard let json = try JSONSerialization.jsonObject(with: data) as? [String: Any],
                  let credential = json["upload_credential"] as? String,
                  MyselfCredentialStore.isWellFormed(credential) else { throw MyselfConnectError.malformedResponse }
            let statusBody = (json["status"]).flatMap { try? JSONSerialization.data(withJSONObject: $0) }
            return (credential, statusBody.flatMap { try? Self.decoder.decode(MyselfConnectionStatus.self, from: $0) })
        case 401: throw MyselfConnectError.signInExpired
        case 402: throw MyselfConnectError.purchaseRequired
        case 403 where (try? JSONSerialization.jsonObject(with: data) as? [String: Any])?["error"] as? String == "consent_required":
            throw MyselfConnectError.consentRequired
        default: throw MyselfConnectError.rejected(status: status)
        }
    }

    func status(credential: String) async throws -> MyselfConnectionStatus {
        let (data, response) = try await session.data(for: authorized("v1/connection", method: "GET", credential: credential))
        let http = response as? HTTPURLResponse
        guard http?.statusCode == 200 else {
            throw MyselfIngestResponse.transportError(status: http?.statusCode ?? 0, headers: http?.allHeaderFields ?? [:], body: data)
        }
        return try Self.decoder.decode(MyselfConnectionStatus.self, from: data)
    }

    /// The body of `PUT /v1/connection/purchase`: `{"purchase": …}`, the same object as in connect (app-api.md §5).
    static func refreshBody(_ purchase: MyselfConnectRequest.Purchase) throws -> Data {
        let encoder = JSONEncoder()
        encoder.outputFormatting = .sortedKeys
        return try encoder.encode(["purchase": purchase])
    }

    /// Sends the current purchase proof again after a renewal, restore or upgrade (app API §5).
    func refreshPurchase(credential: String, purchase: MyselfConnectRequest.Purchase) async throws {
        var request = authorized("v1/connection/purchase", method: "PUT", credential: credential)
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.httpBody = try Self.refreshBody(purchase)
        let (data, response) = try await session.data(for: request)
        let http = response as? HTTPURLResponse
        guard let code = http?.statusCode, (200..<300).contains(code) else {
            throw MyselfIngestResponse.transportError(status: http?.statusCode ?? 0, headers: http?.allHeaderFields ?? [:], body: data)
        }
    }

    /// Revokes this device's credential. Data already on myself.md stays.
    func disconnect(credential: String) async throws {
        let (data, response) = try await session.data(for: authorized("v1/connection", method: "DELETE", credential: credential))
        let http = response as? HTTPURLResponse
        // 401 means it's already gone, which is what disconnecting wants.
        guard let code = http?.statusCode, code == 204 || code == 200 || code == 401 else {
            throw MyselfIngestResponse.transportError(status: http?.statusCode ?? 0, headers: http?.allHeaderFields ?? [:], body: data)
        }
    }

    /// Which artifacts the connection already stores, in order. At most 400 per call.
    func known(credential: String, artifacts: [MyselfArtifact]) async throws -> [Bool] {
        guard !artifacts.isEmpty else { return [] }
        precondition(artifacts.count <= 400)
        var request = authorized("v1/ingest/known", method: "POST", credential: credential)
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        let items = artifacts.map { ["artifact_kind": $0.kind.rawValue, "owner_date": $0.ownerDate, "sha256": $0.sha256] }
        request.httpBody = try JSONSerialization.data(withJSONObject: ["items": items])
        let (data, response) = try await session.data(for: request)
        let http = response as? HTTPURLResponse
        guard http?.statusCode == 200 else {
            throw MyselfIngestResponse.transportError(status: http?.statusCode ?? 0, headers: http?.allHeaderFields ?? [:], body: data)
        }
        guard let known = (try JSONSerialization.jsonObject(with: data) as? [String: Any])?["known"] as? [Bool],
              known.count == artifacts.count else { throw MyselfUploadError.unexpected(status: 200) }
        return known
    }

    func upload(credential: String, artifact: MyselfArtifact, completeness: MyselfCompleteness, purpose: MyselfUploadPurpose) async throws -> MyselfUploadOutcome {
        let request = try MyselfIngestRequest.urlRequest(base: base, credential: credential, artifact: artifact, completeness: completeness, purpose: purpose)
        let data: Data
        let response: URLResponse
        do {
            (data, response) = try await session.data(for: request)
        } catch {
            throw MyselfUploadError.transport(retryAfter: nil)
        }
        let http = response as? HTTPURLResponse
        return try MyselfIngestResponse.outcome(status: http?.statusCode ?? 0, headers: http?.allHeaderFields ?? [:], body: data)
    }

    private func authorized(_ path: String, method: String, credential: String) -> URLRequest {
        var request = URLRequest(url: base.appendingPathComponent(path))
        request.httpMethod = method
        request.setValue("Bearer \(credential)", forHTTPHeaderField: "Authorization")
        return request
    }

    static let decoder: JSONDecoder = {
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .custom { decoder in
            let value = try decoder.singleValueContainer().decode(String.self)
            let formatter = ISO8601DateFormatter()
            if let date = formatter.date(from: value) { return date }
            formatter.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
            if let date = formatter.date(from: value) { return date }
            throw DecodingError.dataCorrupted(.init(codingPath: decoder.codingPath, debugDescription: "Not an ISO 8601 time"))
        }
        return decoder
    }()
}
