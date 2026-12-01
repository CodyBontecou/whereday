package com.bontecou.whereday.billing

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class PurchaseAcknowledgerTest {
    /** Stands in for Play's BillingClient.acknowledgePurchase: records each call and answers from [answers]. */
    private class FakeBilling(var answers:(String)->Boolean={true}) {
        val calls=mutableListOf<String>()
        suspend fun acknowledge(token:String):Boolean {calls+=token;return answers(token)}
    }
    private val products=setOf("lifetime","individual")
    private fun purchase(token:String,product:String="individual",state:StorePurchaseState?=StorePurchaseState.purchased,acknowledged:Boolean=false)=
        AcknowledgeCandidate(token,listOf(product),state,acknowledged)

    @Test fun completedSubscriptionAndLifetimePurchasesAreAcknowledged()=runBlocking {
        val play=FakeBilling()
        val acknowledger=PurchaseAcknowledger(products,play::acknowledge)
        assertEquals(2,acknowledger.acknowledge(listOf(purchase("synthetic-sub"),purchase("synthetic-life","lifetime"))))
        assertEquals(listOf("synthetic-sub","synthetic-life"),play.calls)
    }
    @Test fun restoredPurchasesThatPlayAlreadyAcknowledgedAreSkipped()=runBlocking {
        val play=FakeBilling()
        assertEquals(0,PurchaseAcknowledger(products,play::acknowledge).acknowledge(listOf(purchase("synthetic-sub",acknowledged=true))))
        assertTrue(play.calls.isEmpty())
    }
    @Test fun pendingPurchasesWaitUntilPlayReportsThemPurchased()=runBlocking {
        val play=FakeBilling()
        val acknowledger=PurchaseAcknowledger(products,play::acknowledge)
        assertEquals(0,acknowledger.acknowledge(listOf(purchase("synthetic-sub",state=StorePurchaseState.pending),purchase("synthetic-other",state=null))))
        assertTrue(play.calls.isEmpty())
        assertEquals(1,acknowledger.acknowledge(listOf(purchase("synthetic-sub"))))
        assertEquals(listOf("synthetic-sub"),play.calls)
    }
    @Test fun failedAcknowledgementsAreLoggedWithoutTokensAndRetriedOnTheNextQuery()=runBlocking {
        val logs=mutableListOf<String>()
        val play=FakeBilling { false }
        val acknowledger=PurchaseAcknowledger(products,play::acknowledge,logs::add)
        assertEquals(0,acknowledger.acknowledge(listOf(purchase("synthetic-sub"))))
        assertEquals(1,logs.size);assertFalse(logs.single().contains("synthetic-sub"))
        // A throwing client (e.g. a disconnected service) is a failure too, not a crash of the purchase query.
        play.answers={ throw IllegalStateException("service disconnected") }
        assertEquals(0,acknowledger.acknowledge(listOf(purchase("synthetic-sub"))))
        play.answers={true}
        assertEquals(1,acknowledger.acknowledge(listOf(purchase("synthetic-sub"))))
        assertEquals(List(3) {"synthetic-sub"},play.calls)
    }
    @Test fun aPurchaseSeenByTheCallbackAndTheNextQueryIsAcknowledgedOnce()=runBlocking {
        val play=FakeBilling()
        val acknowledger=PurchaseAcknowledger(products,play::acknowledge)
        // The callback and the refresh it triggers run together; Play's query cache can still report the purchase unacknowledged.
        listOf(async(Dispatchers.Default) {acknowledger.acknowledge(listOf(purchase("synthetic-sub")))},
            async(Dispatchers.Default) {acknowledger.acknowledge(listOf(purchase("synthetic-sub")))}).awaitAll()
        assertEquals(0,acknowledger.acknowledge(listOf(purchase("synthetic-sub"))))
        assertEquals(listOf("synthetic-sub"),play.calls)
    }
    @Test fun purchasesOfOtherProductsAreLeftAlone()=runBlocking {
        val play=FakeBilling()
        assertEquals(0,PurchaseAcknowledger(products,play::acknowledge).acknowledge(listOf(purchase("synthetic-other","another_product"))))
        assertTrue(play.calls.isEmpty())
    }
    @Test fun cancellationIsNotSwallowedAsAFailedAcknowledgement() {
        val acknowledger=PurchaseAcknowledger(products,{ throw CancellationException("job cancelled") })
        try {runBlocking {acknowledger.acknowledge(listOf(purchase("synthetic-sub")))};fail("Expected cancellation")}
        catch(expected:CancellationException) {}
    }
}
