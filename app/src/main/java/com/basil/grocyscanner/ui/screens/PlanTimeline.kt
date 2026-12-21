package com.basil.grocyscanner.ui.screens

import com.basil.grocyscanner.domain.model.MealPlanEntry
import com.basil.grocyscanner.domain.model.MealPlanSection
import com.basil.grocyscanner.domain.model.MealPlanWeek
import com.basil.grocyscanner.domain.model.mealIsOver
import com.basil.grocyscanner.domain.model.parseMealTime
import java.time.LocalDate
import java.time.LocalTime

/** One meal of one day: where a dragged meal can go. A null section is the day's meals without one. */
internal data class MealPeriod(val date: LocalDate, val sectionId: Int?)

/** The mark on the day's line beside a row. */
internal enum class StopDot { NONE, FILLED, FADED, HOLLOW, NOW }

/**
 * One row of the plan's timeline. A meal is a stop on the day's line: its first row carries the
 * dot and the meal's name and time beside it, and the rows after it (more meals, the open meal's
 * cards) carry the line on.
 */
internal sealed interface RailRow {
    val key: String
    val dot: StopDot
    // Beside the dot: the meal's name and its time, as Grocy has them
    val name: String?
    val timeInfo: String?

    /** A planned meal. [period] is the meal it's in, for dragging. */
    data class Entry(
        val entry: MealPlanEntry,
        val period: MealPeriod,
        val past: Boolean,
        override val dot: StopDot,
        override val name: String?,
        override val timeInfo: String?,
    ) : RailRow {
        override val key get() = "entry_${entry.id}"
    }

    /** A meal still to come with nothing planned: add to it, or drop a dragged meal on it. */
    data class Open(
        val period: MealPeriod,
        val section: MealPlanSection?,
        override val name: String?,
        override val timeInfo: String?,
    ) : RailRow {
        override val key get() = "open_${period.date}_${period.sectionId ?: "day"}"
        override val dot get() = StopDot.HOLLOW
    }

    /** The open meal's leftovers to eat. */
    data class Leftovers(val cards: OpenMealCards) : RailRow {
        override val key get() = "leftovers"
        override val dot get() = StopDot.NONE
        override val name: String? get() = null
        override val timeInfo: String? get() = null
    }

    /** The open meal's way in to meal ideas. */
    data class Ideas(val cards: OpenMealCards) : RailRow {
        override val key get() = "meal_ideas"
        override val dot get() = StopDot.NONE
        override val name: String? get() = null
        override val timeInfo: String? get() = null
    }

    /** Where now falls among today's meals. */
    data class Now(val time: LocalTime) : RailRow {
        override val key get() = "now"
        override val dot get() = StopDot.NOW
        override val name: String? get() = null
        override val timeInfo: String? get() = null
    }
}

/**
 * A day on the timeline. A day with nothing planned is [folded] into one line, with a chip for
 * each of its meals still to come ([addTo]; a null section is the whole day).
 */
internal data class TimelineDay(
    val date: LocalDate,
    val rows: List<RailRow>,
    val folded: Boolean,
    val addTo: List<MealPlanSection?>,
)

/**
 * The week as the timeline shows it. Each day's meals come in Grocy's section order, the meals
 * without a section first. Meals gone by stay where they are, faded; empty ones gone by aren't
 * shown. The meals still to come with nothing planned are open: [canAdd] gives them an Add line,
 * and while a meal is dragged ([dragging]) they take a drop. [placed] puts the leftovers and meal
 * ideas cards in their open meals (not while dragging). Today has a Now line, when Grocy's
 * meals have times.
 */
internal fun timelineDays(
    week: MealPlanWeek,
    today: LocalDate,
    now: LocalTime,
    placed: List<OpenMealCards>,
    dragging: Boolean,
    canAdd: Boolean,
): List<TimelineDay> = week.days.map { day ->
    val date = day.date
    val sections = week.sections
    val helpers = if (dragging) emptyList() else placed.filter { it.slot.date == date }
    val rows = mutableListOf<RailRow>()
    // The time of each section's rows, for where Now goes
    val rowTimes = mutableListOf<LocalTime?>()
    fun add(row: RailRow, time: LocalTime?) {
        rows += row
        rowTimes += time
    }
    fun meal(entries: List<MealPlanEntry>, period: MealPeriod, name: String?, timeInfo: String?) {
        val past = mealIsOver(date, timeInfo, today, now, sections)
        val time = timeInfo?.let(::parseMealTime)
        entries.forEachIndexed { i, entry ->
            add(
                RailRow.Entry(
                    entry = entry,
                    period = period,
                    past = past,
                    dot = if (i > 0) StopDot.NONE else if (past) StopDot.FADED else StopDot.FILLED,
                    name = name.takeIf { i == 0 },
                    timeInfo = timeInfo.takeIf { i == 0 },
                ),
                time,
            )
        }
    }
    fun open(section: MealPlanSection?) {
        val cards = helpers.firstOrNull { it.slot.section?.id == section?.id }
        if (!canAdd && !dragging && cards == null) return
        val time = section?.timeInfo?.let(::parseMealTime)
        add(RailRow.Open(MealPeriod(date, section?.id), section, section?.name, section?.timeInfo), time)
        if (cards != null) {
            if (cards.leftovers.isNotEmpty()) add(RailRow.Leftovers(cards), time)
            if (cards.suggest) add(RailRow.Ideas(cards), time)
        }
    }

    day.sections.firstOrNull { it.id == null }?.entries?.takeIf { it.isNotEmpty() }?.let { unsorted ->
        meal(unsorted, MealPeriod(date, null), null, null)
    }
    if (sections.isEmpty()) {
        // No meals of the day in Grocy: an empty day still to come is one open meal
        if (day.isEmpty && !date.isBefore(today)) open(null)
    } else {
        sections.forEach { section ->
            val entries = day.sections.firstOrNull { it.id == section.id }?.entries.orEmpty()
            when {
                entries.isNotEmpty() -> meal(entries, MealPeriod(date, section.id), section.name, section.timeInfo)
                !mealIsOver(date, section.timeInfo, today, now, sections) -> open(section)
            }
        }
    }

    val nothingPlanned = rows.none { it is RailRow.Entry }
    if (nothingPlanned && helpers.isEmpty() && !dragging) {
        val addTo = when {
            !canAdd || date.isBefore(today) -> emptyList()
            sections.isEmpty() -> listOf(null)
            else -> sections.filter { !mealIsOver(date, it.timeInfo, today, now, sections) }
        }
        return@map TimelineDay(date, emptyList(), folded = true, addTo = addTo)
    }

    // Now goes before the first meal whose time hasn't come, or after the last
    if (date == today && rows.isNotEmpty() && sections.any { it.timeInfo?.let(::parseMealTime) != null }) {
        val at = rowTimes.indexOfFirst { it != null && it.isAfter(now) }.takeIf { it >= 0 } ?: rows.size
        rows.add(at, RailRow.Now(now))
    }
    TimelineDay(date, rows, folded = false, addTo = emptyList())
}
