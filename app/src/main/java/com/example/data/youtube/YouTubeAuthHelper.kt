package com.example.data.youtube

import android.webkit.CookieManager
import java.security.MessageDigest

/**
 * Manages real YouTube/Google WebView session cookies stored by Android's CookieManager
 * and computes standard SAPISIDHASH Authorization headers for authenticated Innertube requests.
 * No passwords or raw cookies are ever persisted in DataStore or logged.
 */
object YouTubeAuthHelper {
    private const val YOUTUBE_ORIGIN = "https://www.youtube.com"
    private const val MOBILE_YOUTUBE_ORIGIN = "https://m.youtube.com"

    fun hasSessionCookies(): Boolean {
        val cookies = getCookieMap()
        return cookies.containsKey("SAPISID") ||
            cookies.containsKey("__Secure-3PAPISID") ||
            cookies.containsKey("__Secure-1PAPISID") ||
            cookies.containsKey("LOGIN_INFO")
    }

    fun getCookieHeader(): String? {
        val cm = runCatching { CookieManager.getInstance() }.getOrNull() ?: return null
        val desktop = cm.getCookie(YOUTUBE_ORIGIN).orEmpty()
        val mobile = cm.getCookie(MOBILE_YOUTUBE_ORIGIN).orEmpty()
        return when {
            desktop.isNotBlank() && mobile.isNotBlank() && desktop != mobile -> mergeCookieStrings(desktop, mobile)
            desktop.isNotBlank() -> desktop
            mobile.isNotBlank() -> mobile
            else -> null
        }
    }

    fun buildAuthHeaders(): Map<String, String> {
        val cookieHeader = getCookieHeader() ?: return emptyMap()
        val cookies = parseCookieString(cookieHeader)
        val sapisid = cookies["SAPISID"]
            ?: cookies["__Secure-3PAPISID"]
            ?: cookies["__Secure-1PAPISID"]
            ?: return emptyMap()

        val timestamp = System.currentTimeMillis() / 1000L
        val authParts = mutableListOf<String>()
        authParts += "SAPISIDHASH ${timestamp}_${sha1("$timestamp $sapisid $YOUTUBE_ORIGIN")}"
        cookies["__Secure-1PAPISID"]?.let { p1 ->
            authParts += "SAPISID1PHASH ${timestamp}_${sha1("$timestamp $p1 $YOUTUBE_ORIGIN")}"
        }
        cookies["__Secure-3PAPISID"]?.let { p3 ->
            authParts += "SAPISID3PHASH ${timestamp}_${sha1("$timestamp $p3 $YOUTUBE_ORIGIN")}"
        }

        return mapOf(
            "Cookie" to cookieHeader,
            "Authorization" to authParts.joinToString(" "),
            "X-Goog-AuthUser" to "0",
            "X-Origin" to YOUTUBE_ORIGIN
        )
    }

    fun flushCookies() {
        runCatching { CookieManager.getInstance().flush() }
    }

    fun clearSessionCookies() {
        runCatching {
            val cm = CookieManager.getInstance()
            cm.removeAllCookies(null)
            cm.flush()
        }
    }

    private fun getCookieMap(): Map<String, String> =
        parseCookieString(getCookieHeader().orEmpty())

    private fun parseCookieString(raw: String): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        raw.split(';').forEach { part ->
            val idx = part.indexOf('=')
            if (idx > 0) {
                val key = part.substring(0, idx).trim()
                val value = part.substring(idx + 1).trim()
                if (key.isNotEmpty() && value.isNotEmpty()) {
                    map[key] = value
                }
            }
        }
        return map
    }

    private fun mergeCookieStrings(first: String, second: String): String {
        val merged = LinkedHashMap<String, String>()
        merged.putAll(parseCookieString(first))
        merged.putAll(parseCookieString(second))
        return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun sha1(input: String): String {
        val md = MessageDigest.getInstance("SHA-1")
        val bytes = md.digest(input.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            sb.append(String.format("%02x", b))
        }
        return sb.toString()
    }
}
