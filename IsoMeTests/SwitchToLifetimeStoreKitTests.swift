import XCTest
import StoreKitTest
@testable import IsoMe

/// #390: a subscriber (trial or paid, Individual or Family) is offered only the matching Lifetime; buying it
/// grants Lifetime and flags the still-renewing subscription so the cancel step (#387) runs. Everything runs in
/// a local StoreKit test session; nothing is bought from the App Store.
@MainActor
final class SwitchToLifetimeStoreKitTests: XCTestCase {
    private var session: SKTestSession!

    override func setUpWithError() throws {
        let url = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "IsoMe", withExtension: "storekit"))
        session = try SKTestSession(contentsOf: url)
        session.resetToDefaultState()
        session.clearTransactions()
        session.disableDialogs = true
        session.askToBuyEnabled = false
    }

    override func tearDown() async throws {
        session?.resetToDefaultState()
        session?.clearTransactions()
        session = nil
    }

    /// StoreKit's test session applies purchases and renewals asynchronously, and under a loaded full-suite run the first read
    /// can be stale, so re-read the entitlement (a few times, briefly) until `until` holds.
    private func makeStore(until ready: (StoreManager) -> Bool = { _ in true }) async throws -> StoreManager {
        let defaults = try XCTUnwrap(UserDefaults(suiteName: "SwitchToLifetimeStoreKitTests.\(UUID().uuidString)"))
        let store = StoreManager(defaults: defaults, forceStoreKit: true)
        await store.loadProducts()
        for _ in 0..<20 {
            await store.checkEntitlement()
            if ready(store) { break }
            try await Task.sleep(nanoseconds: 250_000_000)
        }
        return store
    }

    private func assertSwitch(from plan: IsoMePurchaseOption, to lifetime: IsoMePurchaseOption, paid: Bool,
                              file: StaticString = #filePath, line: UInt = #line) async throws {
        try await session.buyProduct(identifier: plan.productID)
        if paid { try session.forceRenewalOfSubscription(productIdentifier: plan.productID) }
        let store = try await makeStore(until: { $0.activePurchaseOption == plan && $0.subscriptionWillRenew })
        XCTAssertEqual(store.activePurchaseOption, plan, file: file, line: line)
        XCTAssertTrue(store.subscriptionWillRenew, "an active renewing subscription", file: file, line: line)

        // Only the matching Lifetime is offered; no subscription plan is.
        XCTAssertEqual(PaywallView.lifetimeSwitchOption(for: plan), lifetime, file: file, line: line)
        XCTAssertNotNil(store.product(for: lifetime), file: file, line: line)

        // Product.purchase() needs a UI scene and an Apple Account sheet, which a unit-test host lacks (it returns
        // .userCancelled), so the Lifetime transaction is bought in the local test session and StoreManager
        // re-reads entitlements exactly as it does after a purchase.
        try await session.buyProduct(identifier: lifetime.productID)
        // The test session applies it asynchronously, so re-read until Lifetime shows.
        for _ in 0..<20 {
            await store.checkEntitlement()
            if store.activePurchaseOption?.isSubscription == false && store.lifetimeWithRenewingSubscription { break }
            try await Task.sleep(nanoseconds: 250_000_000)
        }
        XCTAssertTrue(store.lifetimeWithRenewingSubscription, "cancel step offered after the Lifetime purchase", file: file, line: line)
        XCTAssertFalse(store.activePurchaseOption?.isSubscription ?? true, "Lifetime is granted", file: file, line: line)
        XCTAssertEqual(store.activePurchaseOption?.isFamilyPlan, lifetime.isFamilyPlan, file: file, line: line)
        // A Lifetime owner is never offered subscriptions.
        XCTAssertTrue(StoreManager.offerableOptions(IsoMePurchaseOption.allCases,
                                                    unlockedProductID: store.unlockedProductID).allSatisfy { !$0.isSubscription },
                      file: file, line: line)
    }

    func testTrialIndividualYearlySwitchesToIndividualLifetime() async throws {
        try await assertSwitch(from: .individualYearly, to: .individual, paid: false)
    }

    func testPaidIndividualYearlySwitchesToIndividualLifetime() async throws {
        try await assertSwitch(from: .individualYearly, to: .individual, paid: true)
    }

    func testTrialFamilyYearlySwitchesToFamilyLifetime() async throws {
        try await assertSwitch(from: .familyYearly, to: .family, paid: false)
    }

    func testPaidFamilyYearlySwitchesToFamilyLifetime() async throws {
        try await assertSwitch(from: .familyYearly, to: .family, paid: true)
    }

    func testAutoRenewOffMeansTheDateLineEnds() async throws {
        try await session.buyProduct(identifier: IsoMePurchaseOption.individualYearly.productID)
        let transactions = session.allTransactions()
        let transaction = try XCTUnwrap(transactions.first)
        try session.disableAutoRenewForTransaction(identifier: UInt(transaction.identifier))
        let store = try await makeStore(until: { $0.willAutoRenew == false })
        XCTAssertEqual(store.willAutoRenew, false)
        XCTAssertFalse(store.subscriptionWillRenew)
        XCTAssertNotNil(store.trackingExpiration)
        // Settings' plan line and the paywall's active-plan card both build the line with this helper.
        XCTAssertEqual(StoreManager.subscriptionDateLabel("Jan 1", willAutoRenew: store.willAutoRenew), "Ends Jan 1")
        XCTAssertEqual(StoreManager.subscriptionDateLabel("Jan 1", willAutoRenew: true), "Renews Jan 1")
    }
}
