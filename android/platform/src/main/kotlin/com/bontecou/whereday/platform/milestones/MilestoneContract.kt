package com.bontecou.whereday.platform.milestones

import com.bontecou.whereday.billing.StorePlan
import com.bontecou.whereday.domain.ReviewSuccess
import com.bontecou.whereday.platform.LocationAuthorization
import com.bontecou.whereday.platform.PurchaseSource

/**
 * The contract table of docs/analytics/app-milestones.md. Every label is a fixed word: never a place,
 * location, date, count of days or anything the person typed.
 */
enum class MilestoneName(val wire:String,val labels:Set<String>) {
    onboardingStep("onboarding_step",setOf("cover","intent","scrub","pen","location","stamp","backfill","glance","export","tonight")),
    onboardingIntent("onboarding_intent",setOf("days","countries","routes","notes","none")),
    recordingDetail("recording_detail",setOf("places","routes","every_step","custom")),
    locationAccess("location_access",setOf("always","while_using","denied","skipped")),
    firstPlace("first_place",setOf("saved","skipped","no_fix")),
    photoMatching("photo_matching",setOf("on","off","denied")),
    finalOffer("final_offer",setOf("trial","subscribe","has_access","loading")),
    purchaseTap("purchase_tap",PLANS),
    purchaseDone("purchase_done",PLANS+"restored"),
    onboardingDone("onboarding_done",setOf("recording","no_location","import")),
    paywallView("paywall_view",setOf("gate","recording","export","settings","webhook")),
    paywallTap("paywall_tap",PLANS),
    paywallDone("paywall_done",PLANS+"restored"),
    firstExport("first_export",setOf("")),
    firstImport("first_import",setOf(""));

    fun allows(label:String)=label in labels
}

private val PLANS:Set<String> get()=setOf("yearly","weekly","lifetime","family_yearly","family_weekly","family_lifetime","family_upgrade")

/** One milestone: a contract name and label (`""` when it has none). */
data class MilestoneEvent(val name:String,val label:String) {
    /** Storage key; names and labels never contain `|`. */
    val key:String get()="$name|$label"
    val allowed:Boolean get()=MilestoneName.entries.firstOrNull {it.wire==name}?.allows(label)==true

    companion object {
        fun of(name:MilestoneName,label:String="")=MilestoneEvent(name.wire,label)
        fun fromKey(key:String):MilestoneEvent? {
            val separator=key.indexOf('|')
            if(separator<=0) return null
            return MilestoneEvent(key.substring(0,separator),key.substring(separator+1))
        }
    }
}

/** Pure mappings from app state to contract labels, kept identical in meaning to iOS. */
object MilestoneLabels {
    /** Android sells no family plans. */
    fun plan(plan:StorePlan)=when(plan) {StorePlan.yearly->"yearly";StorePlan.weekly->"weekly";StorePlan.lifetime->"lifetime"}

    /** Leaving the permission step forward. [asked] is whether this run requested location and Android answered. */
    fun locationAccess(authorization:LocationAuthorization,asked:Boolean)=when(authorization) {
        LocationAuthorization.always->"always"
        LocationAuthorization.foreground->"while_using"
        LocationAuthorization.denied->"denied"
        LocationAuthorization.unknown->if(asked) "denied" else "skipped"
    }

    fun firstPlace(saved:Boolean,hadFix:Boolean)=if(saved) "saved" else if(hadFix) "skipped" else "no_fix"

    fun photoMatching(enabled:Boolean,denied:Boolean)=if(enabled) "on" else if(denied) "denied" else "off"

    /**
     * What the last onboarding step offers. [sells] is false on the tonight step ("Start my day": access already in place
     * or a build without billing). With no Play products yet it is still loading.
     */
    fun finalOffer(sells:Boolean,hasProducts:Boolean,yearlyTrialDays:Int)=when {
        !sells->"has_access"
        !hasProducts->"loading"
        yearlyTrialDays>0->"trial"
        else->"subscribe"
    }

    fun onboardingDone(start:Boolean,opensImport:Boolean)=if(opensImport) "import" else if(start) "recording" else "no_location"

    /** Null for the onboarding step, which reports [MilestoneName.finalOffer] instead of a paywall view. */
    fun paywallView(source:PurchaseSource):String?=when(source) {
        PurchaseSource.onboarding->null
        PurchaseSource.gate->"gate"
        PurchaseSource.recording->"recording"
        PurchaseSource.export->"export"
        PurchaseSource.settings->"settings"
        PurchaseSource.webhook->"webhook"
    }

    /** The tap/done pair for a purchase from [source]. */
    fun purchaseNames(source:PurchaseSource)=if(source==PurchaseSource.onboarding) MilestoneName.purchaseTap to MilestoneName.purchaseDone
        else MilestoneName.paywallTap to MilestoneName.paywallDone

    /** A finished export or import the person chose and saw succeed. Scheduled exports, backups and purchases are not. */
    fun success(source:ReviewSuccess):MilestoneName?=when(source) {
        ReviewSuccess.countryDaysExport,ReviewSuccess.fileExport,ReviewSuccess.outingExport->MilestoneName.firstExport
        ReviewSuccess.historyImport->MilestoneName.firstImport
        ReviewSuccess.purchase,ReviewSuccess.backup,ReviewSuccess.scheduledExport,ReviewSuccess.visitConfirmed,ReviewSuccess.monthRecap->null
    }

    private val versionPattern=Regex("""^\d{1,3}\.\d{1,3}(\.\d{1,3})?$""")

    /** `MAJOR.MINOR[.PATCH]` only; a suffixed versionName (`-mapqa`, `-scrawl`) is never sent. */
    fun sendableVersion(versionName:String?):String?=versionName?.takeIf {versionPattern.matches(it)}
}
