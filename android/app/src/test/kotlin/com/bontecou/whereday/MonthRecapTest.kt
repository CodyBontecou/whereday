package com.bontecou.whereday

import com.bontecou.whereday.domain.Coordinate
import com.bontecou.whereday.domain.Visit
import org.junit.Assert.*
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class MonthRecapTest {
    private val zone=ZoneId.of("America/Puerto_Rico")
    private val month=YearMonth.of(2026,11)
    private fun at(value:String,zone:ZoneId=this.zone)=java.time.LocalDateTime.parse(value).atZone(zone).toInstant()
    private fun visit(id:String,start:String,end:String?=null,name:String=id)=
        Visit(id,Coordinate(0.0,0.0),at(start),end?.let {at(it)},name=name)
    private fun recap(visits:List<Visit>,now:Instant=at("2026-11-07T16:30"),points:Set<Int> = emptySet())=
        MonthRecap.of(month,zone,visits,emptyList(),points,emptySet(),now)

    @Test fun multiDayVisitCountsEveryOccupiedDayAlongsidePointOnlyDays() {
        val value=recap(listOf(visit("overnight","2026-11-04T15:21","2026-11-06T16:21")),points=setOf(6))
        assertEquals(4,value.recordedDays)
        assertEquals(listOf(1,1,1),value.placesPerDay.subList(3,6))
        assertEquals(1,value.visitCount)
        assertTrue(value.arcs.subList(3,6).all {it.size==1})
    }

    @Test fun midnightDepartureDoesNotCountTheFollowingDay() {
        val value=recap(listOf(visit("overnight","2026-11-04T23:00","2026-11-06T00:00")))
        assertEquals(2,value.recordedDays)
        assertEquals(listOf(1,1,0),value.placesPerDay.subList(3,6))
        assertTrue(value.arcs[5].isEmpty())
    }

    @Test fun openVisitCountsOnlyPositiveOverlapThroughNow() {
        val value=recap(listOf(visit("open","2026-11-04T23:00")),now=at("2026-11-06T00:00"))
        assertEquals(2,value.recordedDays)
        assertEquals(listOf(1,1,0),value.placesPerDay.subList(3,6))
        assertTrue(value.arcs[5].isEmpty())
    }

    @Test fun visitsAreClippedToTheMonthAndPlacesAreDistinctWithinEachDay() {
        val value=recap(listOf(
            visit("before","2026-10-30T10:00","2026-11-02T10:00",name="Home"),
            visit("again","2026-11-02T12:00","2026-11-03T10:00",name="Home"),
            visit("end","2026-11-30T10:00","2026-12-02T10:00",name="Away"),
        ),now=at("2026-12-03T00:00"))
        assertEquals(4,value.recordedDays)
        assertEquals(listOf(1,1,1),value.placesPerDay.take(3))
        assertEquals(1,value.placesPerDay.last())
        assertEquals(LocalDate.of(2026,11,1),value.biggestDay)
    }

    @Test fun fullCivilDaysFillTheirDialsAcrossBothDaylightSavingTransitions() {
        val dstZone=ZoneId.of("America/New_York")
        for(day in listOf(LocalDate.of(2026,3,8),LocalDate.of(2026,11,1))) {
            val start=day.atStartOfDay(dstZone).toInstant()
            val end=day.plusDays(1).atStartOfDay(dstZone).toInstant()
            val value=MonthRecap.of(YearMonth.from(day),dstZone,
                listOf(Visit("dst",Coordinate(0.0,0.0),start,end,name="Home")),
                emptyList(),emptySet(),emptySet(),end)
            val arc=value.arcs[day.dayOfMonth-1].single()
            assertEquals(1,value.recordedDays)
            assertEquals(0f,arc.start,0.00001f)
            assertEquals("Full civil day on $day",1f,arc.end,0.00001f)
        }
    }

    /** The same month as testSampleMonthMatchesAndroid in IsoMeTests/MonthRecapTests.swift: change both together. */
    @Test fun sampleMonthMatchesIos() {
        val york=ZoneId.of("America/New_York")
        fun stay(id:String,start:String,end:String?,name:String?,lat:Double,country:String,address:String?=null)=
            Visit(id,Coordinate(lat,-74.0),at(start,york),end?.let {at(it,york)},name=name,address=address,countryCode=country)
        val visits=listOf(
            stay("home","2026-10-31T22:00","2026-11-03T09:00","Home",40.0,"US"),
            stay("cafe","2026-11-05T12:00","2026-11-05T13:30","Cafe",40.0,"US"),
            stay("unnamed-1","2026-11-06T10:00","2026-11-06T12:00",null,41.0,"US"),
            stay("unnamed-2","2026-11-07T10:00","2026-11-07T12:00",null,42.0,"US"),
            stay("address","2026-11-08T10:00","2026-11-08T10:45",null,43.0,"CA",address="12 Main Street"),
            stay("home-again","2026-11-29T20:00","2026-11-30T08:00","Home",40.0,"US"),
            stay("hotel","2026-11-30T21:00",null,"Hotel",43.0,"CA"),
        )
        val value=MonthRecap.of(month,york,visits,emptyList(),emptySet(),setOf("Home"),at("2026-12-03T00:00",york))
        assertEquals(9,value.recordedDays);assertEquals(7,value.visitCount);assertEquals(5,value.placeCount)
        assertEquals(4,value.newPlaces);assertEquals(2,value.countryCount)
        assertEquals(2,value.cityCount {if(it.latitude<43) "New York" else "Toronto"})
        assertEquals(LocalDate.of(2026,11,30),value.biggestDay)
        assertEquals(listOf(RecapPlace("Home",Duration.ofHours(70)),RecapPlace(null,Duration.ofHours(4)),RecapPlace("Hotel",Duration.ofHours(3))),value.topPlaces)
    }

    @Test fun unnamedVisitsAreOnePlaceAndNewOnlyOnce() {
        fun unnamed(id:String,day:String,name:String?=null)=Visit(id,Coordinate(0.0,0.0),at("${day}T10:00"),at("${day}T11:00"),name=name)
        val visits=listOf(unnamed("a","2026-11-02"),unnamed("b","2026-11-03"," "),unnamed("c","2026-11-04"))
        val value=recap(visits)
        assertEquals(1,value.placeCount);assertEquals(1,value.newPlaces);assertEquals(3,value.visitCount)
        assertEquals(listOf(RecapPlace(null,Duration.ofHours(3))),value.topPlaces)
        val known=MonthRecap.of(month,zone,visits,emptyList(),emptySet(),setOf(recapPlaceKey(unnamed("before","2026-10-02"))),at("2026-11-07T16:30"))
        assertEquals(0,known.newPlaces)
    }

    @Test fun staysAcrossEitherMonthBoundaryCountOnlyTheirHoursInside() {
        val value=recap(listOf(visit("in","2026-10-31T23:00","2026-11-01T02:00"),visit("out","2026-11-30T19:00","2026-12-01T09:00")),now=at("2026-12-03T00:00"))
        assertEquals(listOf(RecapPlace("out",Duration.ofHours(5)),RecapPlace("in",Duration.ofHours(2))),value.topPlaces)
        assertEquals(2,value.recordedDays);assertEquals("a place first seen in October is not new",1,value.newPlaces)
    }

    @Test fun anOpenVisitCountsUpToNowAndFutureVisitsDoNotCount() {
        val value=recap(listOf(visit("open","2026-11-06T16:30"),visit("future","2026-11-20T10:00","2026-11-21T10:00")))
        assertEquals(listOf(RecapPlace("open",Duration.ofHours(24))),value.topPlaces)
        assertEquals(1,value.visitCount);assertEquals(1,value.newPlaces);assertEquals(2,value.recordedDays)
    }

    @Test fun aStayOfNoLengthCountsItsDayWithoutAnArc() {
        val value=recap(listOf(visit("instant","2026-11-04T00:00","2026-11-04T00:00")))
        assertEquals(1,value.recordedDays);assertEquals(listOf(0,1,0),value.placesPerDay.subList(2,5))
        assertTrue(value.arcs.all {it.isEmpty()})
    }

    @Test fun anEmptyMonthHasNoPlacesCountriesOrCities() {
        val value=recap(emptyList())
        assertEquals(0,value.recordedDays);assertEquals(0,value.placeCount);assertEquals(0,value.countryCount)
        assertEquals(0,value.cityCount {"City"});assertTrue(value.topPlaces.isEmpty());assertNull(value.biggestDay)
    }

    @Test fun onlyTheThreeLongestPlacesAreListed() {
        val value=recap((1..5).map {visit("p$it","2026-11-0${it}T10:00","2026-11-0${it}T1$it:00")})
        assertEquals(listOf("p5","p4","p3"),value.topPlaces.map {it.name})
    }
}
