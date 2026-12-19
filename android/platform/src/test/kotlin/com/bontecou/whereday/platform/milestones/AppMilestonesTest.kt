package com.bontecou.whereday.platform.milestones

import com.bontecou.whereday.billing.StorePlan
import com.bontecou.whereday.domain.ReviewSuccess
import com.bontecou.whereday.platform.PurchaseSource
import com.google.gson.JsonParser
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** The recorder on [Dispatchers.Unconfined]: every call finishes before it returns unless a fake suspends. */
class AppMilestonesTest {
    private class FakeTransport(var status:Int=204,override val logsOnly:Boolean=false):MilestoneTransport {
        val bodies=mutableListOf<String>()
        override suspend fun post(body:String):Int {bodies+=body;return status}
        fun pairs()=bodies.flatMap {body->JsonParser.parseString(body).asJsonObject["events"].asJsonArray.map {it.asJsonObject.let {e->e["name"].asString to e["label"].asString}}}
        fun consents()=bodies.map {JsonParser.parseString(it).asJsonObject["consent"].asString}
    }

    private fun recorder(store:MilestoneStore=InMemoryMilestoneStore(),region:RegionSource?=RegionSource {RegionRule.optOut},
        transport:MilestoneTransport=FakeTransport(),version:String?="3.4.1")=
        AppMilestones(store,region,transport,version,CoroutineScope(SupervisorJob()+Dispatchers.Unconfined),Dispatchers.Unconfined)

    @Test fun optOutRegionRecordsByDefaultAndSendsOnFlush() {
        val transport=FakeTransport()
        val milestones=recorder(transport=transport)
        milestones.start()
        assertEquals(WelcomeConsent.notice,milestones.consent.value.welcome)
        milestones.record(MilestoneName.onboardingStep,"cover")
        milestones.record(MilestoneName.onboardingStep,"cover")
        milestones.record(MilestoneName.firstPlace,"saved")
        milestones.flush()
        assertEquals(listOf("onboarding_step" to "cover","first_place" to "saved"),transport.pairs())
        assertEquals(listOf("default"),transport.consents())
        assertTrue(milestones.pending.isEmpty())
        // Once per install: a later session never re-sends it.
        milestones.record(MilestoneName.onboardingStep,"cover");milestones.flush()
        assertEquals(1,transport.bodies.size)
    }

    @Test fun optInRegionRecordsNothingUntilAllowAndAllowCountsTheCover() {
        val transport=FakeTransport()
        val milestones=recorder(region={RegionRule.optIn},transport=transport)
        milestones.start()
        assertEquals(WelcomeConsent.prompt,milestones.consent.value.welcome)
        milestones.record(MilestoneName.onboardingStep,"cover");milestones.flush()
        assertTrue(transport.bodies.isEmpty());assertTrue(milestones.pending.isEmpty())
        milestones.allow()
        assertEquals(WelcomeConsent.none,milestones.consent.value.welcome)
        // The cover was seen before Allow and was not kept: the onboarding re-records it after Allow.
        milestones.record(MilestoneName.onboardingStep,"cover")
        milestones.record(MilestoneName.onboardingStep,"intent");milestones.flush()
        assertEquals(listOf("onboarding_step" to "cover","onboarding_step" to "intent"),transport.pairs())
        assertEquals(listOf("explicit"),transport.consents())
    }

    @Test fun declineAndTheSwitchTurnedOffDeleteTheQueue() {
        val transport=FakeTransport(status=503)
        val store=InMemoryMilestoneStore()
        val milestones=recorder(store=store,transport=transport)
        milestones.start()
        milestones.record(MilestoneName.onboardingStep,"cover");milestones.flush()
        assertEquals(1,store.queue.size)
        milestones.setSharing(false)
        assertTrue(store.queue.isEmpty())
        assertEquals(SharingChoice.declined,store.choice)
        milestones.record(MilestoneName.onboardingStep,"intent");milestones.flush()
        assertTrue(store.queue.isEmpty())
        milestones.setSharing(true)
        assertEquals("explicit",milestones.consent.value.basis)
    }

    @Test fun aFailedRegionLookupIsOptInAndAskedAgainNextLaunch() {
        val store=InMemoryMilestoneStore()
        var asks=0
        recorder(store=store,region={asks++;null}).apply {start()}.also {
            assertEquals(WelcomeConsent.prompt,it.consent.value.welcome)
            it.record(MilestoneName.onboardingStep,"cover")
            assertTrue(it.pending.isEmpty())
        }
        assertNull(store.regionRule)
        recorder(store=store,region={asks++;RegionRule.optOut}).start()
        assertEquals(2,asks);assertEquals(RegionRule.optOut,store.regionRule)
        // A cached answer is not asked for again.
        recorder(store=store,region={asks++;RegionRule.optIn}).start()
        assertEquals(2,asks)
    }

    @Test fun aFailedLookupKeepsMilestonesWaitingAndTheForegroundRetryCountsThemInOptOutRegions() {
        for((rule,expected) in listOf(RegionRule.optOut to listOf("onboarding_step" to "cover","onboarding_step" to "intent"),RegionRule.optIn to emptyList())) {
            var answer:RegionRule?=null
            var asks=0
            val transport=FakeTransport()
            val store=InMemoryMilestoneStore()
            val milestones=recorder(store=store,region={asks++;answer},transport=transport)
            milestones.retryRegion() // before start(): nothing to retry yet
            assertEquals(0,asks)
            milestones.start()
            assertEquals(WelcomeConsent.prompt,milestones.consent.value.welcome)
            milestones.record(MilestoneName.onboardingStep,"cover")
            milestones.retryRegion() // still no answer
            milestones.record(MilestoneName.onboardingStep,"intent")
            assertTrue(store.queue.isEmpty());assertTrue(transport.bodies.isEmpty())
            assertEquals(2,asks)
            answer=rule
            milestones.retryRegion()
            assertEquals(rule,store.regionRule)
            assertEquals("$rule",expected,transport.pairs())
            milestones.retryRegion() // known now: not asked again
            assertEquals(3,asks)
        }
    }

    @Test fun aDecisionDropsWhatWaitedForAFailedLookup() {
        var answer:RegionRule?=null
        val store=InMemoryMilestoneStore()
        val milestones=recorder(store=store,region={answer},transport=FakeTransport(status=503))
        milestones.start()
        milestones.record(MilestoneName.onboardingStep,"cover")
        milestones.allow()
        answer=RegionRule.optOut
        milestones.retryRegion()
        assertTrue(store.queue.isEmpty())
    }

    @Test fun milestonesBeforeTheRegionAnswerWaitAndCountOnlyInOptOutRegions() = runBlocking {
        for((rule,expected) in listOf(RegionRule.optOut to 1,RegionRule.optIn to 0)) {
            val answer=CompletableDeferred<RegionRule?>()
            val store=InMemoryMilestoneStore()
            val milestones=recorder(store=store,region={answer.await()},transport=FakeTransport(status=503))
            milestones.start()
            assertTrue(milestones.consent.value.waiting)
            assertEquals(WelcomeConsent.none,milestones.consent.value.welcome)
            milestones.record(MilestoneName.onboardingStep,"cover")
            assertTrue(store.queue.isEmpty())
            answer.complete(rule)
            assertEquals("$rule",expected,store.queue.size)
        }
    }

    @Test fun aDecisionBeforeTheRegionAnswerSkipsTheWait() = runBlocking {
        val answer=CompletableDeferred<RegionRule?>()
        val store=InMemoryMilestoneStore()
        val milestones=recorder(store=store,region={answer.await()},transport=FakeTransport(status=503))
        milestones.start()
        milestones.allow()
        milestones.record(MilestoneName.onboardingStep,"cover")
        assertEquals(1,store.queue.size)
        answer.complete(RegionRule.optIn);Unit
    }

    @Test fun debugBuildsLookUpNothingAndShowNothingUnlessQaForcesARule() {
        val transport=FakeTransport(logsOnly=true)
        val milestones=recorder(region=null,transport=transport,version="3.4.1-mapqa")
        milestones.start()
        assertEquals(WelcomeConsent.none,milestones.consent.value.welcome)
        milestones.record(MilestoneName.onboardingStep,"cover");milestones.flush()
        assertTrue(transport.bodies.isEmpty())
        milestones.applyTestRegion(RegionRule.optOut)
        assertEquals(WelcomeConsent.notice,milestones.consent.value.welcome)
        milestones.record(MilestoneName.onboardingStep,"cover");milestones.flush()
        // Logged, never posted: the log shows the marketing version behind the -mapqa suffix.
        assertEquals(listOf("onboarding_step" to "cover"),transport.pairs())
        assertEquals("3.4.1",JsonParser.parseString(transport.bodies.single()).asJsonObject["version"].asString)
    }

    @Test fun aTestRegionStartsFromAFreshInstall() {
        val store=InMemoryMilestoneStore()
        val milestones=recorder(store=store,region=null,transport=FakeTransport(status=503))
        milestones.allow();milestones.record(MilestoneName.onboardingStep,"cover")
        assertEquals(1,store.recorded.size)
        milestones.applyTestRegion(RegionRule.optIn)
        assertEquals(SharingChoice.undecided,store.choice)
        assertTrue(store.recorded.isEmpty());assertTrue(store.queue.isEmpty())
        assertEquals(WelcomeConsent.prompt,milestones.consent.value.welcome)
    }

    @Test fun releaseBuildsWithAnUnsendableVersionKeepTheQueue() {
        val transport=FakeTransport()
        val milestones=recorder(transport=transport,version="3.4.1-scrawl")
        milestones.start();milestones.record(MilestoneName.firstExport);milestones.flush()
        assertTrue(transport.bodies.isEmpty())
        assertEquals(1,milestones.pending.size)
    }

    @Test fun deliveryResultsAndBatching() {
        val transport=FakeTransport(status=500)
        val store=InMemoryMilestoneStore()
        val milestones=recorder(store=store,transport=transport)
        milestones.start()
        MilestoneName.onboardingStep.labels.forEach {milestones.record(MilestoneName.onboardingStep,it)}
        MilestoneName.onboardingIntent.labels.forEach {milestones.record(MilestoneName.onboardingIntent,it)}
        MilestoneName.paywallView.labels.forEach {milestones.record(MilestoneName.paywallView,it)}
        milestones.record(MilestoneName.firstImport)
        milestones.flush()
        assertEquals(1,transport.bodies.size);assertEquals(21,store.queue.size)
        transport.status=400
        milestones.flush()
        // 400 drops each batch; the next one follows right away (20 + 1).
        assertEquals(listOf(20,1),transport.bodies.drop(1).map {JsonParser.parseString(it).asJsonObject["events"].asJsonArray.size()})
        assertTrue(store.queue.isEmpty())
    }

    @Test fun unknownPairsAreNeverQueued() {
        val store=InMemoryMilestoneStore()
        val milestones=recorder(store=store,transport=FakeTransport(status=503))
        milestones.start()
        milestones.record(MilestoneName.onboardingStep,"Home")
        milestones.record(MilestoneName.firstExport,"2026-12-12")
        assertTrue(store.queue.isEmpty());assertTrue(store.recorded.isEmpty())
    }

    @Test fun purchaseAndSuccessHelpersUseTheSourceAndPlanOnly() {
        val transport=FakeTransport()
        val milestones=recorder(transport=transport)
        milestones.start()
        milestones.recordPurchaseTap(PurchaseSource.onboarding,StorePlan.yearly)
        milestones.recordPurchaseDone(PurchaseSource.onboarding,StorePlan.yearly)
        milestones.recordPaywallView(PurchaseSource.onboarding)
        milestones.recordPaywallView(PurchaseSource.export)
        milestones.recordPurchaseTap(PurchaseSource.export,StorePlan.lifetime)
        milestones.recordPurchaseDone(PurchaseSource.settings,null)
        milestones.recordSuccess(ReviewSuccess.scheduledExport)
        milestones.recordSuccess(ReviewSuccess.fileExport)
        milestones.recordSuccess(ReviewSuccess.historyImport)
        milestones.flush()
        assertEquals(listOf("purchase_tap" to "yearly","purchase_done" to "yearly","paywall_view" to "export","paywall_tap" to "lifetime",
            "paywall_done" to "restored","first_export" to "","first_import" to ""),transport.pairs())
    }

    @Test fun stateSurvivesARestart() {
        val store=InMemoryMilestoneStore()
        recorder(store=store,transport=FakeTransport(status=503)).apply {start();record(MilestoneName.onboardingStep,"cover")}
        val transport=FakeTransport()
        recorder(store=store,transport=transport).start()
        // The next launch sends what the last session left.
        assertEquals(listOf("onboarding_step" to "cover"),transport.pairs())
        assertTrue(store.queue.isEmpty());assertEquals(setOf("onboarding_step|cover"),store.recorded)
    }
}
