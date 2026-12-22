package com.bontecou.whereday.platform.myself

import android.content.SharedPreferences
import com.bontecou.whereday.billing.StorePurchase

/** How "Connect to myself.md" ended. Every failure maps to a line on the Connect screen. */
sealed interface MyselfSignInResult {
    /** Connected; [sendHistory] is the "Also send history" choice made before signing in. */
    data class Connected(val status:MyselfConnectionStatus?,val sendHistory:Boolean):MyselfSignInResult
    data object Canceled:MyselfSignInResult
    /** The redirect didn't match a sign-in this install started (or it was already used). */
    data object Stale:MyselfSignInResult
    /** No paid Whereday plan on this Play account, or myself.md refused it (402). */
    data object PurchaseRequired:MyselfSignInResult
    /** A child account whose parent or guardian hasn't approved myself.md yet. */
    data object ConsentRequired:MyselfSignInResult
    data object Network:MyselfSignInResult
    data class Failed(val reason:String):MyselfSignInResult
}

/**
 * Runs "Connect to myself.md" across the Custom Tab: [begin] makes the PKCE pair and remembers it (the app can be killed
 * while the browser is open), [complete] takes the `whereday://myself-md/oauth` redirect, exchanges the code, creates the
 * connection with the Play purchase and stores the upload credential. The access token is dropped afterwards.
 */
class MyselfSignIn(
    private val prefs:SharedPreferences,
    private val client:MyselfClient,
    private val credentials:MyselfCredentialStore,
    private val deviceId:()->String,
    private val deviceName:()->String,
    private val schedule:()->String,
    private val purchase:suspend ()->StorePurchase?,
    private val now:()->Long=System::currentTimeMillis,
) {
    /** Returns the URL to open in a Custom Tab. */
    suspend fun begin(provider:MyselfOAuth.Provider?,sendHistory:Boolean):String {
        val endpoints=client.discover()
        val pkce=MyselfOAuth.Pkce.make()
        val state=MyselfOAuth.randomState()
        prefs.edit().putString(STATE,state).putString(VERIFIER,pkce.verifier).putString(AUTH,endpoints.authorization)
            .putString(TOKEN,endpoints.token).putBoolean(HISTORY,sendHistory).putLong(STARTED,now()).commit()
        return MyselfOAuth.authorizationUrl(endpoints,pkce,state,provider)
    }

    val hasPending:Boolean get()=prefs.getString(STATE,null)!=null && now()-prefs.getLong(STARTED,0)<MAX_AGE_MS

    suspend fun complete(callback:String):MyselfSignInResult {
        val state=prefs.getString(STATE,null);val verifier=prefs.getString(VERIFIER,null)
        val auth=prefs.getString(AUTH,null);val token=prefs.getString(TOKEN,null)
        val sendHistory=prefs.getBoolean(HISTORY,false);val started=prefs.getLong(STARTED,0)
        clearPending()
        if(state==null || verifier==null || auth==null || token==null || now()-started>=MAX_AGE_MS) return MyselfSignInResult.Stale
        return try {
            val code=MyselfOAuth.code(callback,state)
            val accessToken=client.exchange(code,MyselfOAuth.Pkce(verifier),MyselfOAuth.Endpoints(auth,token))
            val proof=if(MyselfServer.isStaging) MyselfPurchaseProof.StagingTest.current()
                else purchase()?.let {MyselfPurchaseProof.GooglePlay(it.productId,it.token)} ?: return MyselfSignInResult.PurchaseRequired
            val (credential,status)=client.connect(accessToken,MyselfConnectRequest(deviceId(),deviceName(),schedule(),proof))
            if(!credentials.write(credential)) return MyselfSignInResult.Failed("credential_store")
            MyselfSignInResult.Connected(status,sendHistory)
        } catch(e:MyselfOAuth.Failure) {
            when(e) {
                MyselfOAuth.Failure.Canceled->MyselfSignInResult.Canceled
                MyselfOAuth.Failure.StateMismatch->MyselfSignInResult.Stale
                MyselfOAuth.Failure.Discovery->MyselfSignInResult.Network
                is MyselfOAuth.Failure.Denied->MyselfSignInResult.Failed(e.code)
                is MyselfOAuth.Failure.TokenExchange->if(e.status==0) MyselfSignInResult.Network else MyselfSignInResult.Failed("token_${e.status}")
            }
        } catch(e:MyselfConnectError) {
            when(e) {
                MyselfConnectError.PurchaseRequired->MyselfSignInResult.PurchaseRequired
                MyselfConnectError.ConsentRequired->MyselfSignInResult.ConsentRequired
                MyselfConnectError.Network->MyselfSignInResult.Network
                MyselfConnectError.SignInExpired->MyselfSignInResult.Failed("sign_in_expired")
                MyselfConnectError.MalformedResponse->MyselfSignInResult.Failed("malformed_response")
                is MyselfConnectError.Rejected->MyselfSignInResult.Failed("connect_${e.status}")
            }
        }
    }

    /** The person closed the browser without finishing. */
    fun cancel()=clearPending()

    private fun clearPending() {prefs.edit().remove(STATE).remove(VERIFIER).remove(AUTH).remove(TOKEN).remove(HISTORY).remove(STARTED).commit()}

    private companion object {
        const val STATE="state";const val VERIFIER="verifier";const val AUTH="authorization";const val TOKEN="token"
        const val HISTORY="send_history";const val STARTED="started_at"
        /** Authorization codes are short-lived; an older pending sign-in is abandoned. */
        const val MAX_AGE_MS=15*60*1000L
    }
}
