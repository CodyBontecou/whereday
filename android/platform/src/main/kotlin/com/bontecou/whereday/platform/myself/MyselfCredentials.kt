package com.bontecou.whereday.platform.myself

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Where the `mup_` upload credential lives. Tests use an in-memory one. */
interface MyselfCredentialStore {
    fun read():String?
    fun write(credential:String):Boolean
    fun delete()
}

object MyselfCredentials {
    /** Only well-formed credentials are accepted from the server: `mup_` and 43 base64url characters. */
    fun isWellFormed(credential:String)=Regex("^mup_[A-Za-z0-9_-]{43}$").matches(credential)
}

/**
 * Keeps the upload credential encrypted with an AES-GCM key in the Android Keystore; only the ciphertext is stored in
 * app preferences (backups are off for the whole app). If the key is lost the credential reads as missing, which shows as
 * "signed out" with a SIGN IN AGAIN fix.
 */
class KeystoreCredentialStore(context:Context,private val alias:String="myselfmd.upload-credential"):MyselfCredentialStore {
    private val prefs=context.applicationContext.getSharedPreferences("myselfmd.credentials",Context.MODE_PRIVATE)

    override fun read():String? {
        val stored=prefs.getString(KEY,null) ?: return null
        return runCatching {
            val bytes=Base64.getDecoder().decode(stored)
            val cipher=Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE,key(create=false) ?: return null,GCMParameterSpec(128,bytes,0,IV))
            String(cipher.doFinal(bytes,IV,bytes.size-IV),Charsets.UTF_8)
        }.getOrNull()?.takeIf(MyselfCredentials::isWellFormed)
    }

    override fun write(credential:String):Boolean {
        if(!MyselfCredentials.isWellFormed(credential)) return false
        return runCatching {
            val cipher=Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.ENCRYPT_MODE,key(create=true))
            check(cipher.iv.size==IV)
            val sealed=cipher.iv+cipher.doFinal(credential.toByteArray(Charsets.UTF_8))
            prefs.edit().putString(KEY,Base64.getEncoder().encodeToString(sealed)).commit()
        }.getOrDefault(false)
    }

    override fun delete() {
        prefs.edit().remove(KEY).commit()
        runCatching {KeyStore.getInstance(STORE).apply {load(null)}.deleteEntry(alias)}
    }

    private fun key(create:Boolean):SecretKey? {
        val store=KeyStore.getInstance(STORE).apply {load(null)}
        (store.getKey(alias,null) as? SecretKey)?.let {return it}
        if(!create) return null
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,STORE).apply {
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
        }.generateKey()
    }

    private companion object {const val STORE="AndroidKeyStore";const val TRANSFORM="AES/GCM/NoPadding";const val KEY="sealed";const val IV=12}
}

/** A random id made once per install (docs: `device.id`), never derived from hardware. */
object MyselfDeviceId {
    fun get(context:Context):String {
        val prefs=context.applicationContext.getSharedPreferences("myselfmd.device",Context.MODE_PRIVATE)
        prefs.getString("id",null)?.let {return it}
        return UUID.randomUUID().toString().also {prefs.edit().putString("id",it).commit()}
    }
    /** The device model ("Pixel 7"), never the person's device name. */
    fun name():String=android.os.Build.MODEL?.trim().orEmpty().ifEmpty {"Android"}
}
