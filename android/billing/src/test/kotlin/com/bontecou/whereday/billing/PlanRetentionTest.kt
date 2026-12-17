package com.bontecou.whereday.billing

import org.junit.Assert.*
import kotlinx.coroutines.*
import org.junit.Test

class PlanRetentionTest {
    private val sub="whereday_individual"
    private val lifetime="whereday_export_lifetime"
    private fun active(product:String=sub,renewing:Boolean=true,hash:String?="hash-a",alsoRenewing:Boolean=false)=
        BillingState(AccessState.active,activeProductId=product,autoRenewing=renewing,activePurchaseHash=hash,subscriptionRenewing=alsoRenewing,renewalKnown=true)
    private fun summary(state:BillingState,history:PlanHistory=PlanHistory())=PlanRetention.summary(state,history,sub)

    @Test fun aVerifiedSubscriptionIsRememberedOnceAndSurvivesItsLapse() {
        var history=PlanHistory()
        history=PlanRetention.observe(history,BillingState(),sub)
        assertFalse("checking is not a subscription",history.hadSubscription)
        history=PlanRetention.observe(history,active(),sub)
        assertTrue(history.hadSubscription)
        val remembered=history
        // Play no longer reports the purchase: the memory stays, so the lapse is recognizable.
        history=PlanRetention.observe(history,BillingState(AccessState.free),sub)
        assertSame(remembered,history)
        assertEquals(SubscriptionStatus.lapsed,summary(BillingState(AccessState.free),history).status)
    }

    @Test fun lifetimeAndOtherStatesNeverCountAsAPastSubscription() {
        for(state in listOf(active(lifetime,renewing=false),BillingState(AccessState.pending),BillingState(AccessState.verificationRequired),
            BillingState(AccessState.unavailable,enforced=false),BillingState(AccessState.free)))
            assertFalse(state.toString(),PlanRetention.observe(PlanHistory(),state,sub).hadSubscription)
    }

    @Test fun aFirstVisitWithNothingOwnedIsNotALapse() {
        assertEquals(SubscriptionStatus.none,summary(BillingState(AccessState.free)).status)
    }

    @Test fun uncertainStatesAreNeverReportedAsALapse() {
        val had=PlanHistory(hadSubscription=true)
        assertEquals(SubscriptionStatus.unknown,summary(BillingState(AccessState.checking),had).status)
        assertEquals(SubscriptionStatus.unverified,summary(BillingState(AccessState.verificationRequired),had).status)
        assertEquals(SubscriptionStatus.pending,summary(BillingState(AccessState.pending),had).status)
        // Builds without Play billing configured don't describe plans at all.
        assertEquals(SubscriptionStatus.unknown,summary(BillingState(AccessState.free,enforced=false),had).status)
        assertEquals(SubscriptionStatus.unknown,summary(BillingState(AccessState.unavailable,enforced=false),had).status)
    }

    @Test fun renewingAndCanceledSubscriptionsMapToTheirStatusAndCancelPath() {
        val renewing=summary(active(renewing=true))
        assertEquals(SubscriptionStatus.renewing,renewing.status)
        assertTrue(renewing.offersCancel);assertTrue(renewing.managesInPlay)
        val ending=summary(active(renewing=false))
        assertEquals(SubscriptionStatus.ending,ending.status)
        assertFalse("already canceled: no Before you go",ending.offersCancel);assertTrue(ending.managesInPlay)
    }

    @Test fun lifetimeHasNoCancelPathUnlessASubscriptionStillRenews() {
        val alone=summary(active(lifetime,renewing=false))
        assertEquals(SubscriptionStatus.lifetime,alone.status);assertEquals(StorePlan.lifetime,alone.plan)
        assertFalse(alone.offersCancel);assertFalse(alone.managesInPlay)
        val both=summary(active(lifetime,renewing=false,alsoRenewing=true))
        assertTrue(both.subscriptionAlsoRenewing);assertFalse(both.offersCancel);assertTrue(both.managesInPlay)
    }

    @Test fun cachedSubscriptionKeepsManagementWithoutClaimingCancellationOrRenewal() {
        // Even a stale true renewal flag must not turn signed offline access into renewal certainty.
        val cached=summary(active().copy(renewalKnown=false))
        assertEquals(SubscriptionStatus.active,cached.status)
        assertFalse(cached.renewalKnown);assertFalse(cached.offersCancel);assertTrue(cached.managesInPlay)
    }

    @Test fun cachedLifetimeKeepsManagementUntilSeparateRenewalCanBeChecked() {
        val cached=summary(active(lifetime,renewing=false).copy(renewalKnown=false))
        assertEquals(SubscriptionStatus.lifetime,cached.status)
        assertFalse(cached.renewalKnown);assertFalse(cached.offersCancel);assertTrue(cached.managesInPlay)
    }

    @Test fun aCheckoutPlanIsShownOnlyForTheSamePurchase() {
        val bought=PlanRetention.checkoutCompleted(PlanHistory(),StorePlan.weekly,"hash-a")
        assertEquals(StorePlan.weekly,summary(active(hash="hash-a"),bought).plan)
        // A plan change in Play issues a new token: the old base plan is no longer known.
        assertNull(summary(active(hash="hash-b"),bought).plan)
        assertNull(summary(active(hash=null),bought).plan)
        // Restoring on a new install knows the product but not the base plan.
        assertNull(summary(active(hash="hash-a"),PlanHistory(true)).plan)
    }

    @Test fun lifetimeOrUnidentifiedCheckoutsKeepTheRememberedSubscriptionPlan() {
        val bought=PlanRetention.checkoutCompleted(PlanHistory(true),StorePlan.yearly,"hash-a")
        assertSame(bought,PlanRetention.checkoutCompleted(bought,StorePlan.lifetime,"hash-l"))
        assertSame(bought,PlanRetention.checkoutCompleted(bought,StorePlan.weekly,null))
        assertEquals(PlanHistory(true,StorePlan.weekly,"hash-b"),PlanRetention.checkoutCompleted(bought,StorePlan.weekly,"hash-b"))
    }

    @Test fun resubscribingAfterALapseReturnsToRenewing() {
        val history=PlanHistory(true)
        assertEquals(SubscriptionStatus.lapsed,summary(BillingState(AccessState.free),history).status)
        assertEquals(SubscriptionStatus.renewing,summary(active(),PlanRetention.observe(history,active(),sub)).status)
    }

    @Test fun aPurchaseTheVerifierRejectsIsNotReportedAsEnded() {
        // Revoked or refunded: Play still lists the purchase, so "Your subscription ended" would be false.
        val had=PlanHistory(hadSubscription=true)
        assertEquals(SubscriptionStatus.none,summary(BillingState(AccessState.free,notice=BillingNotice.notEligible),had).status)
        assertEquals(SubscriptionStatus.lapsed,summary(BillingState(AccessState.free,notice=BillingNotice.notFound),had).status)
    }

    @Test fun lifetimeWithARenewingSubscriptionPromptsCancelAndShowsTheLaunchNoticeOnce() {
        val both=active(lifetime,renewing=false,alsoRenewing=true)
        assertTrue(LifetimeCancelPrompt.needed(both,sub))
        assertTrue(LifetimeCancelPrompt.showNoticeAtLaunch(both,sub,alreadyShown=false))
        assertFalse("shown once",LifetimeCancelPrompt.showNoticeAtLaunch(both,sub,alreadyShown=true))
    }

    @Test fun noCancelPromptWithoutLifetimeOrWithoutARenewingSubscription() {
        assertFalse(LifetimeCancelPrompt.needed(active(lifetime,renewing=false),sub))
        assertFalse("a subscriber is managed on the Subscription page",LifetimeCancelPrompt.needed(active(sub,alsoRenewing=true),sub))
        assertFalse(LifetimeCancelPrompt.needed(BillingState(AccessState.free),sub))
        assertFalse(LifetimeCancelPrompt.needed(active(lifetime,alsoRenewing=true).copy(renewalKnown=false),sub))
    }

    private fun product(id:String,plan:StorePlan)=StoreProduct(id,plan,"$1")

    @Test fun subscriberBuyingLifetimeIsWarnedFirst() {
        val subscriber=active(sub,renewing=true).copy(products=listOf(product(sub,StorePlan.yearly),product(lifetime,StorePlan.lifetime)))
        assertTrue(LifetimeCancelPrompt.warnBeforeLifetime(subscriber))
        assertFalse("an ending subscription needs no cancelling",LifetimeCancelPrompt.warnBeforeLifetime(active(sub,renewing=false)))
        assertFalse(LifetimeCancelPrompt.warnBeforeLifetime(BillingState(AccessState.free)))
    }

    @Test fun lifetimeOwnerIsOfferedNoSubscription() {
        val products=listOf(product(sub,StorePlan.yearly),product(sub,StorePlan.weekly),product(lifetime,StorePlan.lifetime))
        val owner=active(lifetime,alsoRenewing=true).copy(products=products)
        assertTrue(LifetimeCancelPrompt.ownsLifetime(owner))
        assertEquals(listOf(StorePlan.lifetime),LifetimeCancelPrompt.offerable(owner).map {it.plan})
        assertFalse("a Lifetime owner is not warned before buying",LifetimeCancelPrompt.warnBeforeLifetime(owner))
        val subscriber=active(sub,renewing=true).copy(products=products)
        assertEquals(3,LifetimeCancelPrompt.offerable(subscriber).size)
    }

    @Test fun verifiedLifetimeAcquisitionWithARenewingSubscriptionEmitsOneCancelRequest() {
        fun emitted(state:BillingState):Int {
            val requests=LifetimeCancelRequests({state},sub)
            var count=0
            runBlocking {
                val collector=launch(start=CoroutineStart.UNDISPATCHED) {requests.requests.collect {count++}}
                requests.afterVerifiedAcquisition()
                yield()
                collector.cancel()
            }
            return count
        }
        assertEquals(1,emitted(active(lifetime,renewing=false,alsoRenewing=true)))
        assertEquals("no renewing subscription",0,emitted(active(lifetime)))
        assertEquals("a subscriber buying a subscription",0,emitted(active(sub,alsoRenewing=true)))
    }

    @Test fun anActiveSubscriberMayBuyOnlyLifetimeTrialOrPaid() {
        // Trial and paid periods both report the subscription product as active; renewing or ending alike.
        for(state in listOf(active(sub,renewing=true),active(sub,renewing=false))) {
            assertTrue(LifetimeCancelPrompt.mayPurchase(state,StorePlan.lifetime,sub))
            for(plan in StorePlan.entries.filter {it!=StorePlan.lifetime}) assertFalse("$plan",LifetimeCancelPrompt.mayPurchase(state,plan,sub))
        }
    }

    @Test fun lifetimeOwnersAndPendingPurchasesCannotBuyAnything() {
        for(plan in StorePlan.entries) {
            assertFalse("$plan",LifetimeCancelPrompt.mayPurchase(active(lifetime,renewing=false),plan,sub))
            assertFalse("$plan",LifetimeCancelPrompt.mayPurchase(BillingState(AccessState.pending),plan,sub))
            assertTrue("$plan",LifetimeCancelPrompt.mayPurchase(BillingState(AccessState.free),plan,sub))
        }
    }

    @Test fun afterTheLifetimePurchaseTheCancelStepIsOfferedOnlyWhileTheSubscriptionRenews() {
        // PurchaseController.cancelSubscriptionRequests emits when this holds after a verified purchase.
        assertTrue(LifetimeCancelPrompt.needed(active(lifetime,renewing=false,alsoRenewing=true),sub))
        assertFalse("auto-renew already off: nothing to cancel",LifetimeCancelPrompt.needed(active(lifetime,renewing=false,alsoRenewing=false),sub))
    }
}
