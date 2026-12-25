package com.bontecou.whereday.domain

import java.time.Duration
import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

/**
 * Most expectations follow the iOS `RouteMetrics` algorithm (RecordingSession.swift) worked by hand for each fixed route.
 * The `swiftParity*` tests pin numbers produced by the Swift code itself: the `struct RouteMetrics` source was copied
 * unchanged from IsoMe/Models/RecordingSession.swift into a throwaway macOS script (with a minimal `LocationPoint` whose
 * `distance(to:)` is `CLLocation.distance(from:)`), compiled with swiftc and run on the fixed routes below; the values
 * are printed with 17 significant digits.
 */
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
        val metrics = RouteMetrics.from(altitudes.mapIndexed { i, alt -> pt(i * 10L, alt = alt) })
        assertEquals(10.0, metrics.climbMeters!!, 1e-9)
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

    @Test fun sparseFixesOnASteadyWalkShowNoFalseStops() {
        // 1200 s => 25 s buckets, but fixes 30 s apart: every sixth bucket holds no interval midpoint.
        val metrics = RouteMetrics.from((0..40L).map { pt(it * 30, 10.0 + it * 0.0003) })
        assertEquals(48, metrics.speedSamples.size)
        assertEquals(8, metrics.speedSamples.count { it.isFilled })
        metrics.speedSamples.forEach { assertEquals(1.106, it.metersPerSecond, 0.01) }
    }

    @Test fun aPauseBetweenSparseFixesStaysAStop() {
        val before = (0..20L).map { pt(it * 30, 10.0 + it * 0.0003) }
        val after = (0..20L).map { pt(1080 + it * 30, 10.006 + it * 0.0003) }
        val samples = RouteMetrics.from(before + after).speedSamples
        val paused = samples.filter { it.time > t0.plusSeconds(640) && it.time < t0.plusSeconds(1040) }
        assertTrue(paused.isNotEmpty() && paused.all { it.metersPerSecond < 1e-6 })
        assertTrue(samples.filter { it.time < t0.plusSeconds(560) }.all { it.metersPerSecond > 1 })
    }

    @Test fun aLastBucketCentredPastTheFinalFixTakesTheLastInterval() {
        val samples = RouteMetrics.from(listOf(pt(0), pt(10, 10.0001), pt(20, 10.0002), pt(31, 10.0003))).speedSamples
        assertEquals(3, samples.size)
        assertTrue(samples[2].isFilled)
        assertEquals(1.0055, samples[2].metersPerSecond, 1e-3)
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

    private fun swiftRoute(vararg p: Triple<Long, Double, Double?>) = RouteMetrics.from(p.map { (sec, lat, alt) -> pt(sec, lat, alt) })

    @Test fun swiftParityStopsAndAGapOverTenMinutes() {
        val m = swiftRoute(Triple(0, 10.0, null), Triple(10, 10.0001, null), Triple(20, 10.0002, null), Triple(50, 10.0003, null), Triple(750, 10.5, null), Triple(760, 10.5001, null))
        assertEquals(55314.943831408462, m.distanceMeters, 55314.943831408462 * 1e-4)
        assertEquals(30.0, m.movingSeconds, 0.0)
        assertNull(m.climbMeters)
        assertEquals(48, m.speedSamples.size) // 760 s => bucket max(15, 15.83) = 15.83 s
        assertEquals(78.958143408177463, m.topSpeedMetersPerSecond!!, 78.958143408177463 * 1e-4)
        assertEquals(1.1060776543044892, m.speedSamples[0].metersPerSecond, 1.1060776543044892 * 1e-4)
        assertEquals(0.36869255143482976, m.speedSamples[2].metersPerSecond, 0.36869255143482976 * 1e-4)
        assertEquals(78.958143408177463, m.speedSamples[25].metersPerSecond, 78.958143408177463 * 1e-4)
        // Every bucket inside the gap takes the gap's own speed; only bucket 25 holds its midpoint.
        (3..46).forEach { assertEquals(78.958143408177463, m.speedSamples[it].metersPerSecond, 78.958143408177463 * 1e-4) }
        assertEquals(listOf(1) + ((3..46) - 25), m.speedSamples.indices.filter { m.speedSamples[it].isFilled })
        assertEquals(1.1061116055104843, m.speedSamples[47].metersPerSecond, 1.1061116055104843 * 1e-4)
        assertEquals(7.9166666269302368, Duration.between(t0, m.speedSamples[0].time).toNanos() / 1e9, 1e-3)
    }

    @Test fun swiftParityClimbRouteWithTwoMeterHysteresis() {
        val alts = listOf(0.0, 0.0, 0.0, 10.0, 10.0, 10.0)
        val m = swiftRoute(*alts.mapIndexed { i, a -> Triple(i * 10L, 10.0 + i * 0.0001, a) }.toTypedArray())
        assertEquals(55.303882715420947, m.distanceMeters, 55.303882715420947 * 1e-4)
        assertEquals(50.0, m.movingSeconds, 0.0)
        assertEquals(10.0, m.climbMeters!!, 1e-12)
        assertEquals(4, m.speedSamples.size)
        m.speedSamples.forEach { assertEquals(1.1060776543, it.metersPerSecond, 1e-4) }
        assertEquals(1.1060776543241373, m.topSpeedMetersPerSecond!!, 1.1060776543241373 * 1e-4)
    }

    @Test fun swiftParityFewerThanThreeAltitudesHasNoClimb() {
        val m = swiftRoute(Triple(0, 10.0, 1.0), Triple(10, 10.0001, 50.0), Triple(20, 10.0002, null), Triple(30, 10.0003, null))
        assertNull(m.climbMeters)
        assertEquals(33.182329629134678, m.distanceMeters, 33.182329629134678 * 1e-4)
        assertEquals(30.0, m.movingSeconds, 0.0)
        assertEquals(2, m.speedSamples.size)
        assertEquals(1.1060776543044892, m.topSpeedMetersPerSecond!!, 1.1060776543044892 * 1e-4)
    }

    @Test fun swiftParityShortRouteBuckets() {
        val m = swiftRoute(Triple(0, 10.0, null), Triple(10, 10.0001, null), Triple(20, 10.0002, null), Triple(30, 10.0004, null), Triple(60, 10.0005, null))
        assertEquals(55.30388271542094, m.distanceMeters, 55.30388271542094 * 1e-4)
        assertEquals(30.0, m.movingSeconds, 0.0)
        listOf(1.1060776543044892, 1.6591164814665578, 0.36869255143482976, 0.36869255143482976).forEachIndexed { i, v -> assertEquals(v, m.speedSamples[i].metersPerSecond, v * 1e-4 + 1e-12) }
        assertEquals(1.6591164814665578, m.topSpeedMetersPerSecond!!, 1.6591164814665578 * 1e-4)
    }

    @Test fun swiftParityLongRouteUsesDurationOverFortyEightBuckets() {
        val m = swiftRoute(*(0..40).map { Triple(it * 120L, 10.0 + it * 0.001, (it * 0.5) as Double?) }.toTypedArray())
        assertEquals(4424.3152602043438, m.distanceMeters, 4424.3152602043438 * 1e-4)
        assertEquals(4800.0, m.movingSeconds, 0.0)
        assertEquals(18.0, m.climbMeters!!, 1e-9)
        assertEquals(48, m.speedSamples.size)
        assertEquals(0.92173339640575935, m.topSpeedMetersPerSecond!!, 0.92173339640575935 * 1e-4)
        assertEquals(0.9217314034570461, m.speedSamples.first().metersPerSecond, 0.9217314034570461 * 1e-4)
        assertEquals(0.9217333964041221, m.speedSamples.last().metersPerSecond, 0.9217333964041221 * 1e-4)
        assertEquals(50.0, Duration.between(t0, m.speedSamples[0].time).toNanos() / 1e9, 1e-6)
        assertEquals(4750.0, Duration.between(t0, m.speedSamples[47].time).toNanos() / 1e9, 1e-6)
    }

    @Test fun swiftParityRouteBeyondTheDisplaySamplingCap() {
        val m = swiftRoute(*(0 until 6000).map { Triple(it * 5L, 10.0 + it * 0.00005, (it * 0.1) as Double?) }.toTypedArray())
        assertEquals(33177.09529193402, m.distanceMeters, 33177.09529193402 * 1e-4)
        assertEquals(29995.0, m.movingSeconds, 0.0)
        assertEquals(598.5, m.climbMeters!!, 1e-6)
        assertEquals(48, m.speedSamples.size)
        assertEquals(1.1060974589650514, m.topSpeedMetersPerSecond!!, 1.1060974589650514 * 1e-4)
    }
}
