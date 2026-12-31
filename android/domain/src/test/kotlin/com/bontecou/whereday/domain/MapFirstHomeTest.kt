package com.bontecou.whereday.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test

/** Map-first home: route colouring, day story, multi-day aggregation and replay playback. */
class MapFirstHomeTest {
    private val zone=ZoneOffset.UTC
    private val day=LocalDate.of(2026,11,1)
    private fun at(hour:Int,minute:Int=0)=day.atTime(hour,minute).toInstant(zone)
    private fun point(id:String,time:Instant,longitude:Double,outlier:Boolean=false)=TrackPoint(id,Coordinate(37.0,longitude),time,5.0,outlier=outlier)
    private fun visit(id:String,name:String?,from:Instant,until:Instant?,longitude:Double=0.0)=Visit(id,Coordinate(37.0,longitude),from,until,name=name)

    private val home=visit("home","Home",at(0),at(8,12),0.0)
    private val ferry=visit("ferry","Ferry Building",at(8,40),at(9,25),0.02)
    private val office=visit("office","Mission Office",at(9,50),null,0.03)

    @Test fun routeLegsTakeTheInkOfTheVisitTheyLeadTo() {
        val path=listOf(point("a",at(8,12),0.0),point("b",at(8,20),0.01),point("c",at(8,40),0.02),point("d",at(9,30),0.025),point("e",at(9,50),0.03))
        val legs=RouteLegs.build(listOf(path),listOf(office,home,ferry))
        // Home(0) → Ferry(1) → Office(2), in order of first arrival whatever the input order.
        assertEquals(listOf("Home","Ferry Building","Mission Office"),legs.map {it.destination})
        assertEquals(listOf(0,1,2),legs.map {it.ink})
        // Legs share boundary fixes so the drawn line is continuous.
        legs.zipWithNext().forEach {(a,b)->assertEquals(a.points.last(),b.points.first())}
        assertEquals(listOf("b","c","d"),legs[1].points.map {it.id})
    }

    @Test fun eachMovementIsOneLegFromItsOriginToItsDestination() {
        val path=listOf(point("a",at(7),0.0),point("b",at(8),0.0),point("c",at(8,12),0.0),point("d",at(8,20),0.01),point("e",at(8,30),0.015),
            point("f",at(8,40),0.02),point("g",at(9),0.02),point("h",at(9,30),0.025),point("i",at(9,50),0.03))
        val moves=RouteLegs.movements(listOf(path),listOf(home,ferry,office))
        assertEquals(listOf(listOf("c","f"),listOf("g","i")),moves.map {leg->leg.points.map {it.id}})
        assertEquals(listOf("Ferry Building","Mission Office"),moves.map {it.destination})
        assertEquals(listOf(1,2),moves.map {it.ink})
    }

    @Test fun aMovementWithNoStayAfterItEndsAtItsLastFix() {
        val done=visit("v","Cafe",at(10),at(11))
        val moves=RouteLegs.movements(listOf(listOf(point("a",at(11),0.0),point("b",at(11,20),0.01),point("c",at(11,40),0.02))),listOf(done))
        assertEquals(listOf(listOf("a","c")),moves.map {leg->leg.points.map {it.id}})
        assertNull(moves.single().ink)
    }

    @Test fun pathAfterTheLastStayHasNoDestinationInk() {
        val done=visit("v","Cafe",at(10),at(11))
        val legs=RouteLegs.build(listOf(listOf(point("a",at(11,30),0.0),point("b",at(11,40),0.01))),listOf(done))
        assertEquals(1,legs.size);assertNull(legs.single().destination);assertNull(legs.single().ink)
        assertEquals(0,RouteLegs.inkAt(at(9),listOf(done)))
        assertNull(RouteLegs.inkAt(at(12),listOf(done)))
    }

    @Test fun visitsWithTheSameNameShareOneInk() {
        val again=visit("office-2","Mission Office",at(13,50),null,0.03)
        val first=visit("office-1","Mission Office",at(9,50),at(12,30),0.03)
        val tartine=visit("tartine","Tartine",at(12,45),at(13,35),0.04)
        val inks=PlaceInks.index(listOf(again,tartine,first))
        assertEquals(mapOf("Mission Office" to 0,"Tartine" to 1),inks)
    }

    @Test fun timeChipsMarkOnlyTheMainLegs() {
        val short=RouteLeg("a",0,listOf(point("1",at(8),0.0),point("2",at(8,1),0.0001)))
        val long=RouteLeg("b",1,listOf(point("3",at(9),0.0),point("4",at(9,10),0.05)))
        assertEquals(listOf(long),RouteLegs.chipLegs(listOf(short,long)))
    }

    @Test fun dayStoryClipsStaysAndMeasuresMovesBetweenThem() {
        val points=listOf(point("a",at(8,12),0.0),point("b",at(8,30),0.01),point("c",at(8,40),0.02),point("x",at(8,35),5.0,outlier=true))
        val story=DayStory.build(day,zone,listOf(ferry,home,office),points,at(14))
        assertEquals(listOf("home","ferry","office"),story.stays.map {it.id})
        assertEquals("office",story.currentStay?.id)
        assertEquals(3,story.placeCount)
        val move=(story.entries[1] as DayEntry.Move).move
        assertEquals(Duration.ofMinutes(28),move.duration)
        assertTrue(move.distanceMeters>1700 && move.distanceMeters<1800)
        assertEquals(TravelMode.walk,move.mode)
        // Away: 14:00 since midnight, minus 8h12 + 45 + 4h10 at stays.
        assertEquals(Duration.ofMinutes(14*60-(8*60+12)-45-(4*60+10)),story.awayDuration)
        assertEquals(1.0,story.segments.last().end*24/14,0.001)
    }

    @Test fun pastDayHasNoCurrentStay() {
        val story=DayStory.build(day,zone,listOf(office),emptyList(),at(0).plus(Duration.ofDays(2)))
        assertNull(story.currentStay);assertEquals(1.0,story.segments.single().end,0.0)
    }

    @Test fun travelModeFollowsTheIosThresholds() {
        assertNull(TravelMode.infer(0.2));assertEquals(TravelMode.walk,TravelMode.infer(1.2));assertEquals(TravelMode.run,TravelMode.infer(3.0))
        assertEquals(TravelMode.bike,TravelMode.infer(5.0));assertEquals(TravelMode.drive,TravelMode.infer(20.0));assertEquals(TravelMode.fly,TravelMode.infer(200.0))
    }

    @Test fun multiDayAggregationCountsVisitDaysPerPlaceAndDistancePerDay() {
        val accumulator=DayDistanceAccumulator(zone)
        val d1=day;val d2=day.plusDays(1)
        listOf(point("a",at(9),0.0),point("b",at(10),0.01),point("o",at(10,30),3.0,outlier=true),
            point("c",d2.atTime(9,0).toInstant(zone),0.02),point("d",d2.atTime(9,30).toInstant(zone),0.03)).forEach(accumulator::add)
        val distances=accumulator.distances()
        assertEquals(Coordinate(37.0,0.0).distanceTo(Coordinate(37.0,0.01)),distances.getValue(d1),0.001)
        // Each day is its own fixes' path, as its day sheet shows; the overnight leg is a crossing into the day it ends on.
        // Outliers never add distance.
        assertEquals(Coordinate(37.0,0.02).distanceTo(Coordinate(37.0,0.03)),distances.getValue(d2),0.001)
        assertEquals(Coordinate(37.0,0.01).distanceTo(Coordinate(37.0,0.02)),accumulator.crossings().getValue(d2),0.001)
        assertEquals(3L,accumulator.counts().getValue(d1))

        val visits=listOf(visit("1","Cafe",at(9),at(10)),visit("2","Cafe",at(12),at(13)),
            visit("3","Cafe",d2.atTime(8,0).toInstant(zone),d2.atTime(9,0).toInstant(zone)),visit("4","Park",d2.atTime(11,0).toInstant(zone),d2.atTime(12,0).toInstant(zone)))
        val range=HistoryRange.days(d1,d2.plusDays(1),zone)
        val summary=MapRangeAggregation.summarize(range,zone,d2.plusDays(1).atTime(12,0).toInstant(zone),visits,distances,accumulator.counts(),accumulator.crossings())
        assertEquals(listOf(d1,d2,d2.plusDays(1)),summary.days.map {it.day})
        val cafe=summary.places.first {it.key=="Cafe"}
        assertEquals(2,cafe.days);assertEquals(3,cafe.visits);assertEquals(0,cafe.ink)
        assertEquals(1,summary.places.first {it.key=="Park"}.days)
        assertEquals(listOf(2,2,0),summary.days.map {it.visitCount})
        assertEquals(listOf(1,2,0),summary.days.map {it.placeCount})
        assertEquals(4,summary.visitCount)
        assertEquals(d2,summary.latestActiveDay)
        // The range total keeps the overnight leg, so it is the range's whole path.
        assertEquals(distances.values.sum()+accumulator.crossings().values.sum(),summary.distanceMeters,0.0001)
    }

    @Test fun anOvernightStayCountsOnBothDaysItCovers() {
        // The synthetic SF Tuesday: Home from 19:18 the evening before, then Ferry Building, Mission Office, Tartine and Mission Office again.
        val monday=day;val tuesday=day.plusDays(1)
        fun tue(hour:Int,minute:Int=0)=tuesday.atTime(hour,minute).toInstant(zone)
        val visits=listOf(visit("lunch","Tartine Manufactory",at(12),at(13),0.01),visit("home","Home",at(19,18),tue(7,30),0.0),
            visit("ferry","Ferry Building",tue(8,10),tue(9,0),0.02),visit("office","Mission Office",tue(9,30),tue(12,0),0.03),
            visit("tartine","Tartine Manufactory",tue(12,20),tue(13,0),0.01),visit("office2","Mission Office",tue(13,20),null,0.03))
        val now=tue(18)
        val summary=MapRangeAggregation.summarize(HistoryRange.days(monday,tuesday.plusDays(1),zone),zone,now,visits,emptyMap())
        val today=DayStory.build(tuesday,zone,visits,emptyList(),now)
        assertEquals(4,today.placeCount)
        assertEquals(today.placeCount,summary.day(tuesday)!!.placeCount)
        assertEquals(today.places,summary.day(tuesday)!!.places)
        assertEquals(listOf("Home","Ferry Building","Mission Office","Tartine Manufactory"),summary.day(tuesday)!!.places)
        assertEquals(listOf("Tartine Manufactory","Home"),summary.day(monday)!!.places)
        // Arrivals still belong to the day they happened on.
        assertEquals(listOf(2,4),summary.days.map {it.visitCount})
        assertEquals(2,summary.places.first {it.key=="Home"}.days)
    }

    @Test fun weekChipsEqualEachDaysStoryAndDaySheetDistance() {
        val first=day;val last=day.plusDays(6)
        fun t(offset:Long,hour:Int,minute:Int=0)=day.plusDays(offset).atTime(hour,minute).toInstant(zone)
        val now=t(6,20)
        val visits=listOf(
            visit("before","Home",t(-1,18),t(0,8),0.0),            // began before the range
            visit("cafe","Cafe",t(0,9),t(0,9),0.01),               // lasts no time
            visit("stop",null,t(0,11),t(0,12),0.02),               // unnamed
            visit("hotel","Hotel",t(1,22),t(3,0),0.05),            // two nights, ends exactly at midnight
            visit("park","Park",t(3,10),t(3,11),0.03),
            visit("home","Home",t(4,19),t(5,7),0.0),
            visit("office","Office",t(5,9),t(5,17),0.04),
            visit("home2","Home",t(5,18),null,0.0))                // still there now
        val points=(0 until 6*24*3).map {i->point("p$i",t(0,0).plusSeconds(i*1200L),(i%17)/1000.0,outlier=i%29==5)}
        val accumulator=DayDistanceAccumulator(zone).apply {points.forEach(::add)}
        val summary=MapRangeAggregation.summarize(HistoryRange.days(first,last.plusDays(1),zone),zone,now,visits,accumulator.distances(),accumulator.counts(),accumulator.crossings())
        assertEquals((0L..6L).map {first.plusDays(it)},summary.days.map {it.day})
        summary.days.forEach {chip->
            val start=chip.day.atStartOfDay(zone).toInstant();val end=chip.day.plusDays(1).atStartOfDay(zone).toInstant()
            val sheet=PointSummaryBuilder().apply {points.filter {it.time>=start && it.time<end}.forEach(::add)}.build()
            val story=DayStory.build(chip.day,zone,visits.filter {it.arrivedAt<end && (it.departedAt==null || it.departedAt!!>=start)},emptyList(),now,sheet.distanceMeters)
            assertEquals("${chip.day} places",story.placeCount,chip.placeCount)
            assertEquals("${chip.day} place list",story.places,chip.places)
            assertEquals("${chip.day} distance",story.distanceMeters,chip.distanceMeters,1e-6)
        }
        assertEquals(listOf(2,1,1,1,1,2,1),summary.days.map {it.placeCount})
        // The total is the week's whole path, legs across midnight included.
        val week=PointSummaryBuilder().apply {points.forEach(::add)}.build()
        assertEquals(week.distanceMeters,summary.distanceMeters,1e-6)
        assertTrue(summary.distanceMeters>summary.days.sumOf {it.distanceMeters})
    }

    @Test fun overnightStaysCountForEveryDayTheyCover() {
        val night=visit("n","Hotel",at(22),at(8).plus(Duration.ofDays(1)))
        val summary=MapRangeAggregation.summarize(HistoryRange.days(day,day.plusDays(1),zone),zone,at(23).plus(Duration.ofDays(1)),listOf(night),emptyMap())
        assertEquals(2,summary.places.single().days)
    }

    @Test fun dayPathsAreCappedButKeepTheirEnds() {
        val many=(0 until 1000).map {point("p$it",at(0).plusSeconds(it*60L),it/1000.0)}
        val capped=MapRangeAggregation.dayPaths(many,zone,limit=100)
        assertEquals(100,capped.getValue(day).size)
        assertEquals("p0",capped.getValue(day).first().id);assertEquals("p999",capped.getValue(day).last().id)
    }

    @Test fun allTimeCoversEveryYearFromTheFirstRecordedDay() {
        val now=at(12);val all=HistoryRange(Instant.parse("0001-01-01T00:00:00Z"),now)
        val first=day.minusDays(1825)
        val days=MapRangeAggregation.days(all,zone,now,first.atTime(9,0).toInstant(zone))
        assertEquals(1826,days.size);assertEquals(first,days.first());assertEquals(day,days.last())
        // Nothing recorded yet reads as today, never as the start of the calendar; one broken clock cannot list millennia.
        assertEquals(listOf(day),MapRangeAggregation.days(all,zone,now,null))
        assertEquals(36_525,MapRangeAggregation.days(all,zone,now,Instant.parse("0100-01-01T00:00:00Z")).size)
    }

    @Test(timeout=20_000) fun yearsOfUnnamedStopsAreCountedInFullAndQuickly() {
        val now=at(23);val first=day.minusDays(1824)
        val visits=(0 until 1825).flatMap {d->(0 until 5).map {n->
            val arrived=first.plusDays(d.toLong()).atTime(6+n*3,0).toInstant(zone)
            Visit("stop-$d-$n",Coordinate(37.7+n*0.02,-122.4),arrived,arrived.plusSeconds(3600))
        }}
        val summary=MapRangeAggregation.summarize(HistoryRange(Instant.parse("0001-01-01T00:00:00Z"),now),zone,now,visits,emptyMap())
        assertEquals(1825,summary.days.size);assertEquals(9125,summary.visitCount)
        // Five spots, each a single circle counting its days, rather than 9,125 circles reading "1".
        assertEquals(List(5) {1825 to 1825},summary.places.map {it.days to it.visits})
        assertEquals("stop-1824-0",summary.places.single {it.coordinate.latitude==37.7}.visit.id)
    }

    @Test fun onlyNearbyUnnamedStopsShareACircle() {
        fun stop(id:String,hour:Int,coordinate:Coordinate,name:String?=null)=Visit(id,coordinate,at(hour),at(hour).plusSeconds(600),name=name)
        val range=HistoryRange.days(day,day.plusDays(1),zone)
        fun places(vararg visits:Visit)=MapRangeAggregation.summarize(range,zone,at(23),visits.toList(),emptyMap()).places.map {it.key to it.visits}.toSet()
        // About 90 m and 130 m north of the first; a named place keeps its own circle.
        assertEquals(setOf("a" to 2,"c" to 1,"Cafe" to 1),places(stop("a",6,Coordinate(18.0,-66.0)),stop("b",8,Coordinate(18.0008,-66.0)),
            stop("c",10,Coordinate(17.9988,-66.0)),stop("d",12,Coordinate(18.0,-66.0),"Cafe")))
        // The same 90 m eastwards near the pole spans far more longitude.
        assertEquals(setOf("a" to 2),places(stop("a",6,Coordinate(70.0,25.0)),stop("b",8,Coordinate(70.0,25.0023))))
    }

    @Test fun replayAdvancesByItsSpeedAndStopsAtTheEnd() {
        var playback=ReplayPlayback(count=1801).toggle()
        assertTrue(playback.playing)
        assertEquals(10L,playback.stepSize())
        playback=playback.tick();assertEquals(10L,playback.index)
        assertEquals(100L,playback.withSpeed(ReplaySpeed.fast).stepSize())
        assertEquals(600L,playback.withSpeed(ReplaySpeed.fastest).stepSize())
        repeat(5) {playback=playback.withSpeed(ReplaySpeed.fastest).tick()}
        assertEquals(1800L,playback.index);assertFalse(playback.playing);assertTrue(playback.atEnd)
        // Playing again at the end starts over.
        val again=playback.toggle();assertEquals(0L,again.index);assertTrue(again.playing)
    }

    @Test fun replayScrubbingPausesAndReduceMotionJumps() {
        val playing=ReplayPlayback(count=11).toggle()
        val scrubbed=playing.scrub(0.5);assertEquals(5L,scrubbed.index);assertFalse(scrubbed.playing)
        assertEquals(0.5,scrubbed.progress,0.0)
        val jumped=ReplayPlayback(count=11).toggle(reduceMotion=true)
        assertEquals(10L,jumped.index);assertFalse(jumped.playing)
        assertEquals(3L,ReplayPlayback(index=9,count=20).withCount(4).index)
        assertFalse(ReplayPlayback(count=1).toggle().playing)
        assertEquals(ReplaySpeed.fast,ReplaySpeed.restore("fast"));assertEquals(ReplaySpeed.normal,ReplaySpeed.restore(null))
    }

    @Test fun replaySpeedUsesGpsSpeedOrTheNeighbourPace() {
        val a=point("a",at(9),0.0);val b=point("b",at(9,1),0.001)
        assertEquals(3.0,ReplayPlayback.movementSpeed(a.copy(speed=3.0),b)!!,0.0)
        assertEquals(a.coordinate.distanceTo(b.coordinate)/60,ReplayPlayback.movementSpeed(a,b)!!,0.0001)
        assertNull(ReplayPlayback.movementSpeed(a,point("c",at(10),0.001)))
    }
}
