import Foundation
import StoreKit
import CoreLocation
import UserNotifications

nonisolated enum IsoMePurchaseOption: String, CaseIterable, Identifiable, Sendable {
    // Preserve every legacy ID: previous purchases remain valid.
    case individual, family, familyUpgrade
    case individualWeekly, individualYearly, familyWeekly, familyYearly

    var id: String { rawValue }
    var productID: String {
        switch self {
        case .individual: return "com.bontecou.isome.lifetime.individual"
        case .family: return "com.bontecou.isome.lifetime"
        case .familyUpgrade: return "com.bontecou.isome.lifetime.family.upgrade"
        case .individualWeekly: return "com.bontecou.isome.individual.weekly"
        case .individualYearly: return "com.bontecou.isome.individual.yearly"
        case .familyWeekly: return "com.bontecou.isome.family.weekly"
        case .familyYearly: return "com.bontecou.isome.family.yearly"
        }
    }
    var isFamilyPlan: Bool { [.family, .familyUpgrade, .familyWeekly, .familyYearly].contains(self) }
    var isSubscription: Bool { [.individualWeekly, .individualYearly, .familyWeekly, .familyYearly].contains(self) }
    var title: String {
        switch self {
        case .individual: return String(localized: "Individual Lifetime")
        case .family: return String(localized: "Family Lifetime")
        case .familyUpgrade: return String(localized: "Family Lifetime Upgrade")
        case .individualWeekly: return String(localized: "Individual Weekly")
        case .individualYearly: return String(localized: "Individual Yearly")
        case .familyWeekly: return String(localized: "Family Weekly")
        case .familyYearly: return String(localized: "Family Yearly")
        }
    }
    /// Localize the whole caption, not an English preposition plus a period name.
    var billingCaption: String {
        switch self {
        case .individualWeekly, .familyWeekly: return String(localized: "per week")
        case .individualYearly, .familyYearly: return String(localized: "per year")
        default: return String(localized: "once")
        }
    }
}

/// The reminder the paywall's free-week page promises: two days before a free trial ends.
enum TrialReminder {
    static let identifier = "com.bontecou.isome.trial-reminder"
    static let leadTime: TimeInterval = 2 * 24 * 60 * 60

    /// Nil when the trial ends too soon for a reminder to be useful.
    nonisolated static func fireDate(trialEnds: Date, now: Date = Date()) -> Date? {
        let date = trialEnds.addingTimeInterval(-leadTime)
        return date > now ? date : nil
    }

    nonisolated static func body(displayPrice: String, renewal: Date, bundle: Bundle = .main) -> String {
        let day = renewal.formatted(date: .abbreviated, time: .omitted)
        return String(localized: "Your plan starts on \(day) at \(displayPrice). Cancel in Apple settings before then if you don't want to continue.", bundle: bundle)
    }

    /// Asks for notification permission at the moment it's needed: right after the trial starts.
    static func schedule(trialEnds: Date, displayPrice: String, center: UNUserNotificationCenter = .current()) async {
        guard let fireDate = fireDate(trialEnds: trialEnds),
              (try? await center.requestAuthorization(options: [.alert, .sound])) == true else { return }
        let content = UNMutableNotificationContent()
        content.title = String(localized: "Your free week ends in 2 days")
        content.body = body(displayPrice: displayPrice, renewal: trialEnds)
        content.sound = .default
        let components = Calendar.current.dateComponents([.year, .month, .day, .hour, .minute], from: fireDate)
        let trigger = UNCalendarNotificationTrigger(dateMatching: components, repeats: false)
        try? await center.add(UNNotificationRequest(identifier: identifier, content: content, trigger: trigger))
    }

    static func cancel(center: UNUserNotificationCenter = .current()) {
        center.removePendingNotificationRequests(withIdentifiers: [identifier])
    }
}

nonisolated enum StorePurchaseFailure: Equatable, Sendable {
    case notEligible, productUnavailable, verificationFailed, storeError
}
nonisolated enum StorePurchaseOutcome: Equatable, Sendable {
    case succeeded, cancelled, pending, failed(StorePurchaseFailure)
}
nonisolated enum StoreRestoreOutcome: Equatable, Sendable {
    case restored, notFound, failed
}

nonisolated enum TrackingAccessPolicy {
    static func initializeLegacyCohort(defaults: UserDefaults, hasLocationAuthorization: Bool) -> Bool {
        let key = PaidTrackingMigration.legacyCohortKey
        if defaults.object(forKey: key) == nil {
            let existing = defaults.object(forKey: "hasCompletedOnboarding") != nil
                || defaults.object(forKey: "isTrackingEnabled") != nil || hasLocationAuthorization
            defaults.set(existing, forKey: key)
        }
        return defaults.bool(forKey: key)
    }

    static func isLegacyOriginalVersion(_ version: String) -> Bool {
        PaidTrackingMigration.isLegacyOriginalVersion(version)
    }

    static func canTrack(legacy: Bool, purchased: Bool, expiration: Date?, now: Date = Date()) -> Bool {
        legacy || (purchased && (expiration.map { $0 > now } ?? true))
    }
    static func canExport(legacy: Bool, purchased: Bool) -> Bool { !legacy || purchased }
    static func requiresPaywall(legacy: Bool, purchasedBefore: Bool, purchased: Bool) -> Bool {
        !legacy && !purchasedBefore && !purchased
    }
}

@MainActor
final class StoreManager: ObservableObject {
    static let shared = StoreManager()
    nonisolated static let individualProductID = IsoMePurchaseOption.individual.productID
    nonisolated static let familyProductID = IsoMePurchaseOption.family.productID
    nonisolated static let familyUpgradeProductID = IsoMePurchaseOption.familyUpgrade.productID
    nonisolated static let productIDs = IsoMePurchaseOption.allCases.map(\.productID)
    nonisolated static let firstPaidTrackingBuild = PaidTrackingMigration.firstPaidTrackingBuild

    @Published private(set) var productsByID: [String: Product] = [:]
    @Published private(set) var isPurchased = false
    @Published private(set) var unlockedProductID: String?
    @Published private(set) var purchaseError: String?
    @Published private(set) var productLoadError: String?
    @Published private(set) var isLoadingProducts = false
    @Published private(set) var purchasingOption: IsoMePurchaseOption?
    @Published private(set) var isRestoring = false
    @Published private(set) var hasResolvedEntitlements = false
    @Published private(set) var hasLegacyTrackingAccess = false
    @Published private(set) var hasPurchasedBefore = false
    @Published private(set) var trackingExpiration: Date?
    /// StoreKit's renewal intent for the active subscription: true renews, false ends at `trackingExpiration`,
    /// nil when there's no subscription or the status couldn't be read.
    @Published private(set) var willAutoRenew: Bool?
    /// True when Lifetime is owned and a subscription in the entitlements will still renew (and keep charging).
    @Published private(set) var lifetimeWithRenewingSubscription = false
    @Published private(set) var trialEligibleProductIDs: Set<String> = []
    /// When the free week ends, while the subscription that grants access is in its introductory free trial
    /// and set to renew. Nil otherwise. Settings › Reminders lists the trial reminder only then.
    @Published private(set) var activeTrialEnds: Date?

    var isLoading: Bool { isLoadingProducts || purchasingOption != nil || isRestoring }
    var activePurchaseOption: IsoMePurchaseOption? {
        IsoMePurchaseOption.allCases.first { $0.productID == unlockedProductID }
    }
    /// A subscription (not Lifetime) grants access and will renew: buying Lifetime now would not stop the charges.
    var subscriptionWillRenew: Bool { activePurchaseOption?.isSubscription == true && willAutoRenew == true }
    /// The paywall asks before a Lifetime purchase while a subscription still renews.
    func shouldWarnBeforeBuying(_ option: IsoMePurchaseOption) -> Bool {
        Self.shouldWarnBeforeBuying(option, unlockedProductID: unlockedProductID, willAutoRenew: willAutoRenew)
    }
    nonisolated static func shouldWarnBeforeBuying(_ option: IsoMePurchaseOption, unlockedProductID: String?, willAutoRenew: Bool?) -> Bool {
        let owned = IsoMePurchaseOption.allCases.first { $0.productID == unlockedProductID }
        return !option.isSubscription && owned?.isSubscription == true && willAutoRenew == true
    }
    var isIndividualUnlocked: Bool { activePurchaseOption?.isFamilyPlan == false }
    var isFamilyUnlocked: Bool { activePurchaseOption?.isFamilyPlan == true }
    var canBuyFamilyUpgrade: Bool { Self.canBuyFamilyUpgrade(unlockedProductID: unlockedProductID) }
    var canTrack: Bool {
        TrackingAccessPolicy.canTrack(legacy: hasLegacyTrackingAccess, purchased: isPurchased, expiration: trackingExpiration)
    }
    // New-cohort users retain access to their own exports after expiration.
    // Existing free users retain the previous export-only purchase requirement.
    var canExport: Bool { TrackingAccessPolicy.canExport(legacy: hasLegacyTrackingAccess, purchased: isPurchased) }
    var requiresInitialPaywall: Bool {
        TrackingAccessPolicy.requiresPaywall(legacy: hasLegacyTrackingAccess, purchasedBefore: hasPurchasedBefore, purchased: isPurchased)
    }
    private var transactionListener: Task<Void, Never>?
    private var expirationTask: Task<Void, Never>?
    private var reconciliationTask: Task<Void, Never>?
    private var reconciliationGeneration = 0
    private let defaults: UserDefaults
    private let forceStoreKit: Bool

    init(defaults: UserDefaults = .standard, forceStoreKit: Bool = false) {
        self.defaults = defaults
        self.forceStoreKit = forceStoreKit
        hasLegacyTrackingAccess = TrackingAccessPolicy.initializeLegacyCohort(
            defaults: defaults, hasLocationAuthorization: CLLocationManager().authorizationStatus != .notDetermined
        )
        hasPurchasedBefore = defaults.bool(forKey: "tracking.hasPurchased.v1")
        #if DEBUG
        // e2e: forget that the launch notice was shown (a launch-argument override would also hide the app's own writes).
        if ProcessInfo.processInfo.arguments.contains("--reset-lifetime-notice") {
            defaults.removeObject(forKey: "lifetimeSubscriptionNoticeShown")
        }
        if !forceStoreKit && !ProcessInfo.processInfo.arguments.contains("--use-storekit") {
            let args = ProcessInfo.processInfo.arguments
            if ProcessInfo.processInfo.arguments.contains("--fake-store") {
                // A yearly subscriber whose plan renews; purchases are simulated (see `purchase`) so e2e needs no App Store.
                fakeStore = true
                applyEntitlement(productID: IsoMePurchaseOption.individualYearly.productID)
                willAutoRenew = true
            } else if ProcessInfo.processInfo.arguments.contains("--seed-lifetime-renewing") {
                // Lifetime owned while a subscription still renews: exercises the launch notice without a purchase.
                applyEntitlement(productID: Self.individualProductID)
                lifetimeWithRenewingSubscription = true
            } else if args.contains("--review-subscriber-paywall") || args.contains("--review-subscriber-ending-paywall") {
                // Debug-only fixture for e2e: an Individual Yearly subscriber, renewing or (ending) with auto-renew off.
                applyEntitlement(productID: IsoMePurchaseOption.individualYearly.productID)
                trackingExpiration = Date().addingTimeInterval(30 * 86_400)
                willAutoRenew = !args.contains("--review-subscriber-ending-paywall")
            } else if !ProcessInfo.processInfo.arguments.contains("--review-hard-paywall") {
                let id = ProcessInfo.processInfo.arguments.contains("--review-upgrade-paywall")
                    ? Self.individualProductID : Self.familyProductID
                applyEntitlement(productID: id)
            }
            hasResolvedEntitlements = true
            return
        }
        #endif
        transactionListener = Task { [weak self] in
            for await result in Transaction.updates {
                guard case .verified(let transaction) = result,
                      Self.productIDs.contains(transaction.productID) else { continue }
                await transaction.finish()
                await self?.checkEntitlement()
            }
        }
        Task {
            await checkEntitlement()
            await loadProducts()
        }
    }
    deinit {
        transactionListener?.cancel()
        expirationTask?.cancel()
    }

    func product(for option: IsoMePurchaseOption) -> Product? { productsByID[option.productID] }
    /// Whether the paywall offers `option`: the App Store returned it (a Debug `--fake-store` run offers every plan).
    func isOffered(_ option: IsoMePurchaseOption) -> Bool { fakeStore || product(for: option) != nil }
    /// Debug-only: `--fake-store` simulates a subscriber buying Lifetime without the App Store.
    private(set) var fakeStore = false

    func loadProducts() async {
        guard !isLoadingProducts else { return }
        isLoadingProducts = true
        productLoadError = nil
        defer { isLoadingProducts = false }
        do {
            let products = try await Product.products(for: Self.productIDs)
            productsByID = Dictionary(uniqueKeysWithValues: products.map { ($0.id, $0) })
            var eligible: Set<String> = []
            for product in products {
                if let subscription = product.subscription,
                   let offer = subscription.introductoryOffer,
                   offer.paymentMode == .freeTrial,
                   ((offer.period.unit == .day && offer.period.value == 7)
                    || (offer.period.unit == .week && offer.period.value == 1)),
                   await subscription.isEligibleForIntroOffer {
                    eligible.insert(product.id)
                }
            }
            trialEligibleProductIDs = eligible
            if productsByID.isEmpty {
                productLoadError = String(localized: "Purchase options are unavailable. Please try again later.")
            }
        } catch {
            productLoadError = String(localized: "Failed to load purchase options: \(error.localizedDescription)")
        }
    }

    /// A trial reminder whose permission prompt waits for the end of onboarding (see `purchase(_:defersTrialReminder:)`).
    private var deferredTrialReminder: (trialEnds: Date, displayPrice: String)?

    /// With `defersTrialReminder`, a started trial's reminder is kept until `scheduleDeferredTrialReminder()`,
    /// so onboarding can ask for notification permission once, on its "You're in" screen.
    @discardableResult
    func purchase(_ option: IsoMePurchaseOption = .individual, defersTrialReminder: Bool = false) async -> StorePurchaseOutcome {
        guard !isRestoring, purchasingOption == nil else { return .failed(.storeError) }
        if option == .familyUpgrade && !canBuyFamilyUpgrade {
            purchaseError = String(localized: "Family Upgrade requires an Individual Lifetime purchase.")
            return .failed(.notEligible)
        }
        #if DEBUG
        if fakeStore { return simulatePurchase(option) }
        #endif
        purchasingOption = option
        purchaseError = nil
        defer { purchasingOption = nil }
        let offersTrial = option.isSubscription && trialEligibleProductIDs.contains(option.productID)
        if product(for: option) == nil { await loadProducts() }
        guard let product = product(for: option) else {
            purchaseError = String(localized: "Product not available")
            return .failed(.productUnavailable)
        }
        do {
            switch try await product.purchase() {
            case .success(let verification):
                guard case .verified(let transaction) = verification,
                      Self.productIDs.contains(transaction.productID),
                      Self.isActive(revocationDate: transaction.revocationDate,
                                    expirationDate: transaction.expirationDate,
                                    isUpgraded: transaction.isUpgraded) else {
                    purchaseError = String(localized: "Purchase verification failed.")
                    return .failed(.verificationFailed)
                }
                rememberPurchase()
                await transaction.finish()
                await checkEntitlement()
                if offersTrial, Self.isIntroductoryOffer(transaction), let trialEnds = transaction.expirationDate {
                    if defersTrialReminder {
                        deferredTrialReminder = (trialEnds, product.displayPrice)
                    } else {
                        await TrialReminder.schedule(trialEnds: trialEnds, displayPrice: product.displayPrice)
                    }
                }
                return .succeeded
            case .userCancelled: return .cancelled
            case .pending:
                purchaseError = String(localized: "Purchase is pending approval")
                return .pending
            @unknown default: return .failed(.storeError)
            }
        } catch {
            purchaseError = String(localized: "Purchase failed: \(error.localizedDescription)")
            return .failed(.storeError)
        }
    }

    #if DEBUG
    /// The subscription seeded by `--fake-store` keeps renewing after a Lifetime purchase, as it does in the App Store.
    private func simulatePurchase(_ option: IsoMePurchaseOption) -> StorePurchaseOutcome {
        applyEntitlement(productID: option.productID)
        lifetimeWithRenewingSubscription = !option.isSubscription
        return .succeeded
    }
    #endif

    /// Schedules the reminder a deferred trial purchase kept back, asking for notification permission then.
    func scheduleDeferredTrialReminder() async {
        guard let reminder = deferredTrialReminder else { return }
        deferredTrialReminder = nil
        await TrialReminder.schedule(trialEnds: reminder.trialEnds, displayPrice: reminder.displayPrice)
    }

    @discardableResult
    func restorePurchases() async -> StoreRestoreOutcome {
        guard !isRestoring, purchasingOption == nil else { return .failed }
        isRestoring = true
        purchaseError = nil
        defer { isRestoring = false }
        do { try await AppStore.sync() } catch {
            purchaseError = String(localized: "Restore failed: \(error.localizedDescription)")
            return .failed
        }
        await checkEntitlement()
        guard isPurchased else {
            purchaseError = String(localized: "No active purchase found. For a Family plan, check your Family Sharing settings.")
            return .notFound
        }
        return .restored
    }

    // Serialize snapshots: startup, transaction updates, foreground refresh, and
    // purchase completion can otherwise overwrite each other with stale results.
    func checkEntitlement() async {
        reconciliationGeneration += 1
        let generation = reconciliationGeneration
        let preceding = reconciliationTask
        let task = Task { [weak self] in
            await preceding?.value
            await self?.reconcileEntitlement()
        }
        reconciliationTask = task
        await task.value
        if generation == reconciliationGeneration { reconciliationTask = nil }
    }

    private func reconcileEntitlement() async {
        #if DEBUG
        if !forceStoreKit && !ProcessInfo.processInfo.arguments.contains("--use-storekit") { return }
        #endif
        if !hasLegacyTrackingAccess,
           let result = try? await AppTransaction.shared,
           case .verified(let app) = result,
           PaidTrackingMigration.restoreLegacyAccess(verifiedOriginalVersion: app.originalAppVersion, defaults: defaults) {
            hasLegacyTrackingAccess = true
        }
        var active: [String] = []
        var expirations: [String: Date] = [:]
        var groupIDs: [String: String] = [:]
        var introductory: Set<String> = []
        for await result in Transaction.currentEntitlements {
            guard case .verified(let transaction) = result,
                  Self.productIDs.contains(transaction.productID),
                  Self.isActive(revocationDate: transaction.revocationDate,
                                expirationDate: transaction.expirationDate,
                                isUpgraded: transaction.isUpgraded) else { continue }
            active.append(transaction.productID)
            expirations[transaction.productID] = transaction.expirationDate
            groupIDs[transaction.productID] = transaction.subscriptionGroupID
            if Self.isIntroductoryOffer(transaction) { introductory.insert(transaction.productID) }
        }
        let preferred = Self.preferredEntitlementProductID(from: active)
        trackingExpiration = preferred.flatMap { expirations[$0] }
        if let preferred, let groupID = groupIDs[preferred] {
            willAutoRenew = await Self.autoRenewStatus(productID: preferred, subscriptionGroupID: groupID)
        } else {
            willAutoRenew = nil
        }
        var renewing: Set<String> = []
        for id in active where IsoMePurchaseOption.allCases.first(where: { $0.productID == id })?.isSubscription == true {
            if id == preferred { if willAutoRenew == true { renewing.insert(id) } }
            else if let groupID = groupIDs[id], await Self.autoRenewStatus(productID: id, subscriptionGroupID: groupID) == true {
                renewing.insert(id)
            }
        }
        lifetimeWithRenewingSubscription = Self.isLifetimeWithRenewingSubscription(active: active, renewing: renewing)
        unlockedProductID = preferred
        isPurchased = preferred != nil
        activeTrialEnds = Self.activeTrialEnd(productID: preferred, introductory: introductory,
                                              expirations: expirations, willAutoRenew: willAutoRenew)
        // A canceled trial, or Lifetime bought during one, has nothing left to remind about.
        if willAutoRenew == false || (hasResolvedEntitlements && activePurchaseOption?.isSubscription != true) {
            TrialReminder.cancel()
        }
        if isPurchased { rememberPurchase() }
        if !hasPurchasedBefore {
            for await result in Transaction.all {
                if case .verified(let transaction) = result, Self.productIDs.contains(transaction.productID) {
                    rememberPurchase()
                    break
                }
            }
        }
        hasResolvedEntitlements = true
        expirationTask?.cancel()
        if let expiration = trackingExpiration {
            expirationTask = Task { [weak self] in
                try? await Task.sleep(for: .seconds(max(0, expiration.timeIntervalSinceNow)))
                guard !Task.isCancelled else { return }
                await self?.checkEntitlement()
            }
        }
    }

    /// Lifetime is among the active products and at least one active subscription will still renew.
    nonisolated static func isLifetimeWithRenewingSubscription(active: [String], renewing: Set<String>) -> Bool {
        let lifetime = IsoMePurchaseOption.allCases.filter { !$0.isSubscription }.map(\.productID)
        return active.contains { lifetime.contains($0) } && !renewing.isEmpty
    }

    nonisolated static func activeTrialEnd(productID: String?, introductory: Set<String>, expirations: [String: Date],
                                           willAutoRenew: Bool?, now: Date = Date()) -> Date? {
        guard let productID, introductory.contains(productID), willAutoRenew != false,
              let end = expirations[productID], end > now else { return nil }
        return end
    }

    /// Reads the verified renewal info for the subscription that grants access.
    private static func autoRenewStatus(productID: String, subscriptionGroupID: String) async -> Bool? {
        guard let statuses = try? await Product.SubscriptionInfo.status(for: subscriptionGroupID) else { return nil }
        let matching = statuses.first { status in
            if case .verified(let renewal) = status.renewalInfo, renewal.currentProductID == productID { return true }
            if case .verified(let transaction) = status.transaction, transaction.productID == productID { return true }
            return false
        } ?? statuses.first
        guard let matching, case .verified(let renewal) = matching.renewalInfo else { return nil }
        return renewal.willAutoRenew
    }

    /// `Transaction.offer` is iOS 17.2+; earlier iOS 17 releases only have `offerType`.
    nonisolated static func isIntroductoryOffer(_ transaction: Transaction) -> Bool {
        if #available(iOS 17.2, *) {
            return transaction.offer?.type == .introductory
        }
        return transaction.offerType == .introductory
    }

    nonisolated static func isActive(revocationDate: Date?, expirationDate: Date?, isUpgraded: Bool, now: Date = Date()) -> Bool {
        revocationDate == nil && !isUpgraded && (expirationDate.map { $0 > now } ?? true)
    }
    nonisolated static func isFamilyEntitlement(productID: String) -> Bool {
        IsoMePurchaseOption.allCases.first { $0.productID == productID }?.isFamilyPlan == true
    }
    /// The launch notice about a renewing subscription appears once.
    nonisolated static func shouldShowLifetimeNotice(renewing: Bool, alreadyShown: Bool) -> Bool { renewing && !alreadyShown }
    /// The launch notice's presentation state: it opens at most once per install, closing it never reopens it, and
    /// re-evaluating (the view's `onChange(initial:)`, a refresh) after that is a no-op.
    struct LifetimeLaunchNotice: Equatable {
        private(set) var isPresented = false
        /// `shown` is the persisted flag; it is set the moment the notice opens.
        mutating func evaluate(renewing: Bool, shown: inout Bool) {
            guard StoreManager.shouldShowLifetimeNotice(renewing: renewing, alreadyShown: shown) else { return }
            shown = true
            isPresented = true
        }
        mutating func dismiss() { isPresented = false }
    }
    /// The "shown" flag the launch notice reads once the paywall's purchase or restore finishes. While the work runs the
    /// paywall holds it true so the notice stays quiet. It keeps that only when the paywall itself sends the person to the
    /// cancel page (success with a renewing subscription); otherwise the earlier value returns and the notice may still appear.
    nonisolated static func launchNoticeFlagAfterPaywall(previous: Bool, succeeded: Bool, renewingAfter: Bool) -> Bool {
        succeeded && renewingAfter ? true : previous
    }
    /// Lifetime owners are never offered a subscription: they would be paying for what they already own.
    nonisolated static func offerableOptions(_ options: [IsoMePurchaseOption], unlockedProductID: String?) -> [IsoMePurchaseOption] {
        let ownsLifetime = IsoMePurchaseOption.allCases.first { $0.productID == unlockedProductID }?.isSubscription == false
        return ownsLifetime ? options.filter { !$0.isSubscription } : options
    }
    /// "Renews <date>" only while the subscription will auto-renew; otherwise "Ends <date>". Shared by Settings and the paywall.
    nonisolated static func subscriptionDateLabel(_ date: String, willAutoRenew: Bool?) -> String {
        willAutoRenew == true ? String(localized: "Renews \(date)") : String(localized: "Ends \(date)")
    }
    nonisolated static func canBuyFamilyUpgrade(unlockedProductID: String?) -> Bool {
        unlockedProductID == individualProductID
    }
    nonisolated static func preferredEntitlementProductID<S: Sequence>(from productIDs: S) -> String? where S.Element == String {
        let available = Set(productIDs)
        return [familyProductID, familyUpgradeProductID, individualProductID,
                IsoMePurchaseOption.familyYearly.productID, IsoMePurchaseOption.familyWeekly.productID,
                IsoMePurchaseOption.individualYearly.productID, IsoMePurchaseOption.individualWeekly.productID]
            .first { available.contains($0) }
    }
    private func applyEntitlement(productID: String) {
        unlockedProductID = productID
        isPurchased = true
        // Debug unlocks must not mutate the real purchase history/cohort.
    }
    private func rememberPurchase() {
        hasPurchasedBefore = true
        defaults.set(true, forKey: "tracking.hasPurchased.v1")
    }
}
