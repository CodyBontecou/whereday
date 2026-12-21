package com.bontecou.whereday.domain

import java.time.Duration
import java.time.Instant

/** One geotagged photo, reduced to what clustering needs. */
data class PhotoFix(val takenAt:Instant,val coordinate:Coordinate)

/** A stay the user probably made, inferred from geotagged photos. Never stored until accepted (iOS SuggestedPhotoVisit). */
data class SuggestedPhotoVisit(val coordinate:Coordinate,val arrivedAt:Instant,val departedAt:Instant,val photoCount:Int) {
    /** Same shape as iOS: whole seconds of arrival, then latitude and longitude in thousandths, truncated toward zero. */
    val id:String get()="${arrivedAt.epochSecond}-${(coordinate.latitude*1000).toLong()}-${(coordinate.longitude*1000).toLong()}"
}

/** Groups geotagged photos into suggested visits. Pure and on-device; mirrors iOS PhotoVisitClusterer. */
object PhotoVisitClusterer {
    const val radiusMeters=150.0
    /** A gap this long between photos at one place starts a new visit. */
    val maxGap:Duration=Duration.ofHours(3)
    /** Added before the first and after the last photo. */
    val margin:Duration=Duration.ofMinutes(5)
    const val minimumPhotos=2

    fun cluster(photos:List<PhotoFix>):List<SuggestedPhotoVisit> {
        val results=mutableListOf<SuggestedPhotoVisit>()
        var members=mutableListOf<PhotoFix>()
        var lat=0.0;var lon=0.0
        fun flush() {
            if(members.size>=minimumPhotos) results+=SuggestedPhotoVisit(Coordinate(lat,lon),members.first().takenAt.minus(margin),members.last().takenAt.plus(margin),members.size)
            members=mutableListOf()
        }
        for(photo in photos.sortedBy {it.takenAt}) {
            val last=members.lastOrNull()
            if(last!=null && Duration.between(last.takenAt,photo.takenAt)<=maxGap && Coordinate(lat,lon).distanceTo(photo.coordinate)<=radiusMeters) {
                val n=members.size.toDouble()
                lat=(lat*n+photo.coordinate.latitude)/(n+1)
                lon=(lon*n+photo.coordinate.longitude)/(n+1)
                members.add(photo)
            } else {
                flush()
                members.add(photo);lat=photo.coordinate.latitude;lon=photo.coordinate.longitude
            }
        }
        flush()
        return results
    }

    /** Recorded and imported visits always win: drop suggestions that overlap any stored visit, and dismissed ones. */
    fun removingOverlaps(suggestions:List<SuggestedPhotoVisit>,existing:List<Pair<Instant,Instant?>>,dismissed:Set<String> = emptySet()):List<SuggestedPhotoVisit> =
        suggestions.filter {suggestion->
            suggestion.id !in dismissed && existing.none {(arrived,departed)->arrived<suggestion.departedAt && (departed ?: Instant.MAX)>suggestion.arrivedAt}
        }

    /** The saved place whose radius holds the coordinate, nearest first; null falls back to geocoding. */
    fun savedPlace(coordinate:Coordinate,places:List<SavedPlace>):SavedPlace? =
        places.map {it to it.coordinate.distanceTo(coordinate)}.filter {(place,distance)->distance<=place.radius}.minByOrNull {it.second}?.first
}

/** The Suggested-from-photos search window (iOS PhotoVisitSuggestionRange). */
object PhotoVisitSuggestionRange {
    const val defaultWeeks=12
    fun range(weeks:Int,now:Instant,zone:java.time.ZoneId):HistoryRange {
        require(weeks>0)
        val start=now.atZone(zone).toLocalDate().minusDays(weeks*7L).atStartOfDay(zone).toInstant()
        return HistoryRange(start,now.plusMillis(1))
    }
}
