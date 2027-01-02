package com.bontecou.whereday.domain

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class PlacesLibraryTest {
    private val base=Instant.parse("2026-01-01T00:00:00Z")
    private fun visit(id:String,lat:Double,lon:Double,day:Long,name:String?="Spot") =
        Visit(id=id,coordinate=Coordinate(lat,lon),arrivedAt=base.plusSeconds(day*86_400),name=name)
    private val home=SavedPlace("h","Zed Home",Coordinate(10.0,10.0),radius=100.0,kind=SavedPlaceKind.home)
    private val cafe=SavedPlace("c","Cafe",Coordinate(20.0,20.0),radius=100.0,kind=SavedPlaceKind.cafe)
    private val gym=SavedPlace("g","Gym",Coordinate(30.0,30.0),radius=100.0)
    private val visits=listOf(visit("1",30.0,30.0,5),visit("2",20.0,20.0,4),visit("3",20.0,20.0,3),visit("4",30.0,30.0,2),visit("5",30.0,30.0,1))

    @Test fun mostVisitedPinsHomeThenOrdersByVisitCount() {
        val library=PlacesLibrary(listOf(cafe,gym,home),visits)
        assertEquals(listOf("h","g","c"),library.sorted(PlacesFilter.mostVisited).map {it.id})
    }
    @Test fun recentOrdersByLatestVisit() {
        val library=PlacesLibrary(listOf(cafe,gym),visits)
        assertEquals(listOf("g","c"),library.sorted(PlacesFilter.recent).map {it.id})
    }
    @Test fun alphabeticalKeepsHomeFirst() {
        val library=PlacesLibrary(listOf(gym,cafe,home),visits)
        assertEquals(listOf("h","c","g"),library.sorted(PlacesFilter.alphabetical).map {it.id})
    }
    @Test fun suggestionsNeedThreeUnmatchedVisitsInOneCell() {
        val far=listOf(visit("a",50.0,50.0,9),visit("b",50.0,50.0,8),visit("c",50.0,50.0,7),visit("d",51.0,51.0,6),visit("e",51.0,51.0,5))
        val library=PlacesLibrary(listOf(gym),visits+far)
        assertEquals(1,library.suggestions.size)
        assertEquals(3,library.suggestions.single().visitCount)
        assertEquals("Spot",library.suggestions.single().name)
        assertEquals(3,library.suggestions.single().visits(library.index).size)
    }
    @Test fun mergePlanMovesVisitsGrowsRadiusAndRenames() {
        val kept=SavedPlace("k","Office",Coordinate(0.0,0.0),radius=100.0,notes="a")
        val removed=SavedPlace("r","Desk",Coordinate(0.0,0.0005),radius=50.0,kind=SavedPlaceKind.work,notes="b")
        val moved=visit("m",0.0,0.0005,1,"Desk")
        val plan=SavedPlaceMergePlan.build(kept,removed,listOf(kept,removed),listOf(moved,visit("x",0.0,0.0,2,"Office")))
        assertEquals(setOf("m"),plan.movedVisitIds);assertEquals(setOf("m"),plan.renamedVisitIds)
        assertTrue(plan.mergedRadius>kept.radius);assertTrue(plan.radiusGrows);assertTrue(plan.coversRemovedPlace)
        val merged=SavedPlaceMergePlan.mergedPlace(kept,removed,plan)
        assertEquals(SavedPlaceKind.work,merged.kind);assertEquals("a\n\nb",merged.notes);assertEquals(plan.mergedRadius,merged.radius,0.0)
    }
    @Test fun mergeRenamesElsewhereOnlyWhenTheUserEnteredTheName() {
        val kept=SavedPlace("k","Morning cafe",Coordinate(0.0,0.0));val removed=SavedPlace("r","Starbucks",Coordinate(0.0,0.0005))
        val inside=visit("inside",0.0,0.0005,1,"Starbucks");val custom=visit("custom",0.0,0.0005,2,"Coffee with Ana")
        val detected=visit("detected",3.0,3.0,3,"Starbucks").copy(placeSource="mapKit");val entered=visit("entered",3.0,3.0,4,"starbucks ").copy(placeSource="userEntered")
        val plan=SavedPlaceMergePlan.build(kept,removed,listOf(removed),listOf(inside,custom,detected,entered))
        assertEquals(setOf("inside","custom"),plan.movedVisitIds);assertEquals(setOf("inside","entered"),plan.renamedVisitIds)
        assertEquals(3,plan.affectedVisitCount)
    }
    @Test fun mergeRadiusIsCappedAndFlagged() {
        val kept=SavedPlace("k","A",Coordinate(0.0,0.0));val removed=SavedPlace("r","B",Coordinate(0.0,5.0))
        val plan=SavedPlaceMergePlan.build(kept,removed,listOf(kept,removed),emptyList())
        assertEquals(SavedPlaceMergePlan.maximumRadius,plan.mergedRadius,0.0);assertFalse(plan.coversRemovedPlace)
    }
    @Test fun mergeInsideTheKeptCircleKeepsItsRadius() {
        val kept=SavedPlace("k","Campus",Coordinate(0.0,0.0),radius=500.0);val removed=SavedPlace("r","Desk",Coordinate(0.0,0.0005),radius=50.0)
        val plan=SavedPlaceMergePlan.build(kept,removed,listOf(kept,removed),emptyList())
        assertEquals(500.0,plan.mergedRadius,0.0);assertFalse(plan.radiusGrows);assertTrue(plan.coversRemovedPlace)
    }
    @Test fun aVisitInsideTwoPlacesCountsOnlyForTheNearest() {
        val near=SavedPlace("near","Bakery",Coordinate(0.0,0.0),radius=200.0);val other=SavedPlace("other","Bank",Coordinate(0.0,0.001),radius=200.0)
        val library=PlacesLibrary(listOf(other,near),listOf(visit("1",0.0,0.0002,1),visit("2",0.0,0.0003,2),visit("3",0.0,0.0008,3)))
        assertEquals(listOf("2","1"),library.index.visits(near).map {it.id});assertEquals(listOf("3"),library.index.visits(other).map {it.id})
        assertTrue(library.index.unmatched.isEmpty())
    }
    @Test fun aVisitJustInsideTheRadiusToTheNorthStillMatches() {
        // At the equator a degree of latitude is shortest (110.57 km); the cheap latitude check must not drop these.
        val place=SavedPlace("p","Pier",Coordinate(0.0,0.0),radius=10_000.0)
        val edge=visit("edge",9_990/110_574.0,0.0,1)
        assertTrue(place.coordinate.distanceTo(edge.coordinate)<=place.radius)
        assertEquals(1,PlaceVisitIndex(listOf(place),listOf(edge)).visits(place).size)
    }
    @Test fun rowsSayLastVisitOrHereNowOrNoVisits() {
        val open=visit("open",20.0,20.0,9);val closed=visits.map {it.copy(departedAt=it.arrivedAt.plusSeconds(60))}
        val addressed=SavedPlace("a","Pool",Coordinate(40.0,40.0),address="1 Demo St");val empty=SavedPlace("e","Park",Coordinate(41.0,41.0))
        val library=PlacesLibrary(listOf(cafe,gym,addressed,empty),closed+open)
        assertEquals(PlaceRowDetail.HereNow,library.detail(cafe));assertEquals(3,library.index.visits(cafe).size)
        assertEquals(PlaceRowDetail.LastVisit(base.plusSeconds(5*86_400)),library.detail(gym.copy(address="2 Demo St")))
        assertEquals(PlaceRowDetail.Address("1 Demo St"),library.detail(addressed));assertEquals(PlaceRowDetail.NoVisits,library.detail(empty))
    }
    @Test fun onlyTheLatestOpenVisitIsHereNow() {
        val library=PlacesLibrary(listOf(cafe,gym),listOf(visit("stale",20.0,20.0,1),visit("now",30.0,30.0,2)))
        assertEquals(PlaceRowDetail.HereNow,library.detail(gym));assertEquals(PlaceRowDetail.LastVisit(base.plusSeconds(86_400)),library.detail(cafe))
    }
    @Test fun homeCountsDaysInTheLocalZoneAndKeepsItsAddress() {
        fun at(id:String,time:String)=Visit(id,home.coordinate,Instant.parse(time))
        val library=PlacesLibrary(listOf(home),listOf(at("1","2026-01-02T08:00:00Z"),at("2","2026-01-02T20:00:00Z"),at("3","2026-01-03T02:00:00Z")))
        assertEquals(2,library.dayCount(home,ZoneOffset.UTC));assertEquals(1,library.dayCount(home,ZoneId.of("America/Los_Angeles")))
        assertEquals(PlaceRowDetail.HereNow,library.detail(home));assertEquals(PlaceRowDetail.Address("3 Demo St"),library.detail(home.copy(address="3 Demo St")))
    }
    @Test fun headerCountsVisitedPlacesAndUnsavedSpots() {
        // Cafe and Gym have visits, Home has none, and the two unsaved spots count once each.
        val far=listOf(visit("a",50.0,50.0,9),visit("b",50.0,50.0,8),visit("c",51.0,51.0,7))
        assertEquals(4,PlacesLibrary(listOf(home,cafe,gym),visits+far).visitedPlaceCount)
    }
    @Test fun kindWireValuesMatchIos() {
        assertEquals(listOf("home","work","cafe","gym","other"),SavedPlaceKind.entries.map {it.wire})
        assertNull(SavedPlaceKind.fromWire("bogus"));assertNull(SavedPlaceKind.fromWire(null))
    }
}
