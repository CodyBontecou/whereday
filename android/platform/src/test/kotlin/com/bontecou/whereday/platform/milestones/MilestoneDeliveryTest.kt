package com.bontecou.whereday.platform.milestones

import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test

class MilestoneDeliveryTest {
    private fun step(label:String)=MilestoneEvent.of(MilestoneName.onboardingStep,label)
    private fun many(count:Int)=(0 until count).map {MilestoneEvent("onboarding_step","s$it")}

    @Test fun eachPairIsRecordedOncePerInstallAndOnlyWhileSharing() {
        val ledger=MilestoneLedger()
        assertFalse(ledger.record(step("cover"),sharing=false))
        assertFalse(ledger.seen(step("cover")))
        assertTrue(ledger.record(step("cover"),sharing=true))
        assertFalse(ledger.record(step("cover"),sharing=true))
        assertTrue(ledger.record(step("intent"),sharing=true))
        assertEquals(listOf(step("cover"),step("intent")),ledger.queue)
        // Delivered pairs stay recorded: once per install, not once per queue.
        ledger.applyResult(ledger.nextBatch(),204)
        assertFalse(ledger.record(step("cover"),sharing=true))
        assertTrue(ledger.queue.isEmpty())
    }

    @Test fun theQueueIsCappedAndOverflowIsNotMarkedRecorded() {
        val ledger=MilestoneLedger()
        many(MilestoneLedger.MAX_QUEUE).forEach {assertTrue(ledger.record(it,true))}
        val extra=step("tonight")
        assertFalse(ledger.record(extra,true))
        assertFalse(ledger.seen(extra))
        assertEquals(50,ledger.queue.size)
        ledger.applyResult(ledger.nextBatch(),204)
        assertTrue(ledger.record(extra,true))
    }

    @Test fun batchesHoldAtMostTwentyOldestFirst() {
        val ledger=MilestoneLedger()
        val events=many(45);events.forEach {ledger.record(it,true)}
        assertEquals(events.take(20),ledger.nextBatch())
        ledger.applyResult(ledger.nextBatch(),204)
        assertEquals(events.subList(20,40),ledger.nextBatch())
        ledger.applyResult(ledger.nextBatch(),204)
        assertEquals(events.takeLast(5),ledger.nextBatch())
    }

    @Test fun deliveredAndRejectedBatchesLeaveAndEverythingElseStays() {
        listOf(500,503,429,404,301,0,MilestoneTransport.NETWORK_FAILURE).forEach {status->
            val ledger=MilestoneLedger().apply {record(step("cover"),true)}
            assertFalse("$status",ledger.applyResult(ledger.nextBatch(),status))
            assertEquals("$status",1,ledger.queue.size)
        }
        listOf(204,400).forEach {status->
            val ledger=MilestoneLedger().apply {record(step("cover"),true)}
            assertTrue("$status",ledger.applyResult(ledger.nextBatch(),status))
            assertTrue("$status",ledger.queue.isEmpty())
        }
    }

    @Test fun clearingTheQueueKeepsTheRecordedSet() {
        val ledger=MilestoneLedger().apply {record(step("cover"),true)}
        ledger.clearQueue()
        assertTrue(ledger.queue.isEmpty())
        assertTrue(ledger.seen(step("cover")))
    }

    @Test fun payloadHasExactlyTheFourContractKeys() {
        val body=MilestonePayload.json("default","3.4.1",listOf(step("stamp"),MilestoneEvent.of(MilestoneName.firstExport)))
        val root=JsonParser.parseString(body).asJsonObject
        assertEquals(setOf("consent","platform","version","events"),root.keySet())
        assertEquals("default",root["consent"].asString)
        assertEquals("android",root["platform"].asString)
        assertEquals("3.4.1",root["version"].asString)
        val events=root["events"].asJsonArray.map {it.asJsonObject}
        events.forEach {assertEquals(setOf("name","label"),it.keySet())}
        assertEquals(listOf("onboarding_step" to "stamp","first_export" to ""),events.map {it["name"].asString to it["label"].asString})
    }

    @Test fun payloadRefusesEmptyAndOversizedBatches() {
        assertThrows(IllegalArgumentException::class.java) {MilestonePayload.json("explicit","3.4",emptyList())}
        assertThrows(IllegalArgumentException::class.java) {MilestonePayload.json("explicit","3.4",many(21))}
    }
}
