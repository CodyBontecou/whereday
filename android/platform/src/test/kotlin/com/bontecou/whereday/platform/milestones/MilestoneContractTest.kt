package com.bontecou.whereday.platform.milestones

import com.bontecou.whereday.billing.StorePlan
import com.bontecou.whereday.domain.ReviewSuccess
import com.bontecou.whereday.platform.LocationAuthorization
import com.bontecou.whereday.platform.PurchaseSource
import org.junit.Assert.*
import org.junit.Test

class MilestoneContractTest {
    @Test fun namesAndLabelsMatchTheContractAllowlist() {
        // docs/analytics/app-milestones.md, "Allowlist".
        val expected=mapOf(
            "onboarding_step" to setOf("cover","intent","scrub","pen","location","stamp","backfill","glance","export","tonight"),
            "onboarding_intent" to setOf("days","countries","routes","notes","none"),
            "recording_detail" to setOf("places","routes","every_step","custom"),
            "location_access" to setOf("always","while_using","denied","skipped"),
            "first_place" to setOf("saved","skipped","no_fix"),
            "photo_matching" to setOf("on","off","denied"),
            "final_offer" to setOf("trial","subscribe","has_access","loading"),
            "purchase_tap" to PLANS,"purchase_done" to PLANS+"restored",
            "onboarding_done" to setOf("recording","no_location","import"),
            "paywall_view" to setOf("gate","recording","export","settings","webhook"),
            "paywall_tap" to PLANS,"paywall_done" to PLANS+"restored",
            "first_export" to setOf(""),"first_import" to setOf(""))
        assertEquals(expected,MilestoneName.entries.associate {it.wire to it.labels})
    }

    @Test fun eventsOutsideTheAllowlistAreNotAllowedAndKeysRoundTrip() {
        assertTrue(MilestoneEvent.of(MilestoneName.firstExport).allowed)
        assertFalse(MilestoneEvent("onboarding_step","Home").allowed)
        assertFalse(MilestoneEvent("place_name","").allowed)
        val event=MilestoneEvent.of(MilestoneName.firstPlace,"saved")
        assertEquals(event,MilestoneEvent.fromKey(event.key))
        assertEquals(MilestoneEvent("first_import",""),MilestoneEvent.fromKey("first_import|"))
        assertNull(MilestoneEvent.fromKey("garbage"))
    }

    @Test fun labelMappings() {
        assertEquals(listOf("weekly","yearly","lifetime"),listOf(StorePlan.weekly,StorePlan.yearly,StorePlan.lifetime).map(MilestoneLabels::plan))
        assertEquals("always",MilestoneLabels.locationAccess(LocationAuthorization.always,false))
        assertEquals("while_using",MilestoneLabels.locationAccess(LocationAuthorization.foreground,true))
        assertEquals("denied",MilestoneLabels.locationAccess(LocationAuthorization.unknown,asked=true))
        assertEquals("skipped",MilestoneLabels.locationAccess(LocationAuthorization.unknown,asked=false))
        assertEquals("denied",MilestoneLabels.locationAccess(LocationAuthorization.denied,false))
        assertEquals("saved",MilestoneLabels.firstPlace(saved=true,hadFix=true))
        assertEquals("skipped",MilestoneLabels.firstPlace(saved=false,hadFix=true))
        assertEquals("no_fix",MilestoneLabels.firstPlace(saved=false,hadFix=false))
        assertEquals("on",MilestoneLabels.photoMatching(enabled=true,denied=false))
        assertEquals("off",MilestoneLabels.photoMatching(enabled=false,denied=false))
        assertEquals("denied",MilestoneLabels.photoMatching(enabled=false,denied=true))
        assertEquals("has_access",MilestoneLabels.finalOffer(sells=false,hasProducts=true,yearlyTrialDays=7))
        assertEquals("loading",MilestoneLabels.finalOffer(sells=true,hasProducts=false,yearlyTrialDays=0))
        assertEquals("trial",MilestoneLabels.finalOffer(sells=true,hasProducts=true,yearlyTrialDays=7))
        assertEquals("subscribe",MilestoneLabels.finalOffer(sells=true,hasProducts=true,yearlyTrialDays=0))
        assertEquals("recording",MilestoneLabels.onboardingDone(start=true,opensImport=false))
        assertEquals("no_location",MilestoneLabels.onboardingDone(start=false,opensImport=false))
        assertEquals("import",MilestoneLabels.onboardingDone(start=true,opensImport=true))
        assertNull(MilestoneLabels.paywallView(PurchaseSource.onboarding))
        assertEquals(listOf("gate","recording","export","settings","webhook"),
            listOf(PurchaseSource.gate,PurchaseSource.recording,PurchaseSource.export,PurchaseSource.settings,PurchaseSource.webhook).map {MilestoneLabels.paywallView(it)})
        assertEquals(MilestoneName.purchaseTap to MilestoneName.purchaseDone,MilestoneLabels.purchaseNames(PurchaseSource.onboarding))
        PurchaseSource.entries.filter {it!=PurchaseSource.onboarding}.forEach {
            assertEquals(it.name,MilestoneName.paywallTap to MilestoneName.paywallDone,MilestoneLabels.purchaseNames(it))
        }
    }

    @Test fun onlyChosenExportsAndImportsCount() {
        assertEquals(MilestoneName.firstExport,MilestoneLabels.success(ReviewSuccess.fileExport))
        assertEquals(MilestoneName.firstExport,MilestoneLabels.success(ReviewSuccess.countryDaysExport))
        assertEquals(MilestoneName.firstExport,MilestoneLabels.success(ReviewSuccess.outingExport))
        assertEquals(MilestoneName.firstImport,MilestoneLabels.success(ReviewSuccess.historyImport))
        assertNull(MilestoneLabels.success(ReviewSuccess.scheduledExport))
        assertNull(MilestoneLabels.success(ReviewSuccess.backup))
        assertNull(MilestoneLabels.success(ReviewSuccess.purchase))
        assertNull(MilestoneLabels.success(ReviewSuccess.visitConfirmed))
        assertNull(MilestoneLabels.success(ReviewSuccess.monthRecap))
    }

    @Test fun onlyPlainMarketingVersionsAreSendable() {
        listOf("3.4","3.4.1","10.20.300").forEach {assertEquals(it,MilestoneLabels.sendableVersion(it))}
        listOf(null,"","3","3.4-mapqa","3.4.1-scrawl","v3.4","3.4.1.2","1000.1","3.4 ").forEach {assertNull(it,MilestoneLabels.sendableVersion(it))}
    }

    private companion object {
        val PLANS=setOf("yearly","weekly","lifetime","family_yearly","family_weekly","family_lifetime","family_upgrade")
    }
}
