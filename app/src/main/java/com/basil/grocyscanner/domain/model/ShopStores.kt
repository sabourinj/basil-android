package com.basil.grocyscanner.domain.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** A store: grocy's shopping location, which a product names as its default store. */
data class ShopStore(val id: Int, val name: String)

/**
 * Shop's store filter: only what comes from the stores picked, by each product's default store.
 * Products without one, and notes (which have no product), come under "No store". Any of the
 * stores picked. It works on the list already read, so offline too, and this device keeps it for
 * every shopping list, as Basil Web keeps it in the browser.
 *
 * Stores are keyed by id as text, and No store by [NONE], as Basil Web keeps them.
 */
object ShopStoreFilter {
    const val NONE = "none"
    const val NONE_LABEL = "No store"

    /** The key [item] files under: its product's store, or [NONE]. */
    fun keyOf(item: ShoppingListItem): String = item.storeId?.toString() ?: NONE

    /** The stores picked that still exist; a store deleted since drops out of the filter. */
    fun active(saved: Set<String>, stores: List<ShopStore>): Set<String> =
        saved.filterTo(LinkedHashSet()) { it == NONE || stores.any { s -> s.id.toString() == it } }

    /** The [items] from the stores [picked], in their order; all of them when none is picked. */
    fun apply(items: List<ShoppingListItem>, picked: Set<String>): List<ShoppingListItem> =
        if (picked.isEmpty()) items else items.filter { keyOf(it) in picked }

    /** Whether the filter is offered: once any item has a store, or while it's on. */
    fun offered(items: List<ShoppingListItem>, picked: Set<String>): Boolean =
        picked.isNotEmpty() || items.any { it.storeId != null }

    /**
     * What the filter offers for [items]: their stores A to Z, then No store. Ones [picked] stay
     * while they're picked, so they can be unpicked.
     */
    fun choices(items: List<ShoppingListItem>, picked: Set<String>, stores: List<ShopStore>): List<String> {
        val keys = items.map(::keyOf).toSet() + picked
        return stores.sortedBy { it.name.lowercase() }.map { it.id.toString() }.filter { it in keys } +
            listOfNotNull(NONE.takeIf { it in keys })
    }

    fun name(key: String, stores: List<ShopStore>): String =
        if (key == NONE) NONE_LABEL else stores.firstOrNull { it.id.toString() == key }?.name.orEmpty()

    /** What the filter reads as on its chip: "Costco, No store", or "Costco, Aldi +1". */
    fun summary(picked: Set<String>, stores: List<ShopStore>): String {
        val names = choices(emptyList(), picked, stores).map { name(it, stores) }
        return if (names.size > 2) names.take(2).joinToString(", ") + " +${names.size - 2}" else names.joinToString(", ")
    }

    // ---- kept on the device as Basil Web keeps it: a JSON array of keys, ["3", "none"]

    fun encode(picked: Set<String>): String = JsonArray(picked.map { JsonPrimitive(it) }).toString()

    fun decode(saved: String?): Set<String> {
        val array = saved?.takeIf { it.isNotBlank() }?.let { runCatching { Json.parseToJsonElement(it) as? JsonArray }.getOrNull() } ?: return emptySet()
        return array.mapNotNullTo(LinkedHashSet()) { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
    }
}
