package com.bontecou.whereday.platform.myself

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** This install's myself.md connection: whether a credential is stored, the last sign-in result, and stop sending. */
class MyselfAccount internal constructor(
    val credentials:MyselfCredentialStore,
    val client:MyselfClient,
    val signIn:MyselfSignIn,
) {
    private val connectedFlow=MutableStateFlow(credentials.read()!=null)
    val connected:StateFlow<Boolean> = connectedFlow.asStateFlow()
    private val resultFlow=MutableStateFlow<MyselfSignInResult?>(null)
    /** The last finished "Connect to myself.md", for the Connect screen to show; cleared with [consumeResult]. */
    val lastResult:StateFlow<MyselfSignInResult?> = resultFlow.asStateFlow()

    suspend fun complete(callback:String):MyselfSignInResult = signIn.complete(callback).also {
        connectedFlow.value=credentials.read()!=null
        resultFlow.value=it
    }

    fun consumeResult() {resultFlow.value=null}

    /** Revokes this device's credential on myself.md (best effort) and forgets it. Data already sent stays there. */
    suspend fun stopSending() {
        credentials.read()?.let {runCatching {client.disconnect(it)}}
        credentials.delete()
        connectedFlow.value=false
    }

    /** A send found the credential revoked or missing: forget it so the Archive shows SIGN IN AGAIN. */
    fun signedOut() {credentials.delete();connectedFlow.value=false}

    companion object {
        fun create(context:Context,schedule:()->String,purchase:suspend ()->com.bontecou.whereday.billing.StorePurchase?):MyselfAccount {
            val app=context.applicationContext
            MyselfServer.restoreDebugOverride(app)
            val credentials=KeystoreCredentialStore(app)
            val client=MyselfClient()
            val signIn=MyselfSignIn(app.getSharedPreferences("myselfmd.sign-in",Context.MODE_PRIVATE),client,credentials,
                {MyselfDeviceId.get(app)},MyselfDeviceId::name,schedule,purchase)
            return MyselfAccount(credentials,client,signIn)
        }
    }
}
