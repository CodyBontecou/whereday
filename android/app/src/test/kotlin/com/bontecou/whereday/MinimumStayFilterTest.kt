package com.bontecou.whereday

import com.bontecou.whereday.data.MapLayerSettings
import com.bontecou.whereday.domain.Coordinate
import com.bontecou.whereday.domain.Visit
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

/** The Layers "Shortest stop" filter matches iOS filteredVisits: ongoing stays always show, the minimum is inclusive. */
class MinimumStayFilterTest {
    private val start=Instant.parse("2026-01-01T10:00:00Z")
    private fun visit(id:String,minutes:Long?)=Visit(id=id,coordinate=Coordinate(1.0,2.0),arrivedAt=start,departedAt=minutes?.let {start.plusSeconds(it*60)})
    private val all=listOf(visit("short",4),visit("edge",10),visit("long",45),visit("open",null))

    @Test fun zeroShowsEveryStop() {
        assertEquals(listOf("short","edge","long","open"),MapLayerSettings().filterVisits(all).map {it.id})
    }
    @Test fun dropsFinishedStopsBelowMinimumAndKeepsOngoing() {
        assertEquals(listOf("edge","long","open"),MapLayerSettings(minimumStayMinutes=10).filterVisits(all).map {it.id})
        assertEquals(listOf("long","open"),MapLayerSettings(minimumStayMinutes=15).filterVisits(all).map {it.id})
    }
    @Test fun unknownStoredValueFallsBackToZero() {
        assertEquals(0,MapLayerSettings.normalizedMinimumStay(7));assertEquals(0,MapLayerSettings.normalizedMinimumStay(null))
        assertEquals(30,MapLayerSettings.normalizedMinimumStay(30))
    }
}
