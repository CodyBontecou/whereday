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
