package com.basil.grocyscanner.data.remote

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Act as, as on Basil Web: an admin on Basil Server uses Basil as another user, with their access,
 * until they stop. Basil Server takes the user from the BASIL-ACT-AS header on every request (from
 * an admin only), so everything Basil sends to the server carries it: the API, pictures, Gemini
 * through the server and the background work. Alerts stop while acting: they're the admin's own.
 *
 * It belongs to the API key it was started with, so another server or sign-in never inherits it.
 */
object ActAs {
    const val HEADER = "BASIL-ACT-AS"
    // In Basil Server's /api/system/info features
    const val FEATURE = "act_as"

    private const val PREF_USER = "ACT_AS_USER"
    private const val PREF_KEY = "ACT_AS_KEY"
    private const val PREF_NAME = "ACT_AS_NAME"
    private const val PREF_BY = "ACT_AS_BY"

    /** Acting as [name] (user [userId]) for the admin [by], on the API key [keyId] stands for. */
    data class Session(val userId: Int, val keyId: String, val name: String, val by: String)

    /** Someone to act as: [label] as Basil Web lists them, with their username in [sub] when it differs. */
    data class Choice(val id: Int, val label: String, val sub: String?)

    private val _session = MutableStateFlow<Session?>(null)
    val session: StateFlow<Session?> = _session.asStateFlow()

    /** Whether Basil is acting as someone now. */
    val acting: Boolean get() = _session.value != null

    /** Picks up the acting that was going on when Basil last ran (at startup, before any request). */
    fun load(prefs: SharedPreferences) {
        _session.value = read(prefs)
    }

    fun read(prefs: SharedPreferences): Session? {
        val id = prefs.getInt(PREF_USER, 0).takeIf { it > 0 } ?: return null
        val key = prefs.getString(PREF_KEY, null)?.takeIf { it.isNotBlank() } ?: return null
        return Session(id, key, prefs.getString(PREF_NAME, null).orEmpty(), prefs.getString(PREF_BY, null).orEmpty())
    }

    /**
     * Acts as [userId] on requests signed with [apiKey]. Written at once (commit), since Basil
     * restarts straight after.
     */
    fun start(prefs: SharedPreferences, apiKey: String, userId: Int, name: String, by: String) {
        require(userId > 0) { "No user to act as" }
        val session = Session(userId, keyId(apiKey), name, by)
        prefs.edit()
            .putInt(PREF_USER, session.userId)
            .putString(PREF_KEY, session.keyId)
            .putString(PREF_NAME, session.name)
            .putString(PREF_BY, session.by)
            .commit()
        _session.value = session
    }

    /** Back to being yourself. */
    fun stop(prefs: SharedPreferences) {
        prefs.edit().remove(PREF_USER).remove(PREF_KEY).remove(PREF_NAME).remove(PREF_BY).commit()
        _session.value = null
    }

    /** The names as Basil Server gives them now (/api/admin/me), for the banner. */
    fun rename(prefs: SharedPreferences, name: String, by: String) {
        val now = _session.value ?: return
        if (now.name == name && now.by == by) return
        prefs.edit().putString(PREF_NAME, name).putString(PREF_BY, by).apply()
        _session.value = now.copy(name = name, by = by)
    }

    /** The user to act as on requests signed with [apiKey], or null to be the key's own user. */
    fun userIdFor(apiKey: String?): Int? {
        val now = _session.value ?: return null
        if (apiKey.isNullOrBlank()) return null
        return now.userId.takeIf { now.keyId == keyId(apiKey) }
    }

    /** The header's value for requests signed with [apiKey], or null for none. */
    fun headerFor(apiKey: String?): String? = userIdFor(apiKey)?.toString()

    /**
     * Who what's cached from the server belongs to: the API key's user (a hash of the key, as
     * before), or the user it acts as.
     */
    fun account(apiKey: String): String = keyId(apiKey) + (userIdFor(apiKey)?.let { "~as$it" } ?: "")

    /** As Basil Web offers it: on a server with [feature], to an admin, or to the admin acting (to stop). */
    fun offered(feature: Boolean, isAdmin: Boolean, actingBy: String?): Boolean =
        feature && (isAdmin || actingBy != null)

    /**
     * A user's name as /api/users gives it: their display name, else their first and last names (which
     * /api/admin/me leaves unjoined), else their username.
     */
    fun nameOf(user: BasilPublicUserDto): String =
        user.displayName?.trim()?.takeIf { it.isNotEmpty() }
            ?: listOfNotNull(user.firstName, user.lastName).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ").takeIf { it.isNotEmpty() }
            ?: user.username?.trim().orEmpty()

    /** Everyone but [myId], to act as, in the server's order. */
    fun choices(users: List<GrocyUserDto>, myId: Int?): List<Choice> =
        users.filter { it.id > 0 && it.id != myId }.map { user ->
            val username = user.username?.trim().orEmpty()
            val label = user.displayName?.trim()?.takeIf { it.isNotEmpty() } ?: username.ifEmpty { "User ${user.id}" }
            Choice(user.id, label, username.takeIf { it.isNotEmpty() && it != label })
        }

    /**
     * Whether Basil Server's answer to /api/admin/me, while acting, means it no longer lets this
     * key act: it refused (the user is gone, or the key's user is no longer an admin), or it
     * answered without anyone acting. Being offline isn't one: the acting stands.
     */
    fun refused(httpCode: Int?, actingBy: Boolean): Boolean = when {
        httpCode == null -> !actingBy
        else -> httpCode in 400..499
    }

    // The key stands for its user; only a hash of it is kept
    @Volatile private var memo: Pair<String, String>? = null

    fun keyId(apiKey: String): String {
        val clean = apiKey.trim()
        memo?.let { (key, id) -> if (key == clean) return id }
        val id = java.security.MessageDigest.getInstance("SHA-256").digest(clean.toByteArray())
            .take(8).joinToString("") { "%02x".format(it) }
        memo = clean to id
        return id
    }
}
