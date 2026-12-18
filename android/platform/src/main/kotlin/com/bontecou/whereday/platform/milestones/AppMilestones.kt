package com.bontecou.whereday.platform.milestones

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.bontecou.whereday.billing.StorePlan
import com.bontecou.whereday.domain.ReviewSuccess
import com.bontecou.whereday.platform.PurchaseSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Anonymous setup counts (docs/analytics/app-milestones.md).
 *
 * - Records a name/label pair at most once per install, only while sharing is on.
 * - While the region answer is pending, an undecided install's milestones wait in memory; they are recorded if the
 *   region is opt-out and dropped otherwise, so nothing is kept before a decision in opt-in regions.
 * - Sends batches on onboarding step changes ([flush]), when the app goes to the background and on the next launch
 *   ([start]). No retry loop, no background job.
 * - [region] is null in debug builds: no lookup, so an undecided debug install shows nothing and records nothing
 *   unless QA forces a rule with [applyTestRegion].
 *
 * State is touched on one serial dispatcher; only network calls leave it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AppMilestones(
    private val store:MilestoneStore,
    private val region:RegionSource?,
    private val transport:MilestoneTransport,
    private val versionName:String?,
    parentScope:CoroutineScope=CoroutineScope(SupervisorJob()+Dispatchers.IO),
    serial:CoroutineDispatcher=Dispatchers.IO.limitedParallelism(1),
) {
    private val scope=CoroutineScope(parentScope.coroutineContext+serial)
    private var loaded=false
    private var ledger=MilestoneLedger()
    private var storedRule:RegionRule?=null
    private var override:RegionRule?=null
    private var choice=SharingChoice.undecided
    private var regionAttempted=false
    private var lookingUp=false
    private val waiting=mutableListOf<MilestoneEvent>()
    private var flushing=false
    private var started=false
    private val mutable=MutableStateFlow(MilestoneConsent(null,SharingChoice.undecided,false))

    /** The consent state the onboarding notice/prompt and the Settings switch show. */
    val consent:StateFlow<MilestoneConsent> = mutable.asStateFlow()

    /** Pending pairs (tests and QA). */
    val pending:List<MilestoneEvent> get()=ledger.queue

    /** Application start: load, ask the region once (release builds), send what the last session left. */
    fun start(application:Application?=null):Job {
        if(!started) {started=true;application?.registerActivityLifecycleCallbacks(BackgroundFlush())}
        return scope.launch {
            load()
            if(!regionAttempted) lookUpRegion()
            publish()
            send()
        }
    }

    /**
     * The app came back to the foreground: after a failed lookup, ask again, so a slow or offline first launch in an
     * opt-out region still counts the milestones that waited.
     */
    fun retryRegion():Job=scope.launch {
        load()
        if(!regionAttempted) return@launch // start() is still asking
        if(lookUpRegion()) send()
    }

    /** Asks the region once (release builds) when it isn't known; true when this answered it. */
    private suspend fun lookUpRegion():Boolean {
        val source=region
        if(source==null || override!=null || storedRule!=null || lookingUp) return false
        lookingUp=true
        // A failed lookup is not cached: treated as opt-in for the prompt, and what was reached keeps waiting.
        val rule=try {source.fetch()} finally {lookingUp=false}
        regionAttempted=true
        if(rule!=null) {storedRule=rule;store.regionRule=rule}
        resolveWaiting()
        publish()
        return rule!=null
    }

    /** QA (debug builds, `UITEST_MILESTONES_REGION`): force the rule and start from a fresh install state. */
    fun applyTestRegion(rule:RegionRule):Job=scope.launch {
        load()
        override=rule
        choice=SharingChoice.undecided;store.choice=choice
        ledger=MilestoneLedger();waiting.clear();persist()
        publish()
    }

    fun record(name:MilestoneName,label:String=""):Job {
        val event=MilestoneEvent.of(name,label)
        return scope.launch {
            load()
            if(!event.allowed) return@launch // Never queue a pair the contract (and server allowlist) does not know.
            val current=current()
            if(current.waiting) {
                if(waiting.none {it.key==event.key} && !ledger.seen(event)) waiting+=event
            } else if(ledger.record(event,current.sharing)) persist()
        }
    }

    fun recordPurchaseTap(source:PurchaseSource,plan:StorePlan)=record(MilestoneLabels.purchaseNames(source).first,MilestoneLabels.plan(plan))
    /** [plan] null = a verified restore. */
    fun recordPurchaseDone(source:PurchaseSource,plan:StorePlan?):Job {
        val job=record(MilestoneLabels.purchaseNames(source).second,plan?.let(MilestoneLabels::plan) ?: "restored")
        flush();return job
    }
    fun recordPaywallView(source:PurchaseSource):Job?=MilestoneLabels.paywallView(source)?.let {record(MilestoneName.paywallView,it)}
    fun recordSuccess(source:ReviewSuccess) {MilestoneLabels.success(source)?.let {record(it);flush()}}

    fun flush():Job=scope.launch {send()}

    /** The onboarding prompt's Allow, or the Settings switch turned on. */
    fun allow():Job=setChoice(SharingChoice.allowed)
    /** The onboarding prompt's No thanks, or the Settings switch turned off: the queue is deleted at once. */
    fun decline():Job=setChoice(SharingChoice.declined)
    fun setSharing(enabled:Boolean):Job=if(enabled) allow() else decline()

    private fun setChoice(value:SharingChoice):Job=scope.launch {
        load()
        choice=value;store.choice=value
        // Milestones reached before the decision never count retroactively (the cover is re-recorded by its Allow).
        waiting.clear()
        if(value==SharingChoice.declined) {ledger.clearQueue();persist()}
        publish()
    }

    private fun load() {
        if(loaded) return
        loaded=true
        storedRule=store.regionRule
        choice=store.choice
        ledger=MilestoneLedger(store.recorded,store.queue)
        publish()
    }

    private fun current()=MilestoneConsent(override ?: storedRule,choice,override!=null || storedRule!=null || regionAttempted)

    private fun resolveWaiting() {
        if(current().waiting) return // still unknown: keep waiting for a retry
        val sharing=current().sharing
        var changed=false
        waiting.forEach {changed=ledger.record(it,sharing) || changed}
        waiting.clear()
        if(changed) persist()
    }

    private fun publish() {mutable.value=current()}

    private fun persist() {store.recorded=ledger.recorded;store.queue=ledger.queue}

    private suspend fun send() {
        load()
        if(flushing) return
        flushing=true
        try {
            while(true) {
                val consent=current().basis ?: return
                val batch=ledger.nextBatch().takeIf {it.isNotEmpty()} ?: return
                // A suffixed versionName (-mapqa, -scrawl) is never sent; log-only builds show the version it stands for.
                val version=MilestoneLabels.sendableVersion(versionName)
                    ?: (if(transport.logsOnly) MilestoneLabels.sendableVersion(versionName?.substringBefore('-')) ?: "unknown" else null) ?: return
                val status=transport.post(MilestonePayload.json(consent,version,batch))
                if(!ledger.applyResult(batch,status)) return
                persist()
            }
        } finally {flushing=false}
    }

    /** Sends the queue when the last activity stops (the app went to the background). */
    private inner class BackgroundFlush:Application.ActivityLifecycleCallbacks {
        private var visible=0
        override fun onActivityStarted(activity:Activity) {
            if(visible++==0 && !activity.isChangingConfigurations) retryRegion()
        }
        override fun onActivityStopped(activity:Activity) {
            visible=(visible-1).coerceAtLeast(0)
            if(visible==0 && !activity.isChangingConfigurations) flush()
        }
        override fun onActivityCreated(activity:Activity,savedInstanceState:Bundle?)=Unit
        override fun onActivityResumed(activity:Activity)=Unit
        override fun onActivityPaused(activity:Activity)=Unit
        override fun onActivitySaveInstanceState(activity:Activity,outState:Bundle)=Unit
        override fun onActivityDestroyed(activity:Activity)=Unit
    }
}
