package com.bontecou.whereday

import android.Manifest
import android.app.NotificationManager
import androidx.test.platform.app.InstrumentationRegistry
import com.bontecou.whereday.data.AppSettings
import com.bontecou.whereday.domain.RecordingPreset
import com.bontecou.whereday.platform.AppGraph
import com.bontecou.whereday.platform.QaScriptedLocation
import com.bontecou.whereday.platform.RecordingRuntime
import com.bontecou.whereday.platform.RecordingService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.*
import org.junit.Assert.*
import java.time.Duration
import java.time.Instant

/**
 * The real recording service on the disposable QA package with scripted location and a deadline shortened to a few
 * seconds (the auto-stop setting only counts hours). The ticker checks every 5 s.
 */
class RecordingLimitServiceTest {
    private val context get()=InstrumentationRegistry.getInstrumentation().targetContext
    private val graph get()=AppGraph.from(context)
    private val notifications get()=context.getSystemService(NotificationManager::class.java)

    @Before fun guard() {
        check(context.packageName=="com.bontecou.whereday.mapqa")
        listOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.POST_NOTIFICATIONS).forEach {
            InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(context.packageName,it)
        }
        QaScriptedLocation.enabled=true
        runBlocking {graph.journalClear.awaitReady();stopIfActive();notifications.cancelAll()}
    }
    @After fun cleanup() {runBlocking {stopIfActive()};QaScriptedLocation.enabled=false;notifications.cancelAll()}

    private suspend fun stopIfActive() {
        if(!RecordingRuntime.active.value) return
        RecordingService.stop(context);withTimeout(20_000) {while(RecordingRuntime.active.value) delay(100)}
    }
    private suspend fun startWith(settings:(AppSettings)->AppSettings):String {
        graph.preferences.update(settings)
        RecordingService.start(context)
        withTimeout(30_000) {while(!RecordingRuntime.active.value) delay(100)}
        val row=requireNotNull(graph.history.dao.recording())
        assertNotNull("The preset's auto-stop sets a deadline",row.deadline)
        // Shorten the 1-2 h deadline so the ticker reaches it within the test.
        graph.history.dao.put(row.copy(deadline=Instant.now().plus(Duration.ofSeconds(2))))
        return requireNotNull(row.sessionId)
    }

    @Test fun setupRecordingContinuesPastItsLimitAsPlacesPlusRoutes():Unit=runBlocking {
        val session=startWith {it.applying(RecordingPreset.everyStep).armingSetupSwitch()}
        delay(12_000)
        assertTrue("The service keeps recording",RecordingRuntime.active.value)
        val row=requireNotNull(graph.history.dao.recording())
        assertTrue(row.requested);assertEquals(session,row.sessionId);assertNull(row.deadline)
        val settings=graph.preferences.settings.first()
        assertEquals(RecordingPreset.routes,settings.recordingPreset);assertNull(settings.setupSwitch)
        assertTrue(notifications.activeNotifications.none {it.id==41})
    }

    @Test fun laterTimedRecordingStopsAndPostsOneQuietNote():Unit=runBlocking {
        startWith {it.applying(RecordingPreset.routes).copy(stopAfterHours=1,setupSwitch=null)}
        withTimeout(30_000) {while(RecordingRuntime.active.value) delay(200)}
        val posted=notifications.activeNotifications.filter {it.id==41}
        assertEquals(1,posted.size)
        assertEquals("Recording stopped",posted.single().notification.extras.getString(android.app.Notification.EXTRA_TITLE))
        assertEquals("Your 1-hour limit was reached. Tap to record again.",posted.single().notification.extras.getString(android.app.Notification.EXTRA_TEXT))
        assertFalse(graph.history.dao.recording()?.requested==true)
    }

    @Test fun stoppingByHandPostsNothing():Unit=runBlocking {
        startWith {it.applying(RecordingPreset.routes).copy(stopAfterHours=1,setupSwitch=null)}
        stopIfActive()
        delay(6_000)
        assertTrue(notifications.activeNotifications.none {it.id==41})
    }
}
