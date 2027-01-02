package com.bontecou.whereday

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.content.IntentFilter
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.bontecou.whereday.domain.Coordinate
import com.bontecou.whereday.domain.Visit
import com.bontecou.whereday.platform.AppGraph
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import java.io.File
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/** The month recap's headline and top places on screen, and the image it shares. */
class MonthRecapCardTest {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    private val instrumentation get()=InstrumentationRegistry.getInstrumentation()
    private val context get()=instrumentation.targetContext
    private val zone=ZoneId.of("UTC")
    private val month=YearMonth.of(2026,11)
    private val longName="The Extraordinarily Long Name of a Neighborhood Community Garden and Reading Room"
    @Before fun setup() {
        check(context.packageName=="com.bontecou.whereday.mapqa")
        runBlocking {AppGraph.from(context).preferences.update {it.copy(networkGeocoding=false)}}
    }
    private fun visit(day:Int,hours:Long,name:String?,country:String?="US"):Visit {
        val start=month.atDay(day).atTime(8,0).atZone(zone).toInstant()
        return Visit("recap-card-$day",Coordinate(18.0,-66.0+day),start,start.plusSeconds(hours*3600),name,countryCode=country)
    }
    private fun show(visits:List<Visit>,distances:List<Double> = emptyList()) {
        val recap=MonthRecap.of(month,zone,visits,distances,emptySet(),emptySet(),Instant.parse("2026-12-02T00:00:00Z"))
        compose.setContent {WheredayTheme(false) {MonthRecapScreen(AppGraph.from(context),true,{recap}) {}}}
        compose.waitUntil(10_000) {compose.onAllNodesWithTag("recap-card").fetchSemanticsNodes().isNotEmpty()}
    }
    private fun place(index:Int)=compose.onNodeWithTag("recap-place-$index").performScrollTo()

    @Test fun headlineAndTopPlacesShowTheMonthsTotals() {
        show(listOf(visit(2,10,"Home"),visit(3,9,null),visit(4,8,"Cafe","CA"),visit(5,1,"Park")),List(30) {if(it==3) 4200.0 else 0.0})
        compose.onNodeWithTag("recap-headline").assertTextEquals("4 days, 4 places, 2 countries.")
        place(0).assertTextEquals("Home","10h")
        place(1).assertTextEquals(context.getString(R.string.calendar_unknown_place),"9h")
        place(2).assertTextEquals("Cafe","8h")
        compose.onNodeWithTag("recap-place-3").assertDoesNotExist()
    }
    @Test fun aMonthWithNoMovementOrPlacesLeavesOutWhatIsNotKnown() {
        show(emptyList())
        compose.onNodeWithTag("recap-headline").assertTextEquals("0 days, 0 places.")
        compose.onNodeWithTag("recap-place-0").assertDoesNotExist()
    }
    /** The PNG is the whole card, scrolled-off parts included, and a long name ends before the hours and the card's edge. */
    @Test fun theSharedImageHoldsTheWholeCardAndLongNamesStayInside() {
        show(listOf(visit(2,10,longName),visit(3,9,"Cafe"),visit(4,2,"Park")))
        place(0).assertTextEquals(longName,"10h")
        val card=compose.onNodeWithTag("recap-card").fetchSemanticsNode()
        val rows=(0..2).map {compose.onNodeWithTag("recap-place-$it").fetchSemanticsNode()}
        val dir=File(context.cacheDir,"recaps").apply {deleteRecursively()}
        val chooser=Instrumentation.ActivityMonitor(IntentFilter(Intent.ACTION_CHOOSER),Instrumentation.ActivityResult(Activity.RESULT_OK,null),true)
        instrumentation.addMonitor(chooser)
        try {
            compose.onNodeWithTag("recap-share").performClick()
            compose.waitUntil(15_000) {chooser.hits>0}
        } finally {instrumentation.removeMonitor(chooser)}
        val file=dir.listFiles()!!.single();assertEquals("whereday-${YearMonth.now()}.png",file.name)
        val image=BitmapFactory.decodeFile(file.path)
        // The tag's bounds are the card's content: its paper adds 22 dp at the sides, 24 dp above and 20 dp below.
        val dp=context.resources.displayMetrics.density;val padLeft=22*dp;val padTop=24*dp
        assertEquals(card.size.width+44*dp,image.width.toFloat(),2f);assertEquals(card.size.height+44*dp,image.height.toFloat(),2f)
        for(row in rows) {
            val top=(row.positionInRoot.y-card.positionInRoot.y+padTop).toInt();val bottom=top+row.size.height
            assertTrue("row inside the image",top>=0 && bottom<=image.height)
            val left=(row.positionInRoot.x-card.positionInRoot.x+padLeft).toInt();val right=left+row.size.width
            fun colors(columns:IntRange)=columns.flatMap {x->(top+2 until bottom-2).map {y->image.getPixel(x,y)}}.toSet().size
            assertTrue("the row is drawn",colors(left until right)>2)
            assertEquals("nothing runs into the right margin",1,colors(right+2 until image.width-2))
        }
    }
}
