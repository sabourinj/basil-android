package com.basil.grocyscanner.notifications

/**
 * Which due-soon items the last expiring alert told the user about, and at what stage, so the
 * same oldest item doesn't come back every check. An item is new to the alert when it first
 * comes due, and again each time it moves on a stage: due soon, due today, expired.
 */
object ExpiringAlertMemory {
    /** One item at one stage; [itemId] is its stock row, so a new purchase counts as new. */
    fun key(itemId: String, bestBefore: String?, daysUntil: Int): String {
        val stage = when {
            daysUntil < 0 -> "expired"
            daysUntil == 0 -> "today"
            else -> "soon"
        }
        return "$itemId|${bestBefore.orEmpty()}|$stage"
    }

    /** One low product at one stage: running low, or out of stock. */
    fun lowStockKey(productKey: String, outOfStock: Boolean): String =
        "$productKey|${if (outOfStock) "out" else "low"}"

    /** Whether to alert: something in [current] wasn't in the [previous] alert. */
    fun shouldAlert(previous: Set<String>, current: Set<String>): Boolean = (current - previous).isNotEmpty()
}
