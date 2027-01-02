package com.bontecou.whereday

import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import com.bontecou.whereday.data.PlaceRow
import com.bontecou.whereday.data.VisitRow
import com.bontecou.whereday.domain.*
import com.bontecou.whereday.platform.*
import com.google.android.gms.tasks.Task
import com.google.android.play.core.review.ReviewInfo
import com.google.android.play.core.review.ReviewManager
import com.google.android.play.core.review.testing.FakeReviewManager
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger

/** What the visit editor, the map's visit sheet and the month recap count as a review moment. Play is always its fake:
 * whether the real card appears is Play's choice and never asserted. */
class ReviewMomentsTest {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    private val target get()=InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var graph:AppGraph
    private val successes=mutableListOf<ReviewSuccess>()
    private val showing=mutableStateOf(true)
    private val at=Instant.ofEpochMilli(System.currentTimeMillis()).minusSeconds(7200)
    private val detected=Visit("review-detected",Coordinate(18.0,-66.0),at,at.plusSeconds(1800),"Detected QA")
    private val candidate=VisitCandidate("other","Other QA place","Other street",Coordinate(18.0005,-66.0),55.0,true)
    @Before fun setup()=runBlocking {
        check(target.packageName=="com.bontecou.whereday.mapqa")
        graph=AppGraph.from(target);graph.journalClear.clear().join()
    }
    @After fun cleanup()=runBlocking {if(::graph.isInitialized) graph.journalClear.clear().join()}
    private fun put(visit:Visit)=runBlocking {graph.history.dao.put(VisitRow(visit))}
    private fun stored(id:String=detected.id)=runBlocking {graph.history.dao.visit(id)?.value}
    private fun tag(name:String)=compose.onNodeWithTag(name)
    private fun text(id:Int)=compose.onNodeWithText(target.getString(id))
    private fun awaitClosed() {compose.waitUntil(10_000) {!showing.value};compose.waitForIdle()}
    private fun click(node:SemanticsNodeInteraction)=node.fetchSemanticsNode().config[SemanticsActions.OnClick].action!!

    private fun editor(visit:Visit?,onSuccess:(ReviewSuccess)->Unit={successes+=it}) {
        visit?.let(::put)
        compose.setContent {MaterialTheme {
            if(showing.value) VisitEditor(graph,visit,{showing.value=false},{value,reuse,remember,overlap->graph.history.saveVisit(value,visit,reuse,remember,overlap)},
                visit?.let {{graph.history.deleteVisit(it)}},onSuccess=onSuccess)
        }}
    }
    private fun editorConfirm()=text(R.string.visit_confirm).performScrollTo()
    private fun sheet(visit:Visit=detected,candidates:List<VisitCandidate> = listOf(candidate),onSuccess:(ReviewSuccess)->Unit={successes+=it}) {
        put(visit)
        compose.setContent {MaterialTheme {
            if(showing.value) MapVisitSheet(graph,visit,candidates,true,{showing.value=false},{},{},onSuccess=onSuccess)
        }}
    }

    // Visit editor
    @Test fun editorConfirmingADetectedVisitRecordsOneSuccessAfterItSaved() {
        var savedFirst=false
        editor(detected) {successes+=it;savedFirst=stored()?.confirmation==Confirmation.confirmed}
        val confirm=click(editorConfirm())
        compose.runOnIdle {confirm();confirm()};awaitClosed()
        assertEquals(listOf(ReviewSuccess.visitConfirmed),successes);assertTrue(savedFirst)
    }
    @Test fun editorPlaceCorrectionRecordsNone() {
        editor(detected);tag("visit-name").performTextReplacement("Corrected QA")
        tag("visit-save").performClick();awaitClosed()
        assertEquals(Confirmation.corrected,stored()!!.confirmation);assertTrue(successes.isEmpty())
    }
    @Test fun editorConfirmAfterChangingThePlaceRecordsNone() {
        editor(detected);tag("visit-name").performTextReplacement("Corrected QA")
        editorConfirm().performClick();awaitClosed()
        assertEquals(Confirmation.corrected,stored()!!.confirmation);assertTrue(successes.isEmpty())
    }
    /** These saves end up confirmed, so only the person's intent tells them apart. */
    @Test fun editorConfirmAfterChangingNotesRecordsNone() {
        editor(detected);tag("visit-notes").performScrollTo().performTextReplacement("QA note")
        editorConfirm().performClick();awaitClosed()
        assertEquals(Confirmation.confirmed,stored()!!.confirmation);assertEquals("QA note",stored()!!.notes);assertTrue(successes.isEmpty())
    }
    @Test fun editorConfirmAfterChangingTimesRecordsNone() {
        editor(detected);compose.onNodeWithContentDescription(target.getString(R.string.visit_still_here)).performScrollTo().performClick()
        editorConfirm().performClick();awaitClosed()
        assertEquals(Confirmation.confirmed,stored()!!.confirmation);assertNull(stored()!!.departedAt);assertTrue(successes.isEmpty())
    }
    @Test fun editorFailedSaveRecordsNone() {
        editor(detected);val newer=detected.copy(notes="Concurrent QA edit");put(newer)
        editorConfirm().performClick()
        compose.waitUntil(10_000) {compose.onAllNodesWithTag("visit-editor-error").fetchSemanticsNodes().isNotEmpty()}
        assertEquals(newer,stored());assertTrue(showing.value);assertTrue(successes.isEmpty())
    }
    @Test fun editorCancelRecordsNone() {
        editor(detected);text(R.string.visit_cancel).performClick();awaitClosed()
        assertEquals(detected,stored());assertTrue(successes.isEmpty())
    }
    @Test fun editorCheckOutRecordsNone() {
        editor(detected.copy(source=VisitSource.manual,confirmation=Confirmation.confirmed,departedAt=null))
        tag("visit-checkout").performScrollTo().performClick();awaitClosed()
        assertNotNull(stored()!!.departedAt);assertTrue(successes.isEmpty())
    }
    @Test fun editorAddingAManualVisitRecordsNone() {
        editor(null);tag("visit-name").performTextReplacement("Manual QA")
        tag("visit-latitude").performScrollTo().performTextReplacement("18");tag("visit-longitude").performScrollTo().performTextReplacement("-66")
        tag("visit-save").performClick();awaitClosed()
        assertEquals(1L,runBlocking {graph.history.dao.totalVisitCount()});assertTrue(successes.isEmpty())
    }
    @Test fun editorDeletingADetectedVisitRecordsNone() {
        editor(detected);text(R.string.visit_delete_action).performScrollTo().performClick()
        text(R.string.visit_delete).performClick();awaitClosed()
        assertNull(stored());assertTrue(successes.isEmpty())
    }
    /** A split marks the detected visit confirmed, but it corrects it. */
    @Test fun editorSplittingADetectedVisitRecordsNone() {
        runBlocking {graph.history.dao.put(PlaceRow(SavedPlace("split-place","Split QA place",candidate.coordinate)))}
        editor(detected);tag("visit-split").performScrollTo().performClick()
        tag("visit-split-saved").performScrollTo().performClick()
        compose.waitUntil(10_000) {compose.onAllNodesWithText("Split QA place",substring=true).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithText("Split QA place",substring=true).performClick()
        tag("visit-split-confirm").performClick();awaitClosed()
        assertEquals(2L,runBlocking {graph.history.dao.totalVisitCount()})
        assertEquals(Confirmation.confirmed,stored()!!.confirmation);assertTrue(successes.isEmpty())
    }
    @Test fun editorConfirmationCanceledWhileSavingRecordsNone() {
        val started=CompletableDeferred<Unit>();val canceled=CompletableDeferred<Unit>()
        compose.setContent {MaterialTheme {
            if(showing.value) VisitEditor(graph,detected,{fail("A canceled save must not finish")},{_,_,_,_->
                started.complete(Unit);try {awaitCancellation()} finally {canceled.complete(Unit)}
            },null,onSuccess={successes+=it})
        }}
        editorConfirm().performClick();compose.waitUntil(10_000) {started.isCompleted}
        compose.runOnIdle {showing.value=false};compose.waitUntil(10_000) {canceled.isCompleted}
        compose.waitForIdle();assertTrue(successes.isEmpty())
    }

    // Map sheet
    @Test fun mapSheetConfirmingADetectedVisitRecordsOneSuccessAfterItSaved() {
        var savedFirst=false
        sheet {successes+=it;savedFirst=stored()?.confirmation==Confirmation.confirmed}
        val confirm=click(tag("map-visit-confirm"))
        compose.runOnIdle {confirm();confirm()};awaitClosed()
        assertEquals(listOf(ReviewSuccess.visitConfirmed),successes);assertTrue(savedFirst)
    }
    /** Regression: the sheet's Confirm button also saves another chosen place, which is a correction. */
    @Test fun mapSheetPlaceCorrectionRecordsNone() {
        sheet();tag("map-visit-candidate-1").performScrollTo().performClick()
        tag("map-visit-confirm").performScrollTo().performClick();awaitClosed()
        assertEquals(Confirmation.corrected,stored()!!.confirmation);assertEquals(candidate.name,stored()!!.name);assertTrue(successes.isEmpty())
    }
    @Test fun mapSheetFailedSaveRecordsNone() {
        sheet();val newer=detected.copy(notes="Concurrent QA edit");put(newer)
        tag("map-visit-confirm").performScrollTo().performClick()
        compose.waitUntil(10_000) {compose.onAllNodesWithText(target.getString(R.string.visit_error_save)).fetchSemanticsNodes().isNotEmpty()}
        assertEquals(newer,stored());assertTrue(showing.value);assertTrue(successes.isEmpty())
    }

    // Month recap: reports the recorded days of the month on screen, once, on an explicit close.
    private val closes=mutableListOf<Int>()
    private fun days(month:YearMonth,count:Int)=MonthRecap.of(month,ZoneId.systemDefault(),emptyList(),emptyList(),(0 until count).toSet(),emptySet(),Instant.now())
    private fun recap(load:suspend (YearMonth)->MonthRecap) {
        compose.setContent {MaterialTheme {if(showing.value) MonthRecapScreen(graph,true,load) {closes+=it;ReviewMoments.recapClose(it)?.let(successes::add)}}}
        compose.waitForIdle()
    }
    private val exits=listOf<Pair<String,()->Unit>>("back arrow" to {tag("recap-close").performClick()},
        "Done" to {text(R.string.recap_done).performClick()},"system back" to {Espresso.pressBack()})
    private fun everyExit(load:suspend (YearMonth)->MonthRecap,expectedDays:Int,expected:List<ReviewSuccess>,card:Boolean=true) {
        val loader=mutableStateOf(0)
        compose.setContent {MaterialTheme {key(loader.value) {if(showing.value) MonthRecapScreen(graph,true,load) {closes+=it;showing.value=false;ReviewMoments.recapClose(it)?.let(successes::add)}}}}
        for((name,exit) in exits) {
            closes.clear();successes.clear();compose.runOnIdle {loader.value++;showing.value=true};compose.waitForIdle()
            if(card) compose.waitUntil(5000) {compose.onAllNodesWithTag("recap-card").fetchSemanticsNodes().isNotEmpty()} else tag("recap-card").assertDoesNotExist()
            exit();compose.waitForIdle()
            assertEquals(name,listOf(expectedDays),closes);assertEquals(name,expected,successes)
        }
    }
    @Test fun recapWithThreeDaysRecordsOneSuccessFromEveryClose()=everyExit({days(it,3)},3,listOf(ReviewSuccess.monthRecap))
    @Test fun recapWithTwoDaysRecordsNone()=everyExit({days(it,2)},2,emptyList())
    @Test fun recapStillLoadingRecordsNone()=everyExit({awaitCancellation()},0,emptyList(),card=false)
    @Test fun recapThatFailedToLoadRecordsNone()=everyExit({error("QA load failure")},0,emptyList(),card=false)
    @Test fun recapClosedTwiceBeforeItLeavesRecordsOnce() {
        recap {days(it,3)}
        val arrow=click(tag("recap-close"));val done=click(text(R.string.recap_done))
        compose.runOnIdle {arrow();done();arrow()};compose.waitForIdle()
        assertEquals(listOf(3),closes);assertEquals(listOf(ReviewSuccess.monthRecap),successes)
    }
    @Test fun recapCountsTheMonthOnScreenNotTheOneBeforeIt() {
        val current=YearMonth.now()
        recap {if(it==current) days(it,3) else awaitCancellation()}
        tag("recap-previous").performClick();compose.waitForIdle();tag("recap-close").performClick();compose.waitForIdle()
        assertEquals(listOf(0),closes);assertTrue(successes.isEmpty())
    }
    /** Regression: a canceled load that ends late cleared the month that had replaced it, which then closed as 0 days. */
    @Test fun aMonthLeftWhileLoadingDoesNotClearTheOneOnScreen() {
        val current=YearMonth.now();val release=CompletableDeferred<Unit>();val ended=CompletableDeferred<Unit>()
        recap {
            if(it!=current) days(it,3)
            else try {awaitCancellation()} finally {withContext(NonCancellable) {release.await()};ended.complete(Unit)}
        }
        tag("recap-previous").performClick();compose.waitUntil(5000) {compose.onAllNodesWithTag("recap-card").fetchSemanticsNodes().isNotEmpty()}
        release.complete(Unit);compose.waitUntil(5000) {ended.isCompleted};compose.waitForIdle()
        tag("recap-card").assertExists();tag("recap-close").performClick();compose.waitForIdle()
        assertEquals(listOf(3),closes)
    }
    @Test fun recapRemovedWithoutAnExplicitCloseRecordsNone() {
        recap {days(it,3)};compose.runOnIdle {showing.value=false};compose.waitForIdle()
        assertTrue(closes.isEmpty())
    }

    // From the tap through the real controller and Play bridge to Play's fake manager.
    private fun withFakePlay(block:(ReviewMilestoneController,PlayReviewHost,AtomicInteger)->Unit) {
        var saved=ReviewMilestone(1,LocalDate.now().minusDays(1))
        val store=object:ReviewMilestoneStore {override suspend fun read()=saved;override suspend fun write(value:ReviewMilestone) {saved=value}}
        val controller=ReviewMilestoneController(store,"1.0");val launches=AtomicInteger();val fake=FakeReviewManager(target)
        val manager=object:ReviewManager by fake {
            override fun launchReviewFlow(activity:Activity,info:ReviewInfo):Task<Void> {launches.incrementAndGet();return fake.launchReviewFlow(activity,info)}
        }
        try {block(controller,PlayReviewHost(compose.activity,true) {manager},launches)} finally {controller.close()}
    }
    private fun request(controller:ReviewMilestoneController,host:PlayReviewHost)=runBlocking {
        withTimeout(10_000) {
            while(controller.pendingSuccess.value==null) delay(20)
            while(!withContext(Dispatchers.Main) {host.ready()}) delay(20)
        }
        withContext(Dispatchers.Main) {controller.maybeRequest(host);controller.maybeRequest(host)}
    }
    @Test fun editorConfirmationWaitsForItsDialogThenAsksPlayOnce()=withFakePlay {controller,host,launches->
        editor(detected,controller::succeeded);compose.waitForIdle()
        val dialogUp=java.util.concurrent.atomic.AtomicBoolean()
        compose.waitUntil(10_000) {InstrumentationRegistry.getInstrumentation().runOnMainSync {dialogUp.set(!host.ready())};dialogUp.get()}
        editorConfirm().performClick();awaitClosed();request(controller,host)
        assertEquals(1,launches.get())
    }
    @Test fun mapSheetConfirmationAsksPlayOnce()=withFakePlay {controller,host,launches->
        sheet(onSuccess=controller::succeeded);tag("map-visit-confirm").performScrollTo().performClick();awaitClosed();request(controller,host)
        assertEquals(1,launches.get())
    }

    // The app's own wiring: neither call site passes a callback, so the default must reach the app's controller.
    private fun awaitAppMoment() {
        compose.waitUntil(10_000) {graph.reviewMilestones.pendingSuccess.value!=null}
        assertEquals(ReviewSuccess.visitConfirmed,graph.reviewMilestones.pendingSuccess.value!!.source)
    }
    @Test fun editorReportsToTheAppByDefault() {
        put(detected);assertNull(graph.reviewMilestones.pendingSuccess.value)
        compose.setContent {MaterialTheme {if(showing.value) VisitEditor(graph,detected,{showing.value=false},{value,reuse,remember,overlap->graph.history.saveVisit(value,detected,reuse,remember,overlap)},null)}}
        editorConfirm().performClick();awaitClosed();awaitAppMoment()
    }
    @Test fun mapSheetReportsToTheAppByDefault() {
        put(detected);assertNull(graph.reviewMilestones.pendingSuccess.value)
        compose.setContent {MaterialTheme {if(showing.value) MapVisitSheet(graph,detected,emptyList(),true,{showing.value=false},{},{})}}
        tag("map-visit-confirm").performScrollTo().performClick();awaitClosed();awaitAppMoment()
    }
}
