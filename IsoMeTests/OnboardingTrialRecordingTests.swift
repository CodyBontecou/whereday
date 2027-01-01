import XCTest
import StoreKitTest
@testable import IsoMe

/// #610: what happens after the free trial starts at the end of setup, in a local StoreKit test session
/// (nothing is bought from the App Store). This is the part `.argent/e2e/onboarding-free-week.yaml` can't
/// run on the runner, which prepares no StoreKit session. The pieces around it are tested in
/// `LocationManagerTrackingTests` (the waiting flag, late permission, late StoreKit access) and
/// `OnboardingPageOneTests` (Places + routes preselected, no auto-stop).
@MainActor
final class OnboardingTrialRecordingTests: XCTestCase {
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

    /// Starts the Individual Yearly free trial and waits until the store confirms recording access. The test
    /// session applies purchases asynchronously, so the entitlement is re-read a few times.
    private func storeWithTrialStarted() async throws -> StoreManager {
        let defaults = try XCTUnwrap(UserDefaults(suiteName: "OnboardingTrialRecordingTests.\(UUID().uuidString)"))
        let store = StoreManager(defaults: defaults, forceStoreKit: true)
        await store.loadProducts()
        try await session.buyProduct(identifier: IsoMePurchaseOption.individualYearly.productID)
        for _ in 0..<20 {
            await store.checkEntitlement()
            if store.isPurchased { break }
            try await Task.sleep(nanoseconds: 250_000_000)
        }
        XCTAssertTrue(store.isPurchased, "the trial gives access")
        XCTAssertTrue(store.canTrack)
        return store
    }

    func testAccessAfterTheTrialWithLocationAllowedStartsPlacesPlusRoutesWithoutAutoStop() async throws {
        let store = try await storeWithTrialStarted()
        let manager = makeIsolatedLocationManager()
        manager.hasRecordingAccess = { store.canTrack }
        manager.authorizationStatus = .authorizedAlways

        // Setup applies the preselected detail (any intents), then the app starts recording on finish.
        OnboardingRecordingDetailRule.preselected(for: [.days, .routes]).apply(to: manager)
        manager.startTracking()

        XCTAssertTrue(manager.isTrackingEnabled)
        XCTAssertEqual(manager.stopAfterHours, 0, "Places + routes has no auto-stop")
        XCTAssertFalse(manager.startsWhenLocationAllowed)
        manager.stopTracking()
    }

    func testAccessAfterTheTrialWithoutLocationWaitsThenStartsOnceWhenAllowed() async throws {
        let store = try await storeWithTrialStarted()
        let manager = makeIsolatedLocationManager()
        manager.hasRecordingAccess = { store.canTrack }
        manager.authorizationStatus = .notDetermined // the simulator may already allow the host app
        OnboardingRecordingDetailRule.preselected(for: [.days, .routes]).apply(to: manager)

        // Setup finished without location permission.
        manager.armStartWhenLocationAllowed()
        XCTAssertTrue(manager.startsWhenLocationAllowed)
        XCTAssertFalse(manager.isTrackingEnabled)

        manager.authorizationStatus = .authorizedWhenInUse
        manager.startIfWaitingForLocation()
        XCTAssertTrue(manager.isTrackingEnabled)
        XCTAssertEqual(manager.stopAfterHours, 0)
        XCTAssertFalse(manager.startsWhenLocationAllowed)

        manager.stopTracking()
        manager.startIfWaitingForLocation()
        XCTAssertFalse(manager.isTrackingEnabled, "Starts only once")
    }
}
