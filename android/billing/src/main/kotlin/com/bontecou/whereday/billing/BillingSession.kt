package com.bontecou.whereday.billing

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.*

enum class StorePlan { weekly, yearly, lifetime }
/** One purchasable Play offer: a subscription base plan (with its eligible free trial, if any) or the one-time Lifetime unlock. */
data class StoreProduct(val id: String,val plan: StorePlan,val formattedPrice: String,val priceMicros: Long=0,val currencyCode: String="",val freeTrialDays: Int=0) {
    val isSubscription get()=plan!=StorePlan.lifetime
}
enum class StorePurchaseState { purchased, pending }
/** [renewingSubscriptionToken]: on a Lifetime purchase, the token of a subscription that still auto-renews, so the verifier can cancel it. */
data class StorePurchase(val token: String,val productId: String,val state: StorePurchaseState,val autoRenewing: Boolean=false,val renewingSubscriptionToken: String?=null) {
    override fun toString()="StorePurchase(productId=$productId, state=$state, token=<redacted>)"
}
data class StoreSnapshot(val products: List<StoreProduct>,val purchases: List<StorePurchase>)
interface PurchaseStore { suspend fun snapshot(): StoreSnapshot }
sealed interface PurchaseVerification {
    /** [subscriptionCanceled]: the verifier cancelled the renewing subscription (paid-through access stays), so no cancel prompt is needed. */
    data class Active(val signedLease: String,val subscriptionCanceled: Boolean=false):PurchaseVerification
    data object Pending:PurchaseVerification
    data object Revoked:PurchaseVerification
}
interface PurchaseVerifier { suspend fun verify(purchase: StorePurchase): PurchaseVerification }
class VerifiedAccessRequired:IllegalStateException("Verified Whereday access is required.")
enum class BillingRefreshResult {verified,pending,notFound,unavailable,failed}
enum class AccessState { checking, free, pending, active, verificationRequired, unavailable }
enum class BillingNotice(val diagnostic:String) {
    /** No longer emitted: a build without Play billing opens every capability instead of explaining that it can't sell them. */
    unavailable("Purchases are not available in this build. Imports and export previews remain free."),
    pendingPayment("Your purchase is pending in Google Play. Access starts after payment is completed and verified."),
    verified("Whereday access is verified."),
    pendingVerification("Your purchase is pending verification."),
    notEligible("Google Play no longer reports an eligible purchase."),
    cached("Using previously verified access. Connect to refresh purchase status."),
    verificationFailed("Purchase status could not be verified. Check your connection and try Restore purchases."),
    canceled("Purchase canceled."),
    storeUnavailable("Google Play could not open the purchase. Try again."),
    notFound("No eligible Whereday subscription or Lifetime purchase was found for this Google Play account.")
}
data class BillingState(val access: AccessState=AccessState.checking,val products: List<StoreProduct> = emptyList(),val busy: Boolean=false,val notice:BillingNotice?=null,
    val activeProductId:String?=null,val autoRenewing:Boolean=false,val enforced:Boolean=true,
    /** SHA-256 of the verified purchase token, so a remembered checkout plan applies only to that purchase. */
    val activePurchaseHash:String?=null,
    /** Play still reports an auto-renewing subscription, even while Lifetime is the verified product. */
    val subscriptionRenewing:Boolean=false,
    /** Renewal belongs to a fresh Play snapshot, not to the cached signed access lease. */
    val renewalKnown:Boolean=false,
    /** Play reports a completed purchase that the verifier has not confirmed yet: buying again would charge twice,
     *  so the paywall offers Restore purchases (which retries verification) instead of a new checkout. */
    val unverifiedPurchase:Boolean=false) {
    val message:String? get()=notice?.diagnostic
    fun product(plan:StorePlan)=products.firstOrNull { it.plan==plan }
    /** Builds without Play billing keep recording free; only configured builds put tracking behind access. */
    val trackingLocked get()=enforced && access!=AccessState.active
    /** Whether paid features (exports, scheduled exports, webhooks, recording) are open now. A build without Play billing
     *  (debug and QA builds; release builds refuse to build without the verifier) opens everything, so nothing reads as locked. */
    val unlocked get()=!enforced || access==AccessState.active
}

/** [productIds] lists every product that grants access, most durable first: an owned Lifetime is verified ahead of a subscription. */
class BillingSession(private val productIds: List<String>,private val configured: Boolean,private val store: PurchaseStore,private val verifier: PurchaseVerifier,private val leaseVerifier: (() -> LeaseVerifier),private val cache: GrantCache,private val clock: Clock=Clock.systemUTC()) {
    private val mutex=Mutex()
    private val renewal=Mutex()
    private var grant: VerifiedGrant?=null
    private var signed: String?=null
    private var lastSeen=Instant.EPOCH
    private val mutable=MutableStateFlow(BillingState(enforced=configured))
    val state=mutable.asStateFlow()

    suspend fun refresh(userRestore:Boolean=false):BillingRefreshResult=mutex.withLock {
        // A purchase the verifier refused keeps its warning while the retry runs; other notices describe the last refresh only.
        mutable.value=mutable.value.copy(busy=true,notice=if(mutable.value.unverifiedPurchase) mutable.value.notice else null)
        var renewalKnown=false
        var sawPurchase=false
        try {
            loadCache()
            if(!configured) { mutable.value=BillingState(AccessState.unavailable,enforced=false); return@withLock BillingRefreshResult.unavailable }
            val snapshot=store.snapshot()
            val owned=snapshot.purchases.filter { it.productId in productIds }.sortedBy { productIds.indexOf(it.productId) }
            val purchased=owned.firstOrNull { it.state==StorePurchaseState.purchased }
            renewalKnown=true
            sawPurchase=purchased!=null
            // unverifiedPurchase keeps its value until the verifier answers, so a retry never shows a checkout in between.
            mutable.value=mutable.value.copy(products=snapshot.products,renewalKnown=true,autoRenewing=purchased?.autoRenewing ?: false,
                subscriptionRenewing=owned.any { it.state==StorePurchaseState.purchased && it.autoRenewing })
            if(purchased==null) {
                clearGrant()
                mutable.value=mutable.value.copy(access=if(owned.any { it.state==StorePurchaseState.pending }) AccessState.pending else AccessState.free,unverifiedPurchase=false,
                    notice=if(owned.isNotEmpty()) BillingNotice.pendingPayment else if(userRestore) BillingNotice.notFound else null)
                return@withLock if(owned.isNotEmpty()) BillingRefreshResult.pending else BillingRefreshResult.notFound
            }
            if(grant!=null && (grant?.purchaseTokenHash!=sha256(purchased.token.toByteArray()) || grant?.product!=purchased.productId)) clearGrant()
            val renewingSubscription=owned.firstOrNull { it.state==StorePurchaseState.purchased && it.autoRenewing && it.productId!=productIds.first() }
            val toVerify=if(purchased.productId==productIds.first() && renewingSubscription!=null) purchased.copy(renewingSubscriptionToken=renewingSubscription.token) else purchased
            when(val result=verifier.verify(toVerify)) {
                is PurchaseVerification.Active -> {
                    val checked=leaseVerifier().verify(result.signedLease)
                    val now=clock.instant()
                    require(Duration.between(checked.issuedAt,now).abs()<=Duration.ofMinutes(5)) { "Check device date and time" }
                    require(checked.purchaseTokenHash==sha256(purchased.token.toByteArray()) && checked.product==purchased.productId)
                    require(checked.allows(now,now))
                    cache.save(CachedGrant(result.signedLease,now))
                    grant=checked;signed=result.signedLease;lastSeen=now
                    mutable.value=mutable.value.copy(access=AccessState.active,notice=BillingNotice.verified,unverifiedPurchase=false,activeProductId=checked.product,autoRenewing=purchased.autoRenewing,activePurchaseHash=checked.purchaseTokenHash)
                    // Play's snapshot above predates the server-side cancel; trust the verifier's answer, else the in-app prompt stays the fallback.
                    if(result.subscriptionCanceled) mutable.value=mutable.value.copy(subscriptionRenewing=false)
                    BillingRefreshResult.verified
                }
                PurchaseVerification.Pending -> { clearGrant(); mutable.value=mutable.value.copy(access=AccessState.pending,notice=BillingNotice.pendingVerification,unverifiedPurchase=false);BillingRefreshResult.pending }
                PurchaseVerification.Revoked -> { clearGrant(); mutable.value=mutable.value.copy(access=AccessState.free,notice=BillingNotice.notEligible,unverifiedPurchase=false);BillingRefreshResult.notFound }
            }
        } catch(e:Exception) {
            if(e is CancellationException) throw e
            val active=grant?.allows(clock.instant(),lastSeen)==true
            mutable.value=mutable.value.copy(access=if(active) AccessState.active else AccessState.verificationRequired,
                notice=if(active) BillingNotice.cached else BillingNotice.verificationFailed,activeProductId=if(active) grant?.product else null,
                activePurchaseHash=if(active) grant?.purchaseTokenHash else null,renewalKnown=renewalKnown,
                autoRenewing=renewalKnown && mutable.value.autoRenewing,subscriptionRenewing=renewalKnown && mutable.value.subscriptionRenewing,
                // Play's answer from this refresh wins; when Play itself could not be reached, keep what it said last time.
                unverifiedPurchase=!active && (if(renewalKnown) sawPurchase else mutable.value.unverifiedPurchase))
            BillingRefreshResult.failed
        } finally { mutable.value=mutable.value.copy(busy=false) }
    }
    private suspend fun loadCache() {
        if(grant!=null) return
        val cached=cache.load() ?: return
        try { grant=leaseVerifier().verify(cached.signedLease);signed=cached.signedLease;lastSeen=cached.lastSeen }
        catch(e:Exception) { if(e is CancellationException) throw e; clearGrant() }
    }
    private suspend fun clearGrant() { grant=null;signed=null;lastSeen=Instant.EPOCH;cache.clear();mutable.value=mutable.value.copy(activeProductId=null,autoRenewing=false,activePurchaseHash=null) }
    /** Without Play billing there is nothing to sell, so every capability is free there (release builds refuse to build unconfigured). */
    private fun free(capability:Capability)=!configured || capability in FREE_CAPABILITIES
    /** Whether [capability] is open now, from the cached signed grant alone: no Play query, no verifier request and no change
     *  to [state]. For background work such as the evening recap; unconfigured builds open everything, as everywhere. */
    suspend fun hasAccess(capability:Capability):Boolean {
        if(free(capability)) return true
        return mutex.withLock {
            loadCache()
            grant?.allows(clock.instant(),lastSeen)==true
        }
    }
    suspend fun requireAccess(capability: Capability) {
        if(free(capability)) return
        mutex.withLock {
        loadCache()
        val now=clock.instant()
        if(grant?.allows(now,lastSeen)!=true) {
            mutable.value=mutable.value.copy(access=AccessState.verificationRequired,notice=BillingNotice.verificationFailed)
            throw VerifiedAccessRequired()
        }
        lastSeen=maxOf(lastSeen,now)
        cache.save(CachedGrant(requireNotNull(signed),lastSeen))
        }
    }
    /** Cold workers can renew expired grants; valid offline leases and free features need no network. */
    suspend fun requireAccessWithRefresh(capability:Capability) {
        try {requireAccess(capability);return}
        catch(e:Exception) {if(e is CancellationException || free(capability)) throw e}
        renewal.withLock {
            try {requireAccess(capability);return@withLock}
            catch(e:Exception) {if(e is CancellationException) throw e}
            refresh()
            requireAccess(capability)
        }
    }
    fun notice(value:BillingNotice) { mutable.value=mutable.value.copy(notice=value) }
    // Recording, exports and webhooks are paid once Play billing is configured; history, imports and previews never are.
    companion object { private val FREE_CAPABILITIES=setOf(Capability.historyImport,Capability.preview) }
}
