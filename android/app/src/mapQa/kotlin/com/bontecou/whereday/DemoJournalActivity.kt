package com.bontecou.whereday

import androidx.lifecycle.lifecycleScope
import com.bontecou.whereday.data.*
import com.bontecou.whereday.domain.*
import com.bontecou.whereday.platform.AppGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.sin

/** QA-only (mapQa) demo journal, like iOS's ScreenshotFeatureDemoSeeder: replaces this disposable package's history with a
 *  synthetic San Francisco week, then opens the app. `adb shell am start -n com.bontecou.whereday.mapqa/com.bontecou.whereday.DemoJournalActivity`
 *  Extras: `google_import` (raw-dwell|raw-sparse|raw-large|semantic, opens the Google import review on a synthetic file without the system picker; use with `clear`), `online` (boolean, street tiles, default true), `suggestions` (boolean), `clear` (boolean, only clear). */
open class DemoJournalActivity:androidx.activity.ComponentActivity() {
    /** Subclasses fix the Google import variant (argent e2e tests cannot pass extras). */
    protected open val googleImport:String? get()=intent.getStringExtra("google_import")
    /** Subclass: seed the Places library fixture (see [seedPlaces]) instead of the San Francisco week. */
    protected open val placesDemo:Boolean get()=false
    /** Subclasses seed only today's four stops of different lengths (see [seedShortStops]). */
    protected open val shortStops:Boolean get()=false
    /** Subclass: behave like a store build whose plan ended (see [com.bontecou.whereday.platform.QaExpiredPlan]). */
    protected open val expiredPlan:Boolean get()=false
    override fun onCreate(state:android.os.Bundle?) {
        super.onCreate(state)
        check(packageName.endsWith(".mapqa")) {"Demo data is for the disposable QA package only"}
        // Before the first AppGraph: the billing session reads it once per process.
        if(expiredPlan) com.bontecou.whereday.platform.QaExpiredPlan.request(this)
        val graph=AppGraph.from(this)
        lifecycleScope.launch {
            graph.journalClear.clear().join()
            if(placesDemo) withContext(Dispatchers.IO) {seedPlaces(graph)}
            else if(shortStops) withContext(Dispatchers.IO) {seedShortStops(graph)}
            else if(!(intent.getBooleanExtra("clear",false) || googleImport!=null)) withContext(Dispatchers.IO) {seed(graph)}
            graph.preferences.update {it.copy(onboarded=true,accessGateCleared=true,networkGeocoding=false,inferredEnabled=false,
                map=MapLayerSettings(online=intent.getBooleanExtra("online",true),visitSuggestions=intent.getBooleanExtra("suggestions",false)))}
            googleImport?.let {startGoogleImport(graph,it)}
            startActivity(android.content.Intent(this@DemoJournalActivity,MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK))
            finish()
        }
    }

    /** Synthetic Google files, written to the cache so no system picker is involved. */
    private fun startGoogleImport(graph:AppGraph,kind:String) {
        val start=1577836800000L // 2020-01-01T00:00:00Z
        fun raw(points:List<Triple<Long,Double,Double>>)="{\"locations\":["+points.joinToString(",") {(t,lat,lon)->"{\"latitudeE7\":${Math.round(lat*1e7)},\"longitudeE7\":${Math.round(lon*1e7)},\"timestampMs\":\"${start+t}\",\"accuracy\":10}"}+"]}"
        if(kind=="raw-large") {
            // 240,000 fixes (just under the 250,000-record cap), a minute apart, in one-hour blocks at places 1 km apart.
            val file=java.io.File(cacheDir,"google-$kind.json")
            file.bufferedWriter().use {out->
                out.write("{\"locations\":[")
                for(i in 0 until 240_000) {
                    if(i>0) out.write(",")
                    val lat=Math.round((37.7+(i/60%50)*0.01)*1e7);val lon=Math.round((-122.4+(i/60/50%10)*0.01)*1e7)
                    out.write("{\"latitudeE7\":$lat,\"longitudeE7\":$lon,\"timestampMs\":\"${start+i*60_000L}\",\"accuracy\":10}")
                }
                out.write("]}")
            }
            graph.historyImports.select(com.bontecou.whereday.platform.AndroidHistoryImportInput(this,android.net.Uri.fromFile(file)),locale=java.util.Locale.US,zone=ZoneId.of("UTC"))
            return
        }
        val text=when(kind) {
            // 30 minutes at one spot, a fix every 5 minutes.
            "raw-dwell"->raw((0..6).map {Triple(it*300_000L,37.7749,-122.4194)})
            // Fixes 5 minutes apart but about 1 km from each other: nothing dwells.
            "raw-sparse"->raw((0..6).map {Triple(it*300_000L,37.7749+it*0.01,-122.4194)})
            "semantic"->"{\"timelineObjects\":[{\"placeVisit\":{\"location\":{\"latitudeE7\":377749000,\"longitudeE7\":-1224194000,\"name\":\"Cafe\"},\"duration\":{\"startTimestampMs\":\"$start\",\"endTimestampMs\":\"${start+1_800_000}\"}}}]}"
            else->error("Unknown google_import $kind")
        }
        val file=java.io.File(cacheDir,"google-$kind.json").apply {writeText(text)}
        graph.historyImports.select(com.bontecou.whereday.platform.AndroidHistoryImportInput(this,android.net.Uri.fromFile(file)),locale=java.util.Locale.US,zone=ZoneId.of("UTC"))
    }

    /** Four saved places with known visit counts and recency, plus an unsaved spot visited three times. */
    private suspend fun seedPlaces(graph:AppGraph) {
        val dao=graph.history.dao
        val now=Instant.now()
        fun place(n:Int,name:String,kind:SavedPlaceKind?,lat:Double,lon:Double)=SavedPlace("00000000-0000-0000-0000-00000000000$n",name,Coordinate(lat,lon),radius=100.0,kind=kind)
        listOf(place(1,"Demo Home",SavedPlaceKind.home,37.7000,-122.4000),place(2,"Beta Cafe",SavedPlaceKind.cafe,37.7100,-122.4100),
            place(3,"Zeta Gym",SavedPlaceKind.gym,37.7200,-122.4200),place(4,"Alpha Studio",null,37.7210,-122.4210)).forEach {dao.put(PlaceRow(it))}
        var serial=0
        suspend fun visits(name:String,lat:Double,lon:Double,daysBack:List<Long>) = daysBack.forEach {days->
            val arrived=now.minus(Duration.ofDays(days))
            dao.put(VisitRow(Visit("demo-places-${serial++}",Coordinate(lat,lon),arrived,arrived.plus(Duration.ofHours(1)),name=name,source=VisitSource.automatic,confirmation=Confirmation.confirmed)))
        }
        visits("Demo Home",37.7000,-122.4000,listOf(3))
        visits("Beta Cafe",37.7100,-122.4100,listOf(10,9,8))
        visits("Zeta Gym",37.7200,-122.4200,listOf(2,1))
        visits("Alpha Studio",37.7210,-122.4210,listOf(4))
        visits("Corner Bakery",37.7500,-122.4500,listOf(7,6,5))
    }

    private data class Stop(val name:String,val coordinate:Coordinate)
    private val home=Stop("Home",Coordinate(37.7449,-122.4156))
    private val ferry=Stop("Ferry Building",Coordinate(37.7955,-122.3937))
    private val office=Stop("Mission Office",Coordinate(37.7599,-122.4148))
    private val tartine=Stop("Tartine Manufactory",Coordinate(37.7618,-122.4115))
    private val park=Stop("Dolores Park",Coordinate(37.7596,-122.4269))
    private val market=Stop("Bi-Rite Market",Coordinate(37.7616,-122.4256))

    /** Today, from midnight: Home 40 min, a quick 8 min stop, a 12 min stop, then the Mission Office, still ongoing. */
    private suspend fun seedShortStops(graph:AppGraph) {
        val today=LocalDate.now(ZoneId.systemDefault()).atStartOfDay(ZoneId.systemDefault()).toInstant()
        fun m(minutes:Long)=today.plus(Duration.ofMinutes(minutes))
        var serial=0
        day(graph,listOf(Triple(home,m(0),m(40)),Triple(ferry,m(41),m(49)),Triple(tartine,m(50),m(62)),Triple(office,m(63),null)),{"demo-$it-${serial++}"})
    }

    private suspend fun seed(graph:AppGraph) {
        val zone=ZoneId.systemDefault()
        val now=Instant.now()
        val dao=graph.history.dao
        // Saved places beside the Ferry Building give its visit "Where were you?" candidates.
        listOf(Stop("Blue Bottle Coffee",Coordinate(37.7958,-122.3932)),Stop("Hog Island Oyster Co.",Coordinate(37.7963,-122.3934)),Stop("Ferry Plaza Farmers Market",Coordinate(37.7950,-122.3945)))
            .forEach {dao.put(PlaceRow(SavedPlace(name=it.name,coordinate=it.coordinate,radius=60.0)))}
        listOf(home,ferry,office,tartine).forEach {dao.put(PlaceRow(SavedPlace(name=it.name,coordinate=it.coordinate,radius=120.0)))}
        var serial=0
        fun id(prefix:String)="demo-$prefix-${serial++}"
        // Today, scaled so the current stay at the Mission Office began about half an hour ago.
        val today=LocalDate.now(zone).atStartOfDay(zone).toInstant()
        val span=Duration.between(today,now.minus(Duration.ofMinutes(30))).toMillis().coerceAtLeast(3_600_000)
        fun at(hour:Double)=today.plusMillis((span*hour/13.83).toLong())
        val plan=listOf(home to (0.0 to 8.2),ferry to (8.67 to 9.42),office to (9.83 to 12.5),tartine to (12.75 to 13.58),office to (13.83 to Double.NaN))
        day(graph,plan.map {(stop,hours)->Triple(stop,at(hours.first),if(hours.second.isNaN()) null else at(hours.second))},::id)
        // The six days before: a commute, lunch and a park or market stop, with a little variety.
        for(back in 1..6) {
            val start=LocalDate.now(zone).minusDays(back.toLong()).atStartOfDay(zone).toInstant()
            fun h(hour:Double)=start.plusSeconds((hour*3600).toLong())
            val extra=if(back%2==0) park else market
            val stops=mutableListOf(Triple(home,h(0.0),h(8.0+back*0.1)),Triple(office,h(8.8),h(12.2)),Triple(if(back%3==0) ferry else tartine,h(12.5),h(13.4)),
                Triple(office,h(13.7),h(17.5)),Triple(extra,h(17.9),h(18.8)),Triple(home,h(19.3),h(23.99)))
            if(back==5) stops.removeAt(4)
            day(graph,stops,::id)
        }
    }

    private suspend fun day(graph:AppGraph,stops:List<Triple<Stop,Instant,Instant?>>,id:(String)->String) {
        val dao=graph.history.dao
        val points=mutableListOf<TrackPoint>()
        stops.forEachIndexed {index,(stop,from,until)->
            dao.put(VisitRow(Visit(id("visit"),stop.coordinate,from,until,name=stop.name,source=VisitSource.automatic,
                confirmation=if(index%3==1) Confirmation.unconfirmed else Confirmation.confirmed)))
            // A few quiet fixes while staying.
            val end=until ?: Instant.now()
            var t=from;var k=0
            while(t<end) {points+=TrackPoint(id("stay"),jitter(stop.coordinate,k++,0.00008),t,8.0);t=t.plus(Duration.ofMinutes(20))}
            val next=stops.getOrNull(index+1) ?: return@forEachIndexed
            val leave=until ?: return@forEachIndexed
            val travel=Duration.between(leave,next.second).seconds.coerceAtLeast(60)
            val steps=(travel/20).toInt().coerceIn(8,240)
            // An L-shaped route along the street grid, so legs read like walks and rides.
            val corner=Coordinate(stop.coordinate.latitude,next.first.coordinate.longitude)
            for(i in 0..steps) {
                val f=i.toDouble()/steps
                val c=if(f<0.5) lerp(stop.coordinate,corner,f*2) else lerp(corner,next.first.coordinate,(f-0.5)*2)
                points+=TrackPoint(id("move"),jitter(c,i,0.00004),leave.plusSeconds((travel*f).toLong()),6.0,speed=null)
            }
        }
        dao.putPoints(points.sortedBy {it.time}.map {PointRow(it,null)})
    }
    private fun lerp(a:Coordinate,b:Coordinate,f:Double)=Coordinate(a.latitude+(b.latitude-a.latitude)*f,a.longitude+(b.longitude-a.longitude)*f)
    private fun jitter(c:Coordinate,i:Int,size:Double)=Coordinate(c.latitude+sin(i*1.7)*size,c.longitude+cos(i*2.3)*size)
}

/** QA-only: today holds four stops (40 min, 8 min, 12 min and one ongoing) for the Layers "Shortest stop" test. */
class DemoShortStopActivity:DemoJournalActivity() {override val shortStops get()=true}
/** QA-only: empty journal, then the Google import review on a synthetic raw file with a 30-minute stationary cluster. */
class DemoGoogleRawDwellActivity:DemoJournalActivity() {override val googleImport:String get()="raw-dwell"}
/** QA-only: empty journal, then the Google import review on a synthetic raw file with no dwell. */
class DemoGoogleRawSparseActivity:DemoJournalActivity() {override val googleImport:String get()="raw-sparse"}
/** QA-only: empty journal, then the Google import review on a synthetic semantic file with a real visit. */
class DemoGoogleSemanticActivity:DemoJournalActivity() {override val googleImport:String get()="semantic"}
/** QA-only: empty journal, then the Google import review on a synthetic raw file of 240,000 fixes. */
class DemoGoogleRawLargeActivity:DemoJournalActivity() {override val googleImport:String get()="raw-large"}

/** QA-only: onboarded, empty journal, "Save battery when still" on and a recording started against a scripted provider
 *  (see [com.bontecou.whereday.platform.QaScriptedLocation]): still for over 5 minutes of fix time, then 200 m away. */
open class DemoStationaryRecordingActivity:androidx.activity.ComponentActivity() {
    protected open val moveAfterRest get()=true
    override fun onCreate(state:android.os.Bundle?) {
        super.onCreate(state)
        check(packageName.endsWith(".mapqa")) {"Demo data is for the disposable QA package only"}
        val graph=AppGraph.from(this)
        lifecycleScope.launch {
            // Stop any recording left by an earlier run so its service starts again with the scripted provider.
            com.bontecou.whereday.platform.RecordingService.stop(this@DemoStationaryRecordingActivity)
            graph.journalClear.clear().join()
            graph.preferences.update {it.copy(onboarded=true,accessGateCleared=true,networkGeocoding=false,inferredEnabled=false,saveBatteryWhenStill=true)}
            com.bontecou.whereday.platform.QaScriptedLocation.moveAfterRest=moveAfterRest
            com.bontecou.whereday.platform.QaScriptedLocation.enabled=true
            com.bontecou.whereday.platform.ActivityLog.process.clear()
            kotlinx.coroutines.delay(1_000)
            com.bontecou.whereday.platform.RecordingService.start(this@DemoStationaryRecordingActivity)
            startActivity(android.content.Intent(this@DemoStationaryRecordingActivity,MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK))
            finish()
        }
    }
}

/** Same, but the scripted phone never leaves, so the recording stays resting. */
class DemoStationaryHoldActivity:DemoStationaryRecordingActivity() {
    override val moveAfterRest get()=false
}
/** QA-only: the sample week with Play billing configured and no verified plan, like a store build after a plan ended.
 *  Start it in a fresh process (the e2e test clears app data first). */
class DemoExpiredPlanActivity:DemoJournalActivity() {override val expiredPlan get()=true}
/** QA-only: replaces the journal with the Places library fixture (4 saved places, one unsaved spot) and opens the app. */
class DemoPlacesActivity:DemoJournalActivity() {override val placesDemo:Boolean get()=true}
