package com.bontecou.whereday.platform.myself

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** The myself.md server this build talks to. Debug builds may point at a synthetic-data staging server. */
object MyselfServer {
    const val production="https://myself.md"
    @Volatile private var debugOverride:String?=null

    val base:String get()=debugOverride ?: production

    /** A Debug build pointed at a staging server: no Apple/Google sign-in there, and purchases are test purchases. */
    val isStaging:Boolean get()=debugOverride!=null

    /** Debug builds only: remembers the override so a sign-in still finishes on staging after the app was killed. */
    fun saveDebugOverride(context:android.content.Context,url:String?) {
        if(!debuggable(context)) return
        setDebugOverride(url)
        prefs(context).edit().putString("server",debugOverride).commit()
    }

    fun restoreDebugOverride(context:android.content.Context) {
        if(!debuggable(context)) return
        setDebugOverride(prefs(context).getString("server",null))
        stagingPlanEnded=prefs(context).getBoolean("plan_ended",false)
    }

    /** Staging test only: the test purchase reads as ended (a past `expires_at`), so myself.md answers app_plan_inactive. */
    @Volatile var stagingPlanEnded=false
        private set

    /** Debug builds only: remembers whether the staging test purchase has ended (see [stagingPlanEnded]). */
    fun saveStagingPlanEnded(context:android.content.Context,ended:Boolean) {
        if(!debuggable(context)) return
        stagingPlanEnded=ended
        prefs(context).edit().putBoolean("plan_ended",ended).commit()
    }

    private fun debuggable(context:android.content.Context)=context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE!=0
    private fun prefs(context:android.content.Context)=context.applicationContext.getSharedPreferences("myselfmd.debug",android.content.Context.MODE_PRIVATE)

    /** Debug builds only: https, or http to the emulator's host loopback. */
    fun setDebugOverride(url:String?) {
        debugOverride=url?.trimEnd('/')?.takeIf {
            val uri=runCatching {URI(it)}.getOrNull()
            uri!=null && (uri.scheme=="https" || (uri.scheme=="http" && uri.host in setOf("localhost","10.0.2.2")))
        }
    }
}

/**
 * Sign-in for "Connect to myself.md": OAuth 2.0 authorization code + PKCE (S256) in a Custom Tab, as on iOS (`MyselfOAuth`).
 * The access token only creates a connection and is never stored (myself.md `docs/cloud/app-api.md` §1).
 */
object MyselfOAuth {
    const val clientId="whereday-phone"
    const val redirectUri="whereday://myself-md/oauth"
    const val scope="myselfmd.connect"
    val issuer:String get()="${MyselfServer.base}/auth/realms/myselfmd"
    val resource:String get()="${MyselfServer.base}/v1"

    /** Providers the Connect screen offers, sent as `kc_idp_hint`; unknown or missing values fall back to the chooser. */
    enum class Provider {apple,google}

    data class Endpoints(val authorization:String,val token:String)

    data class Pkce(val verifier:String) {
        val challenge:String=base64Url(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
        override fun toString()="Pkce(<redacted>)"
        companion object {
            /** 32 random bytes as base64url (43 characters), as RFC 7636 recommends. */
            fun make(random:SecureRandom=SecureRandom()):Pkce=Pkce(base64Url(ByteArray(32).also(random::nextBytes)))
        }
    }

    sealed class Failure(message:String):Exception(message) {
        data object Canceled:Failure("canceled")
        data object StateMismatch:Failure("state mismatch")
        data class Denied(val code:String):Failure("denied: $code")
        data object Discovery:Failure("discovery failed")
        data class TokenExchange(val status:Int):Failure("token exchange failed: $status")
    }

    fun base64Url(bytes:ByteArray):String=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    fun randomState(random:SecureRandom=SecureRandom()):String=base64Url(ByteArray(16).also(random::nextBytes))

    fun authorizationUrl(endpoints:Endpoints,pkce:Pkce,state:String,provider:Provider?):String {
        val items=buildList {
            add("response_type" to "code");add("client_id" to clientId);add("redirect_uri" to redirectUri)
            add("scope" to scope);add("resource" to resource);add("state" to state)
            add("code_challenge" to pkce.challenge);add("code_challenge_method" to "S256")
            provider?.takeUnless {MyselfServer.isStaging}?.let {add("kc_idp_hint" to it.name)}
        }
        val separator=if(URI(endpoints.authorization).rawQuery.isNullOrEmpty()) "?" else "&"
        return endpoints.authorization+separator+form(items)
    }

    /** The code from the redirect, after checking `state`. An `error` is the person declining or the server refusing. */
    fun code(callback:String,expectedState:String):String {
        val items=query(URI(callback).rawQuery)
        if(items["state"]!=expectedState) throw Failure.StateMismatch
        items["error"]?.let {throw if(it=="access_denied") Failure.Canceled else Failure.Denied(it)}
        return items["code"]?.takeIf {it.isNotEmpty()} ?: throw Failure.Denied("missing_code")
    }

    /** `application/x-www-form-urlencoded` body for the token request. */
    fun tokenForm(code:String,pkce:Pkce):String=form(listOf(
        "grant_type" to "authorization_code","code" to code,"redirect_uri" to redirectUri,
        "client_id" to clientId,"code_verifier" to pkce.verifier,"resource" to resource,
    ))

    fun isCallback(uri:String):Boolean=runCatching {URI(uri)}.getOrNull()?.let {it.scheme=="whereday" && it.host=="myself-md" && it.path=="/oauth"}==true

    private fun form(items:List<Pair<String,String>>)=items.joinToString("&") {(k,v)->"${enc(k)}=${enc(v)}"}
    private fun enc(value:String)=URLEncoder.encode(value,Charsets.UTF_8).replace("+","%20")
    private fun query(raw:String?):Map<String,String> = raw.orEmpty().split('&').filter {it.isNotEmpty()}.associate {
        val (k,v)=it.split('=',limit=2).let {p->p[0] to p.getOrElse(1) {""}}
        URLDecoder.decode(k,Charsets.UTF_8) to URLDecoder.decode(v,Charsets.UTF_8)
    }
}
