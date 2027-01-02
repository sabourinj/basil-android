package com.basil.grocyscanner.domain.model

import java.time.LocalDate
import java.time.LocalTime

/** One week of Grocy's meal planner, every day present even when nothing is planned. */
data class MealPlanWeek(
    val start: LocalDate,
    val days: List<MealPlanDay>,
    // Grocy's named meal plan sections (Breakfast, Dinner...), in its order: user config
    val sections: List<MealPlanSection> = emptyList(),
    // The day before [start], read for its meals nobody marked done
    val dayBefore: MealPlanDay? = null,
    // School meals (Basil Server's school menu) hidden for their day, which can be shown again
    val hiddenSchool: List<HiddenSchoolMeal> = emptyList(),
) {
    /** The school meal hidden on [date] in [sectionId], if one is. */
    fun hiddenSchoolMeal(date: LocalDate, sectionId: Int?): HiddenSchoolMeal? =
        sectionId?.let { id -> hiddenSchool.firstOrNull { it.date == date && it.sectionId == id } }

    val mealCount: Int get() = days.sumOf { day -> day.sections.sumOf { it.entries.size } }

    /** The day before's meals that aren't marked done. */
    val unfinishedBefore: List<MealPlanEntry>
        get() = dayBefore?.sections.orEmpty().flatMap { it.entries }.filter { !it.done && !it.school }

    /**
     * The first meal from [today] on with nothing planned: a section of a day, or a whole
     * empty day when Grocy has no sections. Today's meals that are over ([mealIsOver]) are skipped.
     */
    fun nextOpenMeal(today: LocalDate, now: LocalTime): MealSlot? = openMeals(today, now).firstOrNull()

    /** Every meal [nextOpenMeal] could give, in order: the first, then the next, and so on. */
    fun openMeals(today: LocalDate, now: LocalTime): Sequence<MealSlot> = sequence {
        days.filter { !it.date.isBefore(today) }.forEach { day ->
            if (sections.isEmpty()) {
                if (day.isEmpty) yield(MealSlot(day.date, null))
                return@forEach
            }
            sections.forEach { section ->
                val past = mealIsOver(day.date, section.timeInfo, today, now, sections)
                val planned = day.sections.any { it.id == section.id && it.entries.isNotEmpty() }
                // A meal period that isn't suggested isn't offered to fill
                if (section.suggest && !past && !planned) yield(MealSlot(day.date, section))
            }
        }
    }

    /**
     * What was planned for the last two meals that have begun, for naming their leftovers:
     * today's latest sections whose time has come (or, with no time, with something marked
     * done), reaching back to yesterday's last meals as needed. Only meals with anything in
     * them count. Empty when neither day is in this week.
     */
    fun lastMealEntries(today: LocalDate, now: LocalTime): List<MealPlanEntry> {
        val todays = days.firstOrNull { it.date == today }
        val yesterday = today.minusDays(1)
        val yesterdays = days.firstOrNull { it.date == yesterday } ?: dayBefore?.takeIf { it.date == yesterday }
        val begun = todays?.sections.orEmpty().filter { section ->
            val time = section.timeInfo?.let(::parseMealTime)
            if (time != null) !now.isBefore(time) else section.entries.any { it.done }
        }
        // A school meal is eaten at school: nothing comes home to save
        return (begun.asReversed() + yesterdays?.sections.orEmpty().asReversed())
            .map { section -> section.entries.filter { !it.school } }
            .filter { it.isNotEmpty() }
            .take(2)
            .flatten()
    }
}

/**
 * The time from which today's meals are current: the meal under way (the latest whose time
 * has come) and the one before it. Two meals at the same time are two meals, so both are
 * current and the one before them is over. Null while fewer than two of today's meals have begun.
 */
fun currentMealsFrom(sections: List<MealPlanSection>, now: LocalTime): LocalTime? =
    sections.mapNotNull { it.timeInfo?.let(::parseMealTime) }
        .filter { !now.isBefore(it) }
        .sortedDescending()
        .getOrNull(1)

/**
 * Whether a meal is over, to show faded and stop taking meals: any meal of an earlier day, or
 * one of today's older than the meal under way and the one before it ([currentMealsFrom]).
 * Those two stay at full strength, like the meals still to come.
 */
fun mealIsOver(date: LocalDate, timeInfo: String?, today: LocalDate, now: LocalTime, sections: List<MealPlanSection>): Boolean {
    if (date.isBefore(today)) return true
    if (date.isAfter(today)) return false
    val time = timeInfo?.let(::parseMealTime) ?: return false
    val from = currentMealsFrom(sections, now) ?: return false
    return time.isBefore(from)
}

/** A meal with nothing in it yet: [section] of [date], or the whole day when null. */
data class MealSlot(val date: LocalDate, val section: MealPlanSection?)

// Grocy's time info is free text; "18:00", "6:30 pm" and "7pm" all read as a time
internal fun parseMealTime(text: String): LocalTime? {
    val match = Regex("""(\d{1,2})(?::(\d{2}))?\s*([ap])?\.?m?\b""", RegexOption.IGNORE_CASE).find(text) ?: return null
    var hour = match.groupValues[1].toInt()
    val minute = match.groupValues[2].ifEmpty { "0" }.toInt()
    val half = match.groupValues[3].lowercase()
    // A bare number with no minutes or am/pm isn't a time
    if (match.groupValues[2].isEmpty() && half.isEmpty()) return null
    if (half == "p" && hour < 12) hour += 12
    if (half == "a" && hour == 12) hour = 0
    if (hour > 23 || minute > 59) return null
    return LocalTime.of(hour, minute)
}

data class MealPlanDay(
    val date: LocalDate,
    // In Grocy's section order; a null section holds entries without one
    val sections: List<MealPlanSectionEntries>,
) {
    val isEmpty: Boolean get() = sections.isEmpty()
}

data class MealPlanSectionEntries(
    val name: String?,
    // Grocy's section id; null holds entries without a named section
    val id: Int? = null,
    val timeInfo: String?,
    val entries: List<MealPlanEntry>,
)

data class MealPlanSection(
    val id: Int,
    val name: String,
    val timeInfo: String?,
    // Basil Server's meal_suggest: off, Plan doesn't offer to fill it when it's open (snacks, desserts)
    val suggest: Boolean = true,
)

enum class MealPlanKind { RECIPE, PRODUCT, NOTE }

/** A school meal hidden for its day: what the school serves then, in [sectionId]. */
data class HiddenSchoolMeal(val date: LocalDate, val sectionId: Int, val note: String)

data class MealPlanEntry(
    val id: Int,
    val kind: MealPlanKind,
    val title: String,
    // Servings for a recipe, amount and unit for a product, the note's own text is the title
    val detail: String?,
    val imageUrl: String?,
    // Recipes only: how many ingredients stock can't cover; 0 is everything on hand, null unknown
    val missingCount: Int?,
    val done: Boolean,
    // A note's Instructions userfield, e.g. a meal idea's steps
    val instructions: String? = null,
    // The AI Generated userfield: Basil's meal ideas (Gemini) came up with it
    val aiGenerated: Boolean = false,
    // Where it is in the plan, for moving it
    val day: LocalDate? = null,
    val sectionId: Int? = null,
    // Products only: which one, for whether it's still in stock
    val productId: Int? = null,
    // Recipes only: which one, to open its card when the meal is tapped
    val recipeId: Int? = null,
    // How much of it the meal takes in its stock unit; null when it's planned in another unit
    val stockNeeded: Double? = null,
    // From the school's menu (Basil Server): it stays on the school's day, and is hidden, not deleted
    val school: Boolean = false,
    // A school meal's school's users (Basil Server), each having it or not
    val kids: List<SchoolKid> = emptyList(),
    // Notes only: a planned leftover, linked to its product (productId) or named after a leftover
    val leftover: Boolean = false,
) {
    /**
     * A planned product against [stock] (Basil's stock rows, a row per location): enough, only
     * some, or none. Null for recipes and notes, and when the product isn't in [stock] at all.
     */
    fun productStock(stock: List<InventoryItem>): ProductStock? {
        if (kind != MealPlanKind.PRODUCT) return null
        val key = productId?.toString() ?: return null
        val rows = stock.filter { it.productKey == key }.takeIf { it.isNotEmpty() } ?: return null
        val group = StockGroup(rows)
        return when {
            group.isOutOfStock -> ProductStock.Out
            stockNeeded != null && group.quantity < stockNeeded -> ProductStock.Some(group.quantity, group.unit)
            else -> ProductStock.Enough
        }
    }

    /**
     * A leftover already, by [stock] (Basil's stock rows): a leftover product, or a note named after one (as
     * a leftover is planned). Not a recipe: a leftover is named after the meal it came from. Not a school meal.
     */
    fun isLeftover(stock: List<InventoryItem>): Boolean = when {
        school -> false
        kind == MealPlanKind.PRODUCT -> productId?.toString()?.let { key -> stock.any { it.productKey == key && it.leftover } } ?: false
        kind == MealPlanKind.NOTE -> leftover || productId != null ||
            title.trim().lowercase().let { t -> t.isNotEmpty() && stock.any { it.leftover && it.name.trim().lowercase() == t } }
        else -> false
    }
}

/** Whether stock covers a planned product. */
sealed interface ProductStock {
    data object Enough : ProductStock
    data class Some(val have: Int, val unit: String) : ProductStock
    data object Out : ProductStock
}

/** Something to put on the plan: a recipe, a product (linked to it), or a note. */
sealed interface MealPlanAddition {
    val title: String

    data class Recipe(val recipeId: Int, val servings: Double, override val title: String) : MealPlanAddition

    data class Product(val productId: Int, val amount: Double, override val title: String) : MealPlanAddition

    /** A note; a leftover's is its name, linked to its [productId]. */
    data class Note(val text: String, val productId: Int? = null) : MealPlanAddition {
        override val title: String get() = text.trim()
    }
}

/** A meal idea made into a recipe by Basil Server. */
data class RecipeIdeaOutcome(
    val recipeId: Int,
    // Products made for ingredients to buy that no product matched
    val newProducts: List<String>,
    val pictureSaved: Boolean,
    // Pantry staples no product matched, left out of the recipe
    val leftOut: List<String> = emptyList(),
    // Ingredients no product matched, kept as text-only (an import, with recipe_text_ingredients)
    val notLinked: List<String> = emptyList(),
)

/** What made it into Grocy when a meal idea was planned. */
data class MealPlanIdeaOutcome(
    // In the Instructions userfield, or in the note on a Grocy without it
    val instructionsSaved: Boolean,
    val pictureSaved: Boolean,
)

/** One of a school's users on one of its meals: [on] when they're having it. */
data class SchoolKid(val id: Int, val name: String, val on: Boolean)
