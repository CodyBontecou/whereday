package com.bontecou.whereday.platform.milestones

import com.google.gson.JsonParser

/** The website's consent rule for this region (`GET https://whereday.com/_i/region`). */
enum class RegionRule(val wire:String) {
    optIn("opt-in"),
    optOut("opt-out");

    companion object {
        fun fromWire(value:String?):RegionRule?=entries.firstOrNull {it.wire==value?.trim()?.lowercase()}

        /** `{ "rule": "opt-in" | "opt-out" }`; anything else is no answer. */
        fun parse(body:String):RegionRule?=runCatching {
            fromWire(JsonParser.parseString(body).asJsonObject["rule"]?.asString)
        }.getOrNull()
    }
}

/** What the person chose on the onboarding prompt or the Settings switch. */
enum class SharingChoice { undecided, allowed, declined }

/** What the first onboarding screen shows about anonymous setup counts. */
enum class WelcomeConsent {
    /** Region not known yet, or the person already decided. */
    none,
    /** Opt-out region, on by default: one muted line. */
    notice,
    /** Opt-in (or unknown) region, no decision yet: No thanks / Allow. */
    prompt,
}

/**
 * The consent table: the region rule ([rule] null = unknown, treated as opt-in) and the person's choice.
 * [resolved] is false while the region answer is still pending (or never asked, in debug builds).
 */
data class MilestoneConsent(val rule:RegionRule?,val choice:SharingChoice,val resolved:Boolean) {
    /** The payload's `consent` value; null while sharing is off. */
    val basis:String? get()=when(choice) {
        SharingChoice.allowed->"explicit"
        SharingChoice.declined->null
        SharingChoice.undecided->if(rule==RegionRule.optOut) "default" else null
    }
    val sharing:Boolean get()=basis!=null
    val welcome:WelcomeConsent get()=when {
        !resolved || choice!=SharingChoice.undecided->WelcomeConsent.none
        rule==RegionRule.optOut->WelcomeConsent.notice
        else->WelcomeConsent.prompt
    }
    /**
     * Before the region is known an undecided install can't tell yet: milestones wait in memory, also after a
     * failed lookup (it counts as opt-in for the prompt) until a retry answers.
     */
    val waiting:Boolean get()=rule==null && choice==SharingChoice.undecided
}
