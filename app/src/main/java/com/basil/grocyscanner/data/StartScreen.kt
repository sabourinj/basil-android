package com.basil.grocyscanner.data

import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The menu item Basil opens on, which each user picks in Settings (Menu, Opens on) or by tapping an
 * icon while arranging the tab bar. Ids
 * are the menu's own ([NavOrder]): "stock", "recipes", "entity/3". On Basil Server (start_screen)
 * it's the user's, kept by the server, so it follows them to every device; this device keeps a
 * copy for offline starts. On grocy it's this device's alone. Null is the default: Scan.
 */
object StartScreen {
    const val PREF = "START_SCREEN"

    private val _id = MutableStateFlow<String?>(null)
    val id: StateFlow<String?> = _id.asStateFlow()

    // The server has answered, or there's no server to ask: the launch can pick its screen
    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    /** Saves to Basil Server, when it keeps the start screen; true when it took it. */
    @Volatile var serverSave: (suspend (String?) -> Boolean)? = null

    /** The start screen as last seen on this device, until the server answers. */
    fun load(prefs: SharedPreferences) {
        _id.value = prefs.getString(PREF, null)?.takeIf { it.isNotBlank() }
        _ready.value = false
    }

    fun markReady() {
        _ready.value = true
    }

    /** Keeps [id] on this device; [save] then sends it to the server, if it keeps it. */
    fun set(prefs: SharedPreferences, id: String?) {
        val clean = id?.takeIf { it.isNotBlank() }
        _id.value = clean
        prefs.edit { if (clean == null) remove(PREF) else putString(PREF, clean) }
    }

    suspend fun save(prefs: SharedPreferences, id: String?): Boolean {
        set(prefs, id)
        return serverSave?.invoke(id?.takeIf { it.isNotBlank() }) ?: true
    }

    /**
     * The item to open on launch: the one [saved] names, among the menu's [items], if this user may
     * open it. Null means the default (Scan): nothing saved, an item gone (a deleted custom entity,
     * a module turned off) or one [canOpen] refuses, and always for a scan-only user.
     */
    fun <T> choose(saved: String?, items: List<T>, id: (T) -> String, canOpen: (T) -> Boolean, scanOnly: Boolean): T? {
        if (scanOnly || saved.isNullOrBlank()) return null
        return items.firstOrNull { id(it) == saved }?.takeIf(canOpen)
    }
}
