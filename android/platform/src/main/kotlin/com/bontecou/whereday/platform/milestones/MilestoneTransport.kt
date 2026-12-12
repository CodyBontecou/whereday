package com.bontecou.whereday.platform.milestones

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/** Delivers one batch body. Returns the HTTP status, or [NETWORK_FAILURE]. */
interface MilestoneTransport {
    /** True when batches only go to the log (debug, mapQa and scrawl builds). */
    val logsOnly:Boolean get()=false
    suspend fun post(body:String):Int

    companion object {const val NETWORK_FAILURE=-1}
}

/** Asks the website's consent rule for this region. Null when there is no answer. */
fun interface RegionSource {suspend fun fetch():RegionRule?}

object MilestoneEndpoints {
    const val APP_EVENTS="https://whereday.com/_i/v1/app-events"
    const val REGION="https://whereday.com/_i/region"
}

private fun plainClient(client:OkHttpClient)=client.newBuilder().followRedirects(false).followSslRedirects(false)
    .callTimeout(15,TimeUnit.SECONDS).cookieJar(okhttp3.CookieJar.NO_COOKIES).build()

/** Release builds: a plain HTTPS POST. No cookies, identifiers or extra headers. */
class HttpMilestoneTransport(client:OkHttpClient=OkHttpClient(),private val url:String=MilestoneEndpoints.APP_EVENTS):MilestoneTransport {
    private val client=plainClient(client)
    override suspend fun post(body:String):Int=withContext(Dispatchers.IO) {
        runCatching {
            client.newCall(Request.Builder().url(url).post(body.toRequestBody("application/json".toMediaType())).build()).execute().use {it.code}
        }.getOrElse {MilestoneTransport.NETWORK_FAILURE}
    }
}

class HttpRegionSource(client:OkHttpClient=OkHttpClient(),private val url:String=MilestoneEndpoints.REGION):RegionSource {
    private val client=plainClient(client)
    override suspend fun fetch():RegionRule?=withContext(Dispatchers.IO) {
        runCatching {
            client.newCall(Request.Builder().url(url).get().build()).execute().use {response->
                if(response.code!=200) null else RegionRule.parse(response.body?.string().orEmpty())
            }
        }.getOrNull()
    }
}

/** Debug builds: never reaches the network. The batch is logged and treated as delivered. */
class LoggingMilestoneTransport(private val log:(String)->Unit={android.util.Log.i(LOG_TAG,it)}):MilestoneTransport {
    override val logsOnly:Boolean get()=true
    override suspend fun post(body:String):Int {
        log("Not sent (debug build): $body")
        return 204
    }

    companion object {
        /** QA reads `adb logcat -s AppMilestones`. */
        const val LOG_TAG="AppMilestones"
    }
}
