package com.bontecou.whereday

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.bontecou.whereday.data.VisitOverlap
import com.bontecou.whereday.domain.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.time.Instant

class PhotoVisitSuggestionsTest {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    private val now=Instant.parse("2026-12-21T12:00:00Z")
    private val base=now.minusSeconds(3*86_400)
    private fun fix(minutes:Long,lat:Double=40.0)=PhotoFix(base.plusSeconds(minutes*60),Coordinate(lat,-70.0))

    private class FakeSource(var readable:Boolean=true,val photos:List<PhotoFix>,val places:List<SavedPlace> = emptyList(),var failSave:Exception?=null):PhotoVisitSuggestionSource {
        val saved=mutableListOf<Visit>();val dismissedIds=mutableSetOf<String>();val ranges=mutableListOf<HistoryRange>()
        override fun canRead()=readable
        override suspend fun fixes(range:HistoryRange):List<PhotoFix> {ranges+=range;return photos.filter {range.contains(it.takenAt)}}
        override suspend fun existingVisits()=saved.map {it.arrivedAt to it.departedAt}
        override suspend fun savedPlaces()=places
        override suspend fun reverse(coordinate:Coordinate):PhotoStopName?=null
        override suspend fun save(visit:Visit) {failSave?.let {throw it};saved+=visit}
        override suspend fun dismissed():Set<String> = dismissedIds
        override suspend fun dismiss(id:String) {dismissedIds+=id}
        override fun permissions()=emptyArray<String>()
    }
    private fun show(source:PhotoVisitSuggestionSource) {compose.setContent {MaterialTheme {PhotoVisitSuggestionsPanel(source,{},{now})}}}

    @Test fun addCreatesManualVisitNamedFromSavedPlaceAndRemovesRow() {
        val source=FakeSource(photos=listOf(fix(0),fix(5),fix(600),fix(605)),places=listOf(SavedPlace(name="Cafe QA",coordinate=Coordinate(40.0,-70.0))))
        show(source)
        compose.waitUntil(5000) {compose.onAllNodesWithTag("photo-visit-row-1").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag("photo-visit-suggestion-0").assertTextEquals("Cafe QA")
        compose.onNodeWithTag("photo-visit-add-0").performScrollTo().performClick()
        compose.waitUntil(5000) {compose.onAllNodesWithTag("photo-visit-row-1").fetchSemanticsNodes().isEmpty()}
        assertEquals(1,source.saved.size)
        val visit=source.saved.single()
        assertEquals(VisitSource.manual,visit.source);assertEquals(Confirmation.confirmed,visit.confirmation);assertEquals("Cafe QA",visit.name)
        assertEquals("userEntered",visit.placeSource)
    }
    @Test fun dismissHidesRowAndPersistsId() {
        val source=FakeSource(photos=listOf(fix(0),fix(5)))
        show(source)
        compose.waitUntil(5000) {compose.onAllNodesWithTag("photo-visit-row-0").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag("photo-visit-suggestion-0").assertTextEquals("Photo stop")
        compose.onNodeWithTag("photo-visit-dismiss-0").performScrollTo().performClick()
        compose.waitUntil(5000) {compose.onAllNodesWithTag("photo-visit-empty").fetchSemanticsNodes().isNotEmpty()}
        assertEquals(1,source.dismissedIds.size)
    }
    @Test fun overlapIsReportedAndRowKept() {
        val source=FakeSource(photos=listOf(fix(0),fix(5)),failSave=VisitOverlap(Visit(coordinate=Coordinate(40.0,-70.0),arrivedAt=base)))
        show(source)
        compose.waitUntil(5000) {compose.onAllNodesWithTag("photo-visit-row-0").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag("photo-visit-add-0").performScrollTo().performClick()
        compose.waitUntil(5000) {compose.onAllNodesWithTag("photo-visit-message").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag("photo-visit-row-0").assertExists()
    }
    @Test fun lookFurtherBackAddsTwelveWeeks() {
        val source=FakeSource(photos=emptyList())
        show(source)
        compose.waitUntil(5000) {compose.onAllNodesWithTag("photo-visit-empty").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag("photo-visit-further-back").performScrollTo().performClick()
        compose.waitUntil(5000) {source.ranges.size==2}
        assertTrue(source.ranges[1].from<source.ranges[0].from)
        compose.onNodeWithTag("photo-visit-range").assertExists()
    }
    @Test fun noAccessShowsMessageAndNoList() {
        show(FakeSource(readable=false,photos=emptyList()))
        compose.onNodeWithTag("photo-visit-access-message").assertExists()
        compose.onNodeWithTag("photo-visit-allow").assertExists()
        compose.onAllNodesWithTag("photo-visit-further-back").assertCountEquals(0)
    }
}
