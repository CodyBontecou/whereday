package com.bontecou.whereday

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.bontecou.whereday.data.VisitRow
import com.bontecou.whereday.domain.Coordinate
import com.bontecou.whereday.domain.ReviewSuccess
import com.bontecou.whereday.domain.Visit
import com.bontecou.whereday.platform.AppGraph
import com.bontecou.whereday.platform.ReviewSuccessMoment
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import java.time.YearMonth
import java.time.ZoneId
import java.util.concurrent.CopyOnWriteArrayList

/** Every way out of the month recap in the running app: only its own back arrow, Done and system back count. */
class MonthRecapReviewFlowTest {
    @get:Rule val compose=createEmptyComposeRule()
    private val instrumentation get()=InstrumentationRegistry.getInstrumentation()
    private val context get()=instrumentation.targetContext
    private val graph get()=AppGraph.from(context)
    private val moments=CopyOnWriteArrayList<ReviewSuccessMoment>()
    private val collector=CoroutineScope(Dispatchers.Default)
    private lateinit var activity:MainActivity
    /** Last month has three recorded days and the month before it two; the current month stays empty. */
    @Before fun setup() {
        check(context.packageName=="com.bontecou.whereday.mapqa")
        runBlocking {
            graph.journalClear.clear().join()
            graph.preferences.update {it.copy(onboarded=true,networkGeocoding=false)}
            for((back,days) in listOf(1L to 3,2L to 2)) for(day in 1..days) {
                val start=YearMonth.now().minusMonths(back).atDay(day*5).atTime(10,0).atZone(ZoneId.systemDefault()).toInstant()
                graph.history.dao.put(VisitRow(Visit("recap-$back-$day",Coordinate(18.0,-66.0),start,start.plusSeconds(3600),"Recap QA $day")))
            }
        }
        collector.launch {graph.reviewMilestones.pendingSuccess.collect {if(it!=null) moments+=it}}
        activity=instrumentation.startActivitySync(Intent(context,MainActivity::class.java).setAction(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        await(hasTestTag("navigation-atlas"))
    }
    @After fun cleanup() {
        instrumentation.runOnMainSync {Stage.values().flatMap {ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(it)}.filterIsInstance<MainActivity>().distinct().forEach {it.finish()}}
        collector.cancel();runBlocking {graph.journalClear.clear().join()}
    }
    private fun present(matcher:SemanticsMatcher)=compose.onAllNodes(matcher).fetchSemanticsNodes(atLeastOneRootRequired=false).isNotEmpty()
    private fun await(matcher:SemanticsMatcher) {compose.waitUntil(15_000) {present(matcher)}}
    private fun awaitGone(tag:String) {compose.waitUntil(15_000) {!present(hasTestTag(tag))}}
    /** Opens the recap from Atlas and goes back [months] months, waiting for every month's card on the way. */
    private fun openRecap(months:Int=1) {
        compose.onNodeWithTag("navigation-atlas").performClick();await(hasTestTag("atlas-screen"))
        compose.onNode(hasText(context.getString(R.string.recap_title)) and hasClickAction()).performClick()
        awaitDays(0)
        for(days in listOf(3,2).take(months)) {compose.onNodeWithTag("recap-previous").performClick();awaitDays(days)}
    }
    private fun awaitDays(days:Int)=await(hasTestTag("recap-headline") and hasText(context.resources.getQuantityString(R.plurals.recap_days,days,"$days"),substring=true))
    /** Moment ids are consecutive, so a marker sent before and after [leave] counts what it recorded even if a value was conflated. */
    private fun recordedBy(leave:()->Unit):List<ReviewSuccess> {
        val first=mark();leave();compose.waitForIdle();Thread.sleep(500);val last=mark()
        val between=moments.filter {it.id>first && it.id<last}.map {it.source}
        assertEquals("every moment was seen",(last-first-1).toInt(),between.size)
        return between
    }
    private fun mark():Long {
        val before=moments.lastOrNull()?.id ?: 0L
        graph.reviewMilestones.succeeded(ReviewSuccess.fileExport)
        compose.waitUntil(5000) {moments.any {it.id>before && it.source==ReviewSuccess.fileExport}}
        return moments.last {it.source==ReviewSuccess.fileExport}.id
    }
    @Test fun backArrowDoneAndSystemBackEachRecordOne() {
        val exits=listOf<Pair<String,()->Unit>>("back arrow" to {compose.onNodeWithTag("recap-close").performClick()},
            "Done" to {compose.onNodeWithText(context.getString(R.string.recap_done)).performClick()},"system back" to {Espresso.pressBack()})
        for((name,exit) in exits) {
            openRecap()
            assertEquals(name,listOf(ReviewSuccess.monthRecap),recordedBy {exit();awaitGone("month-recap");await(hasTestTag("atlas-screen"))})
        }
    }
    @Test fun twoRecordedDaysRecordNone() {
        openRecap(2)
        assertEquals(emptyList<ReviewSuccess>(),recordedBy {compose.onNodeWithTag("recap-close").performClick();awaitGone("month-recap")})
    }
    @Test fun aTabSwitchRecordsNone() {
        for(tab in listOf("navigation-places","navigation-atlas")) {
            openRecap()
            assertEquals(tab,emptyList<ReviewSuccess>(),recordedBy {compose.onNodeWithTag(tab).performClick();awaitGone("month-recap")})
        }
    }
    @Test fun aLauncherShortcutOrWidgetLinkRecordsNone() {
        openRecap()
        val shortcut=Intent(context,MainActivity::class.java).setAction(LauncherAction.export.action).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        assertEquals(emptyList<ReviewSuccess>(),recordedBy {instrumentation.runOnMainSync {activity.startActivity(shortcut)};awaitGone("month-recap")})
        openRecap()
        val link=Intent(Intent.ACTION_VIEW,Uri.parse("whereday://atlas")).setPackage(context.packageName)
        assertEquals(emptyList<ReviewSuccess>(),recordedBy {instrumentation.runOnMainSync {activity.startActivity(link)};awaitGone("month-recap")})
    }
    /** Backgrounding leaves the recap open; closing it after coming back still counts, once. */
    @Test fun backgroundingRecordsNoneAndTheLaterCloseRecordsOne() {
        openRecap()
        fun stage():Stage {var value=Stage.DESTROYED;instrumentation.runOnMainSync {value=ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(activity)};return value}
        fun awaitStage(stage:Stage) {val end=System.currentTimeMillis()+15_000;while(stage()!=stage) {check(System.currentTimeMillis()<end) {"never $stage"};Thread.sleep(50)}}
        assertEquals(emptyList<ReviewSuccess>(),recordedBy {
            instrumentation.runOnMainSync {activity.moveTaskToBack(true)};awaitStage(Stage.STOPPED)
            context.startActivity(Intent(context,MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            awaitStage(Stage.RESUMED);await(hasTestTag("month-recap"))
        })
        await(hasTestTag("recap-card"))
        assertEquals(listOf(ReviewSuccess.monthRecap),recordedBy {Espresso.pressBack();awaitGone("month-recap")})
    }
}
