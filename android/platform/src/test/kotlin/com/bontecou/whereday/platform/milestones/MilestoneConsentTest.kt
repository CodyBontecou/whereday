package com.bontecou.whereday.platform.milestones

import org.junit.Assert.*
import org.junit.Test

class MilestoneConsentTest {
    @Test fun regionAnswersParseStrictly() {
        assertEquals(RegionRule.optIn,RegionRule.parse("""{"rule":"opt-in"}"""))
        assertEquals(RegionRule.optOut,RegionRule.parse("""{ "rule": "opt-out" }"""))
        listOf("","null","[]","""{"rule":"maybe"}""","""{"rules":"opt-out"}""","<html>").forEach {assertNull(it,RegionRule.parse(it))}
    }

    @Test fun consentTable() {
        fun c(rule:RegionRule?,choice:SharingChoice,resolved:Boolean=true)=MilestoneConsent(rule,choice,resolved)
        // Opt-out region: on by default with a notice until the person decides.
        assertEquals("default",c(RegionRule.optOut,SharingChoice.undecided).basis)
        assertEquals(WelcomeConsent.notice,c(RegionRule.optOut,SharingChoice.undecided).welcome)
        assertNull(c(RegionRule.optOut,SharingChoice.declined).basis)
        assertEquals("explicit",c(RegionRule.optOut,SharingChoice.allowed).basis)
        // Opt-in region, or no answer (treated as opt-in): off until Allow.
        for(rule in listOf(RegionRule.optIn,null)) {
            assertFalse(c(rule,SharingChoice.undecided).sharing)
            assertEquals(WelcomeConsent.prompt,c(rule,SharingChoice.undecided).welcome)
            assertEquals("explicit",c(rule,SharingChoice.allowed).basis)
            assertNull(c(rule,SharingChoice.declined).basis)
        }
        // A decision hides the cover line; so does a pending region answer.
        SharingChoice.entries.filter {it!=SharingChoice.undecided}.forEach {assertEquals(WelcomeConsent.none,c(RegionRule.optIn,it).welcome)}
        assertEquals(WelcomeConsent.none,c(null,SharingChoice.undecided,resolved=false).welcome)
        assertTrue(c(null,SharingChoice.undecided,resolved=false).waiting)
        assertFalse(c(null,SharingChoice.allowed,resolved=false).waiting)
        // A failed lookup shows the prompt, but what was reached keeps waiting for a retry.
        assertTrue(c(null,SharingChoice.undecided,resolved=true).waiting)
        assertFalse(c(RegionRule.optIn,SharingChoice.undecided,resolved=true).waiting)
    }
}
