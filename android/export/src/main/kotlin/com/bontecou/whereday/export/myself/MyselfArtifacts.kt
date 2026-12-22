package com.bontecou.whereday.export.myself

import com.bontecou.whereday.domain.PhotoVisitClusterer
import com.bontecou.whereday.domain.SavedPlace
import com.bontecou.whereday.domain.TrackPoint
import com.bontecou.whereday.domain.Visit
import java.security.MessageDigest
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** The two Whereday artifact kinds sent to myself.md. Field lists: docs/cloud/myself-destination.md. */
enum class MyselfArtifactKind(val raw:String,val artifactSchema:String) {
    visits("whereday_visits_daily","whereday.visits"),
    points("whereday_points_daily","whereday.points"),
}

/** One day's artifact: the exact bytes that are uploaded, and what the manifest says about them. */
class MyselfArtifact(val kind:MyselfArtifactKind,val ownerDate:String,val bytes:ByteArray,val recordCount:Int) {
    val sha256:String by lazy {MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") {"%02x".format(it)}}
}

/**
 * Builds the fixed "myself.md records" artifacts, field for field like iOS (`MyselfArtifactBuilder`). Same records in,
 * same bytes out: keys are sorted, there is no export timestamp, and the Archive's per-export field toggles don't apply.
 */
object MyselfArtifactBuilder {
    const val schemaVersion=1
    private val time:DateTimeFormatter=DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)

    fun time(instant:Instant):String=time.format(instant)
    fun day(instant:Instant,zone:ZoneId):String=instant.atZone(zone).toLocalDate().toString()

    /** Artifacts for every local day (in [days], if given) that has records, visits before points within a day. */
    fun artifacts(visits:List<Visit>,points:List<TrackPoint>,places:List<SavedPlace>,zone:ZoneId,days:Set<String>?=null):List<MyselfArtifact> {
        val visitsByDay=visits.groupBy {day(it.arrivedAt,zone)}
        val pointsByDay=points.groupBy {day(it.time,zone)}
        return (visitsByDay.keys+pointsByDay.keys).filter {days==null || it in days}.sorted().flatMap {d->
            listOfNotNull(
                visitsByDay[d]?.takeIf {it.isNotEmpty()}?.let {visitsArtifact(d,it,places,zone)},
                pointsByDay[d]?.takeIf {it.isNotEmpty()}?.let {pointsArtifact(d,it,zone)},
            )
        }
    }

    fun visitsArtifact(day:String,visits:List<Visit>,places:List<SavedPlace>,zone:ZoneId):MyselfArtifact {
        val ordered=visits.sortedWith(compareBy<Visit>({it.arrivedAt},{it.id.lowercase()}))
        val used=sortedMapOf<String,SavedPlace>()
        val records=ordered.map {visit->
            val place=PhotoVisitClusterer.savedPlace(visit.coordinate,places)
            place?.let {used[it.id.lowercase()]=it}
            visitRecord(visit,place?.id?.lowercase())
        }
        val file=mapOf(
            "schema" to MyselfArtifactKind.visits.artifactSchema,"schema_version" to schemaVersion,
            "date" to day,"timezone" to zone.id,
            "places" to used.values.map(::placeRecord),"visits" to records,
        )
        return MyselfArtifact(MyselfArtifactKind.visits,day,CanonicalJson.encode(file),records.size)
    }

    fun pointsArtifact(day:String,points:List<TrackPoint>,zone:ZoneId):MyselfArtifact {
        val ordered=points.sortedWith(compareBy<TrackPoint>({it.time},{it.id.lowercase()}))
        val range=if(ordered.isEmpty()) null else mapOf(
            "earliest" to time(ordered.first().time),"latest" to time(ordered.last().time),
            "durationSeconds" to seconds(Duration.between(ordered.first().time,ordered.last().time)),
        )
        val file=mapOf(
            "schema" to MyselfArtifactKind.points.artifactSchema,"schema_version" to schemaVersion,
            "date" to day,"timezone" to zone.id,"totalPoints" to ordered.size,"dateRange" to range,
            "points" to ordered.map(::pointRecord),
        )
        return MyselfArtifact(MyselfArtifactKind.points,day,CanonicalJson.encode(file),ordered.size)
    }

    /** Start and end of a local day string, for fetching its records. */
    fun interval(day:String,zone:ZoneId):Pair<Instant,Instant>? = runCatching {
        val date=LocalDate.parse(day)
        date.atStartOfDay(zone).toInstant() to date.plusDays(1).atStartOfDay(zone).toInstant()
    }.getOrNull()

    private fun seconds(duration:Duration):Double=duration.toMillis()/1000.0

    // Android saved places have no kind yet; the field is optional and left out.
    private fun placeRecord(place:SavedPlace)=mapOf(
        "id" to place.id.lowercase(),"name" to place.name.trim(),
        "latitude" to place.coordinate.latitude,"longitude" to place.coordinate.longitude,"radius_meters" to place.radius,
    )

    private fun visitRecord(visit:Visit,placeId:String?)=mapOf(
        "id" to visit.id.lowercase(),"place_id" to placeId,
        "latitude" to visit.coordinate.latitude,"longitude" to visit.coordinate.longitude,
        "arrivedAt" to time(visit.arrivedAt),"departedAt" to visit.departedAt?.let(::time),
        "durationMinutes" to visit.departedAt?.let {seconds(Duration.between(visit.arrivedAt,it))/60.0},
        "locationName" to visit.name,"address" to visit.address,"notes" to visit.notes,
        "source" to visit.source.name,"confirmationStatus" to visit.confirmation.name,
        "confirmedAt" to visit.confirmedAt?.let(::time),"updatedAt" to visit.updatedAt?.let(::time),
        "originalLatitude" to visit.originalCoordinate?.latitude,"originalLongitude" to visit.originalCoordinate?.longitude,
        "originalLocationName" to visit.originalName,"originalAddress" to visit.originalAddress,
        "detectedLatitude" to visit.detectedCoordinate?.latitude,"detectedLongitude" to visit.detectedCoordinate?.longitude,
        "detectedLocationName" to visit.detectedName,"detectedAddress" to visit.detectedAddress,
        "placeSource" to visit.placeSource,"placeDistanceMeters" to visit.placeDistanceMeters,
    )

    private fun pointRecord(point:TrackPoint)=mapOf(
        "latitude" to point.coordinate.latitude,"longitude" to point.coordinate.longitude,
        "timestamp" to time(point.time),"timestampUnix" to point.time.toEpochMilli()/1000.0,
        "altitude" to point.altitude,"speed" to point.speed,"horizontalAccuracy" to point.accuracy,"isOutlier" to point.outlier,
    )
}
