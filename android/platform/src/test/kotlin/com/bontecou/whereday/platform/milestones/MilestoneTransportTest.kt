package com.bontecou.whereday.platform.milestones

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class MilestoneTransportTest {
    private lateinit var server:MockWebServer
    @Before fun start() {server=MockWebServer().apply {start()}}
    @After fun stop() {server.shutdown()}

    @Test fun releaseTransportPostsThePlainBodyAndReturnsTheStatus() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(204).addHeader("Set-Cookie","a=b"))
        server.enqueue(MockResponse().setResponseCode(400))
        server.enqueue(MockResponse().setResponseCode(302).addHeader("Location","/elsewhere"))
        val transport=HttpMilestoneTransport(url=server.url("/_i/v1/app-events").toString())
        assertFalse(transport.logsOnly)
        assertEquals(204,transport.post("""{"consent":"default"}"""))
        val request=server.takeRequest()
        assertEquals("POST",request.method)
        assertEquals("/_i/v1/app-events",request.path)
        assertEquals("""{"consent":"default"}""",request.body.readUtf8())
        assertTrue(request.getHeader("Content-Type")!!.startsWith("application/json"))
        assertEquals(400,transport.post("{}"))
        assertNull("no cookie is sent back",server.takeRequest().getHeader("Cookie"))
        // Redirects are not followed.
        assertEquals(302,transport.post("{}"))
        assertEquals(3,server.requestCount)
    }

    @Test fun networkFailuresAreReportedNotThrown() = runBlocking {
        val url=server.url("/x").toString();server.shutdown()
        assertEquals(MilestoneTransport.NETWORK_FAILURE,HttpMilestoneTransport(url=url).post("{}"))
        assertNull(HttpRegionSource(url=url).fetch())
    }

    @Test fun regionSourceReadsOnlyAValidRule() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"rule":"opt-out"}"""))
        server.enqueue(MockResponse().setResponseCode(500).setBody("""{"rule":"opt-out"}"""))
        server.enqueue(MockResponse().setBody("not json"))
        val region=HttpRegionSource(url=server.url("/_i/region").toString())
        assertEquals(RegionRule.optOut,region.fetch())
        assertNull(region.fetch());assertNull(region.fetch())
        assertEquals("GET",server.takeRequest().method)
    }

    @Test fun loggingTransportNeverTouchesTheNetwork() = runBlocking {
        val lines=mutableListOf<String>()
        val transport=LoggingMilestoneTransport {lines+=it}
        assertTrue(transport.logsOnly)
        assertEquals(204,transport.post("""{"events":[]}"""))
        assertEquals(listOf("""Not sent (debug build): {"events":[]}"""),lines)
        assertEquals("AppMilestones",LoggingMilestoneTransport.LOG_TAG)
        assertEquals(0,server.requestCount)
    }

    @Test fun endpointsAreTheContractUrls() {
        assertEquals("https://whereday.com/_i/v1/app-events",MilestoneEndpoints.APP_EVENTS)
        assertEquals("https://whereday.com/_i/region",MilestoneEndpoints.REGION)
    }
}
