package com.bontecou.whereday.export.myself

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MyselfIngestTest {
    private val artifact=MyselfArtifact(MyselfArtifactKind.points,"2026-12-20","""{"a":1}""".toByteArray(),3)

    @Test fun bodyIsOneManifestLineThenTheBytes() {
        val text=MyselfIngestRequest.body(artifact,MyselfCompleteness.complete).toString(Charsets.UTF_8)
        val (line,rest)=text.split("\n",limit=2)
        assertEquals("""{"a":1}""",rest)
        assertEquals(
            """{"artifact_kind":"whereday_points_daily","artifact_schema":"whereday.points","artifact_schema_version":1,"byte_count":7,"completeness":{"type":"complete"},"media_type":"application/json","owner_date":"2026-12-20","physical_format":"json","platform":"android","record_count":3,"schema":"myselfmd.app_data_ingest","schema_version":1,"sha256":"${artifact.sha256}"}""",
            line)
    }

    @Test fun todayIsAFinalizedPartialAndZeroRecordCountIsLeftOut() {
        val empty=MyselfArtifact(MyselfArtifactKind.visits,"2026-12-22","{}".toByteArray(),0)
        val manifest=MyselfIngestRequest.manifest(empty,MyselfCompleteness.partialToday)
        assertEquals(null,manifest["record_count"])
        assertEquals(mapOf("type" to "partial","finalized" to true,"covered_owner_dates" to listOf("2026-12-22")),manifest["completeness"])
    }

    @Test fun receiptsAndErrors() {
        assertEquals(MyselfUploadOutcome.Accepted,MyselfIngestResponse.outcome(200,null,"""{"schema":"healthmd.agent_ingest_response","outcome":"accepted"}"""))
        assertEquals(MyselfUploadOutcome.Rejected("truncated"),MyselfIngestResponse.outcome(200,null,"""{"schema":"healthmd.agent_ingest_response","outcome":"rejected","rejection":{"code":"truncated"}}"""))
        val t=MyselfIngestResponse::transportError
        assertEquals(MyselfUploadError.SignedOut,t(401,null,"""{"error":"unauthorized"}"""))
        assertEquals(MyselfUploadError.Disconnected,t(401,null,"""{"error":"unauthorized","reason":"disconnected"}"""))
        assertEquals(MyselfUploadError.WrongApp,t(401,null,"""{"error":"unauthorized","reason":"wrong_app"}"""))
        assertEquals(MyselfUploadError.StorageFull("https://myself.md/cloud/apps"),t(403,null,"""{"error":"quota_exceeded","fix_url":"https://myself.md/cloud/apps"}"""))
        assertEquals(MyselfUploadError.PlanInactive(null),t(403,null,"""{"error":"quota_exceeded","reason":"plan_inactive","fix_url":"http://evil.example"}"""))
        assertEquals(MyselfUploadError.ConsentRequired("https://myself.md/cloud/family"),t(403,null,"""{"error":"consent_required","reason":"guardian_consent_required","fix_url":"https://myself.md/cloud/family"}"""))
        assertEquals(MyselfUploadError.AppPlanInactive,t(403,null,"""{"error":"quota_exceeded","reason":"app_plan_inactive"}"""))
        assertTrue(MyselfUploadError.ConsentRequired(null).needsPerson)
        assertEquals(MyselfUploadError.HistoryLimit("https://myself.md/cloud/apps"),t(403,null,"""{"error":"history_limit","reason":"history_limit","fix_url":"https://myself.md/cloud/apps"}"""))
        assertTrue(MyselfUploadError.HistoryLimit(null).needsPerson)
        assertEquals(MyselfUploadError.Transport(30),t(429,"30","not json"))
        assertEquals(MyselfUploadError.Transport(null),t(503,null,""))
        assertEquals(MyselfUploadError.TooLarge,t(413,null,""))
        assertEquals(MyselfUploadError.Unexpected(418),t(418,null,""))
        assertTrue(MyselfUploadError.SignedOut.needsPerson)
        assertFalse(MyselfUploadError.Transport(null).needsPerson)
    }
}
