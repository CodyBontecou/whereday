package com.bontecou.whereday.domain

import java.text.Normalizer
import java.time.Duration
import java.time.Instant
import java.util.Locale

/** LocationManager's duplicate-stop rules. The chronological survivor retains its identity,
 * coordinates and correction provenance; metadata only fills missing target values. */
object VisitReconciliation {
    internal val arrivalTolerance:Duration=Duration.ofMinutes(15)
    internal val mergeGap:Duration=Duration.ofMinutes(30)
    fun shouldMerge(target:Visit,source:Visit,now:Instant,distance:(Coordinate,Coordinate)->Double={a,b->a.distanceTo(b)}):Boolean {
        if(target.id==source.id || target.source!=VisitSource.automatic || source.source!=VisitSource.automatic) return false
        // Reviewed stops named after different places (e.g. a split visit) stay separate, however close.
        if(areDistinctReviewedPlaces(target,source) || distance(target.coordinate,source.coordinate)>100.0) return false
        if(Duration.between(target.arrivedAt,source.arrivedAt).abs()<=arrivalTolerance) return true
        val targetEnd=target.departedAt ?: now;val sourceEnd=source.departedAt ?: now
        val gap=when {
            targetEnd<source.arrivedAt->Duration.between(targetEnd,source.arrivedAt)
            sourceEnd<target.arrivedAt->Duration.between(sourceEnd,target.arrivedAt)
            else->Duration.ZERO
        }
        return gap<=mergeGap
    }
    /** Both visits confirmed or corrected, with display names differing ignoring case and diacritics. */
    fun areDistinctReviewedPlaces(a:Visit,b:Visit):Boolean {
        if(a.confirmation==Confirmation.unconfirmed || b.confirmation==Confirmation.unconfirmed) return false
        return nameKey(a.name ?: a.address)!=nameKey(b.name ?: b.address)
    }
    /** A display name compared ignoring case and diacritics, as Swift's caseInsensitive/diacriticInsensitive compare. */
    internal fun nameKey(name:String?)=Normalizer.normalize(name ?: "",Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"),"").lowercase(Locale.ROOT)
    fun merge(target:Visit,source:Visit):Visit {
        val sourceNotes=source.notes?.trim()?.takeIf {it.isNotEmpty()}
        val targetNotes=target.notes?.trim()?.takeIf {it.isNotEmpty()}
        val notes=when {
            sourceNotes==null->target.notes
            targetNotes==null->source.notes
            sourceNotes!=targetNotes->"$targetNotes\n\n$sourceNotes"
            else->target.notes
        }
        return target.copy(arrivedAt=minOf(target.arrivedAt,source.arrivedAt),
            departedAt=if(target.departedAt==null || source.departedAt==null) null else maxOf(target.departedAt,source.departedAt),
            departureInferred=target.departureInferred || source.departureInferred,
            name=target.name ?: source.name,address=target.address ?: source.address,notes=notes)
    }
    fun inferredDeparture(visit:Visit,nextArrival:Instant?,now:Instant)=maxOf(visit.arrivedAt,nextArrival ?: now)
}

/** Merges duplicate stops in one chronological pass. Feed it every visit in (arrival, id) order; it keeps only the earlier
 *  automatic stops a later one could still match, so the work grows with the visits and not with their square. */
class DuplicateVisitSweep(private val now:Instant,private val distance:(Coordinate,Coordinate)->Double={a,b->a.distanceTo(b)}) {
    private val open=mutableListOf<Visit>()
    /** The surviving stop after absorbing [source], or null when [source] stands on its own. */
    fun merge(source:Visit):Visit? {
        if(source.source!=VisitSource.automatic) return null
        // Later stops arrive no earlier than this one, so a stop out of reach now stays out of reach.
        open.removeAll {Duration.between(it.arrivedAt,source.arrivedAt)>VisitReconciliation.arrivalTolerance && Duration.between(it.departedAt ?: now,source.arrivedAt)>VisitReconciliation.mergeGap}
        val index=open.indexOfFirst {VisitReconciliation.shouldMerge(it,source,now,distance)}
        if(index<0) {open+=source;return null}
        return VisitReconciliation.merge(open[index],source).also {open[index]=it}
    }
}
