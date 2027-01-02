package com.bontecou.whereday.domain

import java.time.Instant
import java.time.ZoneId

enum class PlacesFilter {mostVisited,recent,unsaved,alphabetical}

/** Visits grouped under the nearest saved place whose radius contains them (iOS PlaceVisitIndex). */
class PlaceVisitIndex(places:List<SavedPlace>,visits:List<Visit>) {
    private val byPlace=mutableMapOf<String,MutableList<Visit>>()
    val unmatched=mutableListOf<Visit>()
    init {
        for(visit in visits) {
            var best:SavedPlace?=null;var bestDistance=Double.POSITIVE_INFINITY
            for(place in places) {
                // A degree of latitude is at least 110.5 km, so a cheap check skips most places.
                if(Math.abs(place.coordinate.latitude-visit.coordinate.latitude)*110_000>place.radius) continue
                val distance=place.coordinate.distanceTo(visit.coordinate)
                if(distance<=place.radius && distance<bestDistance) {best=place;bestDistance=distance}
            }
            if(best!=null) byPlace.getOrPut(best.id) {mutableListOf()}.add(visit) else unmatched.add(visit)
        }
    }
    /** Visits keep the caller's order (newest first). */
    fun visits(place:SavedPlace):List<Visit> = byPlace[place.id].orEmpty()
}

/** A spot visited at least three times with no saved place around it (iOS UnsavedPlaceSuggestion). */
data class UnsavedPlaceSuggestion(val id:String,val name:String,val address:String?,val coordinate:Coordinate,val visitCount:Int,val lastVisit:Instant) {
    /** This spot's visits that still match no saved place. */
    fun visits(index:PlaceVisitIndex):List<Visit> = index.unmatched.filter {gridKey(it)==id}
    companion object {
        private const val STEP=0.0014
        /** The ~150 m grid cell a visit falls in; suggestions are keyed by it. */
        fun gridKey(visit:Visit):String="${Math.round(visit.coordinate.latitude/STEP)}:${Math.round(visit.coordinate.longitude/STEP)}"
        private fun displayName(visit:Visit):String=visit.name?.trim()?.takeIf {it.isNotEmpty()} ?: visit.address?.trim()?.takeIf {it.isNotEmpty()}
            ?: "%.4f, %.4f".format(java.util.Locale.ROOT,visit.coordinate.latitude,visit.coordinate.longitude)
        /** `visits` are expected newest first. */
        fun suggestions(visits:List<Visit>,minimumVisits:Int=3,limit:Int=12):List<UnsavedPlaceSuggestion> =
            visits.groupBy(::gridKey).mapNotNull {(key,group)->
                if(group.size<minimumVisits) return@mapNotNull null
                val latest=group.first()
                val names=group.groupingBy {displayName(it)}.eachCount()
                val name=names.entries.maxWithOrNull(compareBy<Map.Entry<String,Int>>({it.value}).thenByDescending {it.key})?.key ?: return@mapNotNull null
                UnsavedPlaceSuggestion(key,name,group.firstNotNullOfOrNull {it.address},
                    Coordinate(group.map {it.coordinate.latitude}.average(),group.map {it.coordinate.longitude}.average()),group.size,latest.arrivedAt)
            }.sortedWith(compareByDescending<UnsavedPlaceSuggestion>({it.visitCount}).thenByDescending {it.lastVisit}).take(limit)
    }
}

/** The line under a place's name in the Places list (iOS SavedLocationsView.placeRow). */
sealed interface PlaceRowDetail {
    data class Address(val text:String):PlaceRowDetail
    data object HereNow:PlaceRowDetail
    data class LastVisit(val arrivedAt:Instant):PlaceRowDetail
    data object NoVisits:PlaceRowDetail
}

/** The Places list (iOS PlacesLibrary): its order, with Home pinned first, and what each row and the header count. */
class PlacesLibrary(val places:List<SavedPlace>,visits:List<Visit>,private val compareNames:Comparator<String> = String.CASE_INSENSITIVE_ORDER) {
    val index=PlaceVisitIndex(places,visits.sortedByDescending {it.arrivedAt})
    val suggestions=UnsavedPlaceSuggestion.suggestions(index.unmatched)
    /** Saved places with at least one visit, plus every distinct unsaved spot you've stopped at. */
    val visitedPlaceCount=places.count {index.visits(it).isNotEmpty()}+index.unmatched.distinctBy {UnsavedPlaceSuggestion.gridKey(it)}.size
    private val currentVisitId=visits.filter {it.departedAt==null}.maxByOrNull {it.arrivedAt}?.id
    /** Home keeps its address; other places say when you were last there. */
    fun detail(place:SavedPlace):PlaceRowDetail {
        val address=place.address?.takeIf {it.isNotEmpty()}?.let {PlaceRowDetail.Address(it)}
        if(place.kind==SavedPlaceKind.home && address!=null) return address
        val last=index.visits(place).firstOrNull() ?: return address ?: PlaceRowDetail.NoVisits
        return if(last.id==currentVisitId) PlaceRowDetail.HereNow else PlaceRowDetail.LastVisit(last.arrivedAt)
    }
    /** Home counts the distinct days you arrived there, not individual visits. */
    fun dayCount(place:SavedPlace,zone:ZoneId):Int=index.visits(place).distinctBy {it.arrivedAt.atZone(zone).toLocalDate()}.size
    fun sorted(filter:PlacesFilter):List<SavedPlace> {
        val byName=Comparator<SavedPlace> {a,b->compareNames.compare(a.name,b.name).takeIf {it!=0} ?: a.id.compareTo(b.id)}
        val ordered=when(filter) {
            PlacesFilter.alphabetical,PlacesFilter.unsaved->places.sortedWith(byName)
            PlacesFilter.mostVisited->places.sortedWith(compareByDescending<SavedPlace> {index.visits(it).size}.then(byName))
            PlacesFilter.recent->places.sortedWith(compareByDescending<SavedPlace> {index.visits(it).firstOrNull()?.arrivedAt ?: Instant.MIN}.then(byName))
        }
        return ordered.filter {it.kind==SavedPlaceKind.home}+ordered.filter {it.kind!=SavedPlaceKind.home}
    }
}

/** What merging `removed` into `kept` changes (iOS SavedPlaceMergePlan). Visits inside the removed radius join the kept place. */
data class SavedPlaceMergePlan(val keptId:String,val removedId:String,val keptName:String,val removedName:String,
    val movedVisitIds:Set<String>,val renamedVisitIds:Set<String>,val mergedRadius:Double,val radiusGrows:Boolean,val coversRemovedPlace:Boolean) {
    /** Visits the merge affects, inside the removed place or renamed elsewhere; the confirmation shows this count. */
    val affectedVisitCount:Int get()=(movedVisitIds+renamedVisitIds).size
    companion object {
        const val maximumRadius=10_000.0
        private fun matches(value:String?,name:String):Boolean {
            val v=value?.trim().orEmpty()
            return v.isNotEmpty() && name.isNotEmpty() && v.equals(name,ignoreCase=true)
        }
        fun build(kept:SavedPlace,removed:SavedPlace,places:List<SavedPlace>,visits:List<Visit>):SavedPlaceMergePlan {
            val moved=PlaceVisitIndex(places,visits).visits(removed).map {it.id}.toSet()
            val oldName=removed.name.trim()
            // Elsewhere the same name can belong to another branch, so only a name the user entered follows the merge there.
            val renamed=visits.filter {matches(it.name,oldName) && (it.placeSource=="userEntered" || it.id in moved)}.map {it.id}.toSet()
            val needed=kept.coordinate.distanceTo(removed.coordinate)+removed.radius
            val radius=minOf(maximumRadius,maxOf(kept.radius,Math.ceil(needed)))
            return SavedPlaceMergePlan(kept.id,removed.id,kept.name.trim(),oldName,moved,renamed,radius,radius>kept.radius,needed<=maximumRadius)
        }
        /** The kept place after absorbing the removed one: its kind, address and notes fill gaps. */
        fun mergedPlace(kept:SavedPlace,removed:SavedPlace,plan:SavedPlaceMergePlan):SavedPlace {
            val notes=listOf(kept.notes,removed.notes).mapNotNull {it?.trim()?.takeIf(String::isNotEmpty)}
            return kept.copy(radius=plan.mergedRadius,kind=kept.kind ?: removed.kind,
                address=kept.address?.takeIf {it.isNotEmpty()} ?: removed.address,notes=notes.joinToString("\n\n").ifEmpty {null})
        }
    }
}
