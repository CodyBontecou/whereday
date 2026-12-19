package com.bontecou.whereday.billing

import com.google.gson.JsonObject
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.security.*
import java.time.*
import java.util.Base64

class BillingSessionTest {
    private val key=KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private val clock=TestClock(Instant.parse("2026-10-27T12:00:00Z"))
    private val purchase=StorePurchase("synthetic-token","lifetime",StorePurchaseState.purchased)
    private fun lease(device:String="device-a",token:String=purchase.token,issued:Instant=clock.now,duration:Duration=Duration.ofDays(7),packageName:String="example.app",product:String="lifetime"):String {
        val claims=JsonObject().apply {
            addProperty("aud",packageName);addProperty("sub",device);addProperty("product_id",product);addProperty("jti","fixture-grant")
            addProperty("purchase_token_hash",sha256(token.toByteArray()));addProperty("iat",issued.epochSecond)
            addProperty("refresh_after",issued.plusSeconds(86400).epochSecond);addProperty("exp",issued.plus(duration).epochSecond)
        }
        fun encode(value:ByteArray)=Base64.getUrlEncoder().withoutPadding().encodeToString(value)
        val message=encode("{\"alg\":\"RS256\",\"typ\":\"JWT\"}".toByteArray())+"."+encode(claims.toString().toByteArray())
        val signature=Signature.getInstance("SHA256withRSA").apply { initSign(key.private);update(message.toByteArray()) }.sign()
        return "$message.${encode(signature)}"
    }
    private fun checker()=LeaseVerifier(Base64.getEncoder().encodeToString(key.public.encoded),"example.app",setOf("lifetime","individual"),"device-a")
    private class Cache:GrantCache {
        var value:CachedGrant?=null
        override suspend fun load()=value
        override suspend fun save(value:CachedGrant) { this.value=value }
        override suspend fun clear() { value=null }
    }
    private fun session(cache:Cache,store:suspend ()->StoreSnapshot,verify:suspend (StorePurchase)->PurchaseVerification,configured:Boolean=true)=BillingSession(listOf("lifetime","individual"),configured,object:PurchaseStore { override suspend fun snapshot()=store() },object:PurchaseVerifier { override suspend fun verify(purchase:StorePurchase)=verify(purchase) },::checker,cache,clock)
    private fun owned(purchase:StorePurchase=this.purchase)=StoreSnapshot(listOf(StoreProduct("lifetime",StorePlan.lifetime,"localized fixture price")),listOf(purchase))
    private suspend fun denied(session:BillingSession) {
        try { session.requireAccess(Capability.fileExport);fail("Expected locked paid feature") } catch(expected:IllegalStateException) { }
    }

    @Test fun signedDeviceProductAndPackageBindingsRejectTamperingAndOverlongLeases() {
        assertEquals("fixture-grant",checker().verify(lease()).id)
        val valid=lease();val pieces=valid.split('.')
        val bad=listOf(lease(device="other-device"),lease(packageName="other.app"),lease(duration=Duration.ofDays(8)),pieces[0]+"."+Base64.getUrlEncoder().withoutPadding().encodeToString("{}".toByteArray())+"."+pieces[2])
        bad.forEach { value -> try { checker().verify(value);fail("Expected grant rejection") } catch(expected:Exception) { } }
    }
    @Test fun pendingPurchasesNeverUnlockAndUnconfiguredBuildsNeverQueryOrAcknowledge()=runBlocking {
        val cache=Cache();var calls=0
        val pending=session(cache,{ owned(purchase.copy(state=StorePurchaseState.pending)) },{ calls++;PurchaseVerification.Active(lease()) })
        assertEquals(BillingRefreshResult.pending,pending.refresh());assertEquals(AccessState.pending,pending.state.value.access);assertEquals(BillingNotice.pendingPayment,pending.state.value.notice);assertEquals(0,calls);denied(pending)
        val disabled=session(cache,{ fail("Must not query Play before configuration");owned() },{ fail("Must not verify");PurchaseVerification.Revoked },false)
        assertEquals(BillingRefreshResult.unavailable,disabled.refresh());assertEquals(AccessState.unavailable,disabled.state.value.access)
        // No "Purchases are not available" notice: there is nothing to buy, and nothing is locked.
        assertNull(disabled.state.value.notice);assertFalse(disabled.state.value.enforced);assertTrue(disabled.state.value.unlocked)
        Capability.entries.forEach { disabled.requireAccess(it) }
        assertEquals(BillingState(AccessState.unavailable,enforced=false),disabled.state.value)
        assertNull(cache.value)
    }
    @Test fun lifetimeVerificationCarriesTheRenewingSubscriptionTokenAndTrustsAServerSideCancel()=runBlocking {
        val sub=StorePurchase("sub-token","individual",StorePurchaseState.purchased,autoRenewing=true)
        val lifetime=StorePurchase(purchase.token,"lifetime",StorePurchaseState.purchased)
        val snapshot=StoreSnapshot(emptyList(),listOf(sub,lifetime))
        var sent:String?=null
        val canceled=session(Cache(),{ snapshot },{ sent=it.renewingSubscriptionToken;PurchaseVerification.Active(lease(),subscriptionCanceled=true) })
        assertEquals(BillingRefreshResult.verified,canceled.refresh())
        assertEquals("sub-token",sent);assertFalse(canceled.state.value.subscriptionRenewing)
        // The cancel failed: the in-app prompt stays the fallback.
        val failed=session(Cache(),{ snapshot },{ PurchaseVerification.Active(lease()) })
        assertEquals(BillingRefreshResult.verified,failed.refresh());assertTrue(failed.state.value.subscriptionRenewing)
    }
    @Test fun unconfiguredBuildsOpenExportAndEveryOtherCapability()=runBlocking {
        val disabled=session(Cache(),{ fail("Unconfigured builds must not query Play");owned() },{ fail("Must not verify");PurchaseVerification.Revoked },false)
        // Open from the first frame, before any refresh, and after it.
        assertTrue(disabled.state.value.unlocked);assertFalse(disabled.state.value.trackingLocked)
        disabled.requireAccess(Capability.fileExport);disabled.requireAccessWithRefresh(Capability.fileExport)
        disabled.refresh()
        Capability.entries.forEach { capability ->
            disabled.requireAccess(capability);disabled.requireAccessWithRefresh(capability);assertTrue(disabled.hasAccess(capability))
        }
        assertTrue(disabled.state.value.unlocked);assertNull(disabled.state.value.notice)
    }
    @Test fun configuredBuildsWithoutAGrantKeepExportLocked()=runBlocking {
        val none=session(Cache(),{StoreSnapshot(emptyList(),emptyList())},{fail("No purchase to verify");PurchaseVerification.Revoked})
        assertFalse(none.state.value.unlocked)
        assertEquals(BillingRefreshResult.notFound,none.refresh());assertEquals(AccessState.free,none.state.value.access);assertFalse(none.state.value.unlocked)
        listOf(Capability.fileExport,Capability.scheduledExport,Capability.webhook,Capability.recording).forEach { capability ->
            assertFalse(none.hasAccess(capability))
            try { none.requireAccess(capability);fail("Expected locked $capability") } catch(_:VerifiedAccessRequired) { }
            try { none.requireAccessWithRefresh(capability);fail("Expected locked $capability") } catch(_:VerifiedAccessRequired) { }
        }
        assertEquals(BillingNotice.verificationFailed,none.state.value.notice)
        // Imports and previews stay free with billing configured.
        none.requireAccess(Capability.historyImport);none.requireAccess(Capability.preview)
        val verified=session(Cache(),{owned()},{PurchaseVerification.Active(lease())})
        verified.refresh();assertTrue(verified.state.value.unlocked);verified.requireAccess(Capability.fileExport)
    }
    @Test fun storePurchasedStateRequiresServerSignatureBeforeGrantingAccess()=runBlocking {
        val cache=Cache()
        val unverified=session(cache,{ owned() },{ throw IOException("fixture offline") })
        assertEquals(BillingRefreshResult.failed,unverified.refresh());assertEquals(BillingNotice.verificationFailed,unverified.state.value.notice);denied(unverified);assertNull(cache.value)
        val verified=session(cache,{ owned() },{ PurchaseVerification.Active(lease()) })
        assertEquals(BillingRefreshResult.verified,verified.refresh());assertEquals(BillingNotice.verified,verified.state.value.notice);verified.requireAccess(Capability.fileExport);assertNotNull(cache.value)
    }
    private lateinit var retrySession:BillingSession
    @Test fun aPurchaseThatFailsVerificationIsMarkedSoThePaywallCannotSellItAgain()=runBlocking {
        var verifierUp=false
        var playReachable=true
        var snapshot=owned()
        val session=session(Cache(),{if(playReachable) snapshot else throw IOException("fixture Play offline")},
            {if(verifierUp) PurchaseVerification.Active(lease()) else throw IOException("fixture verifier refused")})
        assertFalse(session.state.value.unverifiedPurchase)
        // Play reports the purchase, the verifier refuses it: access stays locked and the purchase is marked.
        assertEquals(BillingRefreshResult.failed,session.refresh())
        assertEquals(AccessState.verificationRequired,session.state.value.access);assertTrue(session.state.value.unverifiedPurchase)
        // Play unreachable on a later refresh: what Play said last time still stands.
        playReachable=false
        assertEquals(BillingRefreshResult.failed,session.refresh());assertTrue(session.state.value.unverifiedPurchase)
        // While Restore waits for the verifier the mark and its warning stay, so the paywall never flashes a checkout or the price line during the retry.
        playReachable=true
        var duringRetry:Boolean?=null
        var noticeDuringRetry:BillingNotice?=null
        val retrying=session(Cache(),{snapshot},{duringRetry=retrySession.state.value.unverifiedPurchase;noticeDuringRetry=retrySession.state.value.notice;throw IOException("fixture verifier refused")})
        retrySession=retrying
        retrying.refresh();assertTrue(retrying.state.value.unverifiedPurchase)
        retrying.refresh(userRestore=true);assertEquals(true,duringRetry);assertEquals(BillingNotice.verificationFailed,noticeDuringRetry);assertTrue(retrying.state.value.unverifiedPurchase)
        // Restore once the verifier accepts it clears the mark.
        verifierUp=true
        assertEquals(BillingRefreshResult.verified,session.refresh())
        assertEquals(AccessState.active,session.state.value.access);assertFalse(session.state.value.unverifiedPurchase)
        // A verifier failure without any purchase in Play (nothing to sell twice) never marks one.
        val empty=session(Cache(),{StoreSnapshot(emptyList(),emptyList())},{fail("No purchase to verify");PurchaseVerification.Revoked})
        empty.refresh();assertFalse(empty.state.value.unverifiedPurchase)
        val offline=session(Cache(),{throw IOException("fixture Play offline")},{fail("Nothing to verify");PurchaseVerification.Revoked})
        offline.refresh();assertEquals(AccessState.verificationRequired,offline.state.value.access);assertFalse(offline.state.value.unverifiedPurchase)
        // Play no longer reporting the purchase (refunded, revoked) clears the mark too.
        verifierUp=false;session.refresh()
        snapshot=StoreSnapshot(snapshot.products,emptyList())
        assertEquals(BillingRefreshResult.notFound,session.refresh());assertFalse(session.state.value.unverifiedPurchase)
    }
    @Test fun transientFailurePreservesVerifiedAccessUntilExpiryAndClockRollbackIsRejected()=runBlocking {
        val cache=Cache();cache.value=CachedGrant(lease(),clock.now)
        val offline=session(cache,{ throw IOException("fixture offline") },{ PurchaseVerification.Revoked })
        clock.now=clock.now.plusSeconds(2*86400)
        assertEquals(BillingRefreshResult.failed,offline.refresh());offline.requireAccess(Capability.webhook);assertEquals(AccessState.active,offline.state.value.access)
        clock.now=clock.now.minusSeconds(600);denied(offline)
        assertEquals(BillingNotice.verificationFailed,offline.state.value.notice)
        clock.now=clock.now.plusSeconds(8*86400);denied(offline)
    }
    @Test fun coldOfflineSubscriptionDoesNotInventCancellation()=runBlocking {
        val cache=Cache().apply {value=CachedGrant(lease(product="individual"),clock.now)}
        val offline=session(cache,{throw IOException("offline fixture")},{PurchaseVerification.Revoked})
        assertEquals(BillingRefreshResult.failed,offline.refresh())
        offline.requireAccess(Capability.recording)
        val summary=PlanRetention.summary(offline.state.value,PlanHistory(true),"individual")
        assertEquals("A cached lease contains no cancellation information",SubscriptionStatus.active,summary.status)
        assertFalse(summary.renewalKnown)
        assertTrue("Play management must remain reachable",summary.managesInPlay)
    }
    @Test fun coldOfflineLifetimeDoesNotHidePossibleRenewingSubscription()=runBlocking {
        val cache=Cache().apply {value=CachedGrant(lease(),clock.now)}
        val offline=session(cache,{throw IOException("offline fixture")},{PurchaseVerification.Revoked})
        offline.refresh();offline.requireAccess(Capability.fileExport)
        val summary=PlanRetention.summary(offline.state.value,PlanHistory(true),"individual")
        assertEquals(SubscriptionStatus.lifetime,summary.status)
        assertTrue("Lifetime's cached lease cannot prove there is no separate subscription",summary.managesInPlay)
    }
    @Test fun freshPlayRenewalSurvivesVerifierFailureWithValidCachedAccess()=runBlocking {
        val subscription=StorePurchase(purchase.token,"individual",StorePurchaseState.purchased,autoRenewing=true)
        val cache=Cache().apply {value=CachedGrant(lease(product="individual"),clock.now)}
        val offline=session(cache,{owned(subscription)},{throw IOException("verifier offline fixture")})
        offline.refresh();offline.requireAccess(Capability.recording)
        assertEquals(SubscriptionStatus.renewing,PlanRetention.summary(offline.state.value,PlanHistory(true),"individual").status)
    }
    @Test fun aLaterOfflineRefreshCannotReuseOldRenewalInformation()=runBlocking {
        val subscription=StorePurchase(purchase.token,"individual",StorePurchaseState.purchased,autoRenewing=true)
        var online=true
        val current=session(Cache(),{if(online) owned(subscription) else throw IOException("offline fixture")},
            {PurchaseVerification.Active(lease(product="individual"))})
        assertEquals(BillingRefreshResult.verified,current.refresh())
        assertEquals(SubscriptionStatus.renewing,PlanRetention.summary(current.state.value,PlanHistory(true),"individual").status)
        online=false
        assertEquals(BillingRefreshResult.failed,current.refresh());current.requireAccess(Capability.recording)
        val summary=PlanRetention.summary(current.state.value,PlanHistory(true),"individual")
        assertEquals(SubscriptionStatus.active,summary.status);assertFalse(summary.renewalKnown)
        assertFalse(summary.offersCancel);assertTrue(summary.managesInPlay)
    }
    @Test fun hasAccessReadsOnlyTheCachedGrantAndLeavesStateAlone()=runBlocking {
        val disabled=session(Cache(),{ fail("Must not query Play");owned() },{ fail("Must not verify");PurchaseVerification.Revoked },false)
        assertTrue(disabled.hasAccess(Capability.recording));assertTrue(disabled.hasAccess(Capability.fileExport))
        assertEquals(BillingState(enforced=false),disabled.state.value)
        val none=session(Cache(),{ fail("Must not query Play");owned() },{ fail("Must not verify");PurchaseVerification.Revoked })
        assertFalse(none.hasAccess(Capability.recording));assertEquals(BillingState(enforced=true),none.state.value)
        val cache=Cache();cache.value=CachedGrant(lease(),clock.now)
        val cached=session(cache,{ fail("Must not query Play");owned() },{ fail("Must not verify");PurchaseVerification.Revoked })
        assertTrue(cached.hasAccess(Capability.recording));assertEquals(AccessState.checking,cached.state.value.access)
        clock.now=clock.now.plusSeconds(8*86400);assertFalse(cached.hasAccess(Capability.recording))
    }
    @Test fun refundOrFreshEmptyPlayOwnershipClearsDurableCache()=runBlocking {
        val cache=Cache();cache.value=CachedGrant(lease(),clock.now)
        val revoked=session(cache,{ owned() },{ PurchaseVerification.Revoked })
        assertEquals(BillingRefreshResult.notFound,revoked.refresh());assertEquals(BillingNotice.notEligible,revoked.state.value.notice);assertNull(cache.value);denied(revoked)
        cache.value=CachedGrant(lease(),clock.now)
        val empty=session(cache,{ StoreSnapshot(emptyList(),emptyList()) },{ fail("Must not verify missing purchase");PurchaseVerification.Revoked })
        assertEquals(BillingRefreshResult.notFound,empty.refresh());assertNull(cache.value);denied(empty)
    }
    @Test fun accountOrPurchaseChangeCannotReuseUnrelatedCachedGrant()=runBlocking {
        val cache=Cache();cache.value=CachedGrant(lease(),clock.now)
        val changed=session(cache,{ owned(purchase.copy(token="other-token")) },{ throw IOException("fixture offline") })
        changed.refresh();assertNull(cache.value);denied(changed)
    }
    @Test fun freeFeaturesDoNotWaitForPurchaseVerificationNetworkWork()=runBlocking {
        val started=CompletableDeferred<Unit>();val finish=CompletableDeferred<Unit>()
        val session=session(Cache(),{ owned() },{ started.complete(Unit);finish.await();PurchaseVerification.Active(lease()) })
        val refresh=launch { session.refresh() };started.await()
        withTimeout(1000) { session.requireAccess(Capability.historyImport);session.requireAccess(Capability.preview) }
        finish.complete(Unit);refresh.join()
    }
    @Test fun verificationProtocolIsUnambiguousAndPurchaseTokensAreRedacted() {
        val text=verificationMessage("challenge","nonce","example.app","lifetime",sha256(purchase.token.toByteArray()),"key-hash").toString(Charsets.UTF_8)
        assertEquals(7,text.split('\n').size);assertFalse(text.contains(purchase.token));assertFalse(purchase.toString().contains(purchase.token))
        try { verificationMessage("bad\nchallenge","nonce","app","sku","hash","key");fail("Expected separator rejection") } catch(expected:IllegalArgumentException) { }
    }
    @Test fun coldScheduledAccessUsesValidCacheAndRenewsExpiredLeaseOnce()=runBlocking {
        val cache=Cache();cache.value=CachedGrant(lease(),clock.now);var queries=0;var checks=0
        val session=session(cache,{queries++;owned()},{checks++;PurchaseVerification.Active(lease())})
        session.requireAccessWithRefresh(Capability.scheduledExport);assertEquals(0,queries)
        clock.now=clock.now.plusSeconds(8*86400)
        awaitAll(async {session.requireAccessWithRefresh(Capability.scheduledExport)},async {session.requireAccessWithRefresh(Capability.fileExport)})
        assertEquals(1,queries);assertEquals(1,checks);assertEquals(AccessState.active,session.state.value.access)
        assertEquals(clock.now,cache.value!!.lastSeen)
    }
    @Test fun failedRenewalCannotExtendExpiredAccessAndFreeFeaturesRemainAvailable()=runBlocking {
        val cache=Cache();cache.value=CachedGrant(lease(),clock.now);clock.now=clock.now.plusSeconds(8*86400)
        val started=CompletableDeferred<Unit>();val finish=CompletableDeferred<Unit>()
        val session=session(cache,{started.complete(Unit);finish.await();throw IOException("offline fixture")},{PurchaseVerification.Revoked})
        val refresh=async {try {session.requireAccessWithRefresh(Capability.scheduledExport);false} catch(_:IllegalStateException) {true}}
        started.await()
        withTimeout(1000) {session.requireAccessWithRefresh(Capability.historyImport);session.requireAccessWithRefresh(Capability.preview)}
        finish.complete(Unit);assertTrue(refresh.await());denied(session)
    }
    @Test fun backgroundRenewalHonorsRevocationAndUnconfiguredBuildsNeverQueryStore()=runBlocking {
        val cache=Cache();cache.value=CachedGrant(lease(),clock.now);clock.now=clock.now.plusSeconds(8*86400)
        val revoked=session(cache,{owned()},{PurchaseVerification.Revoked})
        try {revoked.requireAccessWithRefresh(Capability.scheduledExport);fail()} catch(_:IllegalStateException) {}
        assertNull(cache.value)
        // Unconfigured builds open scheduled exports without ever asking Play.
        val disabled=session(Cache(),{fail("Unconfigured builds must not query Play");owned()},{PurchaseVerification.Revoked},false)
        disabled.requireAccessWithRefresh(Capability.scheduledExport)
    }
    @Test fun explicitEmptyRestoreHasFeedbackWithoutChangingTheFreePolicy()=runBlocking {
        val current=session(Cache(),{StoreSnapshot(emptyList(),emptyList())},{fail("No purchase to verify");PurchaseVerification.Revoked})
        assertEquals(BillingRefreshResult.notFound,current.refresh());assertNull(current.state.value.notice)
        assertEquals(BillingRefreshResult.notFound,current.refresh(userRestore=true));assertEquals(BillingNotice.notFound,current.state.value.notice)
        assertEquals(AccessState.free,current.state.value.access)
        current.requireAccess(Capability.historyImport);current.requireAccess(Capability.preview);denied(current)
    }
    @Test fun presentationNoticesCannotGrantOrRevokeVerifiedAccess()=runBlocking {
        val current=session(Cache(),{owned()},{PurchaseVerification.Active(lease())})
        current.notice(BillingNotice.verified);denied(current)
        assertEquals(BillingRefreshResult.verified,current.refresh())
        current.notice(BillingNotice.canceled);current.requireAccess(Capability.fileExport)
        assertEquals(AccessState.active,current.state.value.access);assertEquals("Purchase canceled.",current.state.value.message)
    }
    @Test fun configuredBuildsPutRecordingBehindAccessWhileBuildsWithoutBillingKeepItFree()=runBlocking {
        val locked=session(Cache(),{StoreSnapshot(emptyList(),emptyList())},{fail("No purchase to verify");PurchaseVerification.Revoked})
        assertTrue(locked.state.value.trackingLocked)
        try {locked.requireAccess(Capability.recording);fail("Expected locked recording")} catch(_:VerifiedAccessRequired) {}
        val unlocked=session(Cache(),{owned()},{PurchaseVerification.Active(lease())})
        unlocked.refresh();unlocked.requireAccess(Capability.recording);assertFalse(unlocked.state.value.trackingLocked)
        val disabled=session(Cache(),{fail("Unconfigured builds must not query Play");owned()},{PurchaseVerification.Revoked},false)
        disabled.refresh();disabled.requireAccess(Capability.recording);assertFalse(disabled.state.value.trackingLocked)
    }
    @Test fun subscriptionLeasesAreBoundToTheirProductAndLifetimeIsVerifiedFirst()=runBlocking {
        val subscription=StorePurchase("subscription-token","individual",StorePurchaseState.purchased,autoRenewing=true)
        var verified:StorePurchase?=null
        val both=session(Cache(),{StoreSnapshot(emptyList(),listOf(subscription,purchase))},{verified=it;PurchaseVerification.Active(lease())})
        assertEquals(BillingRefreshResult.verified,both.refresh());assertEquals(purchase.copy(renewingSubscriptionToken=subscription.token),verified);assertEquals("lifetime",both.state.value.activeProductId)
        val renewing=session(Cache(),{StoreSnapshot(emptyList(),listOf(subscription))},{PurchaseVerification.Active(lease(token=subscription.token,product="individual"))})
        assertEquals(BillingRefreshResult.verified,renewing.refresh());renewing.requireAccess(Capability.recording);assertEquals("individual",renewing.state.value.activeProductId)
        // A lease signed for another product cannot unlock this purchase.
        val mismatched=session(Cache(),{StoreSnapshot(emptyList(),listOf(subscription))},{PurchaseVerification.Active(lease(token=subscription.token))})
        assertEquals(BillingRefreshResult.failed,mismatched.refresh());denied(mismatched)
        try {checker().verify(lease(product="unknown"));fail("Expected unknown product rejection")} catch(_:IllegalArgumentException) {}
    }
    private class TestClock(var now:Instant):Clock() { override fun instant()=now;override fun getZone():ZoneId=ZoneOffset.UTC;override fun withZone(zone:ZoneId):Clock=this }
}
