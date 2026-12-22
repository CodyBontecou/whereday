package com.bontecou.whereday.platform.myself

import com.bontecou.whereday.export.myself.MyselfArtifact
import com.bontecou.whereday.export.myself.MyselfCompleteness
import com.bontecou.whereday.export.myself.MyselfIngestRequest
import com.bontecou.whereday.export.myself.MyselfIngestResponse
import com.bontecou.whereday.export.myself.MyselfUploadError
import com.bontecou.whereday.export.myself.MyselfUploadException
import com.bontecou.whereday.export.myself.MyselfUploadOutcome
import com.bontecou.whereday.export.myself.MyselfUploadPurpose
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit

/** Connection status from `GET /v1/connection` (health-free). */
data class MyselfConnectionStatus(
    val deviceName:String?=null,val profileName:String?=null,val lastUploadAt:Instant?=null,
    val accountName:String?=null,val accountEmail:String?=null,
    val planTier:String?=null,val planActive:Boolean?=null,
    val usedBytes:Long?=null,val quotaBytes:Long?=null,
    val backfillEarliestDate:String?=null,val openUrl:String?=null,
) {
    companion object {
        fun parse(json:JsonObject):MyselfConnectionStatus {
            fun JsonObject.obj(k:String)=get(k)?.takeIf {it.isJsonObject}?.asJsonObject
            fun JsonObject?.str(k:String)=this?.get(k)?.takeIf {it.isJsonPrimitive}?.asString
            fun JsonObject?.long(k:String)=this?.get(k)?.takeIf {it.isJsonPrimitive}?.asLong
            val connection=json.obj("connection");val account=json.obj("account");val plan=json.obj("plan");val storage=json.obj("storage")
            return MyselfConnectionStatus(
                deviceName=connection.str("device_name"),profileName=connection.str("profile_name"),
                lastUploadAt=connection.str("last_upload_at")?.let {runCatching {Instant.parse(it)}.getOrNull()},
                accountName=account.str("display_name"),accountEmail=account.str("email"),
                planTier=plan.str("tier"),planActive=plan?.get("active")?.takeIf {it.isJsonPrimitive}?.asBoolean,
                usedBytes=storage.long("used_bytes"),quotaBytes=storage.long("quota_bytes"),
                backfillEarliestDate=json.obj("backfill").str("earliest_date"),
                openUrl=json.str("open_url")?.takeIf {it.startsWith("https://")},
            )
        }
    }
}

/** The plan proof in `POST /v1/connections`. */
sealed interface MyselfPurchaseProof {
    fun json():JsonObject
    data class GooglePlay(val productId:String,val token:String):MyselfPurchaseProof {
        override fun json()=JsonObject().apply {addProperty("store","google_play");addProperty("product_id",productId);addProperty("purchase_token",token)}
        override fun toString()="GooglePlay(productId=$productId, token=<redacted>)"
    }
    /** Staging only (myself.md docs/cloud/staging.md); production refuses it. `expires_at` is epoch milliseconds; staging
     *  ignores it for lifetime products and refuses a subscription that has already ended. */
    data class StagingTest(val productId:String=LIFETIME,val reference:String=ANDROID,val expiresAt:Long?=null):MyselfPurchaseProof {
        override fun json()=JsonObject().apply {
            addProperty("store","test");addProperty("product_id",productId);addProperty("reference",reference)
            if(expiresAt!=null) addProperty("expires_at",expiresAt) else add("expires_at",com.google.gson.JsonNull.INSTANCE)
        }
        companion object {
            const val LIFETIME="com.bontecou.isome.lifetime.individual"
            const val WEEKLY="com.bontecou.isome.individual.weekly"
            const val ANDROID="whereday-android-debug"
            const val IOS="whereday-ios-debug"
            /** What this build proves on staging: the lifetime test purchase, or an already-ended weekly one while a test
             *  has ended the plan (MyselfServer.stagingPlanEnded). */
            fun current(now:Long=System.currentTimeMillis())=
                if(MyselfServer.stagingPlanEnded) StagingTest(WEEKLY,ANDROID,now-60_000) else StagingTest()
        }
    }
}

/** What `POST /v1/connections` needs besides the access token (docs/cloud/myself-destination.md). */
data class MyselfConnectRequest(val deviceId:String,val deviceName:String,val profileSchedule:String,val purchase:MyselfPurchaseProof) {
    fun json():JsonObject=JsonObject().apply {
        addProperty("app","whereday")
        add("device",JsonObject().apply {addProperty("id",deviceId);addProperty("name",deviceName);addProperty("platform","android")})
        add("profile",JsonObject().apply {addProperty("id",profileId);addProperty("name",profileName);addProperty("schedule",profileSchedule)})
        add("purchase",purchase.json())
    }
    companion object {const val profileId="myselfmd-daily";const val profileName="Whereday daily"}
}

sealed class MyselfConnectError(message:String):Exception(message) {
    data object SignInExpired:MyselfConnectError("sign-in expired")
    data object PurchaseRequired:MyselfConnectError("purchase required")
    /** A child whose guardian hasn't approved myself.md (403 `consent_required`). */
    data object ConsentRequired:MyselfConnectError("consent required")
    data class Rejected(val status:Int):MyselfConnectError("rejected: $status")
    data object MalformedResponse:MyselfConnectError("malformed response")
    data object Network:MyselfConnectError("network")
}

/** Calls the myself.md app API (myself.md `docs/cloud/app-api.md`). Holds no state; the credential is passed in. */
class MyselfClient(
    private val base:()->String={MyselfServer.base},
    private val http:OkHttpClient=defaultHttp,
) {
    suspend fun discover():MyselfOAuth.Endpoints=io {
        val json=try {
            http.newCall(Request.Builder().url("${MyselfOAuth.issuer}/.well-known/openid-configuration").build()).execute().use {
                if(it.code!=200) null else JsonParser.parseString(it.body?.string().orEmpty()).asJsonObject
            }
        } catch(_:Exception) {null} ?: throw MyselfOAuth.Failure.Discovery
        val auth=json.get("authorization_endpoint")?.asString;val token=json.get("token_endpoint")?.asString
        if(auth?.startsWith("https://")!=true || token?.startsWith("https://")!=true) throw MyselfOAuth.Failure.Discovery
        MyselfOAuth.Endpoints(auth,token)
    }

    suspend fun exchange(code:String,pkce:MyselfOAuth.Pkce,endpoints:MyselfOAuth.Endpoints):String=io {
        val request=Request.Builder().url(endpoints.token)
            .post(MyselfOAuth.tokenForm(code,pkce).toRequestBody("application/x-www-form-urlencoded".toMediaType())).build()
        val (status,body)=try {http.newCall(request).execute().use {it.code to it.body?.string().orEmpty()}} catch(_:IOException) {0 to ""}
        val token=if(status==200) runCatching {JsonParser.parseString(body).asJsonObject.get("access_token")?.asString}.getOrNull() else null
        token?.takeIf {it.isNotEmpty()} ?: throw MyselfOAuth.Failure.TokenExchange(status)
    }

    /** Creates this device's connection. Returns the `mup_` upload credential and the status, if the server sent one. */
    suspend fun connect(accessToken:String,body:MyselfConnectRequest):Pair<String,MyselfConnectionStatus?> = io {
        val request=Request.Builder().url("${base()}/v1/connections").header("Authorization","Bearer $accessToken")
            .post(com.google.gson.GsonBuilder().serializeNulls().create().toJson(body.json()).toRequestBody(json)).build()
        val (status,text)=try {http.newCall(request).execute().use {it.code to it.body?.string().orEmpty()}} catch(_:IOException) {throw MyselfConnectError.Network}
        when(status) {
            200,201->{
                val obj=runCatching {JsonParser.parseString(text).asJsonObject}.getOrNull() ?: throw MyselfConnectError.MalformedResponse
                val credential=obj.get("upload_credential")?.takeIf {it.isJsonPrimitive}?.asString
                if(credential==null || !MyselfCredentials.isWellFormed(credential)) throw MyselfConnectError.MalformedResponse
                credential to obj.get("status")?.takeIf {it.isJsonObject}?.asJsonObject?.let(MyselfConnectionStatus::parse)
            }
            401->throw MyselfConnectError.SignInExpired
            402->throw MyselfConnectError.PurchaseRequired
            403->if(runCatching {JsonParser.parseString(text).asJsonObject.get("error")?.asString}.getOrNull()=="consent_required")
                throw MyselfConnectError.ConsentRequired else throw MyselfConnectError.Rejected(403)
            else->throw MyselfConnectError.Rejected(status)
        }
    }

    suspend fun status(credential:String):MyselfConnectionStatus=io {
        call(authorized("v1/connection",credential).get().build()) {status,retry,text->
            if(status!=200) throw MyselfUploadException(MyselfIngestResponse.transportError(status,retry,text))
            MyselfConnectionStatus.parse(JsonParser.parseString(text).asJsonObject)
        }
    }

    /** Sends the purchase proof again (`PUT /v1/connection/purchase`) after a renewal or restore. Throws on any non-2xx. */
    suspend fun refreshPurchase(credential:String,purchase:MyselfPurchaseProof)=io {
        // {"purchase": …}, the same object as in connect (app-api.md §5). Keep "expires_at": null: the test store requires the key.
        val body=com.google.gson.GsonBuilder().serializeNulls().create().toJson(JsonObject().apply {add("purchase",purchase.json())}).toRequestBody(json)
        call(authorized("v1/connection/purchase",credential).put(body).build()) {status,retry,text->
            if(status !in 200..299) throw MyselfUploadException(MyselfIngestResponse.transportError(status,retry,text))
        }
    }

    /** Revokes this device's credential. Data already on myself.md stays. A 401 means it's already gone. */
    suspend fun disconnect(credential:String)=io {
        call(authorized("v1/connection",credential).delete().build()) {status,retry,text->
            if(status !in setOf(200,204,401)) throw MyselfUploadException(MyselfIngestResponse.transportError(status,retry,text))
        }
    }

    /** Which artifacts the connection already stores, in order. At most 400 per call. */
    suspend fun known(credential:String,artifacts:List<MyselfArtifact>):List<Boolean> {
        if(artifacts.isEmpty()) return emptyList()
        require(artifacts.size<=400)
        val items=JsonArray().apply {artifacts.forEach {a->add(JsonObject().apply {
            addProperty("artifact_kind",a.kind.raw);addProperty("owner_date",a.ownerDate);addProperty("sha256",a.sha256)})}}
        val body=com.google.gson.Gson().toJson(JsonObject().apply {add("items",items)}).toRequestBody(json)
        return io {
            call(authorized("v1/ingest/known",credential).post(body).build()) {status,retry,text->
                if(status!=200) throw MyselfUploadException(MyselfIngestResponse.transportError(status,retry,text))
                val known=runCatching {JsonParser.parseString(text).asJsonObject.getAsJsonArray("known").map {it.asBoolean}}.getOrNull()
                if(known?.size!=artifacts.size) throw MyselfUploadException(MyselfUploadError.Unexpected(200))
                known
            }
        }
    }

    suspend fun upload(credential:String,artifact:MyselfArtifact,completeness:MyselfCompleteness,purpose:MyselfUploadPurpose):MyselfUploadOutcome {
        val body=MyselfIngestRequest.body(artifact,completeness).toRequestBody(MyselfIngestRequest.contentType.toMediaType())
        val request=authorized("v1/ingest",credential).header("Myselfmd-Upload",purpose.name).post(body).build()
        return io {call(request) {status,retry,text->MyselfIngestResponse.outcome(status,retry,text)}}
    }

    private fun authorized(path:String,credential:String)=Request.Builder().url("${base()}/$path").header("Authorization","Bearer $credential")

    private fun <T> call(request:Request,read:(Int,String?,String)->T):T {
        val response:Response=try {http.newCall(request).execute()} catch(_:IOException) {
            throw MyselfUploadException(MyselfUploadError.Transport(null))
        }
        return response.use {
            val text=try {it.body?.string().orEmpty()} catch(_:IOException) {throw MyselfUploadException(MyselfUploadError.Transport(null))}
            read(it.code,it.header("Retry-After"),text)
        }
    }

    private suspend fun <T> io(block:()->T):T=withContext(Dispatchers.IO) {block()}

    companion object {
        private val json="application/json".toMediaType()
        val defaultHttp:OkHttpClient by lazy {
            OkHttpClient.Builder().connectTimeout(20,TimeUnit.SECONDS).readTimeout(60,TimeUnit.SECONDS).writeTimeout(120,TimeUnit.SECONDS).build()
        }
    }
}
