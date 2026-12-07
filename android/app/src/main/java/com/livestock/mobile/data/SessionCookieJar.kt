package com.livestock.mobile.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persists only the server session cookies, encrypted with an Android Keystore AES-GCM key.
 * The cookie values are never written to disk in plaintext.
 */
internal class PersistentSessionCookieJar(context: Context) : CookieJar {
    private val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val current = readCookies().associateBy { it.name + "|" + it.domain + "|" + it.path }.toMutableMap()
        cookies.forEach { cookie ->
            val key = cookie.name + "|" + cookie.domain + "|" + cookie.path
            if (cookie.expiresAt <= System.currentTimeMillis()) current.remove(key) else current[key] = cookie
        }
        persist(current.values.toList())
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        val valid = readCookies().filter { it.expiresAt > now && it.matches(url) }
        val all = readCookies().filter { it.expiresAt > now }
        if (all.size != readCookies().size) persist(all)
        return valid
    }

    @Synchronized
    fun clear() {
        preferences.edit().remove(COOKIE_PAYLOAD).commit()
    }

    private fun persist(cookies: List<Cookie>) {
        if (cookies.isEmpty()) {
            clear()
            return
        }
        val json = JSONArray()
        cookies.forEach { cookie ->
            json.put(JSONObject().apply {
                put("name", cookie.name)
                put("value", cookie.value)
                put("domain", cookie.domain)
                put("path", cookie.path)
                put("expiresAt", cookie.expiresAt)
                put("secure", cookie.secure)
                put("httpOnly", cookie.httpOnly)
                put("hostOnly", cookie.hostOnly)
                put("persistent", cookie.persistent)
            })
        }
        val encrypted = encrypt(json.toString().toByteArray(Charsets.UTF_8))
        preferences.edit().putString(COOKIE_PAYLOAD, Base64.encodeToString(encrypted, Base64.NO_WRAP)).commit()
    }

    private fun readCookies(): List<Cookie> {
        val encoded = preferences.getString(COOKIE_PAYLOAD, null) ?: return emptyList()
        return runCatching {
            val encrypted = Base64.decode(encoded, Base64.NO_WRAP)
            val json = JSONArray(decrypt(encrypted).toString(Charsets.UTF_8))
            buildList {
                for (index in 0 until json.length()) {
                    val item = json.getJSONObject(index)
                    val builder = Cookie.Builder()
                        .name(item.getString("name"))
                        .value(item.getString("value"))
                        .path(item.getString("path"))
                    if (item.optBoolean("hostOnly", false)) {
                        builder.hostOnlyDomain(item.getString("domain"))
                    } else {
                        builder.domain(item.getString("domain"))
                    }
                    if (item.optBoolean("persistent", false)) {
                        builder.expiresAt(item.getLong("expiresAt"))
                    }
                    if (item.optBoolean("secure", false)) builder.secure()
                    if (item.optBoolean("httpOnly", false)) builder.httpOnly()
                    add(builder.build())
                }
            }
        }.getOrElse {
            clear()
            emptyList()
        }
    }

    private fun encrypt(plainText: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(plainText)
        return cipher.iv + encrypted
    }

    private fun decrypt(payload: ByteArray): ByteArray {
        require(payload.size > IV_LENGTH) { "Invalid encrypted session payload" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_LENGTH_BITS, payload.copyOfRange(0, IV_LENGTH)))
        return cipher.doFinal(payload.copyOfRange(IV_LENGTH, payload.size))
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val PREFERENCES = "livestock_secure_session"
        const val COOKIE_PAYLOAD = "encrypted_cookies"
        const val KEY_ALIAS = "livestock_session_cookie_key"
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH = 12
        const val TAG_LENGTH_BITS = 128
    }
}
