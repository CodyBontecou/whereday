package com.bontecou.whereday.platform.myself

import android.content.SharedPreferences
import com.bontecou.whereday.data.HistoryDao
import com.bontecou.whereday.domain.TrackPoint
import com.bontecou.whereday.domain.Visit
import com.bontecou.whereday.export.ExportOptions
import com.bontecou.whereday.export.myself.MyselfArtifact
import com.bontecou.whereday.export.myself.MyselfArtifactBuilder
import com.bontecou.whereday.export.myself.MyselfCompleteness
import com.bontecou.whereday.export.myself.MyselfUploadError
import com.bontecou.whereday.export.myself.MyselfUploadException
import com.bontecou.whereday.export.myself.MyselfUploadOutcome
import com.bontecou.whereday.export.myself.MyselfUploadPurpose
import com.bontecou.whereday.platform.SnapshotExportSource
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** Why a run stopped. Each has a RECENT RUNS line and a fix (docs/cloud/myself-destination.md), as on iOS. */
enum class MyselfRunFailure {
    signedOut,disconnected,wrongApp,storageFull,planInactive,appPlanInactive,consentRequired,historyLimit,network,unreadable;

    /** Fixed by connecting again from the phone. */
    val needsSignIn:Boolean get()=this==signedOut || this==disconnected || this==wrongApp

    companion object {
        fun of(error:MyselfUploadError)=when(error) {
            MyselfUploadError.SignedOut->signedOut
            MyselfUploadError.Disconnected->disconnected
            MyselfUploadError.WrongApp->wrongApp
            is MyselfUploadError.StorageFull->storageFull
            is MyselfUploadError.PlanInactive->planInactive
            MyselfUploadError.AppPlanInactive->appPlanInactive
            is MyselfUploadError.ConsentRequired->consentRequired
            is MyselfUploadError.HistoryLimit->historyLimit
            is MyselfUploadError.Transport->network
            MyselfUploadError.TooLarge,is MyselfUploadError.Unexpected->unreadable
        }
        private fun fixUrl(error:MyselfUploadError)=when(error) {
            is MyselfUploadError.StorageFull->error.fixUrl
            is MyselfUploadError.PlanInactive->error.fixUrl
            is MyselfUploadError.ConsentRequired->error.fixUrl
            is MyselfUploadError.HistoryLimit->error.fixUrl
            else->null
        }
        internal fun fix(error:MyselfUploadError)=fixUrl(error)
    }
}

/** One RECENT RUNS entry. Counts and dates only. */
data class MyselfRun(
    val id:String=UUID.randomUUID().toString(),
    val finishedAt:Instant,
    val kind:Kind,
    /** Records in the files the server accepted this run. */
    val sentRecords:Int=0,
    /** Local days those files cover, newest first. */
    val days:List<String> = emptyList(),
    /** Files skipped because myself.md already had the same bytes. */
    val alreadyThere:Int=0,
    val failure:MyselfRunFailure?=null,
    val fixUrl:String?=null,
) {
    enum class Kind {scheduled,manual,backfill}
    val succeeded:Boolean get()=failure==null
}

/** What the sender remembers between runs. No records, no credential. */
data class MyselfSendState(
    /** Last accepted file per "kind|day". */
    val sent:Map<String,Sent> = emptyMap(),
    /** The newest local day the last successful run covered; the next run starts there, so missed days catch up. */
    val coveredThrough:String?=null,
    val lastSuccessAt:Instant?=null,
    /** "Also send history from": the oldest day to send, and the next (newest unsent) day, while history is still going out. */
    val backfillFrom:String?=null,
    val backfillNext:String?=null,
    val runs:List<MyselfRun> = emptyList(),
) {
    data class Sent(val sha256:String,val complete:Boolean)

    val historyPending:Boolean get()=backfillFrom!=null && backfillNext!=null

    /** A file needs sending unless the same bytes already went out with at least this completeness. */
    fun needsSending(artifact:MyselfArtifact,complete:Boolean):Boolean {
        val previous=sent[key(artifact.kind.raw,artifact.ownerDate)] ?: return true
        return previous.sha256!=artifact.sha256 || (complete && !previous.complete)
    }

    fun record(run:MyselfRun)=copy(runs=(listOf(run)+runs).take(maximumRuns))
    fun sent(artifact:MyselfArtifact,complete:Boolean)=copy(sent=sent+(key(artifact.kind.raw,artifact.ownerDate) to Sent(artifact.sha256,complete)))

    companion object {
        const val maximumRuns=20
        fun key(kind:String,day:String)="$kind|$day"
    }
}

/** Persists [MyselfSendState] as JSON in its own preferences, separate from the credential so "stop sending" clears both. */
class MyselfSendStateStore(private val preferences:SharedPreferences) {
    private val gson=Gson()
    private data class Stored(val sent:Map<String,MyselfSendState.Sent>?,val coveredThrough:String?,val lastSuccessAt:String?,
        val backfillFrom:String?,val backfillNext:String?,val runs:List<StoredRun>?)
    private data class StoredRun(val id:String,val finishedAt:String,val kind:String,val sentRecords:Int,val days:List<String>?,
        val alreadyThere:Int,val failure:String?,val fixUrl:String?)

    fun load():MyselfSendState {
        val text=preferences.getString(KEY,null) ?: return MyselfSendState()
        return runCatching {
            val s=gson.fromJson(text,Stored::class.java)
            MyselfSendState(s.sent.orEmpty(),s.coveredThrough,s.lastSuccessAt?.let(Instant::parse),s.backfillFrom,s.backfillNext,
                s.runs.orEmpty().mapNotNull {r->runCatching {
                    MyselfRun(r.id,Instant.parse(r.finishedAt),MyselfRun.Kind.valueOf(r.kind),r.sentRecords,r.days.orEmpty(),r.alreadyThere,
                        r.failure?.let {f->MyselfRunFailure.entries.firstOrNull {it.name==f} ?: MyselfRunFailure.unreadable},r.fixUrl)
                }.getOrNull()})
        }.getOrDefault(MyselfSendState())
    }

    fun save(state:MyselfSendState) {
        val stored=Stored(state.sent,state.coveredThrough,state.lastSuccessAt?.toString(),state.backfillFrom,state.backfillNext,
            state.runs.map {StoredRun(it.id,it.finishedAt.toString(),it.kind.name,it.sentRecords,it.days,it.alreadyThere,it.failure?.name,it.fixUrl)})
        preferences.edit().putString(KEY,gson.toJson(stored)).commit()
    }

    fun clear() {preferences.edit().remove(KEY).commit()}

    private companion object {const val KEY="state.v1"}
}

/** Where the sender reads records. The app reads the history database; tests pass fixed records. */
interface MyselfRecordSource {
    /** Artifacts for one local day (visits, then points), empty when the day has no records. */
    suspend fun artifacts(day:String,zone:ZoneId):List<MyselfArtifact>
    /** Local days whose visits were edited after [since] (a rename, a correction, a confirmation), plus the start days of
     *  stays still open or ended since that day began (a stay is in its start day's file). */
    suspend fun editedDays(since:Instant,zone:ZoneId):Set<String>
    /** Local days that have records between [from] and [through] (inclusive), newest first, for history backfill. */
    suspend fun recordedDays(from:String,through:String,zone:ZoneId):List<String>
    /** The oldest local day with any record, for "Also send history from". */
    suspend fun firstDay(zone:ZoneId):String?
}

/** Uploads changed days to myself.md. One request at a time, newest day first (app API §3). A port of iOS `MyselfSender`. */
class MyselfSender(
    private val source:MyselfRecordSource,
    private val upload:suspend (MyselfArtifact,MyselfCompleteness,MyselfUploadPurpose)->MyselfUploadOutcome,
    private val known:suspend (List<MyselfArtifact>)->List<Boolean>,
    private val zone:ZoneId=ZoneId.systemDefault(),
    private val retryDelaysSeconds:List<Long> = listOf(2,8),
    /** Sends the current purchase again (`PUT /v1/connection/purchase`); true when the server took it. */
    private val refreshPurchase:suspend ()->Boolean={false},
    /** The fix for a day older than the plan keeps (`history_limit`) when the server sends none: myself.md's apps page. */
    private val historyLimitFixUrl:String?=null,
    private val sleep:suspend (Long)->Unit={delay(it*1000)},
) {
    /** Days a regular run sends: every day since the last covered one through today (catching up missed days), plus days
     *  edited since the last success. Newest first. */
    suspend fun runDays(state:MyselfSendState,now:Instant):List<String> {
        val today=MyselfArtifactBuilder.day(now,zone)
        val days=sortedSetOf(today)
        state.coveredThrough?.let {runCatching {LocalDate.parse(it)}.getOrNull()}?.let {start->
            var cursor=start
            val end=LocalDate.parse(today)
            while(cursor<=end) {days+=cursor.toString();cursor=cursor.plusDays(1)}
        }
        state.lastSuccessAt?.let {since->days+=source.editedDays(since,zone).filter {it<=today}}
        return days.sortedDescending()
    }

    /** A scheduled or manual run. Returns the new state with the run recorded. */
    suspend fun run(kind:MyselfRun.Kind,state:MyselfSendState,now:Instant=Instant.now()):Pair<MyselfSendState,MyselfRun> {
        val today=MyselfArtifactBuilder.day(now,zone)
        val purpose=if(kind==MyselfRun.Kind.manual) MyselfUploadPurpose.manual else MyselfUploadPurpose.scheduled
        var next=state
        val result=try {
            val days=runDays(state,now)
            val sent=send(days,today,purpose,kind,next,now)
            next=sent.state
            sent.run
        } catch(e:Exception) {
            if(e is CancellationException) throw e
            MyselfRun(finishedAt=now,kind=kind,failure=MyselfRunFailure.unreadable)
        }
        if(result.succeeded) next=next.copy(coveredThrough=today,lastSuccessAt=now)
        return next.record(result) to result
    }

    /** Continues "Also send history" from where it stopped. Null when no backfill is pending.
     *  [earliestDate] is the oldest day the myself.md plan keeps (`backfill.earliest_date`); history stops there. */
    suspend fun backfill(state:MyselfSendState,now:Instant=Instant.now(),maximumDays:Int=Int.MAX_VALUE,
        earliestDate:String?=null):Pair<MyselfSendState,MyselfRun?> {
        val from=state.backfillFrom?.let {if(earliestDate!=null && it<earliestDate) earliestDate else it};val nextDay=state.backfillNext
        if(from==null || nextDay==null || from>nextDay) return state.copy(backfillFrom=null,backfillNext=null) to null
        val today=MyselfArtifactBuilder.day(now,zone)
        val days=try {source.recordedDays(from,nextDay,zone).sortedDescending().take(maximumDays)} catch(e:Exception) {
            if(e is CancellationException) throw e
            val run=MyselfRun(finishedAt=now,kind=MyselfRun.Kind.backfill,failure=MyselfRunFailure.unreadable)
            return state.record(run) to run
        }
        val sent=send(days,today,MyselfUploadPurpose.backfill,MyselfRun.Kind.backfill,state.copy(backfillFrom=from),now)
        var next=sent.state
        // Progress is kept per day, so an interrupted backfill resumes below the last finished day.
        sent.finished.lastOrNull()?.let {next=next.copy(backfillNext=dayBefore(it))}
        if(sent.run.succeeded && days.size<maximumDays) next=next.copy(backfillFrom=null,backfillNext=null)
        return next.record(sent.run) to sent.run
    }

    private class Sent(val run:MyselfRun,val finished:List<String>,val state:MyselfSendState)

    private suspend fun send(days:List<String>,today:String,purpose:MyselfUploadPurpose,kind:MyselfRun.Kind,
        initial:MyselfSendState,now:Instant):Sent {
        var state=initial
        var sentRecords=0
        val sentDays=mutableListOf<String>()
        var alreadyThere=0
        var askedKnown=state.sent.isNotEmpty()
        val finished=mutableListOf<String>()
        var refreshedPurchase=false
        fun finish(failure:MyselfRunFailure?,fixUrl:String?=null)=
            Sent(MyselfRun(finishedAt=now,kind=kind,sentRecords=sentRecords,days=sentDays.toList(),alreadyThere=alreadyThere,failure=failure,fixUrl=fixUrl),finished,state)
        for(day in days) {
            val complete=day<today
            val artifacts=try {source.artifacts(day,zone).filter {state.needsSending(it,complete)}} catch(e:Exception) {
                if(e is CancellationException) throw e
                return finish(MyselfRunFailure.unreadable)
            }
            var pending=artifacts
            // After a reinstall or a reconnect the app has no memory of what it sent; ask once per run instead of re-sending.
            if(!askedKnown && pending.isNotEmpty()) {
                askedKnown=true
                val answers=try {known(pending)} catch(e:Exception) {if(e is CancellationException) throw e;null}
                if(answers!=null && answers.size==pending.size) {
                    pending.zip(answers).filter {it.second}.forEach {state=state.sent(it.first,complete)}
                    alreadyThere+=answers.count {it}
                    pending=pending.zip(answers).filterNot {it.second}.map {it.first}
                }
            }
            var dayHadUpload=false
            for(artifact in pending) {
                val completeness=if(complete) MyselfCompleteness.complete else MyselfCompleteness.partialToday
                val outcome=try {
                    try {uploadWithRetry(artifact,completeness,purpose)}
                    catch(e:MyselfUploadException) {
                        // A renewal or restore the server hasn't seen yet: send the purchase once, then try again.
                        if(e.error!=MyselfUploadError.AppPlanInactive || refreshedPurchase) throw e
                        refreshedPurchase=true
                        if(!refreshPurchase()) throw e
                        uploadWithRetry(artifact,completeness,purpose)
                    }
                } catch(e:MyselfUploadException) {
                    if(e.error is MyselfUploadError.HistoryLimit) {
                        // Older than the plan keeps: never retried (app API §3). Remembered like a sent file, so only an
                        // edit to that day tries it again, and history stops here.
                        state=state.sent(artifact,complete)
                        if(purpose==MyselfUploadPurpose.backfill) state=state.copy(backfillFrom=null,backfillNext=null)
                        return finish(MyselfRunFailure.historyLimit,MyselfRunFailure.fix(e.error) ?: historyLimitFixUrl)
                    }
                    return finish(MyselfRunFailure.of(e.error),MyselfRunFailure.fix(e.error))
                } catch(e:Exception) {
                    if(e is CancellationException) throw e
                    return finish(MyselfRunFailure.network)
                }
                when(outcome) {
                    MyselfUploadOutcome.Accepted->{
                        state=state.sent(artifact,complete)
                        sentRecords+=artifact.recordCount
                        dayHadUpload=true
                    }
                    // A file the server can't read won't get better by retrying now; the next run tries again.
                    is MyselfUploadOutcome.Rejected->return finish(MyselfRunFailure.unreadable)
                }
            }
            if(dayHadUpload) sentDays+=day
            finished+=day
        }
        return finish(null)
    }

    private suspend fun uploadWithRetry(artifact:MyselfArtifact,completeness:MyselfCompleteness,purpose:MyselfUploadPurpose):MyselfUploadOutcome {
        var attempt=0
        while(true) {
            try {
                val outcome=upload(artifact,completeness,purpose)
                if(outcome==MyselfUploadOutcome.Rejected("transient") && attempt<retryDelaysSeconds.size) {
                    sleep(retryDelaysSeconds[attempt]);attempt++;continue
                }
                return outcome
            } catch(e:MyselfUploadException) {
                val transport=e.error as? MyselfUploadError.Transport ?: throw e
                if(attempt>=retryDelaysSeconds.size) throw e
                sleep(minOf(transport.retryAfterSeconds ?: retryDelaysSeconds[attempt],60))
                attempt++
            }
        }
    }

    companion object {
        fun dayBefore(day:String):String=runCatching {LocalDate.parse(day).minusDays(1).toString()}.getOrDefault(day)
    }
}

/** Reads records from the history database, one local day at a time. */
class DatabaseMyselfRecordSource(private val dao:HistoryDao):MyselfRecordSource {
    override suspend fun artifacts(day:String,zone:ZoneId):List<MyselfArtifact> {
        val (start,end)=MyselfArtifactBuilder.interval(day,zone) ?: return emptyList()
        // The export queries are inclusive at both ends; stop just before the next day starts.
        val snapshot=SnapshotExportSource(dao,ExportOptions(from=start,until=end.minusNanos(1),zone=zone))
        val visits=mutableListOf<Visit>();val points=mutableListOf<TrackPoint>()
        snapshot.visits {visits+=it}
        snapshot.points {points+=it}
        if(visits.isEmpty() && points.isEmpty()) return emptyList()
        val places=if(visits.isEmpty()) emptyList() else dao.places().map {it.value}
        return MyselfArtifactBuilder.artifacts(visits,points,places,zone,setOf(day))
    }

    // Departures can be recorded late with an earlier time, hence the start of the last send's day, not the instant.
    // Unchanged files don't go out again.
    override suspend fun editedDays(since:Instant,zone:ZoneId)=
        dao.myselfEditedArrivals(since,since.atZone(zone).toLocalDate().atStartOfDay(zone).toInstant()).map {MyselfArtifactBuilder.day(it,zone)}.toSet()

    override suspend fun recordedDays(from:String,through:String,zone:ZoneId):List<String> {
        val first=runCatching {LocalDate.parse(from)}.getOrNull() ?: return emptyList()
        var cursor=runCatching {LocalDate.parse(through)}.getOrNull() ?: return emptyList()
        val days=mutableListOf<String>()
        while(cursor>=first) {
            val (start,end)=MyselfArtifactBuilder.interval(cursor.toString(),zone) ?: break
            if(dao.myselfHasRecords(start,end)) days+=cursor.toString()
            cursor=cursor.minusDays(1)
        }
        return days
    }

    override suspend fun firstDay(zone:ZoneId):String? =
        listOfNotNull(dao.myselfEarliestVisit(),dao.myselfEarliestPoint()).minOrNull()?.let {MyselfArtifactBuilder.day(it,zone)}
}
