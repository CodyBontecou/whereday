package com.bontecou.whereday.export.myself

import com.google.gson.JsonObject
import com.google.gson.JsonParser

/** Past days are complete; today is a finalized partial that its complete upload replaces. */
enum class MyselfCompleteness {complete,partialToday}

/** Why a request was sent (`Myselfmd-Upload`), for the server's cost accounting. */
enum class MyselfUploadPurpose {scheduled,manual,backfill}

/** `POST /v1/ingest` framing: one `\n`-terminated `myselfmd.app_data_ingest` v1 manifest line, then the artifact bytes. */
object MyselfIngestRequest {
    const val contentType="application/x-healthmd-agent-data-ingest"
    const val maximumArtifactBytes=64*1024*1024

    /** Exactly the v1 fields; an extra or zero `record_count` would be rejected as `manifest_incomplete`. */
    fun manifest(artifact:MyselfArtifact,completeness:MyselfCompleteness):Map<String,Any?> = mapOf(
        "schema" to "myselfmd.app_data_ingest","schema_version" to 1,
        "artifact_kind" to artifact.kind.raw,"platform" to "android",
        "artifact_schema" to artifact.kind.artifactSchema,"artifact_schema_version" to MyselfArtifactBuilder.schemaVersion,
        "owner_date" to artifact.ownerDate,"physical_format" to "json","media_type" to "application/json",
        "byte_count" to artifact.bytes.size,"sha256" to artifact.sha256,
        "record_count" to artifact.recordCount.takeIf {it>=1},
        "completeness" to when(completeness) {
            MyselfCompleteness.complete->mapOf("type" to "complete")
            MyselfCompleteness.partialToday->mapOf("type" to "partial","finalized" to true,"covered_owner_dates" to listOf(artifact.ownerDate))
        },
    )

    fun body(artifact:MyselfArtifact,completeness:MyselfCompleteness):ByteArray {
        if(artifact.bytes.isEmpty() || artifact.bytes.size>maximumArtifactBytes) throw MyselfUploadException(MyselfUploadError.TooLarge)
        return CanonicalJson.encode(manifest(artifact,completeness))+byteArrayOf(0x0A)+artifact.bytes
    }
}

/** What a single upload came to. */
sealed interface MyselfUploadOutcome {
    data object Accepted:MyselfUploadOutcome
    /** Rejected receipt (`truncated`, `transient`, `checksum_invalid`, `manifest_incomplete`). */
    data class Rejected(val code:String):MyselfUploadOutcome
}

/** Failures that stop a run. Each maps to a RECENT RUNS line and a fix (docs/cloud/myself-destination.md). */
sealed interface MyselfUploadError {
    data object SignedOut:MyselfUploadError
    data object Disconnected:MyselfUploadError
    data object WrongApp:MyselfUploadError
    data class StorageFull(val fixUrl:String?):MyselfUploadError
    /** The person's myself.md plan ended (`quota_exceeded` / `plan_inactive`). */
    data class PlanInactive(val fixUrl:String?):MyselfUploadError
    /** Whereday's own paid plan ended on the server's records (`app_plan_inactive`): refresh the purchase proof. */
    data object AppPlanInactive:MyselfUploadError
    /** A child whose guardian hasn't approved myself.md yet (`consent_required`); `fix_url` is the family page. */
    data class ConsentRequired(val fixUrl:String?):MyselfUploadError
    /** A day older than the myself.md plan keeps (`history_limit`); `fix_url` is the apps page. */
    data class HistoryLimit(val fixUrl:String?):MyselfUploadError
    /** Network trouble, 408, 429 or a server error: retried with backoff, then left for the next run. */
    data class Transport(val retryAfterSeconds:Long?):MyselfUploadError
    data object TooLarge:MyselfUploadError
    data class Unexpected(val status:Int):MyselfUploadError

    /** 401/403 are never retried automatically; the person has to act. */
    val needsPerson:Boolean get()=this is SignedOut || this is Disconnected || this is WrongApp || this is StorageFull || this is PlanInactive || this is AppPlanInactive || this is ConsentRequired || this is HistoryLimit
}

class MyselfUploadException(val error:MyselfUploadError):Exception(error.toString())

object MyselfIngestResponse {
    /** Reads a `/v1/ingest` response. Receipts are HTTP 200 `healthmd.agent_ingest_response` v1 bodies. */
    fun outcome(status:Int,retryAfter:String?,body:String):MyselfUploadOutcome {
        if(status!=200) throw MyselfUploadException(transportError(status,retryAfter,body))
        val json=parse(body)?.takeIf {it.string("schema")=="healthmd.agent_ingest_response"}
            ?: throw MyselfUploadException(MyselfUploadError.Unexpected(status))
        return when(json.string("outcome")) {
            "accepted"->MyselfUploadOutcome.Accepted
            "rejected"->MyselfUploadOutcome.Rejected(json.getAsJsonObject("rejection")?.string("code") ?: "unknown")
            else->throw MyselfUploadException(MyselfUploadError.Unexpected(status))
        }
    }

    /** Maps 401/403/429/5xx bodies (`myselfmd.transport_error`) to run failures. Apps key off `error`; `reason` refines it. */
    fun transportError(status:Int,retryAfter:String?,body:String):MyselfUploadError {
        val json=parse(body)
        val error=json?.string("error")
        val reason=json?.string("reason")
        val fixUrl=json?.string("fix_url")?.takeIf {it.startsWith("https://")}
        return when {
            status==401 || error=="unauthorized"->when(reason) {
                "disconnected"->MyselfUploadError.Disconnected
                "wrong_app"->MyselfUploadError.WrongApp
                else->MyselfUploadError.SignedOut
            }
            error=="consent_required"->MyselfUploadError.ConsentRequired(fixUrl)
            error=="history_limit"->MyselfUploadError.HistoryLimit(fixUrl)
            status==403 || error=="quota_exceeded"->when(reason) {
                "plan_inactive"->MyselfUploadError.PlanInactive(fixUrl)
                "app_plan_inactive"->MyselfUploadError.AppPlanInactive
                else->MyselfUploadError.StorageFull(fixUrl)
            }
            status==413->MyselfUploadError.TooLarge
            status==429 || status==408 || status>=500->MyselfUploadError.Transport(retryAfter?.trim()?.toLongOrNull())
            else->MyselfUploadError.Unexpected(status)
        }
    }

    private fun parse(body:String):JsonObject? = runCatching {JsonParser.parseString(body).asJsonObject}.getOrNull()
    private fun JsonObject.string(key:String):String? = get(key)?.takeIf {it.isJsonPrimitive}?.asString
}
