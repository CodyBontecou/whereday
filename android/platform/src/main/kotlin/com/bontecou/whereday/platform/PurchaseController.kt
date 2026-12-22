package com.bontecou.whereday.platform

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.BillingClient
import com.bontecou.whereday.billing.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Clock

/** Application-owned billing connection. Activities are used only while opening Play's sheet. */
class PurchaseController(private val context: Context,
    /** Setup counts (docs/analytics/app-milestones.md): purchase/paywall taps and verified grants, by source and plan only. */
    private val milestones:()->com.bontecou.whereday.platform.milestones.AppMilestones?={null},
    /** A checkout that Play completed and the verifier confirmed; restores and refreshes never report here. */
    private val onPurchased:()->Unit={}) {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private val configuration=PurchaseConfiguration()
    private val identity=PurchaseIdentity()
    private val refreshes=Channel<Unit>(Channel.CONFLATED)
    private val checkout=MutableStateFlow(false)
    val checkoutInFlight=checkout.asStateFlow()
    /** A checkout or restore the person started; [plan] is null for a restore. Only its source and plan are counted. */
    private data class PurchaseAttempt(val source:PurchaseSource,val plan:StorePlan?)
    private val pendingAttempt=java.util.concurrent.atomic.AtomicReference<PurchaseAttempt?>()
    private val restoring=java.util.concurrent.atomic.AtomicBoolean()
    /** The plan whose Play sheet is open, so a completed free-week checkout can schedule its reminder. */
    private val checkoutPlan=java.util.concurrent.atomic.AtomicReference<StoreProduct?>()
    private val planMemory=PlanHistoryStore(context)
    // Loaded on IO at startup instead of during construction (which runs on the main thread). remember() loads it first
    // under the same lock, so a write can never replace stored history with the empty default.
    private val history=MutableStateFlow(PlanHistory())
    private var historyLoaded=false
    @Synchronized private fun loadHistory() {if(!historyLoaded) {history.value=planMemory.load();historyLoaded=true}}
    /** What this installation remembers about its plan: whether it ever had a subscription, and the base plan it bought. */
    val planHistory:StateFlow<PlanHistory> = history.asStateFlow()
    private val store=PlayPurchaseStore(context,configuration.productId,configuration.subscriptionId) { result ->
        val code=result.code
        val attempt=pendingAttempt.getAndSet(null)
        val plan=checkoutPlan.getAndSet(null)
        checkout.value=false
        if(code==BillingClient.BillingResponseCode.OK && plan!=null) remember {PlanRetention.checkoutCompleted(it,plan.plan,result.purchaseTokenHash)}
        if(code==BillingClient.BillingResponseCode.OK && plan!=null && plan.freeTrialDays>0 && result.purchasedAt!=null)
            TrialReminder.schedule(context,result.purchasedAt.plus(java.time.Duration.ofDays(plan.freeTrialDays.toLong())),plan.formattedPrice,plan.plan==StorePlan.yearly)
        if(code==BillingClient.BillingResponseCode.OK) scope.launch {if(refreshAfter(attempt)==BillingRefreshResult.verified && plan!=null) {runCatching {onPurchased()};promptCancelIfNeeded()}}
        else {
            if(code==BillingClient.BillingResponseCode.USER_CANCELED) session.notice(BillingNotice.canceled) else refresh()
        }
    }
    private val session:BillingSession=BillingSession(configuration.productIds,configuration.configured,store,
        RemotePurchaseVerifier(context,configuration,identity),
        { LeaseVerifier(configuration.publicKey,context.packageName,configuration.productIds.toSet(),identity.hash()) },
        PurchaseGrantCache(context),Clock.systemUTC())
    val state=session.state
    /** The Play purchase that proves the plan to myself.md (`google_play` product id + token): Lifetime first, then the subscription. */
    suspend fun myselfPurchaseProof():com.bontecou.whereday.billing.StorePurchase? = runCatching {
        store.snapshot().purchases.filter {it.state==com.bontecou.whereday.billing.StorePurchaseState.purchased}
            .sortedBy {if(it.productId==configuration.productId) 0 else 1}.firstOrNull()
    }.getOrNull()
    private val cancelPrompts=kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity=1)
    /** Emits right after a verified Lifetime purchase or restore while a subscription still renews: open [manageUri]. */
    val cancelSubscriptionRequests:kotlinx.coroutines.flow.SharedFlow<Unit> = cancelPrompts
    private fun promptCancelIfNeeded() {if(LifetimeCancelPrompt.needed(state.value,configuration.subscriptionId)) cancelPrompts.tryEmit(Unit)}
    /** Whether this build sells plans (Play billing configured). Fixed for the process; without it every capability is free. */
    val enforced:Boolean=state.value.enforced

    init {
        scope.launch { loadHistory() }
        scope.launch { for(signal in refreshes) {session.refresh();reconcileReminder()} }
        // A lapse is only recognizable against a subscription this installation has verified before.
        scope.launch { session.state.collect { current -> remember {PlanRetention.observe(it,current,configuration.subscriptionId)} } }
    }
    @Synchronized private fun remember(change:(PlanHistory)->PlanHistory) {
        loadHistory()
        val before=history.value
        val after=change(before)
        if(after!=before) {planMemory.save(after);history.value=after}
    }
    /** A canceled or replaced trial keeps no reminder; Play itself reports cancellation as auto-renew off. */
    private fun reconcileReminder() {
        val current=state.value
        if(current.access==AccessState.active && current.renewalKnown &&
            (current.activeProductId!=configuration.subscriptionId || !current.autoRenewing)) TrialReminder.cancel(context)
        else if(current.access==AccessState.free) TrialReminder.cancel(context)
    }
    val subscriptionId get()=configuration.subscriptionId
    /** Play's own subscription page; cancellation and plan changes happen there. */
    fun manageUri()="https://play.google.com/store/account/subscriptions?sku=${configuration.subscriptionId}&package=${context.packageName}"

    fun refresh() { refreshes.trySend(Unit) }
    // Resuming under Play's sheet must not admit another checkout before its callback.
    fun resumed() {refresh()}

    /** Called directly at the click boundary, before dispatching Play UI work. */
    fun purchase(activity:Activity,plan:StorePlan,source:PurchaseSource=PurchaseSource.export):Job? {
        val current=state.value
        val product=current.product(plan)
        if(!configuration.configured || current.busy || product==null || restoring.get() ||
            !LifetimeCancelPrompt.mayPurchase(current,plan,configuration.subscriptionId) || !checkout.compareAndSet(false,true)) return null
        val attempt=PurchaseAttempt(source,plan)
        milestones()?.recordPurchaseTap(source,plan)
        pendingAttempt.set(attempt);checkoutPlan.set(product)
        return scope.launch(Dispatchers.Main.immediate) {
            try {
                when(store.launch(activity,plan)) {
                    BillingClient.BillingResponseCode.OK -> Unit // Listener completes this exact captured attempt.
                    BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                        pendingAttempt.compareAndSet(attempt,null);checkout.value=false;checkoutPlan.set(null)
                        withContext(Dispatchers.IO) {refreshAfter(attempt)}
                    }
                    BillingClient.BillingResponseCode.USER_CANCELED -> {
                        pendingAttempt.compareAndSet(attempt,null);checkout.value=false;checkoutPlan.set(null)
                        session.notice(BillingNotice.canceled)
                    }
                    else -> {
                        pendingAttempt.compareAndSet(attempt,null);checkout.value=false;checkoutPlan.set(null)
                        session.notice(BillingNotice.storeUnavailable)
                    }
                }
            } catch(e:Exception) {
                pendingAttempt.compareAndSet(attempt,null);checkout.value=false;checkoutPlan.set(null)
                if(e is CancellationException) throw e
                session.notice(BillingNotice.storeUnavailable)
            }
        }
    }
    /** Automatic refreshes never become user restore events. Capture consent before scheduling. */
    fun restore(source:PurchaseSource):Job? {
        if(state.value.busy || checkout.value || !restoring.compareAndSet(false,true)) return null
        val attempt=PurchaseAttempt(source,null)
        return scope.launch {
            try {if(refreshAfter(attempt,userRestore=true)==BillingRefreshResult.verified) promptCancelIfNeeded()}
            finally {restoring.set(false)}
        }
    }

    private suspend fun refreshAfter(attempt:PurchaseAttempt?,userRestore:Boolean=false):BillingRefreshResult {
        val result=session.refresh(userRestore)
        // Only a newly verified grant counts; an offline cached grant or a pending purchase does not.
        if(attempt!=null && result==BillingRefreshResult.verified) milestones()?.recordPurchaseDone(attempt.source,attempt.plan)
        return result
    }

    internal fun close() {scope.cancel();refreshes.close();store.close()}

    /** Offline check from the cached grant: never contacts Play or the verifier and never changes [state]. */
    suspend fun hasAccess(capability:Capability)=withContext(Dispatchers.IO) { session.hasAccess(capability) }
    suspend fun requireAccess(capability:Capability)=withContext(Dispatchers.IO) { session.requireAccessWithRefresh(capability) }
}
