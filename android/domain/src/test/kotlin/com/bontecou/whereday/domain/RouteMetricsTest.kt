package com.bontecou.whereday.domain

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

/** Expected values follow the iOS `RouteMetrics` algorithm (RecordingSession.swift) worked by hand for each fixed route. */
class RouteMetricsTest {
    private val t0 = Instant.parse("2026-06-01T10:00:00Z")
    private fun pt(second: Long, lat: Double = 10.0, alt: Double? = null) =
        TrackPoint(coordinate = Coordinate(lat, 20.0), time = t0.plusSeconds(second), accuracy = 5.0, altitude = alt)

    @Test fun movingTimeCountsOnlyFastIntervalsAtOrBelowTenMinutes() {
        // 0.0001° lat ≈ 11.07 m. 10 s => 1.1 m/s moving; 30 s => 0.37 m/s stopped; 700 s gap never counts.
        val points = listOf(pt(0), pt(10, 10.0001), pt(20, 10.0002), pt(50, 10.0003), pt(750, 10.5), pt(760, 10.5001))
        val metrics = RouteMetrics.from(points)
        assertEquals(20.0 + 10.0, metrics.movingSeconds, 1e-9)
        assertEquals(metrics.distanceMeters / 30.0, metrics.averageMovingSpeed!!, 1e-9)
    }

    @Test fun stationaryRouteHasNoMovingTimeAverageOrTopSpeed() {
        val metrics = RouteMetrics.from(listOf(pt(0), pt(60), pt(120)))
        assertEquals(0.0, metrics.movingSeconds, 0.0)
        assertNull(metrics.averageMovingSpeed)
        assertNull(metrics.topSpeedMetersPerSecond)
    }

    @Test fun climbNeedsThreeAltitudes() {
        assertNull(RouteMetrics.from(listOf(pt(0, alt = 1.0), pt(10, alt = 50.0))).climbMeters)
        assertNull(RouteMetrics.from(listOf(pt(0), pt(10), pt(20), pt(30))).climbMeters)
    }

    @Test fun climbSmoothsAltitudeWithAHalfWidthTwoWindowAndTwoMeterHysteresis() {
        // Altitudes 0,0,0,10,10,10 smooth to 0, 2.5, 4, 6, 7.5, 10; the 2 m hysteresis banks +2.5, +3.5 and +4.
        val altitudes = listOf(0.0, 0.0, 0.0, 10.0, 10.0, 10.0)
        val smoothed = altitudes.indices.map { i -> altitudes.subList(maxOf(0, i - 2), minOf(5, i + 2) + 1).average() }
        var total = 0.0; var anchor = smoothed[0]
        for (a in smoothed.drop(1)) { val d = a - anchor; if (d >= 2) { total += d; anchor = a } else if (d <= -2) anchor = a }
        val metrics = RouteMetrics.from(altitudes.mapIndexed { i, alt -> pt(i * 10L, alt = alt) })
        assertEquals(total, metrics.climbMeters!!, 1e-9)
        assertEquals(10.0, metrics.climbMeters!!, 1e-9)
    }

    @Test fun descentsAndNoiseUnderHysteresisAddNoClimb() {
        val metrics = RouteMetrics.from(listOf(10.0, 9.0, 8.0, 7.0, 6.0, 5.0, 1.0, 0.0).mapIndexed { i, a -> pt(i * 10L, alt = a) })
        assertEquals(0.0, metrics.climbMeters!!, 0.0)
        val noisy = RouteMetrics.from(listOf(0.0, 1.0, 0.0, 1.0, 0.0).mapIndexed { i, a -> pt(i * 10L, alt = a) })
        assertEquals(0.0, noisy.climbMeters!!, 0.0)
    }

    @Test fun shortRoutesUseFifteenSecondBucketsAndTopSpeedIsTheFastestBucket() {
        // 60 s route => bucket max(15, 60/48) = 15 s => 4 buckets. Interval midpoints 5,15,25,... land in buckets 0,1,1,...
        val points = listOf(pt(0), pt(10, 10.0001), pt(20, 10.0002), pt(30, 10.0004), pt(60, 10.0005))
        val metrics = RouteMetrics.from(points)
        assertEquals(4, metrics.speedSamples.size)
        assertEquals(t0.plusMillis(7500), metrics.speedSamples[0].time)
        val first = Coordinate(10.0, 20.0).distanceTo(Coordinate(10.0001, 20.0)) / 10.0
        assertEquals(first, metrics.speedSamples[0].metersPerSecond, 1e-9)
        assertEquals(metrics.speedSamples.maxOf { it.metersPerSecond }, metrics.topSpeedMetersPerSecond!!, 0.0)
    }

    @Test fun longRoutesUseFortyEightBuckets() {
        val points = (0..40L).map { pt(it * 120, 10.0 + it * 0.001) } // 4800 s => bucket 100 s => 48 buckets
        assertEquals(48, RouteMetrics.from(points).speedSamples.size)
    }

    @Test fun fewerThanTwoPointsOrNoElapsedTimeGiveNoSamples() {
        assertTrue(RouteMetrics.from(listOf(pt(0))).speedSamples.isEmpty())
        assertTrue(RouteMetrics.from(listOf(pt(0), pt(0, 10.001))).speedSamples.isEmpty())
    }

    @Test fun aRouteBeyondTheDisplaySamplingCapIsMeasuredFromEveryPoint() {
        // 6000 fixes, 5 s apart, climbing; the display sample (2500 points) stretches every interval.
        val full = (0 until 6000).map { pt(it * 5L, 10.0 + it * 0.00005, alt = it * 0.1) }
        val metrics = RouteMetrics.from(full)
        assertEquals(5999 * 5.0, metrics.movingSeconds, 1e-6) // 5.5 m / 5 s = 1.1 m/s, always above 0.5
        assertEquals(48, metrics.speedSamples.size)
        // A coarse sample (every 150th fix, 750 s apart) sees only tracking gaps: it is no substitute for the full route.
        assertEquals(0.0, RouteMetrics.from(full.filterIndexed { index, _ -> index % 150 == 0 }).movingSeconds, 0.0)
        assertEquals(metrics, RouteMetrics.from(full.shuffled(java.util.Random(7))))
    }
}
