package com.bontecou.whereday.platform.myself

import android.content.Context
import android.content.SharedPreferences
import com.bontecou.whereday.export.myself.MyselfArtifactBuilder
import com.bontecou.whereday.export.myself.MyselfUploadError
import com.bontecou.whereday.export.myself.MyselfUploadException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import java.time.Instant
import java.time.ZoneId

/**
 * This install's myself.md connection: whether a credential is stored, the last sign-in result, what was sent (RECENT RUNS),
 * the account card's status, sending, and stop sending. The Android side of iOS `MyselfConnection`.
 */
class MyselfAccount internal constructor(
    val credentials:MyselfCredentialStore,
    val client:MyselfClient,
    val signIn:MyselfSignIn,
    private val stateStore:MyselfSendStateStore,
    private val source:MyselfRecordSource,
    /** The Archive's destination choice, read where the Archive saves it. */
    private val destination:SharedPreferences,
    /** The purchase proof to send again when the server says Whereday's plan isn't active. */
    private val purchaseProof:suspend ()->MyselfPurchaseProof?,
    private val zone:()->ZoneId={ZoneId.systemDefault()},
    private val clock:()->Instant={Instant.now()},
) {
    private val connectedFlow=MutableStateFlow(credentials.read()!=null)
    val connected:StateFlow<Boolean> = connectedFlow.asStateFlow()
    private val resultFlow=MutableStateFlow<MyselfSignInResult?>(null)
    /** The last finished "Connect to myself.md", for the Connect screen to show; cleared with [consumeResult]. */
    val lastResult:StateFlow<MyselfSignInResult?> = resultFlow.asStateFlow()
    private val stateFlow=MutableStateFlow(stateStore.load())
    /** RECENT RUNS and history progress. */
    val sendState:StateFlow<MyselfSendState> = stateFlow.asStateFlow()
    private val statusFlow=MutableStateFlow<MyselfConnectionStatus?>(null)
    /** The MYSELF.MD ACCOUNT card (masked email, storage). Null until fetched, or when signed out. */
    val status:StateFlow<MyselfConnectionStatus?> = statusFlow.asStateFlow()
    private val sendingFlow=MutableStateFlow(false)
    val sending:StateFlow<Boolean> = sendingFlow.asStateFlow()
    private val sendLock=Mutex()

    /** The daily automatic export sends here instead of writing files when the Archive's destination is myself.md. */
    val isScheduledDestination:Boolean get()=connectedFlow.value && destination.getString(DESTINATION_KEY,null)==DESTINATION_MYSELF

    /** The oldest day "Also send history" would start from, for the Connect screen's toggle. */
    suspend fun historyStart():String?=runCatching {source.firstDay(zone())}.getOrNull()

    suspend fun complete(callback:String):MyselfSignInResult = signIn.complete(callback).also {result->
        if(result is MyselfSignInResult.Connected) {
            // A new connection may be another account: forget what was sent before, and let /v1/ingest/known answer.
            val from=if(result.sendHistory) historyStart() else null
            val today=MyselfArtifactBuilder.day(clock(),zone())
            val state=MyselfSendState(backfillFrom=from?.takeIf {it<today},backfillNext=from?.takeIf {it<today}?.let {MyselfSender.dayBefore(today)})
            stateStore.save(state);stateFlow.value=state
            statusFlow.value=result.status
        }
        connectedFlow.value=credentials.read()!=null
        resultFlow.value=result
    }

    fun consumeResult() {resultFlow.value=null}

    suspend fun refreshStatus() {
        val credential=credentials.read() ?: run {connectedFlow.value=false;statusFlow.value=null;return}
        try {statusFlow.value=client.status(credential)}
        catch(e:MyselfUploadException) {
            // Keep the destination so RECENT RUNS can say "signed out" with Sign in again.
            if(e.error==MyselfUploadError.SignedOut || e.error==MyselfUploadError.Disconnected) statusFlow.value=null
        } catch(_:Exception) {}
    }

    /** Sends what's new, then continues history. Null when already sending or not connected. Used by Send now and the
     *  daily automatic export; history backfill runs from [MyselfSendWorker]. */
    suspend fun send(kind:MyselfRun.Kind,maximumHistoryDays:Int=Int.MAX_VALUE):MyselfRun? {
        val credential=credentials.read() ?: return null
        if(!sendLock.tryLock()) return null
        sendingFlow.value=true
        try {
            val sender=sender(credential)
            val now=clock()
            var (state,last)=sender.run(kind,stateStore.load(),now)
            if(last.succeeded) {
                val (afterHistory,history)=sender.backfill(state,now,maximumHistoryDays)
                state=afterHistory
                if(history!=null) last=history
            }
            stateStore.save(state);stateFlow.value=state
            return last
        } finally {
            sendingFlow.value=false
            sendLock.unlock()
        }
    }

    /** Continues "Also send history" only (up to [maximumDays] days), for [MyselfSendWorker]. Null when nothing is pending,
     *  already sending, or not connected. */
    suspend fun sendHistory(maximumDays:Int):MyselfRun? {
        val credential=credentials.read() ?: return null
        if(!stateFlow.value.historyPending) return null
        if(!sendLock.tryLock()) return null
        sendingFlow.value=true
        try {
            val (state,run)=sender(credential).backfill(stateStore.load(),clock(),maximumDays)
            stateStore.save(state);stateFlow.value=state
            return run
        } finally {
            sendingFlow.value=false
            sendLock.unlock()
        }
    }

    private fun sender(credential:String)=MyselfSender(source,
        upload={artifact,completeness,purpose->client.upload(credential,artifact,completeness,purpose)},
        known={client.known(credential,it)},zone=zone(),
        refreshPurchase={
            val proof=if(MyselfServer.isStaging) MyselfPurchaseProof.StagingTest else purchaseProof()
            proof!=null && runCatching {client.refreshPurchase(credential,proof)}.isSuccess
        })

    /** Revokes this device's credential on myself.md (best effort) and forgets it with what was sent. Data already sent stays there. */
    suspend fun stopSending() {
        credentials.read()?.let {runCatching {client.disconnect(it)}}
        credentials.delete()
        stateStore.clear();stateFlow.value=MyselfSendState()
        statusFlow.value=null
        connectedFlow.value=false
    }

    /** A send found the credential revoked or missing: forget it so the Archive shows SIGN IN AGAIN. RECENT RUNS stays. */
    fun signedOut() {credentials.delete();statusFlow.value=null;connectedFlow.value=false}

    companion object {
        /** Where the Archive stores its destination (`ArchiveDestinationStore`); "myself" is myself.md. */
        const val DESTINATION_PREFERENCES="archive_destination"
        const val DESTINATION_KEY="destination"
        const val DESTINATION_MYSELF="myself"

        fun create(context:Context,dao:com.bontecou.whereday.data.HistoryDao,schedule:()->String,
            purchase:suspend ()->com.bontecou.whereday.billing.StorePurchase?):MyselfAccount {
            val app=context.applicationContext
            MyselfServer.restoreDebugOverride(app)
            val credentials=KeystoreCredentialStore(app)
            val client=MyselfClient()
            val signIn=MyselfSignIn(app.getSharedPreferences("myselfmd.sign-in",Context.MODE_PRIVATE),client,credentials,
                {MyselfDeviceId.get(app)},MyselfDeviceId::name,schedule,purchase)
            return MyselfAccount(credentials,client,signIn,
                MyselfSendStateStore(app.getSharedPreferences("myselfmd.send",Context.MODE_PRIVATE)),
                DatabaseMyselfRecordSource(dao),
                app.getSharedPreferences(DESTINATION_PREFERENCES,Context.MODE_PRIVATE),
                {purchase()?.let {MyselfPurchaseProof.GooglePlay(it.productId,it.token)}})
        }
    }
}
