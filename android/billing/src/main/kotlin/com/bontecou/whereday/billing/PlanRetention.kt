package com.bontecou.whereday.billing

/**
 * What this installation remembers about its own plan, so Settings can tell a lapse from a first visit.
 * [hadSubscription] is set once a verified subscription was seen here and never cleared by a lapse.
 * [checkoutPlan] is the base plan bought through this app, valid only while [checkoutPurchaseHash] matches
 * the verified purchase: Play's client API doesn't report the base plan, and any plan change in Play issues a new token.
 */
data class PlanHistory(val hadSubscription:Boolean=false,val checkoutPlan:StorePlan?=null,val checkoutPurchaseHash:String?=null)

/** The Subscription page's state. Renewal and end dates are never known on the device; Google Play shows them. */
enum class SubscriptionStatus {
    /** Access is still being checked, or the build has no Play billing. */
    unknown,
    /** Never subscribed here, nothing owned. */
    none,
    pending,
    /** Verification failed (for example offline) without a usable cached grant. Not a lapse. */
    unverified,
    /** A valid cached subscription grants access, but renewal has not been refreshed in Play. */
    active,
    renewing,
    /** Canceled in Play; access continues until the period Play already charged for ends. */
    ending,
    lifetime,
    /** Had a verified subscription on this installation and Play now reports none. */
    lapsed,
}

data class SubscriptionSummary(val status:SubscriptionStatus,
    /** weekly or yearly when known, lifetime for Lifetime, null when the base plan can't be known. */
    val plan:StorePlan?=null,
    /** Lifetime is active but a subscription still renews in Play, which Lifetime doesn't cancel. */
    val subscriptionAlsoRenewing:Boolean=false,
    val renewalKnown:Boolean=true) {
    /** "Manage or cancel" goes through the Before you go summary only while a subscription renews. */
    val offersCancel get()=status==SubscriptionStatus.renewing
    /** Any Play subscription page link at all. Lifetime alone has nothing to manage or cancel. */
    val managesInPlay get()=status==SubscriptionStatus.renewing || status==SubscriptionStatus.ending || status==SubscriptionStatus.active ||
        subscriptionAlsoRenewing || (status==SubscriptionStatus.lifetime && !renewalKnown)
}

object PlanRetention {
    /** Folds a new billing state into the remembered history. Returns the same instance when nothing changed. */
    fun observe(history:PlanHistory,state:BillingState,subscriptionId:String):PlanHistory =
        if(!history.hadSubscription && state.access==AccessState.active && state.activeProductId==subscriptionId) history.copy(hadSubscription=true)
        else history

    /** Records a completed Play checkout. Lifetime doesn't replace the remembered subscription plan. */
    fun checkoutCompleted(history:PlanHistory,plan:StorePlan,purchaseHash:String?):PlanHistory =
        if(plan==StorePlan.lifetime || purchaseHash==null) history else history.copy(checkoutPlan=plan,checkoutPurchaseHash=purchaseHash)

    fun summary(state:BillingState,history:PlanHistory,subscriptionId:String):SubscriptionSummary {
        if(!state.enforced) return SubscriptionSummary(SubscriptionStatus.unknown)
        return when(state.access) {
            AccessState.active -> if(state.activeProductId==subscriptionId) {
                val plan=history.checkoutPlan?.takeIf {history.checkoutPurchaseHash!=null && history.checkoutPurchaseHash==state.activePurchaseHash}
                val status=when { !state.renewalKnown->SubscriptionStatus.active;state.autoRenewing->SubscriptionStatus.renewing;else->SubscriptionStatus.ending }
                SubscriptionSummary(status,plan,renewalKnown=state.renewalKnown)
            } else SubscriptionSummary(SubscriptionStatus.lifetime,StorePlan.lifetime,subscriptionAlsoRenewing=state.subscriptionRenewing,renewalKnown=state.renewalKnown)
            AccessState.checking,AccessState.unavailable -> SubscriptionSummary(SubscriptionStatus.unknown)
            AccessState.pending -> SubscriptionSummary(SubscriptionStatus.pending)
            AccessState.verificationRequired -> SubscriptionSummary(SubscriptionStatus.unverified)
            // The verifier rejecting a purchase Play still lists (refund, revocation) is not "Play now reports none".
            AccessState.free -> SubscriptionSummary(if(history.hadSubscription && state.notice!=BillingNotice.notEligible) SubscriptionStatus.lapsed
                else SubscriptionStatus.none)
        }
    }
}

/** When a Lifetime owner should be sent to Google Play to cancel a subscription that Lifetime doesn't cancel. */
object LifetimeCancelPrompt {
    /** Lifetime is the plan granting access and a Play subscription still renews. */
    fun needed(state:BillingState,subscriptionId:String):Boolean =
        state.enforced && state.access==AccessState.active && state.activeProductId!=subscriptionId && state.renewalKnown && state.subscriptionRenewing
    /** Access-state half of the purchase guard: nothing is sold while pending or active, except Lifetime to an active subscriber. */
    fun mayPurchase(state:BillingState,plan:StorePlan,subscriptionId:String):Boolean = when(state.access) {
        AccessState.pending -> false
        AccessState.active -> plan==StorePlan.lifetime && state.activeProductId==subscriptionId
        else -> true
    }
    /** The launch notice appears once; [alreadyShown] is remembered by the caller. */
    fun showNoticeAtLaunch(state:BillingState,subscriptionId:String,alreadyShown:Boolean):Boolean = !alreadyShown && needed(state,subscriptionId)

    /** Lifetime is the verified product granting access. */
    fun ownsLifetime(state:BillingState):Boolean =
        state.access==AccessState.active && state.products.any {it.plan==StorePlan.lifetime && it.id==state.activeProductId}
    /** A subscription is still set to renew, so buying Lifetime now would not stop the charges: warn first. */
    fun warnBeforeLifetime(state:BillingState):Boolean =
        state.enforced && !ownsLifetime(state) && (state.autoRenewing || (state.renewalKnown && state.subscriptionRenewing))
    /** Lifetime owners are never offered a subscription: they would be paying for what they already own. */
    fun offerable(state:BillingState):List<StoreProduct> = if(ownsLifetime(state)) state.products.filter {!it.isSubscription} else state.products
}

/** Emits on [requests] right after a verified Lifetime purchase or restore while a subscription still renews: open Play's page. */
class LifetimeCancelRequests(private val state:()->BillingState,private val subscriptionId:String) {
    private val flow=kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity=1)
    val requests:kotlinx.coroutines.flow.SharedFlow<Unit> get()=flow
    fun afterVerifiedAcquisition():Boolean {
        val needed=LifetimeCancelPrompt.needed(state(),subscriptionId)
        if(needed) flow.tryEmit(Unit)
        return needed
    }
}
