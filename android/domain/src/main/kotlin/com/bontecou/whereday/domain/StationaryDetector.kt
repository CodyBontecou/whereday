package com.bontecou.whereday.domain

import java.time.Duration

/** The "Save battery when still" thresholds (iOS StationaryPolicy). */
object StationaryPolicy {
    const val DEFAULT_ENABLED=false
    /** How long the phone must stay within [REST_RADIUS_METERS] before the GPS rests. */
    val dwell:Duration=Duration.ofMinutes(5)
    const val REST_RADIUS_METERS=50.0
    /** Leaving this circle wakes the recording again. */
    const val GEOFENCE_RADIUS_METERS=100f
    /** Fixes less accurate than this say nothing about whether the phone moved. */
    const val MAX_USABLE_ACCURACY_METERS=100.0
}

/** Decides from delivered fixes whether the phone is resting or has moved again (iOS StationaryDetector). */
class StationaryDetector {
    enum class Change {none,didRest,didMove}

    var anchor:TrackPoint?=null;private set
    private var anchoredSince:java.time.Instant?=null
    var isResting=false;private set

    fun reset() {anchor=null;anchoredSince=null;isResting=false}

    fun process(points:List<TrackPoint>):Change {
        var change=Change.none
        for(fix in points.sortedBy {it.time}) {
            if(!(fix.accuracy>=0 && fix.accuracy<=StationaryPolicy.MAX_USABLE_ACCURACY_METERS)) continue
            val current=anchor
            val since=anchoredSince
            if(current==null || since==null) {anchor=fix;anchoredSince=fix.time;continue}
            if(fix.coordinate.distanceTo(current.coordinate)>StationaryPolicy.REST_RADIUS_METERS) {
                anchor=fix;anchoredSince=fix.time
                if(isResting) {isResting=false;change=Change.didMove}
            } else if(!isResting && Duration.between(since,fix.time)>=StationaryPolicy.dwell) {
                isResting=true;change=Change.didRest
            }
        }
        return change
    }
}
