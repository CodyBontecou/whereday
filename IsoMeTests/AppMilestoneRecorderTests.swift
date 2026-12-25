import XCTest
@testable import IsoMe

/// Anonymous setup counts (docs/analytics/app-milestones.md).
@MainActor
final class AppMilestoneRecorderTests: XCTestCase {
    private final class SentBodies {
        var bodies: [Data] = []
        var statuses: [Int?] = []
        func next() -> Int? { statuses.isEmpty ? 204 : statuses.removeFirst() }
    }

    private func makeRecorder(
        delivery: AppMilestoneRecorder.Delivery = .production,
        version: String? = "2.1.0",
        state: AppMilestoneState = AppMilestoneState(),
        region: AppMilestoneRegionRule? = .optOut,
        lookup: AppMilestoneRegionLookup? = nil,
        sent: SentBodies = SentBodies()
    ) -> (AppMilestoneRecorder, InMemoryAppMilestoneStateStore) {
        let store = InMemoryAppMilestoneStateStore(state)
        let recorder = AppMilestoneRecorder(
            delivery: delivery,
            version: version,
            store: store,
            sender: { body in
                sent.bodies.append(body)
                return sent.next()
            },
            regionLookup: lookup,
            regionOverride: lookup == nil ? region : nil
        )
        return (recorder, store)
    }

    // MARK: Consent

    func testConsentBasisForEveryRegionAndChoice() {
        let rules: [AppMilestoneRegionRule?] = [.optOut, .optIn, nil]
        for rule in rules {
            XCTAssertEqual(AppMilestoneConsent.basis(rule: rule, choice: .allowed), "explicit")
            XCTAssertNil(AppMilestoneConsent.basis(rule: rule, choice: .declined))
        }
        XCTAssertEqual(AppMilestoneConsent.basis(rule: .optOut, choice: .undecided), "default")
        XCTAssertNil(AppMilestoneConsent.basis(rule: .optIn, choice: .undecided))
        // An unknown region (failed lookup) is opt-in.
        XCTAssertNil(AppMilestoneConsent.basis(rule: nil, choice: .undecided))
    }

    func testWelcomePresentation() {
        XCTAssertEqual(AppMilestoneConsent.welcome(rule: .optOut, regionResolved: true, choice: .undecided), .notice)
        XCTAssertEqual(AppMilestoneConsent.welcome(rule: .optIn, regionResolved: true, choice: .undecided), .prompt)
        XCTAssertEqual(AppMilestoneConsent.welcome(rule: nil, regionResolved: true, choice: .undecided), .prompt)
        XCTAssertEqual(AppMilestoneConsent.welcome(rule: nil, regionResolved: false, choice: .undecided), .none)
        XCTAssertEqual(AppMilestoneConsent.welcome(rule: .optIn, regionResolved: true, choice: .allowed), .none)
        XCTAssertEqual(AppMilestoneConsent.welcome(rule: .optOut, regionResolved: true, choice: .declined), .none)
    }

    func testRegionResponseParsing() {
        XCTAssertEqual(AppMilestoneRegionRule.parse(Data(#"{"rule":"opt-in"}"#.utf8)), .optIn)
        XCTAssertEqual(AppMilestoneRegionRule.parse(Data(#"{"rule":"opt-out"}"#.utf8)), .optOut)
        XCTAssertNil(AppMilestoneRegionRule.parse(Data(#"{"rule":"maybe"}"#.utf8)))
        XCTAssertNil(AppMilestoneRegionRule.parse(Data("not json".utf8)))
    }

    func testOptInRegionRecordsNothingUntilAllow() async {
        let sent = SentBodies()
        let (recorder, _) = makeRecorder(region: .optIn, sent: sent)
        XCTAssertFalse(recorder.isSharing)
        XCTAssertEqual(recorder.welcomePresentation, .prompt)
        recorder.record(.onboardingStep, "cover")
        XCTAssertTrue(recorder.pendingEvents.isEmpty)
        XCTAssertTrue(recorder.recordedKeys.isEmpty)

        recorder.allow()
        XCTAssertEqual(recorder.consentBasis, "explicit")
        XCTAssertEqual(recorder.welcomePresentation, .none)
        recorder.record(.onboardingStep, "intent")
        XCTAssertEqual(recorder.pendingEvents, [AppMilestoneEvent(.onboardingStep, "intent")])
        await recorder.flush()
        XCTAssertEqual(sent.bodies.count, 1)
    }

    func testDeclineClearsQueueAndStopsRecording() {
        let (recorder, store) = makeRecorder(region: .optOut)
        recorder.record(.onboardingStep, "cover")
        XCTAssertEqual(recorder.pendingEvents.count, 1)
        recorder.decline()
        XCTAssertTrue(recorder.pendingEvents.isEmpty)
        XCTAssertEqual(store.state.choice, .declined)
        XCTAssertTrue(store.state.queue.isEmpty)
        recorder.record(.onboardingStep, "intent")
        XCTAssertTrue(recorder.pendingEvents.isEmpty)
        // Turning it back on in Settings is an explicit choice.
        recorder.setSharing(true)
        XCTAssertEqual(recorder.consentBasis, "explicit")
    }

    func testMilestonesReachedDuringRegionLookupFollowTheAnswer() async {
        let (optOut, _) = makeRecorder(lookup: { .optOut })
        optOut.record(.onboardingStep, "cover")
        XCTAssertTrue(optOut.pendingEvents.isEmpty)
        await optOut.resolveRegionIfNeeded()
        XCTAssertEqual(optOut.pendingEvents, [AppMilestoneEvent(.onboardingStep, "cover")])

        let (failed, store) = makeRecorder(lookup: { nil })
        failed.record(.onboardingStep, "cover")
        await failed.resolveRegionIfNeeded()
        XCTAssertTrue(failed.pendingEvents.isEmpty)
        XCTAssertEqual(failed.welcomePresentation, .prompt)
        // A failed lookup is not cached.
        XCTAssertNil(store.state.regionRule)
    }

    func testFailedLookupKeepsMilestonesWaitingForTheRetry() async {
        var answer: AppMilestoneRegionRule?
        let sent = SentBodies()
        let (recorder, store) = makeRecorder(lookup: { answer }, sent: sent)
        recorder.record(.onboardingStep, "cover")
        await recorder.resolveRegionIfNeeded()
        recorder.record(.onboardingStep, "intent")
        XCTAssertTrue(recorder.pendingEvents.isEmpty, "nothing is queued while the region is unknown")
        XCTAssertEqual(recorder.welcomePresentation, .prompt)

        await recorder.retryRegionIfNeeded()
        XCTAssertNil(store.state.regionRule, "a second failure keeps waiting")
        XCTAssertTrue(sent.bodies.isEmpty)

        answer = .optOut
        await recorder.retryRegionIfNeeded()
        XCTAssertEqual(store.state.regionRule, .optOut)
        XCTAssertEqual(recorder.welcomePresentation, .notice)
        XCTAssertEqual(sent.bodies.count, 1, "the retry sends what waited")
        let payload = try? JSONDecoder().decode(AppMilestonePayload.self, from: sent.bodies[0])
        XCTAssertEqual(payload?.events, [AppMilestoneEvent(.onboardingStep, "cover"), AppMilestoneEvent(.onboardingStep, "intent")])
    }

    func testRetryInAnOptInRegionDropsWhatWaited() async {
        var answer: AppMilestoneRegionRule?
        let (recorder, _) = makeRecorder(lookup: { answer })
        await recorder.resolveRegionIfNeeded()
        recorder.record(.onboardingStep, "cover")
        answer = .optIn
        await recorder.retryRegionIfNeeded()
        recorder.allow()
        XCTAssertTrue(recorder.pendingEvents.isEmpty, "nothing counts retroactively in an opt-in region")
        XCTAssertFalse(recorder.recordedKeys.contains(AppMilestoneEvent(.onboardingStep, "cover").key))
    }

    func testChoiceBeforeTheRegionAnswerDropsWhatWaited() async {
        let (recorder, _) = makeRecorder(lookup: { .optOut })
        recorder.record(.onboardingStep, "cover")
        recorder.allow()
        await recorder.resolveRegionIfNeeded()
        XCTAssertTrue(recorder.pendingEvents.isEmpty, "like Android: a decision never counts earlier milestones")
        recorder.record(.onboardingStep, "intent")
        XCTAssertEqual(recorder.pendingEvents, [AppMilestoneEvent(.onboardingStep, "intent")])
    }

    func testRetryDoesNothingOnceTheRegionIsKnown() async {
        let (recorder, _) = makeRecorder(lookup: { .optIn })
        await recorder.resolveRegionIfNeeded()
        let (cached, _) = makeRecorder(state: AppMilestoneState(regionRule: .optOut), lookup: { XCTFail("asked again"); return nil })
        await cached.retryRegionIfNeeded()
        XCTAssertEqual(recorder.regionRule, .optIn)
    }

    func testSuccessfulRegionLookupIsCached() async {
        let (recorder, store) = makeRecorder(lookup: { .optIn })
        await recorder.resolveRegionIfNeeded()
        XCTAssertEqual(store.state.regionRule, .optIn)
        let reloaded = AppMilestoneRecorder(delivery: .production, version: "4.1", store: store, regionLookup: { XCTFail("asked again"); return nil })
        await reloaded.resolveRegionIfNeeded()
        XCTAssertEqual(reloaded.regionRule, .optIn)
    }

    // MARK: Once per install and queue

    func testEachPairIsRecordedOncePerInstall() async {
        let sent = SentBodies()
        let (recorder, store) = makeRecorder(sent: sent)
        recorder.record(.finalOffer, "trial")
        recorder.record(.finalOffer, "trial")
        recorder.record(.finalOffer, "loading")
        XCTAssertEqual(recorder.pendingEvents.count, 2)
        await recorder.flush()
        XCTAssertTrue(recorder.pendingEvents.isEmpty)

        recorder.record(.finalOffer, "trial")
        XCTAssertTrue(recorder.pendingEvents.isEmpty)
        // A new launch reads the same install state.
        let relaunched = AppMilestoneRecorder(delivery: .production, version: "4.1.2", store: store, regionOverride: .optOut)
        relaunched.record(.finalOffer, "trial")
        XCTAssertTrue(relaunched.pendingEvents.isEmpty)
        XCTAssertEqual(store.state.recorded, ["final_offer|trial", "final_offer|loading"])
    }

    func testQueueIsCappedAtFifty() {
        var state = AppMilestoneState()
        state.queue = (0..<AppMilestoneRecorder.queueLimit).map { AppMilestoneEvent(name: "synthetic", label: "\($0)") }
        let (recorder, _) = makeRecorder(state: state)
        recorder.record(.firstExport)
        XCTAssertEqual(recorder.pendingEvents.count, 50)
        // Not marked as recorded, so it can still be counted once the queue drains.
        XCTAssertFalse(recorder.recordedKeys.contains("first_export|"))
    }

    func testUnknownPairsAreNotAllowed() {
        XCTAssertTrue(AppMilestoneEvent(.firstExport).isAllowed)
        XCTAssertTrue(AppMilestoneEvent(.locationAccess, "while_using").isAllowed)
        XCTAssertFalse(AppMilestoneEvent(.firstExport, "x").isAllowed)
        XCTAssertFalse(AppMilestoneEvent(.paywallView, "onboarding").isAllowed)
        XCTAssertFalse(AppMilestoneEvent(name: "install", label: "").isAllowed)
    }

    // MARK: Delivery

    func testPayloadHasExactlyTheContractKeys() async throws {
        let sent = SentBodies()
        let (recorder, _) = makeRecorder(version: "4.1", sent: sent)
        recorder.record(.onboardingStep, "tonight")
        recorder.record(.firstExport)
        await recorder.flush()

        let body = try XCTUnwrap(sent.bodies.first)
        let json = try XCTUnwrap(JSONSerialization.jsonObject(with: body) as? [String: Any])
        XCTAssertEqual(Set(json.keys), ["consent", "platform", "version", "events"])
        XCTAssertEqual(json["consent"] as? String, "default")
        XCTAssertEqual(json["platform"] as? String, "ios")
        XCTAssertEqual(json["version"] as? String, "4.1")
        let events = try XCTUnwrap(json["events"] as? [[String: Any]])
        XCTAssertEqual(events.count, 2)
        for event in events { XCTAssertEqual(Set(event.keys), ["name", "label"]) }
        XCTAssertEqual(events[0]["name"] as? String, "onboarding_step")
        XCTAssertEqual(events[0]["label"] as? String, "tonight")
        XCTAssertEqual(events[1]["name"] as? String, "first_export")
        XCTAssertEqual(events[1]["label"] as? String, "")
    }

    func testResponseHandling() async {
        let sent = SentBodies()
        let (recorder, _) = makeRecorder(sent: sent)
        recorder.record(.onboardingStep, "cover")

        sent.statuses = [500]
        await recorder.flush()
        XCTAssertEqual(recorder.pendingEvents.count, 1, "server error keeps the queue")

        sent.statuses = [nil]
        await recorder.flush()
        XCTAssertEqual(recorder.pendingEvents.count, 1, "no response keeps the queue")

        sent.statuses = [400]
        await recorder.flush()
        XCTAssertTrue(recorder.pendingEvents.isEmpty, "400 drops the batch")

        recorder.record(.onboardingStep, "intent")
        sent.statuses = [204]
        await recorder.flush()
        XCTAssertTrue(recorder.pendingEvents.isEmpty, "204 clears the batch")
        XCTAssertEqual(sent.bodies.count, 4)
    }

    func testBatchesHoldAtMostTwentyEvents() async throws {
        var state = AppMilestoneState()
        state.queue = (0..<25).map { AppMilestoneEvent(name: "synthetic", label: "\($0)") }
        let sent = SentBodies()
        let (recorder, _) = makeRecorder(state: state, sent: sent)
        await recorder.flush()
        XCTAssertEqual(sent.bodies.count, 2)
        let first = try JSONDecoder().decode(AppMilestonePayload.self, from: sent.bodies[0])
        let second = try JSONDecoder().decode(AppMilestonePayload.self, from: sent.bodies[1])
        XCTAssertEqual(first.events.count, 20)
        XCTAssertEqual(second.events.count, 5)
        XCTAssertTrue(recorder.pendingEvents.isEmpty)
    }

    func testSuffixedVersionIsNeverSent() async {
        let sent = SentBodies()
        let (recorder, _) = makeRecorder(version: "4.1.2-e2e", sent: sent)
        recorder.record(.onboardingStep, "cover")
        await recorder.flush()
        XCTAssertTrue(sent.bodies.isEmpty)
    }

    func testLogOnlyDeliveryNeverCallsTheSender() async {
        let sent = SentBodies()
        let (recorder, _) = makeRecorder(delivery: .logOnly, sent: sent)
        recorder.record(.onboardingStep, "cover")
        await recorder.flush()
        XCTAssertTrue(sent.bodies.isEmpty)
        XCTAssertEqual(recorder.lastLoggedPayload?.events, [AppMilestoneEvent(.onboardingStep, "cover")])
        XCTAssertTrue(recorder.pendingEvents.isEmpty)
    }

    func testDisabledDeliveryRecordsNothing() async {
        let sent = SentBodies()
        let (recorder, store) = makeRecorder(delivery: .disabled, sent: sent)
        recorder.record(.onboardingStep, "cover")
        recorder.allow()
        await recorder.flush()
        XCTAssertTrue(sent.bodies.isEmpty)
        XCTAssertEqual(store.state, AppMilestoneState())
        XCTAssertEqual(recorder.welcomePresentation, .none)
    }

    func testVersionFilter() {
        XCTAssertEqual(AppMilestoneLabels.sendableVersion("4.1"), "4.1")
        XCTAssertEqual(AppMilestoneLabels.sendableVersion("4.1.2"), "4.1.2")
        XCTAssertEqual(AppMilestoneLabels.sendableVersion("100.200.300"), "100.200.300")
        for bad in ["4", "4.1.2.3", "4.1-e2e", "4.1.2-debug", "v4.1", "1000.1", "4.1 ", "", "4..1"] {
            XCTAssertNil(AppMilestoneLabels.sendableVersion(bad), bad)
        }
        XCTAssertNil(AppMilestoneLabels.sendableVersion(nil))
    }

    // MARK: Storage

    func testFileStoreRoundTripsAndIsExcludedFromBackup() throws {
        let directory = FileManager.default.temporaryDirectory
            .appendingPathComponent("AppMilestoneTests-\(UUID().uuidString)", isDirectory: true)
        defer { try? FileManager.default.removeItem(at: directory) }
        let store = FileAppMilestoneStateStore(directory: directory)
        XCTAssertEqual(store.load(), AppMilestoneState())

        var state = AppMilestoneState()
        state.regionRule = .optOut
        state.choice = .allowed
        state.recorded = ["first_export|"]
        state.queue = [AppMilestoneEvent(.firstExport)]
        store.save(state)
        XCTAssertEqual(FileAppMilestoneStateStore(directory: directory).load(), state)

        let values = try directory.resourceValues(forKeys: [.isExcludedFromBackupKey])
        XCTAssertEqual(values.isExcludedFromBackup, true)
        let fileValues = try store.fileURL.resourceValues(forKeys: [.isExcludedFromBackupKey])
        XCTAssertEqual(fileValues.isExcludedFromBackup, true)
    }

    func testUnknownNamesAndLabelsCannotBeQueued() {
        // Debug builds assert on an unknown pair; this checks the guard data, not the assertion.
        XCTAssertFalse(AppMilestoneEvent(.onboardingStep, "permission").isAllowed)
        XCTAssertFalse(AppMilestoneEvent(.firstPlace, "home").isAllowed, "place kinds are never labels")
        XCTAssertFalse(AppMilestoneEvent(name: "first_place", label: "Home").isAllowed)
    }

    func testEveryLabelMatchesTheWirePattern() {
        let name = try! NSRegularExpression(pattern: "^[a-z][a-z0-9_]{0,39}$")
        let label = try! NSRegularExpression(pattern: "^[a-z0-9_]{0,40}$")
        func matches(_ regex: NSRegularExpression, _ text: String) -> Bool {
            regex.firstMatch(in: text, range: NSRange(text.startIndex..., in: text)) != nil
        }
        XCTAssertEqual(AppMilestoneName.allCases.count, 15)
        for milestone in AppMilestoneName.allCases {
            XCTAssertTrue(matches(name, milestone.rawValue), milestone.rawValue)
            for value in milestone.allowedLabels { XCTAssertTrue(matches(label, value), "\(milestone.rawValue)|\(value)") }
        }
    }

    // MARK: Label mappings

    func testOnboardingStepLabels() {
        let expected: [OnboardingStep: String] = [
            .cover: "cover", .intent: "intent", .scrub: "scrub", .pen: "pen", .permission: "location",
            .stamp: "stamp", .backfill: "backfill", .glance: "glance", .export: "export", .tonight: "tonight",
        ]
        XCTAssertEqual(Set(expected.keys), Set(OnboardingStep.allCases))
        for (step, label) in expected {
            XCTAssertEqual(AppMilestoneLabels.onboardingStep(step), label)
            XCTAssertTrue(AppMilestoneEvent(.onboardingStep, label).isAllowed)
        }
    }

    func testIntentRecordingAndLocationLabels() {
        XCTAssertEqual(AppMilestoneLabels.intents([]), ["none"])
        XCTAssertEqual(AppMilestoneLabels.intents([.notes, .days]), ["days", "notes"])
        XCTAssertEqual(AppMilestoneLabels.intents(Set(OnboardingIntent.allCases)), ["days", "countries", "routes", "notes"])
        XCTAssertEqual(AppMilestoneLabels.recordingDetail(.places), "places")
        XCTAssertEqual(AppMilestoneLabels.recordingDetail(.routes), "routes")
        XCTAssertEqual(AppMilestoneLabels.recordingDetail(.everyStep), "every_step")
        XCTAssertEqual(AppMilestoneLabels.locationAccess(.always), "always")
        XCTAssertEqual(AppMilestoneLabels.locationAccess(.whileUsing), "while_using")
        XCTAssertEqual(AppMilestoneLabels.locationAccess(.denied), "denied")
        XCTAssertEqual(AppMilestoneLabels.locationAccess(.notDetermined), "skipped")
        for intent in OnboardingIntent.allCases {
            XCTAssertTrue(AppMilestoneEvent(.onboardingIntent, intent.rawValue).isAllowed)
        }
    }

    func testStampPhotoAndDoneLabels() {
        XCTAssertEqual(AppMilestoneLabels.firstPlace(saved: true, hadFix: true), "saved")
        XCTAssertEqual(AppMilestoneLabels.firstPlace(saved: false, hadFix: true), "skipped")
        XCTAssertEqual(AppMilestoneLabels.firstPlace(saved: false, hadFix: false), "no_fix")
        XCTAssertEqual(AppMilestoneLabels.photoMatching(enabled: true, accessDenied: false), "on")
        XCTAssertEqual(AppMilestoneLabels.photoMatching(enabled: false, accessDenied: false), "off")
        XCTAssertEqual(AppMilestoneLabels.photoMatching(enabled: false, accessDenied: true), "denied")
        XCTAssertEqual(AppMilestoneLabels.onboardingDone(startsTracking: true, opensImport: false), "recording")
        XCTAssertEqual(AppMilestoneLabels.onboardingDone(startsTracking: false, opensImport: false), "no_location")
        XCTAssertEqual(AppMilestoneLabels.onboardingDone(startsTracking: true, opensImport: true), "import")
    }

    func testFinalOfferLabels() {
        XCTAssertEqual(AppMilestoneLabels.finalOffer(route: .startDay, hasProducts: false, trialEligible: false), "has_access")
        XCTAssertEqual(AppMilestoneLabels.finalOffer(route: .checking, hasProducts: true, trialEligible: true), "loading")
        XCTAssertEqual(AppMilestoneLabels.finalOffer(route: .freeWeek, hasProducts: false, trialEligible: true), "loading")
        XCTAssertEqual(AppMilestoneLabels.finalOffer(route: .freeWeek, hasProducts: true, trialEligible: true), "trial")
        XCTAssertEqual(AppMilestoneLabels.finalOffer(route: .freeWeek, hasProducts: true, trialEligible: false), "subscribe")
    }

    func testPlanLabels() {
        let expected: [IsoMePurchaseOption: String] = [
            .individualYearly: "yearly", .individualWeekly: "weekly", .individual: "lifetime",
            .familyYearly: "family_yearly", .familyWeekly: "family_weekly", .family: "family_lifetime",
            .familyUpgrade: "family_upgrade",
        ]
        XCTAssertEqual(Set(expected.keys), Set(IsoMePurchaseOption.allCases))
        for (option, label) in expected {
            XCTAssertEqual(AppMilestoneLabels.plan(option), label)
            XCTAssertTrue(AppMilestoneEvent(.purchaseTap, label).isAllowed)
            XCTAssertTrue(AppMilestoneEvent(.paywallDone, label).isAllowed)
        }
        XCTAssertTrue(AppMilestoneEvent(.purchaseDone, "restored").isAllowed)
        XCTAssertFalse(AppMilestoneEvent(.purchaseTap, "restored").isAllowed)
    }

    func testPaywallContextLabels() {
        XCTAssertEqual(AppMilestoneLabels.paywallView(.onboarding, isRequired: true), "gate")
        XCTAssertEqual(AppMilestoneLabels.paywallView(.onboarding, isRequired: false), "recording")
        XCTAssertEqual(AppMilestoneLabels.paywallView(.export, isRequired: false), "export")
        XCTAssertEqual(AppMilestoneLabels.paywallView(.settings, isRequired: false), "settings")
        XCTAssertEqual(AppMilestoneLabels.paywallView(.webhook, isRequired: false), "webhook")
        for context in PaywallContext.allCases {
            for required in [true, false] {
                XCTAssertTrue(AppMilestoneEvent(.paywallView, AppMilestoneLabels.paywallView(context, isRequired: required)).isAllowed)
            }
        }
    }

    func testSuccessMapping() {
        for source in AppReviewPromptSuccess.allCases {
            switch source {
            case .countryDaysExport, .folderExport, .obsidianExport, .shareExport, .outingExport:
                XCTAssertEqual(AppMilestoneLabels.success(source), .firstExport)
            case .historyImport:
                XCTAssertEqual(AppMilestoneLabels.success(source), .firstImport)
            case .purchase, .visitConfirmed, .monthRecap, .backupBeforeClear, .scheduledExport:
                XCTAssertNil(AppMilestoneLabels.success(source))
            }
        }
    }

    func testOnboardingCheckoutRecordsTapAndDone() async {
        var recorded: [String] = []
        let checkout = OnboardingCheckout(
            purchase: { _ in .succeeded },
            restore: { .restored },
            expiration: { nil },
            scheduleTrialReminder: {},
            applyRecap: { _ in },
            recordMilestone: { name, label in recorded.append("\(name.rawValue)|\(label)") }
        )
        await checkout.buy(.individualYearly, startsTrial: true)
        XCTAssertEqual(recorded, ["purchase_tap|yearly", "purchase_done|yearly"])

        let cancelled = OnboardingCheckout(
            purchase: { _ in .cancelled }, restore: { .restored }, expiration: { nil },
            scheduleTrialReminder: {}, applyRecap: { _ in },
            recordMilestone: { name, label in recorded.append("\(name.rawValue)|\(label)") }
        )
        recorded = []
        await cancelled.buy(.individual, startsTrial: false)
        XCTAssertEqual(recorded, ["purchase_tap|lifetime"])
        await cancelled.restorePurchases()
        XCTAssertEqual(recorded, ["purchase_tap|lifetime", "purchase_done|restored"])
    }

    func testRetiredAnalyticsCleanupStillRuns() {
        let defaults = UserDefaults(suiteName: "AppMilestoneTests-\(UUID().uuidString)")!
        defaults.set("id", forKey: "onboarding.analytics.install_id.v1")
        defaults.set(Data(), forKey: "onboarding.analytics.queue.v1")
        RetiredAnalyticsCleanup.run(defaults: defaults)
        XCTAssertNil(defaults.object(forKey: "onboarding.analytics.install_id.v1"))
        XCTAssertNil(defaults.object(forKey: "onboarding.analytics.queue.v1"))
    }
}
