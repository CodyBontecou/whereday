package com.bontecou.whereday

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.platform.app.InstrumentationRegistry
import com.bontecou.whereday.data.*
import com.bontecou.whereday.domain.*
import com.bontecou.whereday.platform.AppGraph
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import java.time.Duration
import java.time.Instant

/** Places rows, chips, the Unnamed list, rename, note and merge at screen level, on the disposable QA package's own database. */
class PlacesSortScreenTest {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    private val target get()=InstrumentationRegistry.getInstrumentation().targetContext
    private fun id(n:Int)="00000000-0000-0000-0000-00000000000$n"
    private lateinit var graph:AppGraph

    private fun show(withBakery:Boolean=true,extra:suspend (HistoryDao)->Unit={}) {
        check(target.packageName=="com.bontecou.whereday.mapqa")
        graph=AppGraph.from(target)
        runBlocking {
            // During the startup check clear() only returns that check, so an earlier test's rows would stay.
            graph.journalClear.awaitReady();graph.journalClear.clear().join()
            val dao=graph.history.dao;val now=Instant.now()
            listOf(SavedPlace(id(1),"Demo Home",Coordinate(37.70,-122.40),radius=100.0,kind=SavedPlaceKind.home),SavedPlace(id(2),"Beta Cafe",Coordinate(37.71,-122.41),radius=100.0,kind=SavedPlaceKind.cafe),
                SavedPlace(id(3),"Zeta Gym",Coordinate(37.72,-122.42),radius=100.0),SavedPlace(id(4),"Alpha Studio",Coordinate(37.7210,-122.4210),radius=100.0)).forEach {dao.put(PlaceRow(it))}
            var n=0
            suspend fun visits(lat:Double,lon:Double,name:String,days:List<Long>) = days.forEach {d->val a=now.minus(Duration.ofDays(d));dao.put(VisitRow(Visit("sort-${n++}",Coordinate(lat,lon),a,a.plusSeconds(3600),name=name)))}
            visits(37.70,-122.40,"Demo Home",listOf(3));visits(37.71,-122.41,"Beta Cafe",listOf(10,9,8));visits(37.72,-122.42,"Zeta Gym",listOf(2,1));visits(37.7210,-122.4210,"Alpha Studio",listOf(4))
            if(withBakery) visits(37.75,-122.45,"Corner Bakery",listOf(7,6,5))
            extra(dao)
        }
        compose.setContent {MaterialTheme {
            val places by graph.history.dao.observePlaces().collectAsStateWithLifecycle(emptyList())
            SavedPlacesScreen(graph,places.map {it.value},null)
        }}
        compose.waitUntil(10000) {compose.onAllNodesWithTag("saved-place-${id(1)}").fetchSemanticsNodes().isNotEmpty()}
    }
    private fun order():List<String> {
        compose.waitForIdle()
        return compose.onAllNodes(SemanticsMatcher("place row") {it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("saved-place-")==true})
            .fetchSemanticsNodes().sortedBy {it.boundsInRoot.top}.map {it.config[SemanticsProperties.TestTag].takeLast(1)}
    }
    private fun places()=runBlocking {graph.history.dao.places().map {it.value}}
    private fun wait(condition:()->Boolean) = compose.waitUntil(10000) {condition()}

    @Test fun chipsReorderTheListWithHomePinnedFirstAndMostVisitedIsDefault() {
        show()
        compose.onNodeWithTag("saved-sort-mostVisited").assertIsSelected()
        assertEquals(listOf("1","2","3","4"),order())
        compose.onNodeWithTag("saved-sort-recent").performClick();assertEquals(listOf("1","3","4","2"),order())
        compose.onNodeWithTag("saved-sort-alphabetical").performClick();assertEquals(listOf("1","4","2","3"),order())
        compose.onNodeWithTag("saved-sort-mostVisited").performClick();assertEquals(listOf("1","2","3","4"),order())
    }
    @Test fun unnamedChipIsHiddenWithoutSuggestions() {
        show(withBakery=false)
        compose.onNodeWithTag("saved-sort-recent").assertExists()
        compose.onNodeWithTag("saved-sort-unsaved").assertDoesNotExist()
    }
    @Test fun unnamedChipListsTheUnsavedSpotAndSavePlaceAddsIt() {
        show()
        wait {compose.onAllNodesWithTag("saved-sort-unsaved").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag("saved-sort-unsaved").assertTextContains("1",substring=true).performClick()
        compose.onNodeWithText("Corner Bakery").performClick()
        compose.onNodeWithText("UNSAVED").assertExists()
        compose.onNodeWithTag("place-detail-save").performClick()
        wait {places().any {it.name=="Corner Bakery"}}
        compose.onNodeWithTag("place-rename").assertExists()
    }
    private fun row(n:Int,detail:String,count:String) {
        compose.onNodeWithTag("saved-places-content").performScrollToNode(hasTestTag("saved-place-${id(n)}"))
        compose.onNodeWithTag("saved-place-detail-${id(n)}",useUnmergedTree=true).assertTextEquals(detail)
        compose.onNodeWithTag("saved-place-count-${id(n)}",useUnmergedTree=true).assertTextEquals(count)
    }
    @Test fun rowsShowVisitsDaysAndHereNowAndTheHeaderCountsVisitedPlaces() {
        val now=Instant.now()
        show {dao->
            dao.put(PlaceRow(SavedPlace(id(5),"Empty Park",Coordinate(38.5,-122.0),radius=100.0)))
            dao.put(VisitRow(Visit("open",Coordinate(37.7210,-122.4210),now.minusSeconds(60),name="Alpha Studio")))
            // Same moment as Demo Home's other visit: two visits, one day.
            dao.put(VisitRow(Visit("home-again",Coordinate(37.70,-122.40),dao.visit("sort-0")!!.value.arrivedAt.plusMillis(1),now.minus(Duration.ofDays(2)),name="Demo Home")))
        }
        compose.onNodeWithText("5 SAVED · 5 VISITED",ignoreCase=true).assertExists()
        compose.onNodeWithTag("saved-place-count-${id(1)}",useUnmergedTree=true).assertTextEquals("1 day")
        row(2,"Last visit "+java.time.format.DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(java.util.Locale.US,
            lastVisitSkeleton(now.minus(Duration.ofDays(8)).atZone(java.time.ZoneId.systemDefault()).toLocalDate(),java.time.LocalDate.now())),java.util.Locale.US)
            .format(now.minus(Duration.ofDays(8)).atZone(java.time.ZoneId.systemDefault())),"3 visits")
        row(3,"Last visit yesterday","2 visits");row(4,"Here now","2 visits");row(5,"No visits yet","0 visits")
    }
    @Test fun anOverlappingPlaceDoesNotClaimItsNeighboursVisitsInTheDetail() {
        // A wide circle around the gym and the studio, centred beyond both, with one visit of its own.
        show {dao->
            dao.put(PlaceRow(SavedPlace(id(5),"Big Campus",Coordinate(37.7230,-122.4230),radius=1000.0)))
            dao.put(VisitRow(Visit("campus",Coordinate(37.7230,-122.4230),Instant.now().minus(Duration.ofDays(12)),Instant.now().minus(Duration.ofDays(11)),name="Big Campus")))
        }
        compose.onNodeWithTag("saved-places-content").performScrollToNode(hasTestTag("saved-place-${id(5)}"))
        compose.onNodeWithTag("saved-place-count-${id(5)}",useUnmergedTree=true).assertTextEquals("1 visit")
        compose.onNodeWithTag("saved-place-${id(5)}").performClick()
        compose.onNodeWithTag("place-figure-visits").assertTextEquals("1")
    }
    @Test fun mergePickerSearchesSortsByDistanceAndWarnsBeforeMerging() {
        show {dao->dao.put(PlaceRow(SavedPlace(id(5),"Distant Cabin",Coordinate(38.5,-122.0),radius=100.0)))}
        compose.onNodeWithTag("saved-place-${id(3)}").performClick()
        compose.onNodeWithTag("place-merge").performClick()
        val tops=listOf(4,2,1,5).map {compose.onNodeWithTag("place-merge-${id(it)}").fetchSemanticsNode().boundsInRoot.top}
        assertEquals(tops.sorted(),tops)
        compose.onNodeWithTag("place-merge-${id(4)}").assert(hasText("142 m away")).assert(hasText("1 visit"))
        compose.onNodeWithTag("place-merge-search").performTextInput("nothing like it")
        compose.onNodeWithText("No saved places match your search.").assertExists()
        compose.onNodeWithTag("place-merge-search").performTextReplacement("cabin")
        compose.onNodeWithTag("place-merge-${id(4)}").assertDoesNotExist()
        compose.onNodeWithTag("place-merge-${id(5)}").performClick()
        wait {compose.onAllNodesWithTag("place-merge-far").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag("place-merge-radius").assertTextEquals("The match radius grows to 10,000 m.")
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithTag("place-merge").performClick()
        compose.onNodeWithTag("place-merge-${id(4)}").performClick()
        wait {compose.onAllNodesWithTag("place-merge-radius").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag("place-merge-radius").assertTextEquals("The match radius grows to 242 m.")
        compose.onNodeWithTag("place-merge-far").assertDoesNotExist()
        compose.onNodeWithText("can’t be undone",substring=true).assertExists()
        compose.onNodeWithTag("place-merge-confirm").performClick()
        wait {places().none {it.id==id(4)}}
        assertEquals(242.0,places().single {it.id==id(3)}.radius,0.0)
    }
    @Test fun renameNoteAndMergeUpdateThePlaces() {
        show()
        compose.onNodeWithTag("saved-place-${id(3)}").performClick()
        compose.onNodeWithTag("place-rename").performClick()
        compose.onNodeWithTag("place-rename-field").performTextReplacement("Zeta Gym Club")
        compose.onNodeWithTag("place-rename-save").performClick()
        wait {places().any {it.id==id(3) && it.name=="Zeta Gym Club"}}
        compose.onNodeWithTag("place-note").performClick()
        compose.onNodeWithTag("place-note-field").performTextInput("Bring towel")
        compose.onNodeWithTag("place-note-save").performClick()
        wait {places().any {it.id==id(3) && it.notes=="Bring towel"}}
        compose.onNodeWithTag("place-notes").assertTextContains("Bring towel")
        compose.onNodeWithTag("place-merge").performClick()
        compose.onNodeWithTag("place-merge-${id(4)}").performClick()
        compose.onNodeWithTag("place-merge-confirm").performClick()
        wait {places().none {it.id==id(4)}}
        val kept=places().single {it.id==id(3)}
        assertEquals("Zeta Gym Club",kept.name);assertEquals("Bring towel",kept.notes)
    }
}
