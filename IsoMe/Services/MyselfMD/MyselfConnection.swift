import AuthenticationServices
import Foundation
import StoreKit
import SwiftData
import UIKit

/// The myself.md destination's state for the UI: connected or not, the account card, and RECENT RUNS.
@MainActor
final class MyselfConnection: ObservableObject {
    static let shared = MyselfConnection()

    enum Phase: Equatable {
        case disconnected
        case connecting
        case connected
    }

    enum ConnectFailure: Equatable {
        /// No current Whereday purchase on this Apple Account, or it's tied to another myself.md account.
        case purchaseRequired
        /// A child account whose parent or guardian hasn't approved myself.md yet.
        case consentRequired
        case signInFailed
        case network
    }

    @Published private(set) var phase: Phase
    @Published private(set) var status: MyselfConnectionStatus?
    @Published private(set) var runs: [MyselfRun]
    @Published private(set) var isSending = false
    /// "Also send history": the oldest day asked for, and whether older days are still going out.
    @Published private(set) var historyFrom: String?
    @Published private(set) var historyPending = false
    @Published var connectFailure: ConnectFailure?

    static let profileID = "myselfmd-daily"
    private static let deviceIDKey = "myselfmd.deviceID"

    private let credentials: MyselfCredentialStore
    private let stateStore: MyselfSendStateStore
    private let defaults: UserDefaults
    private let client: MyselfClient

    init(credentials: MyselfCredentialStore = .standard, stateStore: MyselfSendStateStore = .standard,
         defaults: UserDefaults = .standard, client: MyselfClient = MyselfClient()) {
        self.credentials = credentials
        self.stateStore = stateStore
        self.defaults = defaults
        self.client = client
        phase = credentials.read() == nil ? .disconnected : .connected
        let state = stateStore.load(defaults)
        runs = state.runs
        historyFrom = state.backfillFrom
        historyPending = state.backfillNext != nil
    }

    /// The daily export sends here instead of writing files when the Archive's destination is myself.md.
    var isScheduledDestination: Bool {
        isConnected && defaults.string(forKey: ObsidianVaultStore.destinationDefaultsKey) == ArchiveDestination.myself.rawValue
    }

    private func publish(_ state: MyselfSendState) {
        runs = state.runs
        historyFrom = state.backfillFrom
        historyPending = state.backfillNext != nil
    }

    var isConnected: Bool { phase == .connected }

    /// A random id made once per install; never a hardware id.
    var deviceID: String {
        if let id = defaults.string(forKey: Self.deviceIDKey) { return id }
        let id = UUID().uuidString.lowercased()
        defaults.set(id, forKey: Self.deviceIDKey)
        return id
    }

    /// The model name ("iPhone"), never the person's device name.
    static var deviceName: String { UIDevice.current.model }

    /// Signs in, proves the Whereday purchase and stores the upload credential. `historyFrom` turns on "Also send history".
    func connect(provider: MyselfOAuth.Provider?, schedule: String, historyFrom: String?) async {
        guard phase != .connecting else { return }
        connectFailure = nil
        guard let purchase = await Self.currentPurchase() else {
            connectFailure = .purchaseRequired
            return
        }
        guard let anchor = Self.presentationAnchor() else { connectFailure = .signInFailed; return }
        phase = .connecting
        do {
            let token = try await MyselfOAuth.signIn(provider: provider, anchor: anchor)
            let request = MyselfConnectRequest(
                device: .init(id: deviceID, name: Self.deviceName, platform: "apple"),
                profile: .init(id: Self.profileID, name: String(localized: "Whereday daily"), schedule: schedule),
                purchase: purchase
            )
            let result = try await client.connect(accessToken: token, request: request)
            guard credentials.write(result.credential) else { throw MyselfConnectError.malformedResponse }
            // A new connection may be another account: forget what was sent before, and let /v1/ingest/known answer.
            var state = MyselfSendState()
            if let historyFrom {
                state.backfillFrom = historyFrom
                state.backfillNext = MyselfSender.dayBefore(MyselfArtifactBuilder.dayString(Date(), calendar: MyselfArtifactBuilder.gregorian(.current)), timeZone: .current)
            }
            stateStore.save(state, defaults)
            publish(state)
            status = result.status
            phase = .connected
        } catch MyselfOAuth.Failure.canceled {
            phase = .disconnected
        } catch MyselfConnectError.purchaseRequired {
            phase = .disconnected
            connectFailure = .purchaseRequired
        } catch is MyselfOAuth.Failure {
            phase = .disconnected
            connectFailure = .signInFailed
        } catch MyselfConnectError.consentRequired {
            phase = .disconnected
            connectFailure = .consentRequired
        } catch MyselfConnectError.signInExpired {
            phase = .disconnected
            connectFailure = .signInFailed
        } catch {
            phase = .disconnected
            connectFailure = .network
        }
    }

    private static var stagingPurchaseSynced = false

    /// Staging tests only, once per launch: tells staging the test purchase as it is now. With `-myselfmd.planEnded YES`
    /// both of Whereday's own test purchases (iOS and Android, on the shared test account) become a weekly subscription
    /// lapsing 20 s later; otherwise the iOS lifetime purchase comes back.
    private func syncStagingPurchase(credential: String) async {
        guard MyselfClient.isStaging, !Self.stagingPurchaseSynced else { return }
        Self.stagingPurchaseSynced = true
        let purchases: [MyselfConnectRequest.Purchase]
        if MyselfClient.stagingPlanEnded {
            let lapse = Int64(Date().timeIntervalSince1970 * 1000) + 20_000
            purchases = ["whereday-ios-debug", "whereday-android-debug"].map { .stagingSubscription(reference: $0, expiresAt: lapse) }
        } else {
            purchases = [.stagingTest]
        }
        for purchase in purchases { try? await client.refreshPurchase(credential: credential, purchase: purchase) }
    }

    func refreshStatus() async {
        guard let credential = credentials.read() else { phase = .disconnected; return }
        await syncStagingPurchase(credential: credential)
        do {
            status = try await client.status(credential: credential)
        } catch let error as MyselfUploadError where error == .signedOut || error == .disconnected {
            // Keep the destination so the run history can say "signed out" with Sign in again.
            status = nil
        } catch {}
    }

    /// Stop sending: revoke this device's credential. Data already on myself.md stays.
    func stopSending() async {
        if let credential = credentials.read() { try? await client.disconnect(credential: credential) }
        credentials.delete()
        stateStore.clear(defaults)
        status = nil
        publish(MyselfSendState())
        phase = .disconnected
    }

    /// Sends what's new (and continues history). Used by Run now and the daily export.
    @discardableResult
    func send(_ kind: MyselfRun.Kind, container: ModelContainer, now: Date = Date()) async -> MyselfRun? {
        guard !isSending, let credential = credentials.read() else { return nil }
        isSending = true
        defer { isSending = false }
        let client = client
        var sender = MyselfSender(
            source: SwiftDataMyselfRecordSource(container: container),
            upload: { try await client.upload(credential: credential, artifact: $0, completeness: $1, purpose: $2) },
            known: { try await client.known(credential: credential, artifacts: $0) },
            refreshPurchase: {
                guard let purchase = await Self.currentPurchase() else { return false }
                return (try? await client.refreshPurchase(credential: credential, purchase: purchase)) != nil
            }
        )
        sender.historyLimitFixURL = MyselfClient.server.appendingPathComponent("cloud/apps")
        var state = stateStore.load(defaults)
        var last = await sender.run(kind, state: &state, now: now)
        if last.succeeded, state.backfillFrom != nil {
            // History stops at the oldest day the plan keeps. Asked fresh: the date can change with the plan.
            let earliest = (try? await client.status(credential: credential))?.backfill?.earliestDate
            if let history = await sender.backfill(state: &state, now: now, earliestDate: earliest) { last = history }
        }
        stateStore.save(state, defaults)
        publish(state)
        return last
    }

    /// The proof for `POST /v1/connections`: the current Whereday purchase's signed transaction.
    static func currentPurchase() async -> MyselfConnectRequest.Purchase? {
        if MyselfClient.isStaging {
            return MyselfClient.stagingPlanEnded
                ? .stagingSubscription(reference: "whereday-ios-debug", expiresAt: Int64(Date().timeIntervalSince1970 * 1000) - 60_000)
                : .stagingTest
        }
        var best: VerificationResult<Transaction>?
        for await result in Transaction.currentEntitlements {
            guard case .verified(let transaction) = result,
                  StoreManager.productIDs.contains(transaction.productID),
                  transaction.revocationDate == nil,
                  (transaction.expirationDate ?? .distantFuture) > Date() else { continue }
            // Prefer a lifetime unlock (no expiry) over a subscription.
            if best == nil || transaction.expirationDate == nil { best = result }
        }
        return best.map { .appStore(signedTransaction: $0.jwsRepresentation) }
    }

    private static func presentationAnchor() -> ASPresentationAnchor? {
        UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .flatMap(\.windows)
            .first { $0.isKeyWindow }
    }
}
