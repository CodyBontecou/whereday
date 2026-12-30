package com.bontecou.whereday.domain

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

/** Mirrors the "Save battery when still" cases in IsoMeTests/RouteSamplerTests.swift. */
class StationaryDetectorTest {
    private fun fix(meters:Double,at:Long,accuracy:Double=10.0)=
        TrackPoint(coordinate=Coordinate(40+meters/111_000,-74.0),time=Instant.ofEpochSecond(1_000_000+at),accuracy=accuracy)

    @Test fun policyMatchesIos() {
        assertFalse(StationaryPolicy.DEFAULT_ENABLED)
        assertEquals(300,StationaryPolicy.dwell.seconds)
        assertEquals(50.0,StationaryPolicy.REST_RADIUS_METERS,0.0)
        assertEquals(100f,StationaryPolicy.GEOFENCE_RADIUS_METERS,0f)
        assertEquals(100.0,StationaryPolicy.MAX_USABLE_ACCURACY_METERS,0.0)
    }
    @Test fun restsAfterDwellWithinRadius() {
        val detector=StationaryDetector()
        assertEquals(StationaryDetector.Change.none,detector.process(listOf(fix(0.0,0),fix(10.0,120))))
        assertEquals(StationaryDetector.Change.didRest,detector.process(listOf(fix(5.0,301))))
        assertTrue(detector.isResting)
    }
    @Test fun wakesWhenMovingAwayAndRestartsDwell() {
        val detector=StationaryDetector()
        detector.process(listOf(fix(0.0,0),fix(0.0,400)))
        assertTrue(detector.isResting)
        assertEquals(StationaryDetector.Change.didMove,detector.process(listOf(fix(200.0,500))))
        assertFalse(detector.isResting)
        assertEquals(StationaryDetector.Change.none,detector.process(listOf(fix(200.0,600))))
    }
    @Test fun ignoresDriftingBeyondRadiusBeforeResting() {
        val detector=StationaryDetector()
        assertEquals(StationaryDetector.Change.none,detector.process(listOf(fix(0.0,0),fix(80.0,200),fix(80.0,400))))
    }
    @Test fun ignoresInaccurateFixes() {
        val detector=StationaryDetector()
        detector.process(listOf(fix(0.0,0)))
        assertEquals(StationaryDetector.Change.didRest,detector.process(listOf(fix(500.0,400,accuracy=1000.0),fix(0.0,401))))
    }
    @Test fun negativeAccuracyIsUnusable() {
        val detector=StationaryDetector()
        detector.process(listOf(fix(0.0,0)))
        assertEquals(StationaryDetector.Change.none,detector.process(listOf(fix(0.0,400,accuracy=-1.0))))
    }
}
