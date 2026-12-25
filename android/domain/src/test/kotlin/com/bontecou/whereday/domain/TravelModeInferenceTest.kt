package com.bontecou.whereday.domain

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class TravelModeInferenceTest {
    private val start=Instant.parse("2020-02-29T12:00:00Z")
    private fun route(vararg legs:Triple<Int,Double,Long>,outlierAt:Int?=null):InferredTravelModeBuilder {
        val builder=InferredTravelModeBuilder();var lat=18.0;var time=start;var index=0
        builder.add(TrackPoint("p${index++}",Coordinate(lat,-66.0),time,5.0))
        for((count,dLat,step) in legs) repeat(count) {lat+=dLat;time=time.plusSeconds(step);builder.add(TrackPoint("p${index}",Coordinate(lat,-66.0),time,5.0,outlier=index==outlierAt));index++}
        return builder
    }
    @Test fun noRouteHasNoInferredMode() {assertNull(InferredTravelModeBuilder().build());assertNull(route().build())}
    @Test fun walkingAndDrivingFollowAverageMovingSpeed() {
        assertEquals(TravelMode.walk,route(Triple(20,0.00025,20L)).build())
        assertEquals(TravelMode.drive,route(Triple(6,0.0036,20L)).build())
    }
    @Test fun sustainedFastBucketsMakeASlowAverageADrive() {
        assertEquals(TravelMode.drive,route(Triple(40,0.00025,20L),Triple(6,0.0036,20L)).build())
    }
    @Test fun aSingleFastJumpDoesNotMakeAWalkADrive() {
        assertEquals(TravelMode.walk,route(Triple(40,0.00025,20L),Triple(1,0.0036,20L),Triple(10,0.00025,20L)).build())
    }
    /** One ten-minute tracking gap covers several chart buckets; the speed drawn across it (isFilled) is no evidence of a drive. */
    @Test fun aFastGapBetweenSparseFixesDoesNotMakeASlowOutingADrive() {
        val points=mutableListOf(TrackPoint("p0",Coordinate(18.0,-66.0),start,5.0))
        fun leg(count:Int,dLat:Double,step:Long)=repeat(count) {val last=points.last();points+=TrackPoint("p${points.size}",Coordinate(last.coordinate.latitude+dLat,-66.0),last.time.plusSeconds(step),5.0)}
        leg(60,0.00033,30);leg(1,0.076,600);leg(60,0.00033,30)
        val fast=RouteMetrics.from(points).speedSamples.filter {it.metersPerSecond>12.5}
        assertTrue(fast.size>=5);assertEquals(1,fast.count {!it.isFilled})
        val mode=InferredTravelModeBuilder().also {builder->points.forEach(builder::add)}.build()
        assertNotNull(mode);assertNotEquals(TravelMode.drive,mode)
    }
    @Test fun outliersAreIgnoredWhileGoodFixesExist() {
        assertEquals(TravelMode.walk,route(Triple(20,0.00025,20L),outlierAt=5).build())
    }
    @Test fun aSessionKeepsItsModeSourceRules() {
        val session=RecordingSession(startedAt=Instant.EPOCH)
        assertNull(session.resolvedTravelModeSource)
        val manual=session.withManualTravelMode(TravelMode.other)
        assertEquals(TravelModeSource.manual,manual.travelModeSource)
        assertNull(manual.withManualTravelMode(null).travelModeSource)
        val defaulted=session.withDefaultTravelMode(TravelMode.bike)
        assertEquals(TravelModeSource.defaultSetting,defaulted.resolvedTravelModeSource)
        assertSame(manual,manual.withDefaultTravelMode(TravelMode.bike))
        assertSame(session,session.withDefaultTravelMode(null))
    }
}
