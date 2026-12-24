package com.basil.grocyscanner.data

import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The menu's order, which each user sets by tapping and holding a tab. Ids are Basil Web's: "scan",
 * "stock", "plan", "shop", "recipes", "chores", "entity/3". On Basil Server (nav_order) the order is
 * the user's, kept by the server, so it follows them to every device; this device keeps a copy for
 * offline starts. On grocy it's this device's alone. The first [BAR] are the tab bar's, the rest
 * are on More.
 */
object NavOrder {
    const val PREF = "NAV_ORDER"
    const val BAR = 4

    private val _ids = MutableStateFlow<List<String>>(emptyList())
    val ids: StateFlow<List<String>> = _ids.asStateFlow()

    /** Saves to Basil Server, when it keeps the order; true when it took it. */
    @Volatile var serverSave: (suspend (List<String>) -> Boolean)? = null

    /** Reads the order again from Basil Server, when it keeps it (Sync now). */
    @Volatile var resync: (suspend () -> Unit)? = null

    fun load(prefs: SharedPreferences) {
        _ids.value = decode(prefs.getString(PREF, null))
    }

    /** Keeps [ids] on this device; [save] then sends them to the server, if it keeps them. */
    fun set(prefs: SharedPreferences, ids: List<String>) {
        _ids.value = ids
        prefs.edit { putString(PREF, encode(ids)) }
    }

    suspend fun save(prefs: SharedPreferences, ids: List<String>): Boolean {
        set(prefs, ids)
        return serverSave?.invoke(ids) ?: true
    }

    /**
     * [items] in [order]. Items the order doesn't name (a new custom entity, say) come last, in
     * their own order; ids for items not shown are skipped.
     */
    fun <T> arrange(items: List<T>, order: List<String>, id: (T) -> String): List<T> {
        // Activity was Recently added ("recent") before: an order saved then keeps its place
        val ids = order.map { if (it == "recent") "activity" else it }
        return items.withIndex()
            .sortedBy { (i, item) -> ids.indexOf(id(item)).takeIf { it >= 0 } ?: (ids.size + i) }
            .map { it.value }
    }

    fun encode(ids: List<String>): String = ids.joinToString("\n")
    fun decode(raw: String?): List<String> = raw?.split("\n")?.filter { it.isNotBlank() }.orEmpty()
}
