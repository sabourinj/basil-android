package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.MealPlanDay
import com.basil.grocyscanner.domain.model.MealPlanEntry
import com.basil.grocyscanner.domain.model.MealPlanKind
import com.basil.grocyscanner.domain.model.MealPlanSection
import com.basil.grocyscanner.domain.model.MealPlanSectionEntries
import com.basil.grocyscanner.domain.model.MealPlanWeek
import com.basil.grocyscanner.domain.model.MealSlot
import com.basil.grocyscanner.ui.screens.MealPeriod
import com.basil.grocyscanner.ui.screens.OpenMealCards
import com.basil.grocyscanner.ui.screens.RailRow
import com.basil.grocyscanner.ui.screens.StopDot
import com.basil.grocyscanner.ui.screens.TimelineDay
import com.basil.grocyscanner.ui.screens.timelineDays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class PlanTimelineTest {

    private val today = LocalDate.of(2026, 12, 21)
    private val breakfast = MealPlanSection(1, "Breakfast", "7:30")
    private val lunch = MealPlanSection(2, "Lunch", "12:00")
    private val dinner = MealPlanSection(3, "Dinner", "18:00")
    private val sections = listOf(breakfast, lunch, dinner)

    private fun meal(id: Int, date: LocalDate, section: MealPlanSection?) = MealPlanEntry(
        id = id, kind = MealPlanKind.NOTE, title = "Meal $id", detail = null, imageUrl = null,
        missingCount = null, done = false, day = date, sectionId = section?.id,
    )

    private fun week(vararg meals: Pair<MealPlanEntry, MealPlanSection?>, start: LocalDate = today, sections: List<MealPlanSection> = this.sections) =
        MealPlanWeek(
            start = start,
            sections = sections,
            days = (0L..6L).map { offset ->
                val date = start.plusDays(offset)
                MealPlanDay(
                    date,
                    meals.filter { it.first.day == date }
                        .groupBy { it.second }
                        .entries
                        .sortedBy { (section, _) -> section?.let(sections::indexOf) ?: -1 }
                        .map { (section, rows) -> MealPlanSectionEntries(section?.name, section?.id, section?.timeInfo, rows.map { it.first }) },
                )
            },
        )

    private fun days(
        week: MealPlanWeek,
        now: LocalTime = LocalTime.of(16, 0),
        placed: List<OpenMealCards> = emptyList(),
        dragging: Boolean = false,
        canAdd: Boolean = true,
    ): List<TimelineDay> = timelineDays(week, today, now, placed, dragging, canAdd)

    private fun TimelineDay.keys() = rows.map { it.key }

    @Test
    fun `a day's meals hang on its line in Grocy's order, with now among them`() {
        val day = days(week(meal(1, today, dinner) to dinner, meal(2, today, breakfast) to breakfast, meal(3, today, null) to null)).first()
        assertFalse(day.folded)
        // Meals without a section first; lunch has begun and has nothing, so it's still open; then now, then dinner
        assertEquals(listOf("entry_3", "entry_2", "open_${today}_2", "now", "entry_1"), day.keys())
        val breakfastRow = day.rows[1] as RailRow.Entry
        assertEquals("Breakfast", breakfastRow.name)
        assertEquals(StopDot.FILLED, breakfastRow.dot)
        assertEquals(MealPeriod(today, 1), breakfastRow.period)
    }

    @Test
    fun `a meal's second dish carries the line on without its own dot`() {
        val day = days(week(meal(1, today.plusDays(1), dinner) to dinner, meal(2, today.plusDays(1), dinner) to dinner))[1]
        val (first, second) = day.rows.filterIsInstance<RailRow.Entry>()
        assertEquals("Dinner", first.name)
        assertEquals(StopDot.NONE, second.dot)
        assertEquals(null, second.name)
    }

    @Test
    fun `meals gone by fade, and empty ones gone by aren't shown`() {
        val now = LocalTime.of(16, 0)
        val eight = LocalTime.of(20, 0)
        val day = days(week(meal(1, today, breakfast) to breakfast, meal(2, today, dinner) to dinner), now = eight).first()
        // By 8 PM lunch and dinner are the two latest meals begun: breakfast is over, lunch (empty) still open
        assertEquals(StopDot.FADED, day.rows.first().dot)
        assertTrue((day.rows.first() as RailRow.Entry).past)
        assertEquals(listOf("entry_1", "open_${today}_2", "entry_2", "now"), day.keys())
        val yesterday = days(week(meal(3, today.minusDays(1), lunch) to lunch, start = today.minusDays(1)), now = now).first()
        assertEquals(listOf("entry_3"), yesterday.keys())
    }

    @Test
    fun `now comes first before the day's first meal`() {
        val day = days(week(meal(1, today, dinner) to dinner), now = LocalTime.of(6, 0)).first()
        assertEquals(listOf("now", "open_${today}_1", "open_${today}_2", "entry_1"), day.keys())
    }

    @Test
    fun `a day with nothing planned folds to one line, with its meals to add to`() {
        val days = days(week(meal(1, today, dinner) to dinner))
        val tomorrow = days[1]
        assertTrue(tomorrow.folded)
        assertEquals(sections, tomorrow.addTo)
        assertTrue(tomorrow.rows.isEmpty())
        // Read-only: still folded, nothing to add
        assertEquals(emptyList<MealPlanSection?>(), days(week(), canAdd = false)[1].addTo)
        // Past days fold with nothing to add
        val past = days(week(start = today.minusDays(3)))
        assertTrue(past[0].folded)
        assertEquals(emptyList<MealPlanSection?>(), past[0].addTo)
    }

    @Test
    fun `while a meal is dragged no day folds, so its open meals take a drop`() {
        val tomorrow = days(week(), dragging = true)[1]
        assertFalse(tomorrow.folded)
        assertEquals(listOf(1, 2, 3), tomorrow.rows.filterIsInstance<RailRow.Open>().map { it.period.sectionId })
    }

    @Test
    fun `the leftovers and ideas cards sit in their open meals, and keep the day open`() {
        val cards = OpenMealCards(MealSlot(today.plusDays(1), lunch), leftovers = emptyList(), suggest = true)
        val tomorrow = days(week(), placed = listOf(cards))[1]
        assertFalse(tomorrow.folded)
        assertEquals(listOf("open_${today.plusDays(1)}_1", "open_${today.plusDays(1)}_2", "meal_ideas", "open_${today.plusDays(1)}_3"), tomorrow.keys())
        // Not while dragging
        assertTrue(days(week(), placed = listOf(cards), dragging = true)[1].rows.none { it is RailRow.Ideas })
        // Read-only: only the open meal with the card shows
        assertEquals(listOf("open_${today.plusDays(1)}_2", "meal_ideas"), days(week(), placed = listOf(cards), canAdd = false)[1].keys())
    }

    @Test
    fun `without Grocy sections an empty day is one open meal, and there's no now`() {
        val cards = OpenMealCards(MealSlot(today, null), leftovers = emptyList(), suggest = true)
        val day = days(week(sections = emptyList()), placed = listOf(cards)).first()
        assertEquals(listOf("open_${today}_day", "meal_ideas"), day.keys())
        val planned = days(week(meal(1, today, null) to null, sections = emptyList())).first()
        assertEquals(listOf("entry_1"), planned.keys())
    }
}
