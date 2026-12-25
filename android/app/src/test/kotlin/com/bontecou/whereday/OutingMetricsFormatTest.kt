package com.bontecou.whereday

import com.bontecou.whereday.domain.*
import java.time.Instant
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

/** The outing detail's strip and chart rules (no emulator): units, column count, chart visibility and the "top N" label. */
class OutingMetricsFormatTest {
    private val en = Locale.US
    private val t0 = Instant.parse("2026-06-01T10:00:00Z")
    private fun pt(second: Long, lat: Double, alt: Double? = null) = TrackPoint(coordinate = Coordinate(lat, 20.0), time = t0.plusSeconds(second), accuracy = 5.0, altitude = alt)
    /** The QA "moving" demo outing: 41 fixes 30 s apart (20 min) walking north with a steady climb. */
    private val walk = RouteMetrics.from((0..40).map { pt(it * 30L, 37.76 + it * 0.0006, 20.0 + it * 1.5) })

    @Test fun figuresReadKilometersPerHourAndMetersInMetric() {
        assertEquals("8 km/h", OutingMetricsFormat.speedText(walk.averageMovingSpeed!!, true, en))
        assertEquals("+56 m", OutingMetricsFormat.climbText(walk.climbMeters!!, true, en)) // 40 steps of 1.5 m, less the smoothing at both ends and the 2 m hysteresis
        assertEquals(OutingMetricsFormat.MovingTime(0, 20, 0), OutingMetricsFormat.movingTime(walk.movingSeconds))
        assertEquals(8, OutingMetricsFormat.topSpeed(walk, true))
    }

    @Test fun figuresReadMilesPerHourAndFeetInImperial() {
        assertEquals("5 mph", OutingMetricsFormat.speedText(walk.averageMovingSpeed!!, false, en))
        assertEquals("+197 ft", OutingMetricsFormat.climbText(60.0, false, en))
        assertEquals(5, OutingMetricsFormat.topSpeed(walk, false))
        assertEquals("km/h", OutingMetricsFormat.speedUnit(true))
        assertEquals("mph", OutingMetricsFormat.speedUnit(false))
    }

    @Test fun movingTimeSplitsIntoHoursMinutesAndSeconds() {
        assertEquals(OutingMetricsFormat.MovingTime(1, 1, 5), OutingMetricsFormat.movingTime(3665.0))
        assertEquals(OutingMetricsFormat.MovingTime(0, 0, 45), OutingMetricsFormat.movingTime(45.0))
        assertEquals(OutingMetricsFormat.MovingTime(0, 0, 0), OutingMetricsFormat.movingTime(-3.0))
        assertEquals(OutingMetricsFormat.MovingTime(0, 49, 55), OutingMetricsFormat.movingTime(2995.0))
    }

    @Test fun figuresUseFourColumnsUntilTheFontScaleReachesOnePointThree() {
        assertEquals(4, OutingMetricsFormat.columns(1f))
        assertEquals(4, OutingMetricsFormat.columns(1.29f))
        assertEquals(2, OutingMetricsFormat.columns(1.3f))
        assertEquals(2, OutingMetricsFormat.columns(1.5f))
    }

    @Test fun chartNeedsTwoOrMoreSamplesAndAtLeastARoute() {
        assertTrue(OutingMetricsFormat.showsChart(walk))
        assertFalse(OutingMetricsFormat.showsChart(null))
        assertFalse(OutingMetricsFormat.showsChart(RouteMetrics.from(listOf(pt(0, 37.76)))))
        assertTrue(OutingMetricsFormat.showsChart(RouteMetrics.from(listOf(pt(0, 10.0), pt(10, 10.0001), pt(20, 10.0002), pt(30, 10.0003))))) // two 15 s buckets
        assertFalse(OutingMetricsFormat.showsChart(RouteMetrics.from(listOf(pt(0, 10.0), pt(10, 10.0001))))) // one bucket
    }

    @Test fun aStationaryOutingHasNoAverageClimbOrTopSpeed() {
        val single = RouteMetrics.from(listOf(pt(0, 37.76)))
        assertNull(single.averageMovingSpeed)
        assertNull(single.climbMeters)
        assertNull(single.topSpeedMetersPerSecond)
        val still = RouteMetrics.from(listOf(pt(0, 10.0), pt(60, 10.0), pt(120, 10.0)))
        assertNull(still.averageMovingSpeed)
        assertNull(OutingMetricsFormat.topSpeed(still, true))
    }
}
