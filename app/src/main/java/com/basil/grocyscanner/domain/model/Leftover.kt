package com.basil.grocyscanner.domain.model

import java.time.LocalDate

/** A leftover Basil just put in Grocy: its product's name, when it's due, and whether its label printed. */
data class LeftoverOutcome(
    val name: String,
    val due: LocalDate,
    val labelPrinted: Boolean,
    val productId: Int? = null,
)

/** A meal the Leftovers sheet suggests: its name, and its picture (a recipe's, a product's or a note's), if any. */
data class LeftoverMeal(
    val title: String,
    val imageUrl: String? = null,
)

object Leftovers {
    /**
     * The picture a new leftover takes: the meal's, when one of [meals] was picked ([custom]
     * off) and [name] is still its name. Null means the takeout box.
     */
    fun pictureFor(name: String, custom: Boolean, meals: List<LeftoverMeal>): String? {
        if (custom) return null
        return meals.firstOrNull { it.title.equals(name.trim(), ignoreCase = true) }?.imageUrl?.takeIf { it.isNotBlank() }
    }

    /** The meals' entries as suggestions: one per name, keeping the first picture found for it. */
    fun mealsFrom(entries: List<MealPlanEntry>): List<LeftoverMeal> =
        entries.map { it.title.trim() to it.imageUrl }
            .filter { it.first.isNotEmpty() }
            .groupBy { it.first.lowercase() }
            .values
            .map { same -> LeftoverMeal(same.first().first, same.firstNotNullOfOrNull { it.second }) }

    /** How many days leftovers can be good for, and where the pick starts. */
    val DAYS = 1..7
    const val DEFAULT_DAYS = 3

    /** The note on a leftover's stock entry, which a label can show in place of "Purchased". */
    const val STOCK_NOTE = "Leftover"

    /**
     * Leftovers in stock that are still good on [day] (no date counts as good), one per
     * product, soonest due first, leaving out any whose name is in [planned].
     */
    fun stillGood(items: List<InventoryItem>, day: LocalDate, planned: Collection<String> = emptyList()): List<InventoryItem> {
        val plannedNames = planned.map { it.trim().lowercase() }.toSet()
        return items
            .filter { it.leftover && it.quantity > 0 && it.name.trim().lowercase() !in plannedNames }
            .filter { item -> dueDate(item)?.let { !it.isBefore(day) } ?: true }
            .groupBy { it.productKey }
            .values
            .map { rows -> rows.minByOrNull { dueDate(it) ?: LocalDate.MAX } ?: rows.first() }
            .sortedWith(compareBy<InventoryItem> { dueDate(it) ?: LocalDate.MAX }.thenBy { it.name.lowercase() })
    }

    /**
     * The leftovers already planned in [days], for [stillGood]'s planned: notes from [today] on, as both apps
     * plan a leftover. Not recipes or products: a leftover is named after the meal it came from, so tonight's
     * dinner would otherwise hide its own leftovers. Not school meals either.
     */
    fun plannedIn(days: List<MealPlanDay>, today: LocalDate): List<String> =
        days.filter { !it.date.isBefore(today) }
            .flatMap { day -> day.sections.flatMap { it.entries } }
            .filter { it.kind == MealPlanKind.NOTE && !it.school }
            .map { it.title }

    fun dueDate(item: InventoryItem): LocalDate? =
        ExpirationHelper.normalizeIsoDate(item.bestBeforeDate)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    /**
     * [wanted], or with the date (then a number) after it when a product already has that
     * name and names must be unique (grocy). Where the server allows products to share a
     * name ([duplicateNames], Basil Server's duplicate_names), always [wanted].
     */
    fun uniqueName(wanted: String, taken: Collection<String>, today: LocalDate, duplicateNames: Boolean = false): String {
        if (duplicateNames) return wanted
        val names = taken.map { it.trim().lowercase() }.toSet()
        if (wanted.lowercase() !in names) return wanted
        val dated = "$wanted (${today.format(java.time.format.DateTimeFormatter.ofPattern("MMM d", java.util.Locale.US))})"
        if (dated.lowercase() !in names) return dated
        return (2..99).map { "$dated $it" }.firstOrNull { it.lowercase() !in names } ?: "$dated ${System.currentTimeMillis()}"
    }
}
