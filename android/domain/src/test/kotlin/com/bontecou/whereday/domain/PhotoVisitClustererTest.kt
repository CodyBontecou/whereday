package com.bontecou.whereday.domain

import org.junit.Assert.*
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

/** Mirrors IsoMeTests/PhotoVisitClustererTests.swift case for case, with the same base time and offsets. */
class PhotoVisitClustererTest {
    private val base=Instant.ofEpochSecond(1_700_000_000)
    private fun photo(minutes:Long,lat:Double=40.0,lon:Double=-70.0)=PhotoFix(base.plusSeconds(minutes*60),Coordinate(lat,lon))

    @Test fun nearbyPhotosFormOneVisitWithMargin() {
        val result=PhotoVisitClusterer.cluster(listOf(photo(30),photo(0),photo(10,lat=40.0005)))
        assertEquals(1,result.size)
        assertEquals(3,result[0].photoCount)
        assertEquals(base.minus(PhotoVisitClusterer.margin),result[0].arrivedAt)
        assertEquals(base.plusSeconds(30*60).plus(PhotoVisitClusterer.margin),result[0].departedAt)
    }
    @Test fun distantPhotosSplitAndSinglePhotosAreDropped() {
        assertEquals(2,PhotoVisitClusterer.cluster(listOf(photo(0),photo(5),photo(10,lat=41.0),photo(15,lat=41.0),photo(20,lat=42.0))).size)
    }
    @Test fun longGapSplitsSamePlace() {
        assertEquals(2,PhotoVisitClusterer.cluster(listOf(photo(0),photo(5),photo(600),photo(605))).size)
    }
    @Test fun recordedVisitsAndDismissalsWin() {
        val suggestions=PhotoVisitClusterer.cluster(listOf(photo(0),photo(5),photo(600),photo(605)))
        val existing=listOf<Pair<Instant,Instant?>>(base.minusSeconds(3600) to base.plusSeconds(3600))
        val kept=PhotoVisitClusterer.removingOverlaps(suggestions,existing)
        assertEquals(1,kept.size)
        assertTrue(PhotoVisitClusterer.removingOverlaps(kept,emptyList(),setOf(kept[0].id)).isEmpty())
    }
    @Test fun openVisitOverlapsEverythingAfterItsArrival() {
        val suggestions=PhotoVisitClusterer.cluster(listOf(photo(0),photo(5)))
        assertTrue(PhotoVisitClusterer.removingOverlaps(suggestions,listOf<Pair<Instant,Instant?>>(base.minusSeconds(60) to null)).isEmpty())
        assertEquals(1,PhotoVisitClusterer.removingOverlaps(suggestions,listOf<Pair<Instant,Instant?>>(base.plusSeconds(3600) to null)).size)
    }
    @Test fun idMatchesIosFormat() {
        val s=SuggestedPhotoVisit(Coordinate(-40.1239,70.9999),Instant.ofEpochSecond(1_699_999_700),base,2)
        assertEquals("1699999700--40123-70999",s.id)
    }
    @Test fun rangeStartsAtTwelveWeeksAndExtends() {
        val now=Instant.parse("2026-12-21T15:30:00Z")
        val twelve=PhotoVisitSuggestionRange.range(PhotoVisitSuggestionRange.defaultWeeks,now,ZoneOffset.UTC)
        val twentyFour=PhotoVisitSuggestionRange.range(24,now,ZoneOffset.UTC)
        assertEquals(12,PhotoVisitSuggestionRange.defaultWeeks)
        assertEquals(Instant.parse("2026-09-28T00:00:00Z"),twelve.from)
        assertTrue(twentyFour.from<twelve.from)
        assertTrue(twelve.contains(now))
    }
    @Test fun nearestSavedPlaceWithinItsRadiusNamesTheStop() {
        val far=SavedPlace(name="Far",coordinate=Coordinate(40.0010,-70.0),radius=500.0)
        val near=SavedPlace(name="Near",coordinate=Coordinate(40.0003,-70.0),radius=150.0)
        val outside=SavedPlace(name="Outside",coordinate=Coordinate(41.0,-70.0),radius=150.0)
        val spot=Coordinate(40.0,-70.0)
        assertEquals("Near",PhotoVisitClusterer.savedPlace(spot,listOf(far,outside,near))?.name)
        assertNull(PhotoVisitClusterer.savedPlace(spot,listOf(outside)))
    }
}
