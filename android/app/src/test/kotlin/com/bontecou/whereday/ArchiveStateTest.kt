package com.bontecou.whereday

import com.bontecou.whereday.export.ExportFormat
import com.bontecou.whereday.export.HistoryImportProblem
import com.bontecou.whereday.export.HistoryImportRecordKind
import org.junit.Assert.*
import org.junit.Test
import com.bontecou.whereday.billing.*
import kotlinx.coroutines.runBlocking

class ArchiveStateTest {
    @Test fun historyIsLoadingUntilTheFirstCountArrives() {
        // A null count is the first database read in flight; it must not read as "Nothing recorded yet".
        assertEquals(ArchiveHistory.loading,archiveHistory(null))
        assertEquals(ArchiveHistory.empty,archiveHistory(0))
        assertEquals(ArchiveHistory.stored,archiveHistory(25))
    }

    /** Play billing configured, nothing purchased and no cached grant: a plan that ended, offline (no call may reach Play or the verifier). */
    private fun expiredPlan()=BillingSession(listOf("lifetime","individual"),true,
        object:PurchaseStore {override suspend fun snapshot():StoreSnapshot=error("An export must not query Play")},
        object:PurchaseVerifier {override suspend fun verify(purchase:StorePurchase):PurchaseVerification=error("An export must not call the verifier")},
        {error("No lease to check")},object:GrantCache {
            override suspend fun load():CachedGrant?=null
            override suspend fun save(value:CachedGrant) {}
            override suspend fun clear() {}
        })

    @Test fun anExpiredPlanKeepsFileExportCountryCsvAndBackupOpenWithoutAPurchaseCheck()=runBlocking {
        val session=expiredPlan()
        // File export (share, save, folder), the country CSV and backups all deliver through ExportFiles' fileExport check.
        listOf(Capability.fileExport,Capability.scheduledExport,Capability.webhook,Capability.historyImport,Capability.preview).forEach {capability->
            session.requireAccess(capability);session.requireAccessWithRefresh(capability);assertTrue("$capability",session.hasAccess(capability))
        }
        // Nothing to lock or sell on those screens: the billing state carries no per-export lock any more.
        assertFalse(session.state.value.unlocked)
    }

    @Test fun anExpiredPlanStillRefusesRecordingAndVisitMonitoringSoTheyOpenThePaywall()=runBlocking {
        val session=expiredPlan()
        assertTrue(session.state.value.trackingLocked)
        // MainActivity and VisitMonitoringScreen catch exactly this exception to open the paywall.
        try {session.requireAccess(Capability.recording);fail("Recording must need a plan")} catch(_:VerifiedAccessRequired) {}
        try {session.requireAccessWithRefresh(Capability.recording);fail("Visit monitoring must need a plan")} catch(_:Exception) {}
    }

    @Test fun everyFormatHasAProductNameRatherThanItsEnumName() {
        val expected=mapOf(ExportFormat.json to "JSON",ExportFormat.csv to "CSV",ExportFormat.markdown to "Markdown",ExportFormat.geojson to "GeoJSON",
            ExportFormat.gpx to "GPX",ExportFormat.kml to "KML",ExportFormat.owntracks to "OwnTracks",ExportFormat.overland to "Overland")
        assertEquals(ExportFormat.entries.toSet(),expected.keys)
        expected.forEach {(format,name)->assertEquals(name,recipeFormatName(format))}
    }

    @Test fun everyImportProblemAndRecordHasItsOwnText() {
        assertEquals(HistoryImportProblem.entries.size,HistoryImportProblem.entries.map(::historyImportProblemResource).toSet().size)
        assertEquals(HistoryImportRecordKind.entries.size,HistoryImportRecordKind.entries.map(::historyImportRecordResource).toSet().size)
    }

    @Test fun dialTextOnlyShrinksWhenItsDiagonalLeavesTheRing() {
        assertEquals(1f,circleFitScale(60,40,124f),0f)
        assertEquals(1f,circleFitScale(0,0,124f),0f)
        // 300×400 has a 500 diagonal: it must shrink to a fifth to fit a 100 circle.
        assertEquals(0.2f,circleFitScale(300,400,100f),0.0001f)
    }
}
