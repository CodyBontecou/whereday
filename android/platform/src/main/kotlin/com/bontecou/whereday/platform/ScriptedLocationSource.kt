package com.bontecou.whereday.platform

import com.bontecou.whereday.domain.Coordinate
import com.bontecou.whereday.domain.RouteSamplingPolicy
import com.bontecou.whereday.domain.TrackPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant

/**
 * QA-only (the disposable `.mapqa` package, never release or debug): stands in for the fused provider so an e2e test can
 * hold a synthetic phone still for "more than 5 minutes" in seconds, then move it. The recording service's detector,
 * request switching, history writes and activity log run unchanged; only the provider is scripted.
 * Fixes arrive once a second. The first five are stamped 75 s apart so the detector sees the 5-minute dwell at once; the
 * history only stores fixes up to a minute ahead, so just the first of those is saved. Every later fix carries the real time.
 */
object QaScriptedLocation {
    /** Set by the QA seeding activity in the app process before it starts a recording. */
    @Volatile var enabled=false
    /** Whether the script walks away (200 m) a little while after the source reports it is resting. */
    @Volatile var moveAfterRest=true
    fun allowed(packageName:String)=enabled && packageName.endsWith(".mapqa")
}

internal class ScriptedLocationSource(private val moveAfterRest:Boolean):LocationSource {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default)
    private var ticker:Job?=null
    @Volatile private var sink:((List<TrackPoint>)->Unit)?=null
    @Volatile private var resting=false
    override suspend fun start(sampling:RouteSamplingPolicy,onPoints:(List<TrackPoint>)->Unit,onError:(Exception)->Unit) {
        sink=onPoints;resting=false;ensureTicker()
    }
    override suspend fun startResting(onPoints:(List<TrackPoint>)->Unit,onError:(Exception)->Unit) {
        sink=onPoints;resting=true;ensureTicker()
    }
    private fun ensureTicker() {
        if(ticker?.isActive==true) return
        val base=Instant.now()
        ticker=scope.launch {
            var k=0;var restedTicks=0
            while(true) {
                delay(1_000)
                if(resting) restedTicks++
                val away=moveAfterRest && restedTicks>=15
                // About 200 m north of the resting spot once it walks away; 40.0, -74.0 otherwise.
                val coordinate=Coordinate(40.0+if(away) 0.0018 else 0.0,-74.0)
                val time=if(k<=4) base.plusSeconds(75L*k) else Instant.now()
                k++
                sink?.invoke(listOf(TrackPoint(coordinate=coordinate,time=time,accuracy=10.0)))
            }
        }
    }
    override fun stop() {ticker?.cancel();ticker=null;sink=null;resting=false}
}
