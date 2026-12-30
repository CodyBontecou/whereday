package com.bontecou.whereday.export

import com.bontecou.whereday.domain.*
import java.time.Instant
import java.util.UUID
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sqrt

/** Port of IsoMe/Utilities/VisitInferenceService.swift: conservative, deterministic dwell detection for raw Google points. */
internal object VisitInference {
    private const val radius=120.0
    private const val minimumDwell=15*60.0
    private const val maximumGap=30*60.0
    private const val mergeGap=15*60.0
    private const val maximumAccuracy=100.0
    private const val minimumPoints=3
    private const val maximumSpeed=40.0

    internal class Sample(val latitude:Double,val longitude:Double,val weight:Double,val time:Instant,val seconds:Double)
    private class Cluster {
        val samples=ArrayList<Sample>()
        private var sumWeight=0.0;private var sumLatitude=0.0;private var sumLongitude=0.0
        val start get()=samples.first();val end get()=samples.last()
        val latitude get()=sumLatitude/sumWeight;val longitude get()=sumLongitude/sumWeight
        fun add(sample:Sample) {samples+=sample;sumWeight+=sample.weight;sumLatitude+=sample.latitude*sample.weight;sumLongitude+=sample.longitude*sample.weight}
        fun absorb(other:Cluster) {other.samples.forEach(::add)}
    }

    /** Compact primitive copy of the raw fixes (the reader caps a file at 250,000 records), so inference never retains TrackPoints. */
    class Fixes {
        private var size=0
        private var latitude=DoubleArray(1024);private var longitude=DoubleArray(1024);private var accuracy=DoubleArray(1024)
        private var epoch=LongArray(1024);private var nano=IntArray(1024)
        fun add(point:TrackPoint) {
            if(point.outlier || !(point.accuracy<0 || point.accuracy<=maximumAccuracy)) return
            if(size==latitude.size) {val n=size*2;latitude=latitude.copyOf(n);longitude=longitude.copyOf(n);accuracy=accuracy.copyOf(n);epoch=epoch.copyOf(n);nano=nano.copyOf(n)}
            latitude[size]=point.coordinate.latitude;longitude[size]=point.coordinate.longitude;accuracy[size]=point.accuracy
            epoch[size]=point.time.epochSecond;nano[size]=point.time.nano;size++
        }
        internal fun samples():List<Sample> {
            val order=(0 until size).sortedWith {x,y->if(epoch[x]!=epoch[y]) epoch[x].compareTo(epoch[y]) else nano[x].compareTo(nano[y])}
            return order.map {
                // Unknown accuracy counts as mediocre, so measured fixes dominate the centroid.
                Sample(latitude[it],longitude[it],1/max(if(accuracy[it]<0) maximumAccuracy else accuracy[it],5.0),Instant.ofEpochSecond(epoch[it],nano[it].toLong()),epoch[it]+nano[it]/1e9)
            }
        }
    }

    fun infer(fixes:Fixes):List<Visit> {
        val sorted=fixes.samples()
        val samples=removeSpikes(sorted)
        val clusters=ArrayList<Cluster>();var current=Cluster()
        for(sample in samples) {
            val last=current.samples.lastOrNull()
            if(last!=null && (sample.seconds-last.seconds>maximumGap || meters(current.latitude,current.longitude,sample.latitude,sample.longitude)>radius)) {clusters+=current;current=Cluster()}
            current.add(sample)
        }
        if(current.samples.isNotEmpty()) clusters+=current
        val merged=ArrayList<Cluster>()
        for(cluster in clusters.filter {it.samples.size>=minimumPoints}) {
            val previous=merged.lastOrNull()
            if(previous!=null && cluster.start.seconds-previous.end.seconds<=mergeGap && meters(previous.latitude,previous.longitude,cluster.latitude,cluster.longitude)<=radius) previous.absorb(cluster)
            else merged+=cluster
        }
        return merged.filter {it.end.seconds-it.start.seconds>=minimumDwell}.map {cluster->
            val c=Coordinate(cluster.latitude,cluster.longitude);val start=cluster.start.time;val end=cluster.end.time
            Visit(UUID.nameUUIDFromBytes("visit:$start:$c:$end".toByteArray(Charsets.UTF_8)).toString(),c,start,end,source=VisitSource.imported,placeSource="import")
        }
    }

    /** Drops a lone fix that jumps away and straight back faster than a person or vehicle could. */
    private fun removeSpikes(samples:List<Sample>):List<Sample> {
        if(samples.size<=2) return samples
        val kept=arrayListOf(samples[0])
        for(index in 1 until samples.size-1) {
            val previous=kept.last();val sample=samples[index];val next=samples[index+1]
            if(speed(previous,sample)>maximumSpeed && speed(sample,next)>maximumSpeed && meters(previous.latitude,previous.longitude,next.latitude,next.longitude)<=radius) continue
            kept+=sample
        }
        kept+=samples.last()
        return kept
    }
    private fun speed(a:Sample,b:Sample)=meters(a.latitude,a.longitude,b.latitude,b.longitude)/max(abs(b.seconds-a.seconds),1.0)
    /** Equirectangular approximation, identical to the Swift reference. */
    private fun meters(lat1:Double,lon1:Double,lat2:Double,lon2:Double):Double {
        val radians=Math.PI/180
        val x=(lon2-lon1)*radians*cos((lat1+lat2)/2*radians);val y=(lat2-lat1)*radians
        return 6_371_000*sqrt(x*x+y*y)
    }
}
