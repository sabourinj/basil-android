package com.basil.grocyscanner.notifications

/**
 * Takes turns among the items a stock alert could lead with, so the same few don't lead it every
 * day. Items not yet shown this round come first, most urgent first; items already shown fill any
 * room left. Once every item has had its turn a new round begins, and what filled in this time
 * counts as already shown in it.
 */
object AlertRotation {
    data class Turn(
        /** [keys] reordered: this turn's items first. */
        val order: List<String>,
        /** What to remember as shown this round, for the next alert. */
        val shown: Set<String>,
    )

    /**
     * [keys] are the qualifying items, most urgent first, [shown] what earlier alerts this round
     * led with, and [slots] how many this alert shows.
     */
    fun next(keys: List<String>, shown: Set<String>, slots: Int): Turn {
        val distinct = keys.distinct()
        val (fresh, seen) = distinct.partition { it !in shown }
        val order = fresh + seen
        val featured = order.take(slots.coerceAtLeast(0))
        // Items that no longer qualify drop out of the round
        val nowShown = (shown intersect distinct.toSet()) + featured
        val nextShown = if (nowShown.containsAll(distinct)) {
            // Round complete: the ones that filled in have already had their turn in the next one
            featured.filter { it !in fresh }.toSet()
        } else {
            nowShown
        }
        return Turn(order = order, shown = nextShown)
    }
}
