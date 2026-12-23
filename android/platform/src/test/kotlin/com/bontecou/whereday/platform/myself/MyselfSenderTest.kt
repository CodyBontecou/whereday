package com.bontecou.whereday.platform.myself

import android.content.Context
import org.robolectric.RuntimeEnvironment
import com.bontecou.whereday.export.myself.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.ZoneId

/** Synthetic records only. A port of iOS MyselfSenderTests: "only what's new", catching up, today as partial, failures, history. */
@RunWith(RobolectricTestRunner::class)
class MyselfSenderTest {
    private val utc=ZoneId.of("UTC")

    private class Source:MyselfRecordSource {
        val content=mutableMapOf<String,String>()
        var edited=setOf<String>()
        override suspend fun artifacts(day:String,zone:ZoneId)=content[day]?.let {listOf(MyselfArtifact(MyselfArtifactKind.points,day,it.toByteArray(),2))} ?: emptyList()
        override suspend fun editedDays(since:Instant,zone:ZoneId)=edited
        override suspend fun recordedDays(from:String,through:String,zone:ZoneId)=content.keys.filter {it in from..through}.sortedDescending()
        override suspend fun firstDay(zone:ZoneId)=content.keys.minOrNull()
    }

    private class Server {
        data class Upload(val day:String,val completeness:MyselfCompleteness,val purpose:MyselfUploadPurpose)
        val uploads=mutableListOf<Upload>()
        val failures=mutableMapOf<String,MyselfUploadError>()
        var known=setOf<String>()
        var knownCalls=0
        var attempts=0
    }

    private fun sender(source:Source,server:Server,refresh:suspend ()->Boolean={false})=MyselfSender(source,
        upload={a,c,p->server.attempts++;server.failures[a.ownerDate]?.let {throw MyselfUploadException(it)};server.uploads+=Server.Upload(a.ownerDate,c,p);MyselfUploadOutcome.Accepted},
        known={server.knownCalls++;it.map {a->a.ownerDate in server.known}},zone=utc,retryDelaysSeconds=listOf(1,1),refreshPurchase=refresh,sleep={})

    private fun at(iso:String)=Instant.parse(iso)
    private val sentBefore=mapOf("x" to MyselfSendState.Sent("s",true))

    @Test fun onlyNewOrChangedDaysGoOutAndTodayIsPartial()=runBlocking {
        val source=Source();val server=Server()
        source.content+=mapOf("2026-12-21" to "a","2026-12-22" to "b")
        var (state,first)=sender(source,server).run(MyselfRun.Kind.scheduled,MyselfSendState(coveredThrough="2026-12-21"),at("2026-12-22T20:00:00Z"))
        assertTrue(first.succeeded)
        assertEquals("newest day first",listOf("2026-12-22","2026-12-21"),server.uploads.map {it.day})
        assertEquals(listOf(MyselfCompleteness.partialToday,MyselfCompleteness.complete),server.uploads.map {it.completeness})
        assertEquals(4,first.sentRecords)
        assertEquals("2026-12-22",state.coveredThrough)

        server.uploads.clear()
        val second=sender(source,server).run(MyselfRun.Kind.manual,state,at("2026-12-22T21:00:00Z"))
        state=second.first
        assertTrue(server.uploads.isEmpty())
        assertEquals(0,second.second.sentRecords)

        // After midnight yesterday's same bytes go again as complete, replacing the partial; edits resend older days.
        source.edited=setOf("2026-12-21");source.content["2026-12-21"]="a2"
        val third=sender(source,server).run(MyselfRun.Kind.scheduled,state,at("2026-12-23T07:00:00Z")).second
        assertEquals(listOf("2026-12-22","2026-12-21"),server.uploads.map {it.day})
        assertEquals(listOf(MyselfCompleteness.complete,MyselfCompleteness.complete),server.uploads.map {it.completeness})
        assertEquals(listOf("2026-12-22","2026-12-21"),third.days)
    }

    @Test fun missedDaysCatchUpAtTheNextRun()=runBlocking {
        val source=Source();val server=Server()
        source.content+=mapOf("2026-12-18" to "x","2026-12-19" to "y","2026-12-20" to "z")
        sender(source,server).run(MyselfRun.Kind.scheduled,MyselfSendState(sent=sentBefore,coveredThrough="2026-12-17"),at("2026-12-20T09:00:00Z"))
        assertEquals(listOf("2026-12-20","2026-12-19","2026-12-18"),server.uploads.map {it.day})
    }

    @Test fun signedOutStopsTheRunAndKeepsTheDaysForLater()=runBlocking {
        val source=Source();val server=Server()
        source.content+=mapOf("2026-12-21" to "a","2026-12-22" to "b")
        server.failures["2026-12-21"]=MyselfUploadError.SignedOut
        val (state,run)=sender(source,server).run(MyselfRun.Kind.scheduled,MyselfSendState(sent=sentBefore,coveredThrough="2026-12-21"),at("2026-12-22T20:00:00Z"))
        assertEquals(MyselfRunFailure.signedOut,run.failure)
        assertTrue(run.failure!!.needsSignIn)
        assertEquals("a failed run doesn't advance, so the next one retries","2026-12-21",state.coveredThrough)
        assertNull(state.sent["whereday_points_daily|2026-12-21"])
        assertEquals(run,state.runs.first())
    }

    @Test fun storageFullAndConsentKeepTheFixLink()=runBlocking {
        val source=Source();val server=Server()
        source.content["2026-12-22"]="b"
        server.failures["2026-12-22"]=MyselfUploadError.StorageFull("https://myself.md/cloud/apps")
        val full=sender(source,server).run(MyselfRun.Kind.scheduled,MyselfSendState(sent=sentBefore),at("2026-12-22T20:00:00Z")).second
        assertEquals(MyselfRunFailure.storageFull,full.failure)
        assertEquals("https://myself.md/cloud/apps",full.fixUrl)
        server.failures["2026-12-22"]=MyselfUploadError.ConsentRequired("https://myself.md/cloud/family")
        val consent=sender(source,server).run(MyselfRun.Kind.scheduled,MyselfSendState(sent=sentBefore),at("2026-12-22T20:00:00Z")).second
        assertEquals(MyselfRunFailure.consentRequired,consent.failure)
        assertEquals("https://myself.md/cloud/family",consent.fixUrl)
    }

    @Test fun retryableFailuresAreRetriedThenReported()=runBlocking {
        val source=Source();val server=Server()
        source.content["2026-12-22"]="b"
        server.failures["2026-12-22"]=MyselfUploadError.Transport(1)
        val run=sender(source,server).run(MyselfRun.Kind.scheduled,MyselfSendState(sent=sentBefore),at("2026-12-22T20:00:00Z")).second
        assertEquals(3,server.attempts)
        assertEquals(MyselfRunFailure.network,run.failure)
    }

    @Test fun afterReconnectKnownFilesAreNotSentAgain()=runBlocking {
        val source=Source();val server=Server()
        source.content["2026-12-22"]="b"
        server.known=setOf("2026-12-22")
        val run=sender(source,server).run(MyselfRun.Kind.scheduled,MyselfSendState(),at("2026-12-22T20:00:00Z")).second
        assertTrue(server.uploads.isEmpty())
        assertEquals(1,run.alreadyThere)
        assertEquals(1,server.knownCalls)
    }

    @Test fun historyBackfillGoesNewestFirstAndResumes()=runBlocking {
        val source=Source();val server=Server()
        source.content+=mapOf("2026-11-01" to "1","2026-11-15" to "2","2026-12-01" to "3","2026-12-22" to "today")
        var state=MyselfSendState(sent=sentBefore,backfillFrom="2026-11-01",backfillNext="2026-12-21")
        val partial=sender(source,server).backfill(state,at("2026-12-22T20:00:00Z"),maximumDays=2)
        state=partial.first
        assertEquals(listOf("2026-12-01","2026-11-15"),server.uploads.map {it.day})
        assertEquals(listOf(MyselfUploadPurpose.backfill,MyselfUploadPurpose.backfill),server.uploads.map {it.purpose})
        assertEquals(MyselfRun.Kind.backfill,partial.second?.kind)
        assertEquals("2026-11-14",state.backfillNext)
        assertTrue(state.historyPending)

        server.uploads.clear()
        state=sender(source,server).backfill(state,at("2026-12-22T21:00:00Z")).first
        assertEquals(listOf("2026-11-01"),server.uploads.map {it.day})
        assertNull("history is done",state.backfillFrom)
        assertFalse(state.historyPending)
        assertNull(sender(source,server).backfill(state).second)
    }

    @Test fun appPlanInactiveRefreshesThePurchaseOnceThenRetries()=runBlocking {
        val source=Source();val server=Server()
        source.content+=mapOf("2026-12-21" to "a","2026-12-22" to "b")
        server.failures["2026-12-22"]=MyselfUploadError.AppPlanInactive
        var refreshes=0
        val (state,run)=sender(source,server) {refreshes++;server.failures.clear();true}
            .run(MyselfRun.Kind.scheduled,MyselfSendState(sent=sentBefore,coveredThrough="2026-12-21"),at("2026-12-22T20:00:00Z"))
        assertTrue(run.succeeded)
        assertEquals(1,refreshes)
        assertEquals(listOf("2026-12-22","2026-12-21"),server.uploads.map {it.day})

        // No current purchase: the run fails with RESTORE PURCHASE and doesn't loop.
        server.uploads.clear();source.content["2026-12-22"]="b2"
        server.failures["2026-12-22"]=MyselfUploadError.AppPlanInactive
        val failed=sender(source,server) {refreshes++;false}.run(MyselfRun.Kind.manual,state,at("2026-12-22T21:00:00Z")).second
        assertEquals(MyselfRunFailure.appPlanInactive,failed.failure)
        assertEquals(2,refreshes)
    }

    @Test fun historyStopsAtTheOldestDayThePlanKeeps()=runBlocking {
        val source=Source();val server=Server()
        source.content+=mapOf("2025-11-01" to "old","2026-01-10" to "1","2026-12-01" to "2")
        val (state,run)=sender(source,server).backfill(MyselfSendState(sent=sentBefore,backfillFrom="2025-01-01",backfillNext="2026-12-21"),
            at("2026-12-22T20:00:00Z"),earliestDate="2025-12-22")
        assertEquals(listOf("2026-12-01","2026-01-10"),server.uploads.map {it.day})
        assertNull(run?.failure)
        assertFalse("history is done",state.historyPending)
    }

    @Test fun historyLimitStopsTheRunWithoutRetrying()=runBlocking {
        val source=Source();val server=Server()
        source.content+=mapOf("2026-12-01" to "2","2025-11-01" to "old")
        server.failures["2025-11-01"]=MyselfIngestResponse.transportError(403,null,"""{"error":"history_limit","reason":"history_limit","fix_url":"https://myself.md/cloud/apps"}""")
        val (state,run)=sender(source,server).backfill(MyselfSendState(sent=sentBefore,backfillFrom="2025-01-01",backfillNext="2026-12-21"),at("2026-12-22T20:00:00Z"))
        assertEquals(MyselfRunFailure.historyLimit,run?.failure)
        assertEquals("https://myself.md/cloud/apps",run?.fixUrl)
        assertEquals("the old day is tried once, not retried",2,server.attempts)
        assertFalse("history stops",state.historyPending)
        assertFalse(state.needsSending(MyselfArtifact(MyselfArtifactKind.points,"2025-11-01","old".toByteArray(),2),true))
    }

    @Test fun runHistoryKeepsTheLatestTwenty() {
        var state=MyselfSendState()
        repeat(25) {state=state.record(MyselfRun(finishedAt=Instant.ofEpochSecond(it.toLong()),kind=MyselfRun.Kind.scheduled,sentRecords=it))}
        assertEquals(20,state.runs.size)
        assertEquals(24,state.runs.first().sentRecords)
    }

    @Test fun stateSurvivesTheStoreAndClears() {
        val prefs=RuntimeEnvironment.getApplication().getSharedPreferences("myselfmd.send.test",Context.MODE_PRIVATE)
        val store=MyselfSendStateStore(prefs)
        val state=MyselfSendState(sent=sentBefore,coveredThrough="2026-12-21",lastSuccessAt=Instant.parse("2026-12-21T20:00:00Z"),
            backfillFrom="2026-10-27",backfillNext="2026-12-20",
            runs=listOf(MyselfRun(id="r1",finishedAt=Instant.parse("2026-12-21T20:00:00Z"),kind=MyselfRun.Kind.backfill,sentRecords=7,
                days=listOf("2026-12-20"),alreadyThere=1,failure=MyselfRunFailure.storageFull,fixUrl="https://myself.md/cloud/apps")))
        store.save(state)
        assertEquals(state,store.load())
        store.clear()
        assertEquals(MyselfSendState(),store.load())
    }
}
