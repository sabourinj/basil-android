package com.basil.grocyscanner.domain.model

/** How the Stock list is ordered, picked in Settings. */
enum class StockSort(val label: String, val description: String) {
    // What needs attention first: due soon, then running low, then the newest buys
    SMART("Needs attention", "Expiring soon, then low stock, then the rest by purchase date"),
    DUE("Due date", "Soonest due first; no date last"),
    PURCHASED("Purchase date", "Most recently bought first"),
    NAME("Name", "A to Z"),
    ;

    /**
     * [groups] in this order. [soonDays] is what counts as expiring soon; [todayMillis] is
     * today, for working out how many days each has left.
     */
    fun arrange(
        groups: List<StockGroup>,
        soonDays: Int,
        todayMillis: Long = System.currentTimeMillis(),
    ): List<StockGroup> {
        val byName = compareBy<StockGroup> { it.primary.name.lowercase() }
        fun daysLeft(group: StockGroup): Int? =
            group.soonestDue?.let { ExpirationHelper.daysUntilExpiration(it.bestBeforeDate, todayMillis) }
        // Newest purchase first; Grocy's dates sort as text, and a row without one goes last
        val newestFirst = compareByDescending<StockGroup> { group ->
            group.rows.mapNotNull { ExpirationHelper.normalizeIsoDate(it.purchasedDate) }.maxOrNull() ?: ""
        }
        return when (this) {
            SMART -> {
                fun tier(group: StockGroup): Int {
                    val days = daysLeft(group)
                    return when {
                        group.quantity > 0 && days != null && days <= soonDays -> 0
                        group.isLowStock -> 1
                        else -> 2
                    }
                }
                groups.sortedWith(
                    compareBy<StockGroup> { tier(it) }
                        .thenComparator { a, b ->
                            when (tier(a)) {
                                // Expiring: the soonest first
                                0 -> compareValues(daysLeft(a), daysLeft(b))
                                // Low: the furthest under its minimum first
                                1 -> compareValues(a.shortfall, b.shortfall).let { -it }
                                else -> newestFirst.compare(a, b)
                            }
                        }
                        .then(byName),
                )
            }
            DUE -> groups.sortedWith(compareBy<StockGroup, Int?>(nullsLast()) { group -> daysLeft(group) }.then(byName))
            PURCHASED -> groups.sortedWith(newestFirst.then(byName))
            NAME -> groups.sortedWith(byName)
        }
    }

    companion object {
        val DEFAULT = SMART

        fun fromName(name: String?): StockSort = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/** How far the product is below its minimum stock; 0 when it isn't. */
private val StockGroup.shortfall: Int
    get() = if (isLowStock) primary.restockAmount else 0
