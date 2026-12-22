package com.bontecou.whereday.export.myself

import com.bontecou.whereday.domain.Coordinate
import com.bontecou.whereday.domain.SavedPlace
import com.bontecou.whereday.domain.TrackPoint
import com.bontecou.whereday.domain.Visit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/** Synthetic data only. The expected bytes are the example in docs/cloud/myself-destination.md (Android places have no kind). */
class MyselfArtifactsTest {
    private val berlin=ZoneId.of("Europe/Berlin")
    private val cafe=SavedPlace(id="5B0C8A0E-2F4E-4C55-9A61-3D1B0F6E8A10",name=" Corner Café ",coordinate=Coordinate(52.5003,13.4211),radius=150.0)
    private val visit=Visit(id="9F2D6A40-7C1E-4F0B-8E2A-6B5C4D3E2F10",coordinate=Coordinate(52.50031,13.42108),
        arrivedAt=Instant.parse("2026-12-20T08:15:00Z"),departedAt=Instant.parse("2026-12-20T09:02:00Z"),name="Corner Café")

    @Test fun visitsMatchTheDocumentedBytes() {
        val artifact=MyselfArtifactBuilder.artifacts(listOf(visit),emptyList(),listOf(cafe),berlin).single()
        assertEquals(MyselfArtifactKind.visits,artifact.kind)
        assertEquals("2026-12-20",artifact.ownerDate)
        assertEquals(1,artifact.recordCount)
        assertEquals(
            """{"date":"2026-12-20","places":[{"id":"5b0c8a0e-2f4e-4c55-9a61-3d1b0f6e8a10","latitude":52.5003,"longitude":13.4211,"name":"Corner Café","radius_meters":150}],"schema":"whereday.visits","schema_version":1,"timezone":"Europe/Berlin","visits":[{"arrivedAt":"2026-12-20T08:15:00.000Z","confirmationStatus":"unconfirmed","departedAt":"2026-12-20T09:02:00.000Z","durationMinutes":47,"id":"9f2d6a40-7c1e-4f0b-8e2a-6b5c4d3e2f10","latitude":52.50031,"locationName":"Corner Café","longitude":13.42108,"place_id":"5b0c8a0e-2f4e-4c55-9a61-3d1b0f6e8a10","source":"automatic"}]}""",
            artifact.bytes.toString(Charsets.UTF_8))
    }

    @Test fun sameRecordsGiveTheSameBytes() {
        val a=MyselfArtifactBuilder.artifacts(listOf(visit),emptyList(),listOf(cafe),berlin).single()
        val b=MyselfArtifactBuilder.artifacts(listOf(visit.copy()),emptyList(),listOf(cafe),berlin).single()
        assertEquals(a.sha256,b.sha256)
        assertEquals(64,a.sha256.length)
    }

    @Test fun ongoingVisitLeavesOutDepartureAndPlaceWhenOutsideEveryRadius() {
        val far=visit.copy(coordinate=Coordinate(48.1,11.5),departedAt=null,name=null)
        val json=MyselfArtifactBuilder.artifacts(listOf(far),emptyList(),listOf(cafe),berlin).single().bytes.toString(Charsets.UTF_8)
        assertTrue(json.contains(""""places":[]"""))
        for(key in listOf("departedAt","durationMinutes","place_id","locationName","null")) assertFalse(key,json.contains(key))
    }

    @Test fun pointsAreOrderedAndSplitByLocalDay() {
        // 23:30Z on the 20th is already the 21st in Berlin.
        val late=TrackPoint(id="b",coordinate=Coordinate(52.5,13.4),time=Instant.parse("2026-12-20T23:30:00Z"),accuracy=5.0)
        val first=TrackPoint(id="a",coordinate=Coordinate(52.5,13.4),time=Instant.parse("2026-12-20T08:00:00.250Z"),accuracy=12.5,altitude=34.0,speed=1.25)
        val second=first.copy(id="c",time=Instant.parse("2026-12-20T08:01:00.250Z"),outlier=true)
        val artifacts=MyselfArtifactBuilder.artifacts(emptyList(),listOf(late,second,first),emptyList(),berlin)
        assertEquals(listOf("2026-12-20","2026-12-21"),artifacts.map {it.ownerDate})
        assertEquals(
            """{"date":"2026-12-20","dateRange":{"durationSeconds":60,"earliest":"2026-12-20T08:00:00.250Z","latest":"2026-12-20T08:01:00.250Z"},"points":[{"altitude":34,"horizontalAccuracy":12.5,"isOutlier":false,"latitude":52.5,"longitude":13.4,"speed":1.25,"timestamp":"2026-12-20T08:00:00.250Z","timestampUnix":1797753600.25},{"altitude":34,"horizontalAccuracy":12.5,"isOutlier":true,"latitude":52.5,"longitude":13.4,"speed":1.25,"timestamp":"2026-12-20T08:01:00.250Z","timestampUnix":1797753660.25}],"schema":"whereday.points","schema_version":1,"timezone":"Europe/Berlin","totalPoints":2}""",
            artifacts.first().bytes.toString(Charsets.UTF_8))
    }

    @Test fun daysFilterAndVisitsBeforePoints() {
        val point=TrackPoint(coordinate=Coordinate(52.5,13.4),time=Instant.parse("2026-12-20T10:00:00Z"),accuracy=5.0)
        val artifacts=MyselfArtifactBuilder.artifacts(listOf(visit),listOf(point),listOf(cafe),berlin,days=setOf("2026-12-20"))
        assertEquals(listOf(MyselfArtifactKind.visits,MyselfArtifactKind.points),artifacts.map {it.kind})
        assertTrue(MyselfArtifactBuilder.artifacts(listOf(visit),listOf(point),listOf(cafe),berlin,days=setOf("2026-12-19")).isEmpty())
    }

    @Test fun numbersAndStringsFollowTheByteRules() {
        assertEquals("150",CanonicalJson.number(150.0))
        assertEquals("-0.5",CanonicalJson.number(-0.5))
        assertEquals("0.0001",CanonicalJson.number(0.0001))
        assertEquals("0.30000000000000004",CanonicalJson.number(0.1+0.2))
        assertEquals("""{"a":"x/y \"q\"\n","b":[true,1]}""",CanonicalJson.encode(mapOf("b" to listOf(true,1),"a" to "x/y \"q\"\n","c" to null)).toString(Charsets.UTF_8))
    }

    @Test fun dayIntervalCoversTheLocalDay() {
        val (start,end)=MyselfArtifactBuilder.interval("2026-12-20",berlin)!!
        assertEquals(Instant.parse("2026-12-19T23:00:00Z"),start)
        assertEquals(Instant.parse("2026-12-20T23:00:00Z"),end)
    }
}
