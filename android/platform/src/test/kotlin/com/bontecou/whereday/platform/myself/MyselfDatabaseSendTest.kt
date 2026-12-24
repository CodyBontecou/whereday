package com.bontecou.whereday.platform.myself

import androidx.sqlite.driver.AndroidSQLiteDriver
import com.bontecou.whereday.data.*
import com.bontecou.whereday.domain.*
import com.bontecou.whereday.export.myself.MyselfArtifactKind
import com.bontecou.whereday.platform.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/** Synthetic records only. Reading days from the history database, and the automatic export sending to myself.md instead of files. */
@RunWith(RobolectricTestRunner::class)
class MyselfDatabaseSendTest {
    private val context=RuntimeEnvironment.getApplication()
    private val berlin=ZoneId.of("Europe/Berlin")
    private val name="myself-${UUID.randomUUID()}.db"
    private val db=HistoryDatabase.create(context,name=name,driver=AndroidSQLiteDriver())
    private val dao=db.history()

    @After fun close() {db.close();context.deleteDatabase(name)}

    private suspend fun seed() {
        dao.put(PlaceRow(SavedPlace(id="place-1",name="Synthetic Café",coordinate=Coordinate(52.5003,13.4211))))
        // 23:30Z on Dec 19 is already Dec 20 in Berlin.
        dao.put(VisitRow(Visit(id="v-1",coordinate=Coordinate(52.5003,13.4211),arrivedAt=Instant.parse("2026-12-19T23:30:00Z"),
            departedAt=Instant.parse("2026-12-20T00:30:00Z"),updatedAt=Instant.parse("2026-12-21T10:00:00Z"))))
        dao.putPoints(listOf(
            PointRow(TrackPoint(id="p-1",coordinate=Coordinate(52.5,13.4),time=Instant.parse("2026-12-18T10:00:00Z"),accuracy=5.0),null),
            PointRow(TrackPoint(id="p-2",coordinate=Coordinate(52.5,13.4),time=Instant.parse("2026-12-20T22:59:59.999Z"),accuracy=5.0),null),
            PointRow(TrackPoint(id="p-3",coordinate=Coordinate(52.5,13.4),time=Instant.parse("2026-12-20T23:00:00Z"),accuracy=5.0),null),
        ))
    }

    @Test fun daysComeFromTheDatabaseInLocalTime()=runBlocking {
        seed()
        val source=DatabaseMyselfRecordSource(dao)
        val day=source.artifacts("2026-12-20",berlin)
        assertEquals(listOf(MyselfArtifactKind.visits,MyselfArtifactKind.points),day.map {it.kind})
        assertEquals("the last millisecond of the day belongs to it, the next day's first doesn't",1,day[1].recordCount)
        assertTrue(day[0].bytes.toString(Charsets.UTF_8).contains("\"place_id\":\"place-1\""))
        assertEquals(listOf("2026-12-21","2026-12-20","2026-12-18"),source.recordedDays("2026-12-01","2026-12-31",berlin))
        assertEquals("2026-12-18",source.firstDay(berlin))
        assertEquals(setOf("2026-12-20"),source.editedDays(Instant.parse("2026-12-21T00:00:00Z"),berlin))
        assertEquals(emptySet<String>(),source.editedDays(Instant.parse("2026-12-21T11:00:00Z"),berlin))
        assertTrue(source.artifacts("2026-12-19",berlin).isEmpty())
    }

    @Test fun aStayOverSeveralDaysSendsItsStartDayAgainWhenItEnds()=runBlocking {
        val source=DatabaseMyselfRecordSource(dao)
        val utc=ZoneId.of("UTC")
        val trip=Visit(id="trip",coordinate=Coordinate(48.85,2.35),arrivedAt=Instant.parse("2026-12-15T10:00:00Z"))
        dao.put(VisitRow(trip))
        dao.put(VisitRow(Visit(id="earlier",coordinate=Coordinate(48.86,2.34),arrivedAt=Instant.parse("2026-12-10T10:00:00Z"),
            departedAt=Instant.parse("2026-12-10T11:00:00Z"))))
        val lastSend=Instant.parse("2026-12-21T11:00:00Z")
        assertEquals("still open",setOf("2026-12-15"),source.editedDays(lastSend,utc))
        // Ended before the last send's instant but on its day: a late departure still sends the start day again.
        dao.put(VisitRow(trip.copy(departedAt=Instant.parse("2026-12-21T05:00:00Z"))))
        assertEquals(setOf("2026-12-15"),source.editedDays(lastSend,utc))
        assertEquals(emptySet<String>(),source.editedDays(Instant.parse("2026-12-22T11:00:00Z"),utc))
    }

    @Test fun automaticExportSendsToMyselfInsteadOfWritingFiles()=runBlocking {
        val files=ExportFiles(context,db) {}
        var result:ScheduledSendResult?=ScheduledSendResult.sent
        var sends=0
        var now=Instant.parse("2026-12-22T21:05:00Z")
        val coordinator=ScheduledExportCoordinator(context,files,{error("files are not used when sending to myself.md")},{},{now},{ZoneId.of("UTC")},
            scheduledSend={sends++;result})
        try {
            coordinator.configure(AutomaticExportSettings(true,ExportSchedule(21,0,0)))
            assertEquals(AutomaticRunOutcome.exported,coordinator.runIfDue())
            assertEquals(1,sends)
            assertEquals(now,coordinator.snapshot().lastSuccess)
            assertEquals("already sent for this occurrence",AutomaticRunOutcome.notDue,coordinator.runIfDue())

            // Network trouble: the worker retries. The person has to act: skip this occurrence instead of retrying all day.
            now=Instant.parse("2026-12-23T21:05:00Z");result=ScheduledSendResult.retry
            assertEquals(AutomaticRunOutcome.failed,coordinator.runIfDue())
            result=ScheduledSendResult.skip
            assertEquals(AutomaticRunOutcome.notDue,coordinator.runIfDue())
            assertEquals(3,sends)
            assertEquals(AutomaticRunOutcome.notDue,coordinator.runIfDue())
            assertEquals(3,sends)
            assertNotNull(coordinator.snapshot().lastFailure)
        } finally {coordinator.clear()}
    }
}
