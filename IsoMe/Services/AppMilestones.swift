import Combine
import Foundation
import os
import UIKit

// Anonymous setup counts (docs/analytics/app-milestones.md).
//
// The iPhone/iPad app records at most one count per milestone name/label pair per
// install and sends them, without any identifier, to whereday.com. Only the IsoMe
// app target compiles this file: the watch app, widgets and App Intents never send.
// Debug builds log the batch instead of posting it; unit-test processes record nothing.
// No location, place name, date or count of days ever becomes a milestone: every
// label is a fixed word from the contract table.

// MARK: - Contract

/// A milestone name from the contract table. The raw value is the wire name.
nonisolated enum AppMilestoneName: String, CaseIterable, Codable, Sendable {
    case onboardingStep = "onboarding_step"
    case onboardingIntent = "onboarding_intent"
    case recordingDetail = "recording_detail"
    case locationAccess = "location_access"
    case firstPlace = "first_place"
    case photoMatching = "photo_matching"
    case finalOffer = "final_offer"
    case purchaseTap = "purchase_tap"
    case purchaseDone = "purchase_done"
    case onboardingDone = "onboarding_done"
    case paywallView = "paywall_view"
    case paywallTap = "paywall_tap"
    case paywallDone = "paywall_done"
    case firstExport = "first_export"
    case firstImport = "first_import"

    static let plans: Set<String> = [
        "yearly", "weekly", "lifetime", "family_yearly", "family_weekly", "family_lifetime", "family_upgrade",
    ]

    /// The labels the contract allows for this name. The server drops anything
    /// else, so the app never queues it.
    var allowedLabels: Set<String> {
        switch self {
        case .onboardingStep:
            return ["cover", "intent", "scrub", "pen", "location", "stamp", "backfill", "glance", "export", "tonight"]
        case .onboardingIntent: return ["days", "countries", "routes", "notes", "none"]
        // `custom` is Android-only: its pen step can be left with no preset chosen.
        case .recordingDetail: return ["places", "routes", "every_step", "custom"]
        case .locationAccess: return ["always", "while_using", "denied", "skipped"]
        case .firstPlace: return ["saved", "skipped", "no_fix"]
        case .photoMatching: return ["on", "off", "denied"]
        case .finalOffer: return ["trial", "subscribe", "has_access", "loading"]
        case .purchaseTap, .paywallTap: return Self.plans
        case .purchaseDone, .paywallDone: return Self.plans.union(["restored"])
        case .onboardingDone: return ["recording", "no_location", "import"]
        case .paywallView: return ["gate", "recording", "export", "settings", "webhook"]
        case .firstExport, .firstImport: return [""]
        }
    }
}

/// One milestone on the wire: exactly `name` and `label`.
nonisolated struct AppMilestoneEvent: Codable, Hashable, Sendable {
    let name: String
    let label: String

    init(_ name: AppMilestoneName, _ label: String = "") {
        self.name = name.rawValue
        self.label = label
    }

    init(name: String, label: String) {
        self.name = name
        self.label = label
    }

    /// The once-per-install key.
    var key: String { "\(name)|\(label)" }

    var isAllowed: Bool {
        guard let known = AppMilestoneName(rawValue: name) else { return false }
        return known.allowedLabels.contains(label)
    }
}

/// The POST body. Only these four keys are ever sent.
nonisolated struct AppMilestonePayload: Codable, Equatable, Sendable {
    let consent: String
    let platform: String
    let version: String
    let events: [AppMilestoneEvent]
}

/// Maps app state to contract labels. Pure, so the meanings stay identical to the
/// contract table (and to Android) under unit test.
nonisolated enum AppMilestoneLabels {
    static func onboardingStep(_ step: OnboardingStep) -> String {
        switch step {
        case .cover: "cover"
        case .intent: "intent"
        case .scrub: "scrub"
        case .pen: "pen"
        case .permission: "location"
        case .stamp: "stamp"
        case .backfill: "backfill"
        case .glance: "glance"
        case .export: "export"
        case .tonight: "tonight"
        }
    }

    /// One label per picked intent, or `none` when every pick was cleared.
    static func intents(_ intents: Set<OnboardingIntent>) -> [String] {
        let picked = OnboardingIntent.allCases.filter(intents.contains).map(\.rawValue)
        return picked.isEmpty ? ["none"] : picked
    }

    static func recordingDetail(_ detail: RecordingDetail) -> String {
        switch detail {
        case .places: "places"
        case .routes: "routes"
        case .everyStep: "every_step"
        }
    }

    /// The location permission when the person leaves the permission step forward.
    static func locationAccess(_ status: CLAuthorizationStatusLabel) -> String {
        switch status {
        case .always: "always"
        case .whileUsing: "while_using"
        case .denied: "denied"
        case .notDetermined: "skipped"
        }
    }

    /// How the stamp step ended: a named place was saved, it was skipped with a fix,
    /// or no current fix arrived (no permission or the 20-second wait ran out).
    static func firstPlace(saved: Bool, hadFix: Bool) -> String {
        if saved { return "saved" }
        return hadFix ? "skipped" : "no_fix"
    }

    static func photoMatching(enabled: Bool, accessDenied: Bool) -> String {
        if enabled { return "on" }
        return accessDenied ? "denied" : "off"
    }

    /// What the last onboarding step offered: access already in place, purchases still
    /// being read (or no prices yet), or a plan with or without the free week.
    static func finalOffer(route: OnboardingFinalStepRoute, hasProducts: Bool, trialEligible: Bool) -> String {
        switch route {
        case .startDay: return "has_access"
        case .checking: return "loading"
        case .freeWeek:
            guard hasProducts else { return "loading" }
            return trialEligible ? "trial" : "subscribe"
        }
    }

    static func plan(_ option: IsoMePurchaseOption) -> String {
        switch option {
        case .individualYearly: "yearly"
        case .individualWeekly: "weekly"
        case .individual: "lifetime"
        case .familyYearly: "family_yearly"
        case .familyWeekly: "family_weekly"
        case .family: "family_lifetime"
        case .familyUpgrade: "family_upgrade"
        }
    }

    static func onboardingDone(startsTracking: Bool, opensImport: Bool) -> String {
        if opensImport { return "import" }
        return startsTracking ? "recording" : "no_location"
    }

    /// The full paywall's entry point. `.onboarding` is either the required plan
    /// screen after onboarding (`gate`) or the sheet when starting to record needs a plan.
    static func paywallView(_ context: PaywallContext, isRequired: Bool) -> String {
        switch context {
        case .onboarding: isRequired ? "gate" : "recording"
        case .export: "export"
        case .settings: "settings"
        case .webhook: "webhook"
        }
    }

    /// A finished export or import the person chose and saw succeed.
    static func success(_ source: AppReviewPromptSuccess) -> AppMilestoneName? {
        switch source {
        case .countryDaysExport, .folderExport, .obsidianExport, .shareExport, .outingExport: .firstExport
        case .historyImport: .firstImport
        case .purchase, .visitConfirmed, .monthRecap, .backupBeforeClear, .scheduledExport: nil
        }
    }

    /// The marketing version, or nil when it has any suffix (`-e2e`, `-debug`, …).
    static func sendableVersion(_ raw: String?) -> String? {
        guard let raw else { return nil }
        let pattern = #"^\d{1,3}\.\d{1,3}(\.\d{1,3})?$"#
        return raw.range(of: pattern, options: .regularExpression) != nil ? raw : nil
    }
}

/// Location permission, reduced to what `location_access` distinguishes.
nonisolated enum CLAuthorizationStatusLabel: Sendable {
    case always, whileUsing, denied, notDetermined
}

// MARK: - Consent

/// The website's region rule from `GET https://whereday.com/_i/region`.
nonisolated enum AppMilestoneRegionRule: String, Codable, Sendable {
    case optIn = "opt-in"
    case optOut = "opt-out"

    /// Parses `{ "rule": "opt-in" | "opt-out" }`.
    static func parse(_ data: Data) -> AppMilestoneRegionRule? {
        struct Body: Decodable { let rule: String }
        guard let body = try? JSONDecoder().decode(Body.self, from: data) else { return nil }
        return AppMilestoneRegionRule(rawValue: body.rule)
    }
}

/// The user's own choice. `undecided` follows the region rule.
nonisolated enum AppMilestoneChoice: String, Codable, Sendable {
    case undecided
    case allowed
    case declined
}

/// What the first onboarding screen shows about sharing.
nonisolated enum AppMilestoneWelcomePresentation: Equatable, Sendable {
    /// Region unknown yet (lookup in flight) or the user already decided.
    case none
    /// Opt-out region, on by default: one muted line.
    case notice
    /// Opt-in region, no decision yet: Allow / No thanks.
    case prompt
}

nonisolated enum AppMilestoneConsent {
    /// The `consent` value to send, or nil when sharing is off. An unknown region
    /// (`rule == nil`) is treated as opt-in.
    static func basis(rule: AppMilestoneRegionRule?, choice: AppMilestoneChoice) -> String? {
        switch choice {
        case .allowed: return "explicit"
        case .declined: return nil
        case .undecided: return rule == .optOut ? "default" : nil
        }
    }

    static func welcome(
        rule: AppMilestoneRegionRule?,
        regionResolved: Bool,
        choice: AppMilestoneChoice
    ) -> AppMilestoneWelcomePresentation {
        guard regionResolved, choice == .undecided else { return .none }
        return rule == .optOut ? .notice : .prompt
    }
}

// MARK: - Persistence

/// Install-local state. Stored in a file excluded from backups, never in
/// UserDefaults, the App Group or iCloud key-value storage.
nonisolated struct AppMilestoneState: Codable, Equatable, Sendable {
    var regionRule: AppMilestoneRegionRule?
    var choice: AppMilestoneChoice = .undecided
    var recorded: Set<String> = []
    var queue: [AppMilestoneEvent] = []
}

protocol AppMilestoneStateStore {
    func load() -> AppMilestoneState
    func save(_ state: AppMilestoneState)
}

/// `Application Support/AppMilestones/state.json`, excluded from iCloud/Finder
/// backups (and therefore from device-to-device transfer).
final class FileAppMilestoneStateStore: AppMilestoneStateStore {
    let fileURL: URL

    init(directory: URL) {
        self.fileURL = directory.appendingPathComponent("state.json")
    }

    static func live() -> FileAppMilestoneStateStore {
        let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
            ?? FileManager.default.temporaryDirectory
        return FileAppMilestoneStateStore(directory: base.appendingPathComponent("AppMilestones", isDirectory: true))
    }

    func load() -> AppMilestoneState {
        guard let data = try? Data(contentsOf: fileURL),
              let state = try? JSONDecoder().decode(AppMilestoneState.self, from: data) else {
            return AppMilestoneState()
        }
        return state
    }

    func save(_ state: AppMilestoneState) {
        let directory = fileURL.deletingLastPathComponent()
        do {
            try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
            var values = URLResourceValues()
            values.isExcludedFromBackup = true
            var dir = directory
            try? dir.setResourceValues(values)
            let data = try JSONEncoder().encode(state)
            try data.write(to: fileURL, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
            var file = fileURL
            try? file.setResourceValues(values)
        } catch {
            AppMilestoneRecorder.logger.error("Could not save milestone state")
        }
    }
}

final class InMemoryAppMilestoneStateStore: AppMilestoneStateStore {
    var state: AppMilestoneState
    init(_ state: AppMilestoneState = AppMilestoneState()) { self.state = state }
    func load() -> AppMilestoneState { state }
    func save(_ state: AppMilestoneState) { self.state = state }
}

// MARK: - Network

/// Sends one batch and returns the HTTP status, or nil when no response arrived.
typealias AppMilestoneSender = (Data) async -> Int?
/// Returns the region rule, or nil when the lookup failed.
typealias AppMilestoneRegionLookup = () async -> AppMilestoneRegionRule?

nonisolated enum AppMilestoneNetwork {
    static let eventsURL = URL(string: "https://whereday.com/_i/v1/app-events")!
    static let regionURL = URL(string: "https://whereday.com/_i/region")!

    private static let session: URLSession = {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.timeoutIntervalForRequest = 15
        configuration.httpCookieStorage = nil
        configuration.httpShouldSetCookies = false
        configuration.urlCache = nil
        return URLSession(configuration: configuration)
    }()

    static func send(_ body: Data) async -> Int? {
        var request = URLRequest(url: eventsURL)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.httpBody = body
        guard let (_, response) = try? await session.data(for: request) else { return nil }
        return (response as? HTTPURLResponse)?.statusCode
    }

    static func region() async -> AppMilestoneRegionRule? {
        guard let (data, response) = try? await session.data(from: regionURL),
              (response as? HTTPURLResponse)?.statusCode == 200 else { return nil }
        return AppMilestoneRegionRule.parse(data)
    }
}

// MARK: - Recorder

@MainActor
final class AppMilestoneRecorder: ObservableObject {
    nonisolated static let logger = Logger(subsystem: "com.bontecou.isome", category: "AppMilestones")
    static let queueLimit = 50
    static let batchLimit = 20
    /// Debug launch argument that forces the region rule (`opt-in` or `opt-out`) for QA.
    static let regionOverrideArgument = "-UITEST_ANALYTICS_REGION"

    enum Delivery: Equatable {
        /// POST to whereday.com.
        case production
        /// Log the batch (os.Logger) and clear it; never touches the network.
        case logOnly
        /// Unit-test process: record and send nothing.
        case disabled
    }

    static let shared = AppMilestoneRecorder.live()

    @Published private(set) var regionRule: AppMilestoneRegionRule?
    @Published private(set) var regionResolved = false
    @Published private(set) var choice: AppMilestoneChoice = .undecided

    let delivery: Delivery
    let platform = "ios"
    private let version: String?
    private let store: AppMilestoneStateStore
    private let sender: AppMilestoneSender
    private let regionLookup: AppMilestoneRegionLookup?
    private var state: AppMilestoneState
    /// Milestones an undecided install reached before the region answer, including
    /// while a failed lookup waits for its retry. Kept in memory only; queued if the
    /// region turns out to be opt-out, dropped if it is opt-in or the user decides first.
    private var awaitingRegion: [AppMilestoneEvent] = []
    private var started = false
    private var isLookingUp = false
    private var isFlushing = false
    /// Last batch handed to the log in `.logOnly` delivery (QA/test inspection).
    private(set) var lastLoggedPayload: AppMilestonePayload?

    init(
        delivery: Delivery,
        version: String?,
        store: AppMilestoneStateStore,
        sender: @escaping AppMilestoneSender = { _ in nil },
        regionLookup: AppMilestoneRegionLookup? = nil,
        regionOverride: AppMilestoneRegionRule? = nil
    ) {
        self.delivery = delivery
        self.version = AppMilestoneLabels.sendableVersion(version)
        self.store = store
        self.sender = sender
        self.regionLookup = regionLookup
        self.state = delivery == .disabled ? AppMilestoneState() : store.load()
        self.choice = state.choice
        if let regionOverride {
            regionRule = regionOverride
            regionResolved = true
        } else if let cached = state.regionRule {
            regionRule = cached
            regionResolved = true
        }
    }

    private static func live() -> AppMilestoneRecorder {
        let rawVersion = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String
        if ProcessInfo.processInfo.environment["XCTestConfigurationFilePath"] != nil {
            return AppMilestoneRecorder(delivery: .disabled, version: rawVersion, store: InMemoryAppMilestoneStateStore())
        }
        #if DEBUG
        // Debug builds never POST. They look up no region either, so an undecided
        // install shows no notice or prompt and records nothing, which keeps other QA
        // journeys and screenshots unchanged. The Settings switch still works (and
        // logs), and `-UITEST_ANALYTICS_REGION opt-in|opt-out` forces a rule with a
        // fresh in-memory state on every launch.
        let arguments = ProcessInfo.processInfo.arguments
        var override: AppMilestoneRegionRule?
        if let index = arguments.firstIndex(of: regionOverrideArgument), arguments.indices.contains(index + 1) {
            override = AppMilestoneRegionRule(rawValue: arguments[index + 1])
        }
        return AppMilestoneRecorder(
            delivery: .logOnly,
            version: rawVersion,
            store: override == nil ? FileAppMilestoneStateStore.live() : InMemoryAppMilestoneStateStore(),
            regionOverride: override
        )
        #else
        return AppMilestoneRecorder(
            delivery: .production,
            version: rawVersion,
            store: FileAppMilestoneStateStore.live(),
            sender: { await AppMilestoneNetwork.send($0) },
            regionLookup: { await AppMilestoneNetwork.region() }
        )
        #endif
    }

    // MARK: State

    /// The `consent` value for the next batch; nil when sharing is off.
    var consentBasis: String? {
        AppMilestoneConsent.basis(rule: regionRule, choice: choice)
    }

    var isSharing: Bool { consentBasis != nil }

    var welcomePresentation: AppMilestoneWelcomePresentation {
        guard delivery != .disabled else { return .none }
        return AppMilestoneConsent.welcome(rule: regionRule, regionResolved: regionResolved, choice: choice)
    }

    var pendingEvents: [AppMilestoneEvent] { state.queue }
    var recordedKeys: Set<String> { state.recorded }

    // MARK: Lifecycle

    /// Once per launch, from the first foreground scene: resolves the region,
    /// then sends what an earlier session left queued.
    func start() async {
        guard delivery != .disabled, !started else { return }
        started = true
        await resolveRegionIfNeeded()
        await flush()
    }

    func resolveRegionIfNeeded() async {
        // Without a lookup (debug builds) the region stays unknown: onboarding shows
        // nothing and an undecided user records nothing.
        guard !regionResolved, let regionLookup, !isLookingUp else { return }
        isLookingUp = true
        let rule = await regionLookup()
        isLookingUp = false
        // A failed lookup is not cached and counts as opt-in for the prompt; what was
        // reached so far keeps waiting for `retryRegionIfNeeded`.
        regionResolved = true
        if let rule { answerRegion(rule) }
    }

    /// When the app comes back to the foreground after a failed lookup: asks again,
    /// so a slow or offline first launch in an opt-out region still counts its first steps.
    func retryRegionIfNeeded() async {
        guard delivery != .disabled, regionResolved, regionRule == nil, let regionLookup, !isLookingUp else { return }
        isLookingUp = true
        let rule = await regionLookup()
        isLookingUp = false
        guard let rule, regionRule == nil else { return }
        answerRegion(rule)
        await flush()
    }

    private func answerRegion(_ rule: AppMilestoneRegionRule) {
        state.regionRule = rule
        persist()
        regionRule = rule
        let held = awaitingRegion
        awaitingRegion = []
        // Opt-out queues what waited; opt-in never counts it retroactively.
        if choice == .undecided && isSharing { held.forEach(enqueue) }
    }

    // MARK: Consent

    /// The onboarding prompt's Allow, or the Settings switch turned on.
    func allow() { setChoice(.allowed) }

    /// The onboarding prompt's No thanks, or the Settings switch turned off. Deletes the queue.
    func decline() { setChoice(.declined) }

    func setSharing(_ on: Bool) { on ? allow() : decline() }

    private func setChoice(_ newChoice: AppMilestoneChoice) {
        guard delivery != .disabled else { return }
        choice = newChoice
        state.choice = newChoice
        // Milestones reached before the decision never count retroactively (Allow on the
        // cover re-records it), whatever the region turns out to be.
        awaitingRegion = []
        if newChoice == .declined {
            state.queue = []
        }
        persist()
    }

    // MARK: Recording

    func record(_ name: AppMilestoneName, _ label: String = "") {
        let event = AppMilestoneEvent(name, label)
        guard delivery != .disabled else { return }
        guard event.isAllowed else {
            Self.logger.fault("Unknown milestone \(event.key, privacy: .public)")
            assertionFailure("Unknown milestone \(event.key)")
            return
        }
        if regionRule == nil && choice == .undecided {
            // Decide once the region is known (opt-out queues it, opt-in drops it); a
            // failed lookup keeps it waiting for the retry.
            if !awaitingRegion.contains(event) && !state.recorded.contains(event.key) {
                awaitingRegion.append(event)
            }
            return
        }
        guard isSharing else { return }
        enqueue(event)
    }

    /// Records the first export or import milestone for a success the review prompt also sees.
    func recordSuccess(_ source: AppReviewPromptSuccess) {
        guard let name = AppMilestoneLabels.success(source) else { return }
        record(name)
        Task { await flush() }
    }

    private func enqueue(_ event: AppMilestoneEvent) {
        guard !state.recorded.contains(event.key), state.queue.count < Self.queueLimit else { return }
        state.recorded.insert(event.key)
        state.queue.append(event)
        persist()
    }

    // MARK: Delivery

    /// Sends the queue in batches of at most 20. 204 clears a batch, 400 drops
    /// it, any other result keeps the rest for the next trigger. No retry loop.
    func flush() async {
        guard delivery != .disabled, !isFlushing, consentBasis != nil else { return }
        isFlushing = true
        defer { isFlushing = false }
        while !state.queue.isEmpty, let consent = consentBasis {
            let batch = Array(state.queue.prefix(Self.batchLimit))
            guard let version else {
                // A suffixed version is never sent; log once and keep nothing.
                Self.logger.info("Milestones not sent: version is not MAJOR.MINOR[.PATCH]")
                if delivery == .logOnly { log(batch, consent: consent, version: "unsendable") }
                remove(batch)
                continue
            }
            if delivery == .logOnly {
                log(batch, consent: consent, version: version)
                remove(batch)
                continue
            }
            let payload = AppMilestonePayload(consent: consent, platform: platform, version: version, events: batch)
            guard let body = try? JSONEncoder().encode(payload) else { return }
            let backgroundTask = UIApplication.shared.beginBackgroundTask(withName: "AppMilestones")
            let status = await sender(body)
            if backgroundTask != .invalid { UIApplication.shared.endBackgroundTask(backgroundTask) }
            switch status {
            case 204, 400: remove(batch)
            default: return
            }
        }
    }

    private func remove(_ batch: [AppMilestoneEvent]) {
        state.queue.removeFirst(min(batch.count, state.queue.count))
        persist()
    }

    private func log(_ batch: [AppMilestoneEvent], consent: String, version: String) {
        let payload = AppMilestonePayload(consent: consent, platform: platform, version: version, events: batch)
        lastLoggedPayload = payload
        let json = (try? JSONEncoder().encode(payload)).flatMap { String(data: $0, encoding: .utf8) } ?? ""
        Self.logger.notice("App milestones (not sent, log-only): \(json, privacy: .public)")
    }

    private func persist() {
        guard delivery != .disabled else { return }
        store.save(state)
    }
}
