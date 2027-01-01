package com.bontecou.whereday

import android.app.NotificationManager
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.bontecou.whereday.data.*
import com.bontecou.whereday.domain.RecordingPreset
import com.bontecou.whereday.platform.AppGraph
import com.bontecou.whereday.platform.QaScriptedLocation
import com.bontecou.whereday.platform.RecordingRuntime
import com.bontecou.whereday.platform.RecordingService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

/** QA-only (mapQa): onboarded, empty journal, then a scripted recording whose auto-stop deadline is shortened to about
 *  12 s (the setting only counts hours) so the limit behaviour can be watched. The screen reports the recording, its
 *  deadline, the preset and the notifications the app has posted. Grant location and notifications first.
 *  This class is the timed recording:
 *  a Settings auto-stop of 1 hour, so the limit stops it and posts "Recording stopped". */
open class DemoRecordingLimitActivity:androidx.activity.ComponentActivity() {
    protected open val fromSetup get()=false
    override fun onCreate(state:android.os.Bundle?) {
        super.onCreate(state)
        check(packageName.endsWith(".mapqa")) {"Demo data is for the disposable QA package only"}
        val graph=AppGraph.from(this)
        val notifications=getSystemService(NotificationManager::class.java)
        var summary by mutableStateOf("starting")
        setContent {
            WheredayTheme(isSystemInDarkTheme()) {
                Surface(Modifier.fillMaxSize().semantics {testTagsAsResourceId=true}) {
                    Column(Modifier.safeDrawingPadding().padding(24.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Text("QA recording limit",Modifier.testTag("qa-limit-title"))
                        Text(summary,Modifier.testTag("qa-limit-state"))
                    }
                }
            }
        }
        lifecycleScope.launch {
            RecordingService.stop(this@DemoRecordingLimitActivity)
            graph.journalClear.clear().join()
            notifications.cancelAll()
            val preset=if(fromSetup) RecordingPreset.everyStep else RecordingPreset.routes
            graph.preferences.update {
                val base=it.copy(onboarded=true,accessGateCleared=true,networkGeocoding=false,inferredEnabled=false,saveBatteryWhenStill=false).applying(preset)
                if(fromSetup) base.armingSetupSwitch() else base.copy(stopAfterHours=1,setupSwitch=null)
            }
            QaScriptedLocation.enabled=true
            delay(1_000)
            RecordingService.start(this@DemoRecordingLimitActivity)
            while(!RecordingRuntime.active.value) delay(200)
            graph.history.dao.recording()?.let {graph.history.dao.put(it.copy(deadline=Instant.now().plus(Duration.ofSeconds(12))))}
            while(true) {
                val row=graph.history.dao.recording()
                val settings=graph.preferences.settings.first()
                val active=notifications.activeNotifications
                val stopped=active.count {it.id==41}
                summary="recording=${if(RecordingRuntime.active.value) "on" else "off"} deadline=${if(row?.deadline==null) "none" else "set"} " +
                    "stopAfterHours=${settings.stopAfterHours} recordingNotes=${active.count {it.id==40}} stoppedNotes=$stopped"
                delay(1_000)
            }
        }
    }
}

/** Same, for a recording started from setup with Every step (the 2-hour preset). */
class DemoSetupRecordingLimitActivity:DemoRecordingLimitActivity() {override val fromSetup get()=true}
