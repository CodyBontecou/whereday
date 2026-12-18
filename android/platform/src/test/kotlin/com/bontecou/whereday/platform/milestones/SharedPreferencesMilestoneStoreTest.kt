package com.bontecou.whereday.platform.milestones

import android.content.Context
import org.robolectric.RuntimeEnvironment
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SharedPreferencesMilestoneStoreTest {
    @Test fun roundTripsInTheAppMilestonesFile() {
        val context=RuntimeEnvironment.getApplication()
        val store=SharedPreferencesMilestoneStore(context)
        assertNull(store.regionRule);assertEquals(SharingChoice.undecided,store.choice)
        store.regionRule=RegionRule.optIn
        store.choice=SharingChoice.allowed
        store.recorded=setOf("onboarding_step|cover","first_export|")
        store.queue=listOf(MilestoneEvent.of(MilestoneName.onboardingStep,"cover"),MilestoneEvent.of(MilestoneName.firstExport))
        val reread=SharedPreferencesMilestoneStore(context.getSharedPreferences("app_milestones",Context.MODE_PRIVATE))
        assertEquals(RegionRule.optIn,reread.regionRule)
        assertEquals(SharingChoice.allowed,reread.choice)
        assertEquals(setOf("onboarding_step|cover","first_export|"),reread.recorded)
        assertEquals(store.queue,reread.queue)
        store.regionRule=null;store.queue=emptyList()
        assertNull(reread.regionRule);assertTrue(reread.queue.isEmpty())
    }
}
