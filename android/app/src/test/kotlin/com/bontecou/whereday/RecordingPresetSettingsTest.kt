package com.bontecou.whereday

import com.bontecou.whereday.data.AppSettings
import com.bontecou.whereday.data.SETUP_SWITCH_PENDING
import com.bontecou.whereday.domain.RecordingPreset
import com.bontecou.whereday.domain.RouteSamplingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecordingPresetSettingsTest {
    @Test fun applyingWritesThePresetAndLeavesTimeSampling() {
        val tuned=AppSettings(distanceFilter=200,stopAfterHours=8,routeSamplingMode=RouteSamplingMode.time.key,routeSampleIntervalSeconds=30)
        RecordingPreset.entries.forEach {preset->
            val applied=tuned.applying(preset)
            assertEquals(RouteSamplingMode.distance.key,applied.routeSamplingMode)
            assertEquals(preset.distanceMeters,applied.distanceFilter)
            assertEquals(preset.stopAfterHours,applied.stopAfterHours)
            assertEquals(30,applied.routeSampleIntervalSeconds)
            assertEquals(preset,applied.recordingPreset)
        }
    }

    @Test fun tunedSettingsAreCustom() {
        assertNull(AppSettings(distanceFilter=25,stopAfterHours=4).recordingPreset)
        assertNull(AppSettings(distanceFilter=25,routeSamplingMode=RouteSamplingMode.distanceAndTime.key).recordingPreset)
        assertNull(AppSettings().recordingPreset)
    }

    @Test fun onboardingPreselectsRoutesOnFreshInstallAndKeepsCustomOnReplay() {
        assertEquals(RecordingPreset.routes,AppSettings().onboardingPreset)
        assertEquals(RecordingPreset.everyStep,AppSettings(onboarded=false,distanceFilter=5,stopAfterHours=2).onboardingPreset)
        assertNull(AppSettings(distanceFilter=50).onboardingPreset)
        assertNull(AppSettings(routeSamplingMode=RouteSamplingMode.time.key).onboardingPreset)
    }

    @Test fun everyStepSwitchesToPlacesPlusRoutesAndNothingElseDoes() {
        assertEquals(RecordingPreset.routes,RecordingPreset.everyStep.afterAutoStop)
        assertNull(RecordingPreset.routes.afterAutoStop)
        assertNull(RecordingPreset.places.afterAutoStop)
    }

    @Test fun setupSwitchClearsTheAutoStopAndAppliesOnlyToTheSetupRecording() {
        val setup=AppSettings(saveBatteryWhenStill=true).applying(RecordingPreset.everyStep).armingSetupSwitch()
        assertEquals(SETUP_SWITCH_PENDING,setup.setupSwitch)
        val running=setup.claimingSetupSwitch("session-1")
        assertEquals("session-1",running.setupSwitch)
        assertNull(running.switchingAtLimit("session-2"))
        val switched=requireNotNull(running.switchingAtLimit("session-1"))
        assertEquals(RecordingPreset.routes,switched.recordingPreset)
        assertEquals(0,switched.stopAfterHours)
        assertNull(switched.setupSwitch)
        assertEquals(true,switched.saveBatteryWhenStill)
        // Once switched, a later timed recording has no switch left.
        assertNull(switched.applying(RecordingPreset.everyStep).switchingAtLimit("session-1"))
    }

    @Test fun otherPresetsAndSettingsChoicesDropThePendingSwitch() {
        assertNull(AppSettings().applying(RecordingPreset.routes).armingSetupSwitch().setupSwitch)
        val running=AppSettings().applying(RecordingPreset.everyStep).armingSetupSwitch().claimingSetupSwitch("s")
        assertNull(running.applying(RecordingPreset.places).withoutStaleSetupSwitch().setupSwitch)
        assertNull(running.copy(stopAfterHours=4).withoutStaleSetupSwitch().setupSwitch)
        assertEquals("s",running.copy(saveBatteryWhenStill=true).withoutStaleSetupSwitch().setupSwitch)
        // Custom settings from a replayed setup keep their values and never arm the switch.
        val custom=AppSettings(distanceFilter=50,stopAfterHours=4)
        assertEquals(custom,custom.armingSetupSwitch())
        // A restart keeps the switch for the new session while the preset still has its auto-stop, and drops it otherwise.
        assertEquals("s2",running.claimingSetupSwitch("s2").setupSwitch)
        assertNull(AppSettings().claimingSetupSwitch("s2").setupSwitch)
    }
}
