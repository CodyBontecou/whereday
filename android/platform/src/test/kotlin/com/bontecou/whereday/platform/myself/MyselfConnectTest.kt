package com.bontecou.whereday.platform.myself

import android.content.Context
import com.bontecou.whereday.billing.StorePurchase
import com.bontecou.whereday.billing.StorePurchaseState
import com.bontecou.whereday.export.myself.MyselfArtifact
import com.bontecou.whereday.export.myself.MyselfArtifactKind
import com.bontecou.whereday.export.myself.MyselfCompleteness
import com.bontecou.whereday.export.myself.MyselfUploadError
import com.bontecou.whereday.export.myself.MyselfUploadException
import com.bontecou.whereday.export.myself.MyselfUploadOutcome
import com.bontecou.whereday.export.myself.MyselfUploadPurpose
import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.net.URI
import java.net.URLDecoder

/** Synthetic accounts and credentials only; the server is a local MockWebServer. */
@RunWith(RobolectricTestRunner::class)
class MyselfConnectTest {
    private lateinit var server:MockWebServer
    private val credential="mup_"+"A".repeat(43)

    @Before fun start() {server=MockWebServer().apply {start()}}
    @After fun stop() {server.shutdown()}

    private fun base()=server.url("/").toString().trimEnd('/')
    private fun client()=MyselfClient(base={base()})
    private fun query(url:String)=URI(url).rawQuery.split('&').associate {it.split('=',limit=2).let {(k,v)->k to URLDecoder.decode(v,Charsets.UTF_8)}}

    @Test fun authorizationUrlCarriesPkceAndProviderHint() {
        val pkce=MyselfOAuth.Pkce("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk")
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",pkce.challenge)
        val url=MyselfOAuth.authorizationUrl(MyselfOAuth.Endpoints("https://id.example/auth?ui=1","https://id.example/token"),pkce,"s1",MyselfOAuth.Provider.google)
        assertTrue(url.startsWith("https://id.example/auth?ui=1&"))
        val q=query(url)
        assertEquals("whereday-phone",q["client_id"]);assertEquals("whereday://myself-md/oauth",q["redirect_uri"])
        assertEquals("myselfmd.connect",q["scope"]);assertEquals("https://myself.md/v1",q["resource"])
        assertEquals("S256",q["code_challenge_method"]);assertEquals(pkce.challenge,q["code_challenge"]);assertEquals("google",q["kc_idp_hint"])
        assertEquals(43,MyselfOAuth.Pkce.make().verifier.length)
    }

    @Test fun callbackChecksStateAndErrors() {
        assertEquals("c 1",MyselfOAuth.code("whereday://myself-md/oauth?code=c%201&state=s1","s1"))
        assertTrue(MyselfOAuth.isCallback("whereday://myself-md/oauth?code=x"))
        assertFalse(MyselfOAuth.isCallback("whereday://visit?id=1"))
        for((url,expected) in listOf(
            "whereday://myself-md/oauth?code=c&state=other" to MyselfOAuth.Failure.StateMismatch,
            "whereday://myself-md/oauth?error=access_denied&state=s1" to MyselfOAuth.Failure.Canceled,
            "whereday://myself-md/oauth?error=server_error&state=s1" to MyselfOAuth.Failure.Denied("server_error"),
            "whereday://myself-md/oauth?state=s1" to MyselfOAuth.Failure.Denied("missing_code"),
        )) try {MyselfOAuth.code(url,"s1");fail(url)} catch(e:MyselfOAuth.Failure) {assertEquals(expected,e)}
    }

    @Test fun debugServerOverrideOnlyAcceptsSafeUrls() {
        try {
            MyselfServer.setDebugOverride("http://evil.example");assertEquals(MyselfServer.production,MyselfServer.base)
            MyselfServer.setDebugOverride("http://10.0.2.2:8787/");assertEquals("http://10.0.2.2:8787",MyselfServer.base)
            assertEquals("http://10.0.2.2:8787/auth/realms/myselfmd",MyselfOAuth.issuer)
        } finally {MyselfServer.setDebugOverride(null)}
        assertEquals("https://myself.md",MyselfServer.base)
    }

    @Test fun clientSpeaksTheAppApi() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(201).setBody("""{"upload_credential":"$credential","status":{"connection":{"id":"c1","device_name":"Pixel 7","last_upload_at":"2026-12-20T08:00:00Z"},"plan":{"tier":"pro","active":true},"backfill":{"earliest_date":"2026-01-01"},"open_url":"https://myself.md/cloud/apps"}}"""))
        val (got,status)=client().connect("at",MyselfConnectRequest("dev-1","Pixel 7","Every day at 07:00 · only what's new",MyselfPurchaseProof.GooglePlay("whereday_individual","tok")))
        assertEquals(credential,got);assertEquals("Pixel 7",status?.deviceName);assertEquals("2026-01-01",status?.backfillEarliestDate)
        assertEquals(true,status?.planActive);assertEquals("https://myself.md/cloud/apps",status?.openUrl)
        val connect=server.takeRequest()
        assertEquals("/v1/connections",connect.path);assertEquals("Bearer at",connect.getHeader("Authorization"))
        val body=JsonParser.parseString(connect.body.readUtf8()).asJsonObject
        assertEquals("whereday",body["app"].asString);assertEquals("android",body.getAsJsonObject("device")["platform"].asString)
        assertEquals("myselfmd-daily",body.getAsJsonObject("profile")["id"].asString);assertEquals("Whereday daily",body.getAsJsonObject("profile")["name"].asString)
        assertEquals("google_play",body.getAsJsonObject("purchase")["store"].asString);assertEquals("tok",body.getAsJsonObject("purchase")["purchase_token"].asString)

        server.enqueue(MockResponse().setBody("""{"known":[true,false]}"""))
        val a=MyselfArtifact(MyselfArtifactKind.visits,"2026-12-20","{}".toByteArray(),1)
        assertEquals(listOf(true,false),client().known(credential,listOf(a,a)))
        assertEquals("Bearer $credential",server.takeRequest().getHeader("Authorization"))

        server.enqueue(MockResponse().setBody("""{"schema":"healthmd.agent_ingest_response","outcome":"accepted"}"""))
        assertEquals(MyselfUploadOutcome.Accepted,client().upload(credential,a,MyselfCompleteness.complete,MyselfUploadPurpose.backfill))
        val upload=server.takeRequest()
        assertEquals("/v1/ingest",upload.path);assertEquals("backfill",upload.getHeader("Myselfmd-Upload"))
        assertEquals("application/x-healthmd-agent-data-ingest",upload.getHeader("Content-Type"))

        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"error":"quota_exceeded","fix_url":"https://myself.md/cloud/apps"}"""))
        try {client().status(credential);fail()} catch(e:MyselfUploadException) {assertEquals(MyselfUploadError.StorageFull("https://myself.md/cloud/apps"),e.error)}

        server.enqueue(MockResponse().setResponseCode(401))
        client().disconnect(credential) // already gone counts as disconnected
        assertEquals("DELETE",server.takeRequest().let {server.takeRequest()}.method)
    }

    @Test fun stagingSendsATestPurchase() {
        val json=com.google.gson.GsonBuilder().serializeNulls().create().toJson(MyselfConnectRequest("d","Pixel 7","daily",MyselfPurchaseProof.StagingTest()).json())
        assertTrue(json,json.contains(""""purchase":{"store":"test","product_id":"com.bontecou.isome.lifetime.individual","reference":"whereday-android-debug","expires_at":null}"""))
    }

    @Test fun purchaseRefreshWrapsTheProofAndKeepsNulls() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))
        client().refreshPurchase("mup_synthetic",MyselfPurchaseProof.StagingTest())
        val request=server.takeRequest()
        assertEquals("PUT",request.method)
        assertTrue(request.path!!.endsWith("/v1/connection/purchase"))
        assertEquals("Bearer mup_synthetic",request.getHeader("Authorization"))
        assertEquals("""{"purchase":{"store":"test","product_id":"com.bontecou.isome.lifetime.individual","reference":"whereday-android-debug","expires_at":null}}""",request.body.readUtf8())
    }

    @Test fun anEndedStagingPlanSendsAWeeklyPurchaseThatHasAlreadyEnded() {
        val ended=MyselfPurchaseProof.StagingTest(MyselfPurchaseProof.StagingTest.WEEKLY,MyselfPurchaseProof.StagingTest.IOS,1_766_000_000_000).json().toString()
        assertEquals("""{"store":"test","product_id":"com.bontecou.isome.individual.weekly","reference":"whereday-ios-debug","expires_at":1766000000000}""",ended)
    }

    @Test fun connectFailuresAreNamed() = runBlocking {
        val request=MyselfConnectRequest("d","Pixel 7","daily",MyselfPurchaseProof.GooglePlay("p","t"))
        for((code,body,expected) in listOf(
            Triple(402,"",MyselfConnectError.PurchaseRequired),Triple(401,"",MyselfConnectError.SignInExpired),
            Triple(201,"""{"upload_credential":"nope"}""",MyselfConnectError.MalformedResponse),Triple(500,"",MyselfConnectError.Rejected(500)),
            Triple(403,"""{"error":"consent_required","reason":"guardian_consent_required"}""",MyselfConnectError.ConsentRequired),
            Triple(403,"",MyselfConnectError.Rejected(403)),
        )) {
            server.enqueue(MockResponse().setResponseCode(code).setBody(body))
            try {client().connect("at",request);fail()} catch(e:MyselfConnectError) {assertEquals(expected,e)}
        }
    }

    private class MemoryCredentials:MyselfCredentialStore {
        var value:String?=null
        override fun read()=value
        override fun write(credential:String)=MyselfCredentials.isWellFormed(credential).also {if(it) value=credential}
        override fun delete() {value=null}
    }

    private fun signIn(store:MyselfCredentialStore,purchase:StorePurchase?,clock:()->Long={0L}):MyselfSignIn {
        val prefs=RuntimeEnvironment.getApplication().getSharedPreferences("myself-sign-in-test",Context.MODE_PRIVATE).also {it.edit().clear().commit()}
        val local=MyselfClient(base={base()})
        return MyselfSignIn(prefs,local,store,{"dev-1"},{"Pixel 7"},{"Every day"},{purchase},clock)
    }

    private fun enqueueDiscovery() {
        val token=server.url("/token").toString().replace("http://","https://")
        server.enqueue(MockResponse().setBody("""{"authorization_endpoint":"https://id.example/auth","token_endpoint":"$token"}"""))
    }

    @Test fun signInRejectsAForeignOrStaleRedirect() = runBlocking {
        val store=MemoryCredentials()
        val flow=signIn(store,StorePurchase("t","whereday_individual",StorePurchaseState.purchased))
        assertEquals(MyselfSignInResult.Stale,flow.complete("whereday://myself-md/oauth?code=c&state=s"))
        try {MyselfServer.setDebugOverride(base())
            enqueueDiscovery()
            val url=flow.begin(MyselfOAuth.Provider.apple,sendHistory=true)
            assertTrue(flow.hasPending)
            assertEquals(MyselfSignInResult.Stale,flow.complete("whereday://myself-md/oauth?code=c&state=wrong"))
            assertFalse("a used sign-in can't be replayed",flow.hasPending)
            assertNull("staging has no Apple sign-in",query(url)["kc_idp_hint"])
        } finally {MyselfServer.setDebugOverride(null)}
        assertNull(store.value)
    }

    @Test fun signInWithoutPurchaseStopsBeforeConnecting() = runBlocking {
        val flow=signIn(MemoryCredentials(),null)
        try {MyselfServer.setDebugOverride(base())
            enqueueDiscovery()
            val state=query(flow.begin(null,sendHistory=false))["state"]!!
            // The token endpoint is https in discovery, so the exchange can't reach the plain-http mock: a network failure.
            assertEquals(MyselfSignInResult.Network,flow.complete("whereday://myself-md/oauth?code=c&state=$state"))
        } finally {MyselfServer.setDebugOverride(null)}
    }
}
