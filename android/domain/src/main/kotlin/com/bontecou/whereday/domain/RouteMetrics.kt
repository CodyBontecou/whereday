package com.bontecou.whereday.domain

import java.time.Duration
import java.time.Instant
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** Ride statistics derived from an outing's GPS points. Mirrors iOS `RouteMetrics` (RecordingSession.swift). */
data class RouteMetrics(
    val distanceMeters: Double,
    val movingSeconds: Double,
    val climbMeters: Double?,
    val speedSamples: List<SpeedSample>,
    val topSpeedMetersPerSecond: Double?,
) {
    /** The average speed over one time bucket of the route. */
    data class SpeedSample(val time: Instant, val metersPerSecond: Double)

    val averageMovingSpeed: Double? get() = if (movingSeconds > 0 && distanceMeters > 0) distanceMeters / movingSeconds else null

    companion object {
        /** Below this speed a stretch counts as stopped (about 1.8 km/h). */
        const val MOVING_SPEED_THRESHOLD = 0.5
        /** Longer intervals between fixes are tracking gaps and never count as moving time. */
        const val MAXIMUM_MOVING_INTERVAL_SECONDS = 10.0 * 60
        /** Altitude changes smaller than this are GPS noise when summing climb. */
        const val CLIMB_HYSTERESIS_METERS = 2.0

        fun from(points: List<TrackPoint>, distanceMeters: Double? = null): RouteMetrics {
            val ordered = points.sortedBy { it.time }
            var moving = 0.0
            for (index in 1 until ordered.size) {
                val interval = seconds(ordered[index - 1].time, ordered[index].time)
                if (interval <= 0 || interval > MAXIMUM_MOVING_INTERVAL_SECONDS) continue
                val speed = ordered[index - 1].coordinate.distanceTo(ordered[index].coordinate) / interval
                if (speed > MOVING_SPEED_THRESHOLD) moving += interval
            }
            val samples = speedSamples(ordered)
            return RouteMetrics(
                distanceMeters ?: TrackQuality.distance(ordered),
                moving,
                climb(ordered),
                samples,
                samples.maxOfOrNull { it.metersPerSecond }?.takeIf { it > 0 },
            )
        }

        private fun seconds(from: Instant, to: Instant) = Duration.between(from, to).toNanos() / 1e9

        /** Sum of rises in a moving-average-smoothed altitude profile, with hysteresis. */
        private fun climb(points: List<TrackPoint>): Double? {
            val altitudes = points.mapNotNull { it.altitude }.filter { it.isFinite() }
            if (altitudes.size < 3) return null
            val window = 2
            val smoothed = altitudes.indices.map { index ->
                val slice = altitudes.subList(max(0, index - window), min(altitudes.size - 1, index + window) + 1)
                slice.sum() / slice.size
            }
            var total = 0.0
            var anchor = smoothed[0]
            for (altitude in smoothed.drop(1)) {
                val delta = altitude - anchor
                if (delta >= CLIMB_HYSTERESIS_METERS) { total += delta; anchor = altitude }
                else if (delta <= -CLIMB_HYSTERESIS_METERS) anchor = altitude
            }
            return total
        }

        /** Average speed per time bucket, so single-fix spikes don't dominate the chart. */
        private fun speedSamples(points: List<TrackPoint>): List<SpeedSample> {
            if (points.size < 2) return emptyList()
            val first = points.first()
            val duration = seconds(first.time, points.last().time)
            if (duration <= 0) return emptyList()
            val bucketLength = max(15.0, duration / 48)
            val bucketCount = max(1, ceil(duration / bucketLength).toInt())
            val distances = DoubleArray(bucketCount)
            val times = DoubleArray(bucketCount)
            for (index in 1 until points.size) {
                val previous = points[index - 1]
                val current = points[index]
                val interval = seconds(previous.time, current.time)
                if (interval <= 0) continue
                val midpoint = seconds(first.time, previous.time) + interval / 2
                val bucket = min(bucketCount - 1, max(0, (midpoint / bucketLength).toInt()))
                distances[bucket] += previous.coordinate.distanceTo(current.coordinate)
                times[bucket] += interval
            }
            return (0 until bucketCount).map { bucket ->
                val speed = if (times[bucket] > 0) distances[bucket] / times[bucket] else 0.0
                SpeedSample(first.time.plusNanos(((bucket + 0.5) * bucketLength * 1e9).toLong()), speed)
            }
        }
    }
}
