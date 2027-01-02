package com.basil.grocyscanner.domain.model

import java.text.Normalizer

/**
 * How Stock's search matches a product, shared with Shop's Add item and the plan's Add sheet
 * (through [StockGroup.suggest]): every word typed is in the product's name, brand (Basil
 * Server's; grocy has none), group, location, barcode or notes. Both sides are [fold]ed first, so
 * "annie chuns" finds "Annie Chun's" and "creme" finds "Crème", as on web and iOS.
 */
object ProductSearch {

    private val marks = Regex("\\p{M}+")
    private val apostrophes = Regex("['\u2018\u2019\u02BC`\u00B4]")
    private val spaces = Regex("\\s+")

    /** Lower case, with accents and apostrophes dropped. */
    fun fold(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFKD).replace(marks, "").replace(apostrophes, "")

    /** The folded words of [query]; none when it's blank. */
    fun words(query: String): List<String> = fold(query).split(spaces).filter { it.isNotEmpty() }

    fun matches(item: InventoryItem, query: String): Boolean {
        val words = words(query)
        if (words.isEmpty()) return true
        val hay = fold(
            listOfNotNull(
                item.name, item.brand, item.effectiveCategoryName, item.effectiveLocationName, item.barcode, item.notes,
            ).joinToString(" "),
        )
        return words.all { hay.contains(it) }
    }
}
