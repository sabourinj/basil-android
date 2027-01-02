package com.basil.grocyscanner.domain.model

import java.time.LocalDate

/** How urgent a stock status reads: red, amber, green, or plain. */
enum class StockTone { RED, AMBER, GREEN, PLAIN }

/** One thing worth saying about a product on the Stock list, most urgent kinds first. */
data class StockStatus(val kind: Kind, val text: String) {
    enum class Kind(val tone: StockTone) {
        DO_NOT_BUY(StockTone.RED),
        OUT_OF_STOCK(StockTone.RED),
        // Expired, overdue or due today
        DUE(StockTone.RED),
        DUE_SOON(StockTone.AMBER),
        LOW_STOCK(StockTone.AMBER),
        OPENED(StockTone.GREEN),
        LEFTOVER(StockTone.PLAIN),
    }

    val tone: StockTone get() = kind.tone
}

/**
 * What the Stock list's List, Grid and Tiles views show beside a product, the same in Basil Web,
 * Android and iOS: one status at a time, so every card in a view stays the same size.
 */
object StockCards {
    // Tiles are at least this wide, as Basil Web's minmax(160px, 1fr)
    private const val TILE_MIN_DP = 160

    /**
     * Every status [group] has, most urgent first: Do not buy, Out of stock, due (or past it), due
     * soon, Low stock, Opened, Leftover. The due ones use the card's usual words: the lifespan's when
     * there's a purchase date too, else the plain expiry label. Only stock due within [soonDays] counts.
     */
    fun statuses(group: StockGroup, soonDays: Int, today: LocalDate = LocalDate.now()): List<StockStatus> = buildList {
        if (group.doNotBuy) add(StockStatus(StockStatus.Kind.DO_NOT_BUY, "Do not buy"))
        if (group.isOutOfStock) add(StockStatus(StockStatus.Kind.OUT_OF_STOCK, "Out of stock"))
        due(group, soonDays, today)?.let(::add)
        if (group.isLowStock && !group.isOutOfStock) add(StockStatus(StockStatus.Kind.LOW_STOCK, "Low stock"))
        if (group.openedQuantity > 0) {
            add(StockStatus(StockStatus.Kind.OPENED, if (group.openedQuantity > 1) "${group.openedQuantity} opened" else "Opened"))
        }
        if (group.primary.leftover) add(StockStatus(StockStatus.Kind.LEFTOVER, "Leftover"))
    }

    // The due status: red on or past the date, amber within [soonDays], none further out or with no date
    private fun due(group: StockGroup, soonDays: Int, today: LocalDate): StockStatus? {
        val (days, text) = dueLabel(group, today, soonDays) ?: return null
        if (days > soonDays.coerceIn(0, 365)) return null
        return StockStatus(if (days <= 0) StockStatus.Kind.DUE else StockStatus.Kind.DUE_SOON, text)
    }

    // Days to the soonest due date of what's in stock, and the card's usual words for it
    private fun dueLabel(group: StockGroup, today: LocalDate, soonDays: Int): Pair<Int, String>? {
        if (group.quantity <= 0) return null
        val row = group.soonestDue ?: return null
        val todayMillis = today.atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val days = ExpirationHelper.daysUntilExpiration(row.bestBeforeDate, todayMillis) ?: return null
        val lifespan = LifespanState.compute(row.purchasedDate, row.bestBeforeDate, soonDays, today)
        return days to (lifespan?.label ?: ExpirationHelper.formatExpirationLabel(days))
    }

    /** A due date further out than [soonDays], in words ("Due in 335 days"); null when there's none. */
    fun laterDue(group: StockGroup, soonDays: Int, today: LocalDate = LocalDate.now()): String? =
        dueLabel(group, today, soonDays)?.takeIf { it.first > soonDays.coerceIn(0, 365) }?.second

    /**
     * Whether what's in stock has a due date, so its card draws the lifespan track. A product that never
     * expires has none: no date, grocy's 2999-12-31, or a new product's 0 default due days (which
     * basil-server books as 2999-12-31). [StockGroup.soonestDue] already leaves those out.
     */
    fun hasDueDate(group: StockGroup): Boolean = group.quantity > 0 && group.soonestDue != null

    /**
     * Whether a row of Grid cards or Tiles keeps the track's height: when any of them has a due date, so
     * the row stays one height. A row with none leaves the space out, as Basil Web's grid does.
     */
    fun rowKeepsTrackSpace(row: List<StockGroup>): Boolean = row.any(::hasDueDate)

    /** Grid's chips: the first status, and "+N" for how many more there are (null when none). */
    fun more(statuses: List<StockStatus>): String? = (statuses.size - 1).takeIf { it > 0 }?.let { "+$it" }

    // Joined by " · ", the first as it is and the rest starting small: "6 days overdue · opened"
    private fun words(texts: List<String>): String? = texts
        .mapIndexed { i, text -> if (i == 0) text else text.replaceFirstChar { it.lowercase() } }
        .joinToString(" · ")
        .takeIf { it.isNotEmpty() }

    /**
     * A row's right-hand line: the statuses in words ("6 days overdue · opened"), then a due date
     * further out ([laterDue]), or "No date" when there's nothing to say. It takes the first status's colour.
     */
    fun rowLine(statuses: List<StockStatus>, laterDue: String?): String =
        words(statuses.map { it.text } + listOfNotNull(laterDue)) ?: "No date"

    /** A tile's last line: where it is, then the statuses after the first (which sits on the picture). */
    fun tileLine(locations: String?, statuses: List<StockStatus>): String =
        (listOfNotNull(locations?.takeIf { it.isNotBlank() }) + statuses.drop(1).map { it.text }).joinToString(" · ")

    /**
     * How many columns [view] has across [widthDp] of room: rows in one, cards in two from 700dp up
     * (as a custom list's), tiles as many at least 160dp wide as fit.
     */
    fun columns(view: EntityView, widthDp: Int, gapDp: Int = 12): Int = when (view) {
        EntityView.TILES -> ((widthDp + gapDp) / (TILE_MIN_DP + gapDp)).coerceAtLeast(1)
        else -> EntityView.columns(view, widthDp, gapDp)
    }
}
