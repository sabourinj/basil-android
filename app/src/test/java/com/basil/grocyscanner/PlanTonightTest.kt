package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.MealPlanDay
import com.basil.grocyscanner.domain.model.MealPlanEntry
import com.basil.grocyscanner.domain.model.MealPlanKind
import com.basil.grocyscanner.domain.model.MealPlanSection
import com.basil.grocyscanner.domain.model.MealPlanSectionEntries
import com.basil.grocyscanner.domain.model.MealPlanWeek
import com.basil.grocyscanner.domain.model.mealIsOver
import com.basil.grocyscanner.ui.screens.FocusMeal
import com.basil.grocyscanner.ui.screens.MealPeriod
import com.basil.grocyscanner.ui.screens.PlanPage
import com.basil.grocyscanner.ui.screens.focusMeal
import com.basil.grocyscanner.ui.screens.planPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class PlanTonightTest {

    private val today = LocalDate.of(2026, 12, 21)
    private val breakfast = MealPlanSection(1, "Breakfast", "7:30")
    private val lunch = MealPlanSection(2, "Lunch", "12:00")
    private val kidsLunch = MealPlanSection(4, "Kids' lunch", "12:00")
    private val dinner = MealPlanSection(3, "Dinner", "18:00")
    private val sections = listOf(breakfast, lunch, dinner)

    private fun at(hour: Int, minute: Int = 0) = LocalTime.of(hour, minute)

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

    private fun page(week: MealPlanWeek, now: LocalTime = at(16)): PlanPage = planPage(week, today, now)

    @Test
    fun `the meal under way leads until the next one is nearer`() {
        assertEquals(FocusMeal(lunch, underWay = true), focusMeal(sections, at(12, 30)))
        // Lunch at noon, dinner at six: from three o'clock dinner is nearer
        assertEquals(FocusMeal(lunch, underWay = true), focusMeal(sections, at(15)))
        assertEquals(FocusMeal(dinner, underWay = false), focusMeal(sections, at(15, 1)))
        // After the last meal it stays under way; before the first, the first is next
        assertEquals(FocusMeal(dinner, underWay = true), focusMeal(sections, at(23)))
        assertEquals(FocusMeal(breakfast, underWay = false), focusMeal(sections, at(6)))
        // No meals of the day in Grocy: the whole day
        assertEquals(FocusMeal(null, underWay = false), focusMeal(emptyList(), at(12)))
    }

    @Test
    fun `meals at the same time lead together, as on Basil Web`() {
        val withKids = listOf(breakfast, lunch, kidsLunch, dinner)
        assertEquals(FocusMeal(kidsLunch, underWay = true), focusMeal(withKids, at(12, 20)))
        val tonight = page(week(meal(1, today, lunch) to lunch, meal(2, today, kidsLunch) to kidsLunch, sections = withKids), now = at(12, 20)).tonight!!
        // Both lunches, in Grocy's order, each with its own
        assertEquals(listOf(MealPeriod(today, 2), MealPeriod(today, 4)), tonight.meals.map { it.period })
        assertEquals(listOf(listOf(1), listOf(2)), tonight.meals.map { m -> m.entries.map { it.id } })
        assertEquals("${lunch.name} & ${kidsLunch.name}", tonight.title)
        assertTrue(tonight.meals.none { it.past })
        // Neither is earlier today, nor later
        assertTrue(tonight.earlier.isEmpty())
        assertEquals(listOf(3), tonight.later.meals.map { it.period.sectionId })
        // An empty one of them still shows, open
        val oneEmpty = page(week(meal(1, today, lunch) to lunch, sections = withKids), now = at(12, 20)).tonight!!
        assertEquals(listOf(false, true), oneEmpty.meals.map { it.open })
        // Two meals at the same time are two meals: once both have begun, breakfast is over
        assertTrue(mealIsOver(today, "7:30", today, at(12, 20), withKids))
        assertFalse(mealIsOver(today, "12:00", today, at(12, 20), withKids))
    }

    @Test
    fun `today leads with its meal, the meals before it latest first, and the rest after`() {
        val tonight = page(
            week(meal(1, today, breakfast) to breakfast, meal(2, today, lunch) to lunch, meal(3, today, dinner) to dinner, meal(4, today, null) to null),
            now = at(18, 30),
        ).tonight!!
        assertEquals(FocusMeal(dinner, underWay = true), tonight.focus)
        assertEquals(listOf(3), tonight.meal.entries.map { it.id })
        assertEquals(listOf(2, 1), tonight.earlier.map { it.period.sectionId })
        // Dinner and lunch are the two latest begun: breakfast is over
        assertEquals(listOf(false, true), tonight.earlier.map { it.past })
        // The meals without a section come after, with nothing else left today
        assertEquals(listOf(listOf(4)), tonight.later.planned.map { m -> m.entries.map { it.id } })
        assertEquals("Later today", tonight.later.title)
    }

    @Test
    fun `an empty meal still to come is open, and one gone by isn't shown`() {
        val tonight = page(week(meal(1, today, dinner) to dinner), now = at(16)).tonight!!
        // Dinner's next and planned; breakfast and lunch had nothing
        assertEquals(FocusMeal(dinner, underWay = false), tonight.focus)
        assertTrue(tonight.earlier.isEmpty())
        val tomorrow = page(week()).days.first()
        assertEquals(today.plusDays(1), tomorrow.date)
        assertEquals(listOf(1, 2, 3), tomorrow.open.map { it.period.sectionId })
        assertTrue(tomorrow.planned.isEmpty())
    }

    @Test
    fun `a meal period that isn't suggested shows only when something's planned in it`() {
        val snack = MealPlanSection(5, "Snack", "15:00", suggest = false)
        val all = listOf(breakfast, lunch, snack, dinner)
        val tomorrow = today.plusDays(1)
        val days = page(week(meal(1, today.plusDays(2), snack) to snack, sections = all)).days
        assertEquals(listOf(1, 2, 3), days.first { it.date == tomorrow }.open.map { it.period.sectionId })
        assertEquals(listOf(5), days.first { it.date == today.plusDays(2) }.planned.map { it.period.sectionId })
        // Nor is it the next open meal for leftovers and What can I make?
        assertTrue(week(sections = all).openMeals(today, at(14)).none { it.section?.id == 5 })
    }

    @Test
    fun `an empty focus meal still takes an add`() {
        val tonight = page(week(), now = at(17)).tonight!!
        assertEquals(dinner, tonight.focus.section)
        assertTrue(tonight.meal.open)
        assertFalse(tonight.meal.past)
    }

    @Test
    fun `a page without today is days alone, the past ones faded with nothing open`() {
        val past = page(week(meal(1, today.minusDays(3), lunch) to lunch, start = today.minusDays(7)))
        assertNull(past.tonight)
        assertEquals(7, past.days.size)
        val day = past.days.first { it.date == today.minusDays(3) }
        assertEquals(listOf(true), day.meals.map { it.past })
        assertTrue(past.days.first().meals.isEmpty())
        val later = page(week(start = today.plusDays(7)))
        assertNull(later.tonight)
        assertEquals(listOf(1, 2, 3), later.days.first().open.map { it.period.sectionId })
    }

    @Test
    fun `without Grocy sections today is the whole day, and an empty day is one open meal`() {
        val page = page(week(meal(1, today, null) to null, sections = emptyList()))
        val tonight = page.tonight!!
        assertNull(tonight.focus.section)
        assertEquals(listOf(1), tonight.meal.entries.map { it.id })
        assertTrue(tonight.later.meals.isEmpty())
        assertEquals(listOf(MealPeriod(today.plusDays(1), null)), page.days.first().open.map { it.period })
    }
}
