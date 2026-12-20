package com.bontecou.whereday

import com.bontecou.whereday.billing.StorePlan
import com.bontecou.whereday.billing.SubscriptionStatus
import com.bontecou.whereday.billing.SubscriptionSummary
import org.junit.Assert.*
import org.junit.Test

class SubscriptionTextTest {
    private fun summary(status:SubscriptionStatus,plan:StorePlan?=null,alsoRenewing:Boolean=false)=SubscriptionSummary(status,plan,alsoRenewing)

    @Test fun planCardNamesTheKnownBasePlanAndFallsBackToSubscription() {
        assertEquals(R.string.subscription_title_yearly,SubscriptionText.card(summary(SubscriptionStatus.renewing,StorePlan.yearly),false).title)
        assertEquals(R.string.subscription_title_weekly,SubscriptionText.card(summary(SubscriptionStatus.ending,StorePlan.weekly),false).title)
        assertEquals(R.string.settings_plan_title_subscription,SubscriptionText.card(summary(SubscriptionStatus.renewing),false).title)
        assertEquals(R.string.settings_plan_kicker_ending,SubscriptionText.card(summary(SubscriptionStatus.ending),false).kicker)
        assertEquals(R.string.paywall_plan_lifetime,SubscriptionText.card(summary(SubscriptionStatus.lifetime,StorePlan.lifetime),false).title)
    }

    @Test fun onlyActiveSubscribersCanSwitchToLifetime() {
        val offered=SubscriptionStatus.entries.filter {SubscriptionText.offersSwitchToLifetime(summary(it,StorePlan.yearly))}.toSet()
        assertEquals(setOf(SubscriptionStatus.renewing,SubscriptionStatus.ending,SubscriptionStatus.active),offered)
        assertFalse(SubscriptionText.offersSwitchToLifetime(summary(SubscriptionStatus.lifetime,StorePlan.lifetime)))
    }

    @Test fun lapsedCardSaysTheSubscriptionEndedWithoutAFreeWeek() {
        for(trial in listOf(true,false)) {
            val card=SubscriptionText.card(summary(SubscriptionStatus.lapsed),trial)
            assertEquals(R.string.subscription_ended_title,card.title)
            assertEquals(R.string.subscription_ended_body,card.body)
        }
    }

    @Test fun freeWeekCopyAppearsOnlyWhilePlayOffersATrial() {
        assertEquals(R.string.settings_plan_body_none,SubscriptionText.card(summary(SubscriptionStatus.none),true).body)
        assertEquals(R.string.settings_plan_body_none_no_trial,SubscriptionText.card(summary(SubscriptionStatus.none),false).body)
        assertEquals(R.string.subscription_ended_plans_trial,SubscriptionText.endedFootnote(true))
        assertEquals(R.string.subscription_ended_plans,SubscriptionText.endedFootnote(false))
    }

    @Test fun cardOpensTheSubscriptionPageOnlyForAKnownPlanOrALapse() {
        val opens=SubscriptionStatus.entries.filter {SubscriptionText.cardOpensSubscription(summary(it))}.toSet()
        assertEquals(setOf(SubscriptionStatus.renewing,SubscriptionStatus.ending,SubscriptionStatus.lifetime,SubscriptionStatus.lapsed,SubscriptionStatus.active),opens)
    }

    @Test fun pageNeverStatesARenewalDateAndShowsRenewalOnlyWhileRenewing() {
        val renewing=requireNotNull(SubscriptionText.page(summary(SubscriptionStatus.renewing,StorePlan.yearly)))
        assertTrue(renewing.showsRenewal)
        assertEquals(R.string.paywall_plan_yearly,renewing.planValue)
        assertEquals(R.string.subscription_footnote_renewing,renewing.footnote)
        assertFalse(requireNotNull(SubscriptionText.page(summary(SubscriptionStatus.ending))).showsRenewal)
        assertEquals(R.string.subscription_value_in_play,requireNotNull(SubscriptionText.page(summary(SubscriptionStatus.ending))).planValue)
        val lifetime=requireNotNull(SubscriptionText.page(summary(SubscriptionStatus.lifetime,StorePlan.lifetime)))
        assertFalse(lifetime.showsRenewal);assertNull(lifetime.footnote)
        for(status in listOf(SubscriptionStatus.none,SubscriptionStatus.lapsed,SubscriptionStatus.pending,SubscriptionStatus.unverified,SubscriptionStatus.unknown))
            assertNull(status.name,SubscriptionText.page(summary(status)))
    }

    @Test fun lifetimeBodySaysNothingRenewsOnlyWhenNoSubscriptionStillRenews() {
        val alone=requireNotNull(SubscriptionText.page(summary(SubscriptionStatus.lifetime,StorePlan.lifetime)))
        assertEquals(R.string.subscription_body_lifetime,alone.body)
        val alsoRenewing=requireNotNull(SubscriptionText.page(summary(SubscriptionStatus.lifetime,StorePlan.lifetime,alsoRenewing=true)))
        assertEquals(R.string.subscription_body_lifetime_also_renewing,alsoRenewing.body)
        assertEquals(R.string.paywall_plan_lifetime,alsoRenewing.title)
        assertEquals(R.string.subscription_status_lifetime,alsoRenewing.statusValue)
    }

    @Test fun cachedAccessNeverStatesThatRenewalStoppedOrThatNothingRenews() {
        val cached=SubscriptionSummary(SubscriptionStatus.active,StorePlan.yearly,renewalKnown=false)
        assertEquals(R.string.billing_cached,SubscriptionText.card(cached,false).body)
        val page=requireNotNull(SubscriptionText.page(cached))
        assertEquals(R.string.billing_cached,page.body);assertFalse(page.showsRenewal)
        assertTrue(cached.managesInPlay)
        val lifetime=SubscriptionSummary(SubscriptionStatus.lifetime,StorePlan.lifetime,renewalKnown=false)
        assertEquals(R.string.billing_cached,requireNotNull(SubscriptionText.page(lifetime)).body)
        assertTrue(lifetime.managesInPlay)
    }

    @Test fun beforeYouGoHeadingsUseCaseAndTrackingOnlyForCasedLeftToRightScripts() {
        assertTrue(eyebrowUsesCase("What stops",rtl=false))
        assertTrue(eyebrowUsesCase("Что прекращается",rtl=false))
        assertFalse(eyebrowUsesCase("ما الذي يتوقف",rtl=true))
        assertFalse(eyebrowUsesCase("What stops",rtl=true))
        assertFalse(eyebrowUsesCase("क्या रुकता है",rtl=false))
        assertFalse(eyebrowUsesCase("停止的功能",rtl=false))
    }

    @Test fun theOpenPageClosesOnlyForASettledNoPlan() {
        // Checking right after Android restores the page, pending payment and failed verification all pass, so the page stays.
        for(status in listOf(SubscriptionStatus.unknown,SubscriptionStatus.pending,SubscriptionStatus.unverified,SubscriptionStatus.renewing,
            SubscriptionStatus.ending,SubscriptionStatus.active,SubscriptionStatus.lifetime,SubscriptionStatus.lapsed))
            assertFalse(status.name,SubscriptionText.pageCloses(summary(status),enforced=true))
        assertTrue(SubscriptionText.pageCloses(summary(SubscriptionStatus.none),enforced=true))
        assertTrue("a build without billing has no page",SubscriptionText.pageCloses(summary(SubscriptionStatus.unknown),enforced=false))
    }

    @Test fun passingStatesShowANoticeAndPlansShowThePage() {
        assertEquals(R.string.export_access_checking,SubscriptionText.pageNotice(summary(SubscriptionStatus.unknown)))
        assertEquals(R.string.billing_pending_payment,SubscriptionText.pageNotice(summary(SubscriptionStatus.pending)))
        assertEquals(R.string.billing_verification_failed,SubscriptionText.pageNotice(summary(SubscriptionStatus.unverified)))
        for(status in listOf(SubscriptionStatus.renewing,SubscriptionStatus.ending,SubscriptionStatus.active,SubscriptionStatus.lifetime,SubscriptionStatus.lapsed))
            assertNull(status.name,SubscriptionText.pageNotice(summary(status)))
    }

    @Test fun restoreIsOfferedWhereAskingPlayAgainCanChangeTheAnswer() {
        // The unverified notice tells the user to try Restore purchases, so that page must offer it.
        for(status in listOf(SubscriptionStatus.unverified,SubscriptionStatus.pending,SubscriptionStatus.lapsed))
            assertTrue(status.name,SubscriptionText.offersRestore(summary(status)))
        for(status in listOf(SubscriptionStatus.unknown,SubscriptionStatus.none,SubscriptionStatus.renewing,SubscriptionStatus.ending,
            SubscriptionStatus.active,SubscriptionStatus.lifetime))
            assertFalse(status.name,SubscriptionText.offersRestore(summary(status)))
    }
}
