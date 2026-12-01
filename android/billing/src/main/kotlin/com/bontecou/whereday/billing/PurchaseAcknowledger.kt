package com.bontecou.whereday.billing

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the acknowledger reads from one Google Play purchase. [state] is null for states Whereday ignores. */
data class AcknowledgeCandidate(val token:String,val products:List<String>,val state:StorePurchaseState?,val acknowledged:Boolean) {
    override fun toString()="AcknowledgeCandidate(products=$products, state=$state, acknowledged=$acknowledged, token=<redacted>)"
}

/**
 * Acknowledges completed Whereday purchases (the subscription and the non-consumable Lifetime), because Google Play
 * refunds and revokes a purchase nobody acknowledges: within three days, or minutes for license testers.
 *
 * The purchase verifier also acknowledges, but only for purchases it verifies. A purchase it can't verify yet would be
 * refunded while the app offers Restore purchases for it, so the app acknowledges every purchase Play reports as
 * PURCHASED, on every path it sees one: the purchase callback and each purchase query (app start and resume).
 * Pending purchases wait until Play reports them PURCHASED. A failed acknowledgement is logged and tried again on the next query.
 */
class PurchaseAcknowledger(private val productIds:Set<String>,
    /** Calls Play's acknowledgePurchase for this token; true when Play answered OK. */
    private val acknowledge:suspend (token:String)->Boolean,
    /** Receives failures; never given a purchase token. */
    private val log:(String)->Unit={}) {
    private val mutex=Mutex()
    // Play's query cache can report a purchase as unacknowledged for a moment after it was acknowledged.
    private val acknowledged=mutableSetOf<String>()

    /** Returns how many purchases were acknowledged now. Never throws for a failed acknowledgement. */
    suspend fun acknowledge(purchases:List<AcknowledgeCandidate>):Int=mutex.withLock {
        var count=0
        for(purchase in purchases) {
            if(purchase.state!=StorePurchaseState.purchased || purchase.acknowledged || purchase.token in acknowledged ||
                purchase.products.none { it in productIds }) continue
            val ok=try {acknowledge(purchase.token)}
            catch(e:Exception) {if(e is CancellationException) throw e;false}
            if(ok) {acknowledged+=purchase.token;count++}
            else log("Google Play did not acknowledge a ${purchase.products.joinToString()} purchase; retrying on the next purchase query")
        }
        count
    }
}
