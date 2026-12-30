package com.streamcap.mobile.data.security

import android.content.Context
import android.util.Base64
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.streamcap.mobile.domain.model.PlatformCredential
import com.streamcap.mobile.platform.PlatformCatalog
import com.streamcap.mobile.platform.PlatformLoginSites
import okhttp3.HttpUrl
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Stores platform cookies encrypted with an Android Keystore key. */
class CredentialStore(context: Context) {
    private val preferences = context.getSharedPreferences("platform_credentials", Context.MODE_PRIVATE)

    fun get(platform: String): PlatformCredential? {
        val manual = read(key(platform))
        if (manual != null) return PlatformCredential(platform, manual)
        val cookies = readWeb(platform)
        return if (cookies.isEmpty()) null else PlatformCredential(platform, "", cookies)
    }

    internal fun cookieForRequest(url: HttpUrl): String? {
        val site = PlatformLoginSites.forRequest(url) ?: return null
        val account = get(site.platform) ?: return null
        return account.webCookies[url.host] ?: account.cookie.takeIf(String::isNotBlank)
    }

    private fun readWeb(platform: String): Map<String, String> {
        val site = PlatformLoginSites.forPlatform(platform) ?: return emptyMap()
        val value = read(webKey(platform)) ?: return emptyMap()
        return runCatching {
            val json = JSONObject(value)
            site.requestHosts.mapNotNull { host ->
                (json.opt(host) as? String)?.takeIf(String::isNotBlank)?.let { host to it }
            }.toMap()
        }.getOrDefault(emptyMap())
    }

    private fun read(key: String): String? {
        val encoded = preferences.getString(key, null) ?: return null
        return runCatching {
            val payload = Base64.decode(encoded, Base64.NO_WRAP)
            val iv = payload.copyOfRange(0, IV_BYTES)
            val cipher = Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, iv))
            }
            String(cipher.doFinal(payload.copyOfRange(IV_BYTES, payload.size)), StandardCharsets.UTF_8)
        }.getOrNull()
    }

    fun set(platform: String, cookie: String) {
        val normalizedCookie = normalizeCookie(cookie)
        require(isValidCookieHeader(normalizedCookie))
        val encrypted = encrypt(normalizedCookie)
        preferences.edit().putString(key(platform), encrypted).remove(webKey(platform)).apply()
    }

    internal fun setWebCookies(platform: String, cookies: Map<String, String>) {
        val site = requireNotNull(PlatformLoginSites.forPlatform(platform))
        require(site.hasImportableCookies(cookies))
        require(cookies.values.all(::isValidCookieHeader))
        val encrypted = encrypt(JSONObject(cookies).toString())
        preferences.edit().putString(webKey(platform), encrypted).remove(key(platform)).apply()
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.ENCRYPT_MODE, secretKey())
        }
        val ciphertext = cipher.doFinal(value.toByteArray(StandardCharsets.UTF_8))
        return Base64.encodeToString(cipher.iv + ciphertext, Base64.NO_WRAP)
    }

    fun clear(platform: String) {
        preferences.edit().remove(key(platform)).remove(webKey(platform)).apply()
    }

    private fun key(platform: String): String = "cookie_${canonical(platform)}"
    private fun webKey(platform: String): String = "web_cookie_${canonical(platform)}"

    private fun canonical(platform: String): String = PlatformCatalog.canonicalPlatform(platform)

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance("AES", KEYSTORE).apply {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
        }.generateKey()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "CastTracePlatformCredentials"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}

private fun isValidCookieHeader(value: String): Boolean =
    value.isNotBlank() && value.length <= 16_384 && value.all { it in ' '..'~' }

internal fun normalizeCookie(value: String): String = value
    .replace("\r\n", "; ")
    .replace('\r', ';')
    .replace('\n', ';')
    .trim()
    .replace(Regex("(?i)^cookie\\s*:\\s*"), "")
    .trim()
