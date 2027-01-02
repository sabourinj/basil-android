package com.basil.grocyscanner.data

import android.content.SharedPreferences
import com.basil.grocyscanner.data.remote.ActAs

/**
 * How Basil reaches Gemini. On Basil Server, always through the server, which adds its own key
 * (/api/basil/gemini), so the admin decides who uses it; a key saved on this device is ignored
 * there. The server's way is there only when it lists "gemini" in /api/system/info for this user.
 * On grocy, which has no such thing, with a key saved on this device, straight to Google.
 */
sealed interface GeminiAccess {
    /** Where Gemini's v1beta API is, without a trailing slash. */
    val baseUrl: String

    /** The headers that sign the request in. */
    val headers: List<Pair<String, String>>

    data class OwnKey(val key: String) : GeminiAccess {
        override val baseUrl get() = GeminiClient.BASE_URL
        override val headers get() = listOf("x-goog-api-key" to key)
        override fun toString() = "OwnKey(…${key.takeLast(4)})"
    }

    data class Server(val serverUrl: String, val grocyApiKey: String) : GeminiAccess {
        override val baseUrl get() = serverUrl.trimEnd('/').removeSuffix("/api") + "/api/basil/gemini/v1beta"
        // Acting as someone else (Basil Server): Gemini is theirs to use, or not
        override val headers get() = listOfNotNull(
            "GROCY-API-KEY" to grocyApiKey,
            ActAs.headerFor(grocyApiKey)?.let { ActAs.HEADER to it },
        )
        override fun toString() = "Server($serverUrl)"
    }

    companion object {
        const val PREF_OWN_KEY = "GEMINI_KEY"
        const val PREF_ENABLED = "AI_ENABLED"
        // Set from /api/system/info each time Basil connects
        const val PREF_SERVER = "SERVER_GEMINI"
        // Set with it: connected to Basil Server rather than grocy
        const val PREF_BASIL_SERVER = "BASIL_SERVER"
        const val FEATURE = "gemini"
        // From Basil Server's /api/basil/me: false when an admin turned AI off for this user
        const val PREF_ALLOWED = "AI_ALLOWED"

        /** Basil Server's key on Basil Server, else this device's own, whether or not AI is switched on. */
        fun available(prefs: SharedPreferences): GeminiAccess? {
            // Not allowed: no key works, this device's own included
            if (!prefs.getBoolean(PREF_ALLOWED, true)) return null
            if (!prefs.getBoolean(PREF_BASIL_SERVER, false)) {
                return prefs.getString(PREF_OWN_KEY, null)?.trim()?.takeIf { it.isNotEmpty() }?.let { OwnKey(it) }
            }
            if (!prefs.getBoolean(PREF_SERVER, false)) return null
            val url = prefs.getString("API_URL", null)?.takeIf { it.isNotBlank() } ?: return null
            val token = prefs.getString("API_TOKEN", null)?.takeIf { it.isNotBlank() } ?: return null
            return Server(url, token)
        }

        /** What Gemini calls use: null while AI is switched off, or when there's no way to reach Gemini. */
        fun resolve(prefs: SharedPreferences): GeminiAccess? =
            if (prefs.getBoolean(PREF_ENABLED, false)) available(prefs) else null
    }
}
