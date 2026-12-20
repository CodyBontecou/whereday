package com.bontecou.whereday

import androidx.annotation.StringRes
import com.bontecou.whereday.billing.StorePlan
import com.bontecou.whereday.billing.SubscriptionStatus
import com.bontecou.whereday.billing.SubscriptionSummary

/** The Settings plan card's three lines. */
internal data class PlanCardText(@StringRes val kicker:Int,@StringRes val title:Int,@StringRes val body:Int)

/** The Subscription page for a plan this app can describe: renewing, ending or Lifetime. */
internal data class SubscriptionPageText(@StringRes val kicker:Int,@StringRes val title:Int,@StringRes val body:Int,
    @StringRes val planValue:Int,@StringRes val statusValue:Int,
    /** Next renewal is a row only while something renews; its value is always "Shown in Google Play". */
    val showsRenewal:Boolean,@StringRes val footnote:Int?)

internal object SubscriptionText {
    @StringRes fun planTitle(plan:StorePlan?)=when(plan) {
        StorePlan.weekly->R.string.subscription_title_weekly
        StorePlan.yearly->R.string.subscription_title_yearly
        StorePlan.lifetime->R.string.paywall_plan_lifetime
        null->R.string.settings_plan_title_subscription
    }

    /** Lapsed users get the ended card. A free week is mentioned only while Play offers this account one. */
    fun card(summary:SubscriptionSummary,trialAvailable:Boolean)=when(summary.status) {
        SubscriptionStatus.renewing->PlanCardText(R.string.settings_plan_kicker,planTitle(summary.plan),R.string.settings_plan_body_subscription)
        SubscriptionStatus.ending->PlanCardText(R.string.settings_plan_kicker_ending,planTitle(summary.plan),R.string.settings_plan_body_ending)
        SubscriptionStatus.active->PlanCardText(R.string.settings_plan_kicker,planTitle(summary.plan),R.string.billing_cached)
        SubscriptionStatus.lifetime->PlanCardText(R.string.settings_plan_kicker,R.string.paywall_plan_lifetime,R.string.paywall_plan_lifetime_detail)
        SubscriptionStatus.lapsed->PlanCardText(R.string.settings_plan_kicker_none,R.string.subscription_ended_title,R.string.subscription_ended_body)
        else->PlanCardText(R.string.settings_plan_kicker_none,R.string.settings_plan_title_none,
            if(trialAvailable) R.string.settings_plan_body_none else R.string.settings_plan_body_none_no_trial)
    }

    /** The card opens the Subscription page for a known plan or a lapse; otherwise the plans carousel, as before. */
    fun cardOpensSubscription(summary:SubscriptionSummary)=summary.status in setOf(SubscriptionStatus.renewing,SubscriptionStatus.ending,
        SubscriptionStatus.lifetime,SubscriptionStatus.lapsed,SubscriptionStatus.active)

    /** An active subscriber (trial or paid, renewing or ending) can buy Lifetime; Lifetime owners and lapsed users cannot (they see plans). */
    fun offersSwitchToLifetime(summary:SubscriptionSummary)=summary.status in setOf(SubscriptionStatus.renewing,SubscriptionStatus.ending,SubscriptionStatus.active)

    /** The open Subscription page closes only when there is definitely nothing to describe: no plan, or no Play billing. */
    fun pageCloses(summary:SubscriptionSummary,enforced:Boolean)=!enforced || summary.status==SubscriptionStatus.none

    /** A passing state shown on the open page instead of closing it. */
    /**
     * Restore purchases asks Play again for this account's purchases. The page offers it where that can change the answer:
     * verification failed (its notice says to try it), a payment still pending, and a plan that ended (it may have been
     * bought again on another device or account). Checking is already asking, and a known plan has nothing to restore.
     */
    fun offersRestore(summary:SubscriptionSummary)=summary.status in setOf(SubscriptionStatus.unverified,SubscriptionStatus.pending,SubscriptionStatus.lapsed)

    @StringRes fun pageNotice(summary:SubscriptionSummary):Int?=when(summary.status) {
        SubscriptionStatus.unknown->R.string.export_access_checking
        SubscriptionStatus.pending->R.string.billing_pending_payment
        SubscriptionStatus.unverified->R.string.billing_verification_failed
        else->null
    }

    fun page(summary:SubscriptionSummary):SubscriptionPageText?=when(summary.status) {
        SubscriptionStatus.renewing->SubscriptionPageText(R.string.settings_plan_kicker,planTitle(summary.plan),R.string.subscription_body_renewing,
            planValue(summary.plan),R.string.subscription_status_renewing,true,R.string.subscription_footnote_renewing)
        SubscriptionStatus.ending->SubscriptionPageText(R.string.settings_plan_kicker_ending,planTitle(summary.plan),R.string.subscription_body_ending,
            planValue(summary.plan),R.string.subscription_status_ending,false,R.string.subscription_footnote_ending)
        SubscriptionStatus.active->SubscriptionPageText(R.string.settings_plan_kicker,planTitle(summary.plan),R.string.billing_cached,
            planValue(summary.plan),R.string.export_access_verified,false,null)
        /** "Nothing renews" would be false beside the still-renewing warning, so the body names that subscription instead. */
        SubscriptionStatus.lifetime->SubscriptionPageText(R.string.settings_plan_kicker,R.string.paywall_plan_lifetime,
            when { summary.subscriptionAlsoRenewing->R.string.subscription_body_lifetime_also_renewing
                !summary.renewalKnown->R.string.billing_cached;else->R.string.subscription_body_lifetime },
            R.string.paywall_plan_lifetime,R.string.subscription_status_lifetime,false,null)
        else->null
    }

    @StringRes private fun planValue(plan:StorePlan?)=when(plan) {
        StorePlan.weekly->R.string.paywall_plan_weekly
        StorePlan.yearly->R.string.paywall_plan_yearly
        StorePlan.lifetime->R.string.paywall_plan_lifetime
        null->R.string.subscription_value_in_play
    }

    @StringRes fun endedFootnote(trialAvailable:Boolean)=if(trialAvailable) R.string.subscription_ended_plans_trial else R.string.subscription_ended_plans
}
