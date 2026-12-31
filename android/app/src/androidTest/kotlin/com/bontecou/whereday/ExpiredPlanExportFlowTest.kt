package com.bontecou.whereday

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.bontecou.whereday.billing.*
import com.bontecou.whereday.data.*
import com.bontecou.whereday.domain.*
import com.bontecou.whereday.export.ExportFormat
import com.bontecou.whereday.platform.*
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import java.time.LocalDate

/** A store-like billing session with no verified plan (QaExpiredPlan, mapQa only; no Play purchase): the real export engine prepares a
 *  country CSV, a backup and a file export from recorded data, while recording and visit monitoring are still refused, which is
 *  what opens the paywall. The Backup screen shows no lock or plan button. */
class ExpiredPlanExportFlowTest {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    private val target get()=InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var graph:AppGraph
    private lateinit var purchases:PurchaseController
    @Before fun setup()=runBlocking {
        check(target.packageName=="com.bontecou.whereday.mapqa")
        QaExpiredPlan.request(target)
        graph=AppGraph.from(target)
        graph.photoPlaces.clearCache {withContext(Dispatchers.IO) {graph.database.clearAllTables()}}
        graph.history.dao.put(StayRow(CountryStay("expired-stay","PR",LocalDate.parse("2024-01-01"),LocalDate.parse("2024-01-02"))))
        // A controller created now reads the marker: billing is enforced and nothing is verified.
        purchases=PurchaseController(target)
        Unit
    }
    @After fun cleanup()=runBlocking {
        QaExpiredPlan.clear(target)
        if(::graph.isInitialized) graph.photoPlaces.clearCache {withContext(Dispatchers.IO) {graph.database.clearAllTables()}}
        Unit
    }
    @Test fun anExpiredPlanStillPreparesFileExportCountryCsvAndBackupButRefusesTracking()=runBlocking {
        assertTrue(purchases.enforced)
        val files=ExportFiles(target,graph.database,purchases::requireAccess) {}
        try {
            val csv=withTimeout(30_000) {files.prepareCountryDays(CountryDayBounds())}
            assertNotNull(csv)
            assertNotNull(withTimeout(30_000) {files.prepareBackup()})
            assertNotNull(withTimeout(30_000) {files.prepare(ExportFileRequest(setOf(ExportFormat.json)))})
        } finally {files.clearCache()}
        try {purchases.requireAccess(Capability.recording);fail("Recording must need a plan")} catch(_:VerifiedAccessRequired) {}
    }
    @Test fun theBackupScreenOffersTheBackupWithNoLockOrPlanButton() {
        compose.setContent {MaterialTheme {BackupScreen(graph,false,{},{})}}
        compose.onNodeWithTag("backup-screen").assertExists()
        compose.onNodeWithTag("backup-locked").assertDoesNotExist()
        compose.onNodeWithTag("backup-plans").assertDoesNotExist()
        compose.onNodeWithTag("history-export-open").assertExists()
    }
}
