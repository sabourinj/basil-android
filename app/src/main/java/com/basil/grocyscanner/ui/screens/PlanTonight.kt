package com.basil.grocyscanner.ui.screens

import com.basil.grocyscanner.domain.model.MealPlanEntry
import com.basil.grocyscanner.domain.model.MealPlanSection
import com.basil.grocyscanner.domain.model.MealPlanWeek
import com.basil.grocyscanner.domain.model.mealIsOver
import com.basil.grocyscanner.domain.model.parseMealTime
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime

/** One meal of one day: where a dragged meal can go. A null section is the day's meals without one. */
internal data class MealPeriod(val date: LocalDate, val sectionId: Int?)

/**
 * The meal Plan leads with today. [section] is null when Grocy has no meals of the day: then it's
 * the whole day. [underWay] says it's the meal under way, not the next one.
 */
internal data class FocusMeal(val section: MealPlanSection?, val underWay: Boolean)

/**
 * The meal under way (the latest whose time has come; of two at the same time, the later in
 * Grocy's order), until now is nearer the next meal's time than its own. Then, as before the
 * first meal, the next one.
 */
internal fun focusMeal(sections: List<MealPlanSection>, now: LocalTime): FocusMeal {
    if (sections.isEmpty()) return FocusMeal(null, underWay = false)
    val timed = sections.mapIndexedNotNull { i, s -> s.timeInfo?.let(::parseMealTime)?.let { Triple(i, s, it) } }
    val current = timed.filter { !now.isBefore(it.third) }
        .maxWithOrNull(compareBy<Triple<Int, MealPlanSection, LocalTime>> { it.third }.thenBy { it.first })
    val next = timed.filter { it.third.isAfter(now) }
        .minWithOrNull(compareBy<Triple<Int, MealPlanSection, LocalTime>> { it.third }.thenBy { it.first })
    if (current != null) {
        val since = Duration.between(current.third, now)
        val until = next?.let { Duration.between(now, it.third) }
        if (until == null || since <= until) return FocusMeal(current.second, underWay = true)
    }
    return FocusMeal(next?.second ?: sections.first(), underWay = false)
}

/**
 * A meal of a day on its compact card: what's planned in it, or nothing ([entries] empty) when it's
 * still to come and open to add to or drop on. [past] meals are faded and take no drop.
 */
internal data class DayMeal(
    val period: MealPeriod,
    val section: MealPlanSection?,
    val entries: List<MealPlanEntry>,
    val past: Boolean,
) {
    val open: Boolean get() = entries.isEmpty()
}

/** A day as a compact card: its meals in Grocy's order, planned and open. [title] names it instead of its date. */
internal data class PlanDay(val date: LocalDate, val meals: List<DayMeal>, val title: String? = null) {
    val planned: List<DayMeal> get() = meals.filter { !it.open }
    val open: List<DayMeal> get() = meals.filter { it.open }
}

/**
 * Today, led by its [focus] meal and every other meal at its time ([meals], in Grocy's order: Dinner and
 * Kids Dinner at six lead together, as on Basil Web), the meals before them, and those after ([later]).
 */
internal data class TonightPlan(
    val focus: FocusMeal,
    val meals: List<DayMeal>,
    // Meals before the focus with something in them, the latest first; the meals without a section
    // are in [later]
    val earlier: List<DayMeal>,
    val later: PlanDay,
) {
    // The first of them
    val meal: DayMeal get() = meals.first()

    /** "Dinner & Kids Dinner", or "Today" with no meals of the day in Grocy. */
    val title: String get() = meals.mapNotNull { it.section?.name }.ifEmpty { listOf("Today") }.joinToString(" & ")
}

/** [section] and every meal at the same time as it, in Grocy's order; just it when it has no time. */
internal fun sameTimeAs(section: MealPlanSection, sections: List<MealPlanSection>): List<MealPlanSection> {
    val time = section.timeInfo?.let(::parseMealTime) ?: return listOf(section)
    return sections.filter { it.id == section.id || it.timeInfo?.let(::parseMealTime) == time }
}

/** What the Plan tab shows: today led by its meal when today is on the page, then the days. */
internal data class PlanPage(val tonight: TonightPlan?, val days: List<PlanDay>)

/**
 * The page for [week]. Each day's meals come in Grocy's section order, the meals without a section
 * first. Meals gone by stay, faded; empty ones gone by aren't shown. With [today] on the page it
 * leads, with its meal under way (or next) on its own and the rest of today after it.
 */
internal fun planPage(week: MealPlanWeek, today: LocalDate, now: LocalTime): PlanPage {
    val sections = week.sections
    fun mealsOf(date: LocalDate, from: Int = -1): List<DayMeal> {
        val day = week.days.firstOrNull { it.date == date }
        val meals = mutableListOf<DayMeal>()
        day?.sections?.firstOrNull { it.id == null }?.entries?.takeIf { it.isNotEmpty() }?.let {
            meals += DayMeal(MealPeriod(date, null), null, it, past = date.isBefore(today))
        }
        if (sections.isEmpty()) {
            if (meals.isEmpty() && !date.isBefore(today) && from < 0) meals += DayMeal(MealPeriod(date, null), null, emptyList(), past = false)
            return meals
        }
        sections.forEachIndexed { i, section ->
            if (i <= from) return@forEachIndexed
            val entries = day?.sections?.firstOrNull { it.id == section.id }?.entries.orEmpty()
            val past = mealIsOver(date, section.timeInfo, today, now, sections)
            // An open meal shows to add to, unless its period isn't suggested (Basil Server's meal_suggest)
            if (entries.isNotEmpty() || (section.suggest && !past && !date.isBefore(today))) meals += DayMeal(MealPeriod(date, section.id), section, entries, past)
        }
        return meals
    }

    val tonight = week.days.firstOrNull { it.date == today }?.let { day ->
        val focus = focusMeal(sections, now)
        val lead = focus.section?.let { sameTimeAs(it, sections) }.orEmpty()
        val leadIds = lead.map { it.id }.toSet()
        // Where the first of them is in Grocy's order: the meals before it are earlier, the rest later
        val index = lead.minOfOrNull { s -> sections.indexOfFirst { it.id == s.id } } ?: sections.size
        val meals = if (focus.section == null) {
            listOf(DayMeal(MealPeriod(today, null), null, day.sections.flatMap { it.entries }, past = false))
        } else {
            lead.map { section ->
                DayMeal(
                    MealPeriod(today, section.id),
                    section,
                    day.sections.firstOrNull { it.id == section.id }?.entries.orEmpty(),
                    past = mealIsOver(today, section.timeInfo, today, now, sections),
                )
            }
        }
        val earlier = if (focus.section == null) {
            emptyList()
        } else {
            mealsOf(today).filter { m -> !m.open && m.section != null && m.section.id !in leadIds && sections.indexOfFirst { it.id == m.section.id } < index }.asReversed()
        }
        val later = PlanDay(
            today,
            if (focus.section == null) emptyList() else mealsOf(today, from = index).filter { it.section?.id !in leadIds },
            title = "Later today",
        )
        TonightPlan(focus, meals, earlier, later)
    }
    val days = week.days.filter { tonight == null || it.date != today }.map { PlanDay(it.date, mealsOf(it.date)) }
    return PlanPage(tonight, days)
}
