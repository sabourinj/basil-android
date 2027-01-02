package com.basil.grocyscanner.domain.model

/**
 * Where a new product goes when nothing chooses one (a scan, a lookup, produce, a leftover):
 * the same rule in Basil Web and iOS.
 *
 * 1. The user's "Default location for new products" (grocy's product_presets_location_id),
 *    when it's set and the location still exists.
 * 2. Produce only: the first location, by id, named like a fridge.
 * 3. A location named Default.
 * 4. The first location added (the lowest id), never the first by name.
 */
object NewProductLocation {

    /** Grocy's per-user setting that holds it; -1 is unset. */
    const val SETTING = "product_presets_location_id"

    /** [locations] as (id, name); null when there are none. */
    fun pick(locations: List<Pair<Int, String>>, presetId: Int?, produce: Boolean): Int? {
        if (locations.isEmpty()) return null
        if (presetId != null && presetId > 0 && locations.any { it.first == presetId }) return presetId
        val byId = locations.sortedBy { it.first }
        if (produce) {
            byId.firstOrNull { isFridge(it.second) }?.let { return it.first }
        }
        byId.firstOrNull { it.second.trim().equals("Default", ignoreCase = true) }?.let { return it.first }
        return byId.first().first
    }

    fun isFridge(name: String): Boolean =
        name.contains("fridge", ignoreCase = true) || name.contains("refrigerator", ignoreCase = true)

    /** The setting as the server gives it ("5", "5.0", "-1", blank): a location id, or null for unset. */
    fun parsePreset(raw: String?): Int? =
        raw?.trim()?.toDoubleOrNull()?.toInt()?.takeIf { it > 0 }
}
