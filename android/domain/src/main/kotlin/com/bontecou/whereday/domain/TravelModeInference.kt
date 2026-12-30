package com.bontecou.whereday.domain

import java.time.Instant

/**
 * The mode iOS estimates for an outing from its route (RouteMetrics.inferredTravelMode): the average speed over
 * moving time, where a slow average that hides sustained motorized speed reads as a drive.
 *
 * Fixes arrive in time order. Like iOS `distancePoints`, only fixes that are not outliers count unless every fix
 * is one; the segments kept so far are dropped when the first good fix arrives, so memory holds one set.
 */
class InferredTravelModeBuilder {
    private var firstTime: Instant? = null
    private var previous: TrackPoint? = null
    private var haveGood = false
    private var distanceMeters = 0.0
    private var movingTime = 0.0
    private var segments = 0
    private var offsets = DoubleArray(64)
    private var lengths = DoubleArray(64)
    private var times = DoubleArray(64)
    private var lastTime: Instant? = null

    fun add(point: TrackPoint) {
        if (point.outlier && haveGood) return
        if (!point.outlier && !haveGood) {
            haveGood = true
            reset()
        }
        val before = previous
        previous = point
        val first = firstTime ?: point.time.also { firstTime = it }
        lastTime = point.time
        if (before == null) return
        val interval = (point.time.toEpochMilli() - before.time.toEpochMilli()) / 1000.0
        val meters = before.coordinate.distanceTo(point.coordinate)
        distanceMeters += meters
        if (interval <= 0) return
        if (interval <= MAXIMUM_MOVING_INTERVAL && meters / interval > MOVING_SPEED_THRESHOLD) movingTime += interval
        if (segments == offsets.size) {
            offsets = offsets.copyOf(segments * 2); lengths = lengths.copyOf(segments * 2); times = times.copyOf(segments * 2)
        }
        offsets[segments] = (before.time.toEpochMilli() - first.toEpochMilli()) / 1000.0 + interval / 2
        lengths[segments] = meters
        times[segments] = interval
        segments++
    }

    private fun reset() {
        firstTime = null; previous = null; lastTime = null; distanceMeters = 0.0; movingTime = 0.0; segments = 0
    }

    fun build(): TravelMode? {
        val mode = TravelMode.infer(distanceMeters, movingTime)
        return when (mode) {
            TravelMode.walk, TravelMode.run, TravelMode.bike -> if (hasSustainedMotorizedSpeed()) TravelMode.drive else mode
            else -> mode
        }
    }

    private fun hasSustainedMotorizedSpeed(): Boolean {
        val first = firstTime ?: return false
        val last = lastTime ?: return false
        val duration = (last.toEpochMilli() - first.toEpochMilli()) / 1000.0
        if (duration <= 0) return false
        val bucketLength = maxOf(15.0, duration / 48)
        val bucketCount = maxOf(1, Math.ceil(duration / bucketLength).toInt())
        val distances = DoubleArray(bucketCount)
        val spans = DoubleArray(bucketCount)
        for (index in 0 until segments) {
            val bucket = minOf(bucketCount - 1, maxOf(0, (offsets[index] / bucketLength).toInt()))
            distances[bucket] += lengths[index]
            spans[bucket] += times[index]
        }
        val fast = (0 until bucketCount).count { spans[it] > 0 && distances[it] / spans[it] > MOTORIZED_SPEED_THRESHOLD }
        return fast >= MINIMUM_MOTORIZED_BUCKETS && fast.toDouble() / bucketCount >= MINIMUM_MOTORIZED_SHARE
    }

    private companion object {
        const val MOVING_SPEED_THRESHOLD = 0.5
        const val MAXIMUM_MOVING_INTERVAL = 10.0 * 60
        const val MOTORIZED_SPEED_THRESHOLD = 12.5
        const val MINIMUM_MOTORIZED_BUCKETS = 3
        const val MINIMUM_MOTORIZED_SHARE = 0.1
    }
}
