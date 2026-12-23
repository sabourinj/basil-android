package com.basil.grocyscanner.data

import android.content.SharedPreferences
import com.basil.grocyscanner.data.remote.ActAs

/**
 * How Basil reaches Gemini: with a key saved on this device, straight to Google, or through
 * Basil Server, which adds its own key (/api/basil/gemini). The server's way is there only when
 * the server lists "gemini" in /api/system/info for this user; grocy never does.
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
        const val FEATURE = "gemini"
        // From Basil Server's /api/basil/me: false when an admin turned AI off for this user
        const val PREF_ALLOWED = "AI_ALLOWED"

        /** This device's own key, else the server's, whether or not AI is switched on. */
        fun available(prefs: SharedPreferences): GeminiAccess? {
            // Not allowed: no key works, this device's own included
            if (!prefs.getBoolean(PREF_ALLOWED, true)) return null
            prefs.getString(PREF_OWN_KEY, null)?.trim()?.takeIf { it.isNotEmpty() }?.let { return OwnKey(it) }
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
