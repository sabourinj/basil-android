package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.GrocyMealPlanEntryDto
import com.basil.grocyscanner.data.remote.GrocyMealPlanSectionDto
import com.basil.grocyscanner.data.remote.MealPlanMapper
import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.ItemCategory
import com.basil.grocyscanner.domain.model.MealRequest
import com.basil.grocyscanner.ui.screens.placeOpenMeals
import com.basil.grocyscanner.domain.model.parseMealTime
import com.basil.grocyscanner.domain.model.MealPlanSection
import com.basil.grocyscanner.domain.model.currentMealsFrom
import com.basil.grocyscanner.domain.model.mealIsOver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class NextOpenMealTest {

    private val sunday = LocalDate.of(2026, 12, 6)
    private val sections = listOf(
        GrocyMealPlanSectionDto(id = 1, name = "Breakfast", sortNumber = 1, timeInfo = "08:00"),
        GrocyMealPlanSectionDto(id = 2, name = "Dinner", sortNumber = 2, timeInfo = "18:00"),
    )

    private fun note(id: Int, day: LocalDate, sectionId: Int?) =
        GrocyMealPlanEntryDto(id = id, day = day.toString(), type = "note", note = "Meal $id", sectionId = sectionId)

    private fun week(entries: List<GrocyMealPlanEntryDto>, withSections: Boolean = true) = MealPlanMapper.toWeek(
        start = sunday,
        entries = entries,
        sections = if (withSections) sections else emptyList(),
        recipes = emptyList(),
        fulfillment = emptyList(),
        products = emptyList(),
        quantityUnits = emptyList(),
        serverUrl = "",
    )

    @Test
    fun `the day before keeps its meals nobody marked done`() {
        val done = note(2, sunday.minusDays(1), 1).copy(done = 1)
        val w = week(listOf(note(1, sunday.minusDays(1), 2), done, note(3, sunday, 1)))
        assertEquals(sunday.minusDays(1), w.dayBefore?.date)
        assertEquals(listOf(1), w.unfinishedBefore.map { it.id })
        // The day before isn't one of the 7
        assertEquals(1, w.mealCount)
    }

    @Test
    fun `open meals come one after another`() {
        val today = sunday.plusDays(2)
        val open = week(listOf(note(1, today.plusDays(1), 1))).openMeals(today, LocalTime.of(12, 0)).take(2).toList()
        // Breakfast is under way at noon, so it's still open
        assertEquals(listOf(today to "Breakfast", today to "Dinner"), open.map { it.date to it.section?.name })
    }

    @Test
    fun `leftovers and meal ideas take separate meals`() {
        val today = sunday.plusDays(2)
        val open = week(emptyList()).openMeals(today, LocalTime.of(12, 0)).take(2).toList()
        val chili = InventoryItem(id = "1", name = "Chili", category = ItemCategory.entries.first(), quantity = 1, unit = "", lowStockThreshold = 0, leftover = true)

        val both = placeOpenMeals(open) { listOf(chili) }
        assertEquals(listOf(listOf("Chili") to false, emptyList<String>() to true), both.map { c -> c.leftovers.map { it.name } to c.suggest })
        assertEquals(open, both.map { it.slot })

        // No leftovers: ideas stay in the first open meal
        assertEquals(listOf(open[0] to true), placeOpenMeals(open) { emptyList() }.map { it.slot to it.suggest })
        // Only one open meal: they share it
        val alone = placeOpenMeals(open.take(1)) { listOf(chili) }.single()
        assertEquals(true, alone.suggest && alone.leftovers.isNotEmpty())
    }

    @Test
    fun `the last meals are the latest two that have begun`() {
        val today = sunday.plusDays(2)
        val w = week(listOf(note(1, today, 1), note(2, today, 2), note(3, today.minusDays(1), 2), note(4, today.minusDays(1), 1)))
        // Dinner's time has come: dinner, then breakfast
        assertEquals(listOf(2, 1), w.lastMealEntries(today, LocalTime.of(19, 0)).map { it.id })
        // Before dinner: breakfast, then last night's dinner
        assertEquals(listOf(1, 3), w.lastMealEntries(today, LocalTime.of(12, 0)).map { it.id })
        // Before breakfast: yesterday's dinner and breakfast
        assertEquals(listOf(3, 4), w.lastMealEntries(today, LocalTime.of(6, 0)).map { it.id })
    }

    @Test
    fun `school meals are marked, and aren't where leftovers come from`() {
        val today = sunday.plusDays(2)
        val school = note(5, today, 1).copy(note = "Cheese Pizza", basilSchool = true, basilSchoolKids = listOf(
            com.basil.grocyscanner.data.remote.SchoolKidDto(2, "Sam", on = true),
            com.basil.grocyscanner.data.remote.SchoolKidDto(3, "Alex", on = false),
        ))
        val w = week(listOf(school, note(3, today.minusDays(1), 2), note(4, today.minusDays(1), 1)))
        val entry = w.days.first { it.date == today }.sections.single().entries.single()
        assertEquals(true, entry.school)
        assertEquals(null, entry.detail)  // its icon says so
        assertEquals(
            listOf(com.basil.grocyscanner.domain.model.SchoolKid(2, "Sam", true), com.basil.grocyscanner.domain.model.SchoolKid(3, "Alex", false)),
            entry.kids,
        )
        // Breakfast's time has come, but it was the school's: last night's dinner and breakfast instead
        assertEquals(listOf(3, 4), w.lastMealEntries(today, LocalTime.of(12, 0)).map { it.id })
    }

    @Test
    fun `hidden school meals are kept by day and meal`() {
        val today = sunday.plusDays(2)
        val w = MealPlanMapper.toWeek(
            start = sunday, entries = emptyList(), sections = sections, recipes = emptyList(), fulfillment = emptyList(),
            products = emptyList(), quantityUnits = emptyList(), serverUrl = "",
            hiddenSchool = listOf(
                com.basil.grocyscanner.data.remote.HiddenSchoolMealDto(day = today.toString(), sectionId = 1, note = "Tacos"),
                // A meal that's gone isn't kept
                com.basil.grocyscanner.data.remote.HiddenSchoolMealDto(day = today.toString(), sectionId = 9, note = "Soup"),
            ),
        )
        assertEquals("Tacos", w.hiddenSchoolMeal(today, 1)?.note)
        assertNull(w.hiddenSchoolMeal(today, 2))
        assertNull(w.hiddenSchoolMeal(today, null))
        assertEquals(1, w.hiddenSchool.size)
    }

    @Test
    fun `an empty last meal falls back to the one before it`() {
        val today = sunday.plusDays(2)
        val w = week(listOf(note(1, today, 1)))
        assertEquals(listOf(1), w.lastMealEntries(today, LocalTime.of(20, 0)).map { it.id })
        // On the first day, yesterday is the day before the week
        val first = week(listOf(note(4, sunday.minusDays(1), 2)))
        assertEquals(listOf(4), first.lastMealEntries(sunday, LocalTime.of(7, 0)).map { it.id })
        // Nothing today or yesterday
        assertEquals(emptyList<Int>(), week(emptyList()).lastMealEntries(today, LocalTime.of(20, 0)).map { it.id })
    }

    @Test
    fun `today's meals that are over are skipped`() {
        val today = sunday.plusDays(2)
        // At noon breakfast is the meal under way, so it still takes a meal
        val noon = week(emptyList()).nextOpenMeal(today, LocalTime.of(12, 0))
        assertEquals(today to "Breakfast", noon?.date to noon?.section?.name)
        // With dinner under way and breakfast before it, both stay open
        val evening = week(emptyList()).openMeals(today, LocalTime.of(19, 0)).take(2).toList()
        assertEquals(listOf(today to "Breakfast", today to "Dinner"), evening.map { it.date to it.section?.name })
    }

    @Test
    fun `a meal is over once two later ones have begun`() {
        val today = sunday.plusDays(2)
        val three = listOf(
            MealPlanSection(1, "Breakfast", "08:00"),
            MealPlanSection(2, "Lunch", "12:00"),
            MealPlanSection(3, "Dinner", "6 pm"),
            MealPlanSection(4, "Anytime", null),
        )
        fun over(time: String?, at: LocalTime, day: LocalDate = today) = mealIsOver(day, time, today, at, three)
        // Before breakfast and at breakfast, nothing today is over
        assertNull(currentMealsFrom(three, LocalTime.of(7, 0)))
        assertEquals(false, over("08:00", LocalTime.of(9, 0)))
        // Lunch under way: breakfast is the meal before it, so still current
        assertEquals(LocalTime.of(8, 0), currentMealsFrom(three, LocalTime.of(12, 0)))
        assertEquals(false, over("08:00", LocalTime.of(12, 30)))
        // Dinner under way: lunch is current, breakfast is over
        assertEquals(LocalTime.of(12, 0), currentMealsFrom(three, LocalTime.of(18, 0)))
        assertEquals(true, over("08:00", LocalTime.of(19, 0)))
        assertEquals(false, over("12:00", LocalTime.of(19, 0)))
        assertEquals(false, over("6 pm", LocalTime.of(19, 0)))
        // A meal with no time is never over today; any meal of an earlier day is, none of a later day
        assertEquals(false, over(null, LocalTime.of(23, 0)))
        assertEquals(true, over("6 pm", LocalTime.of(7, 0), today.minusDays(1)))
        assertEquals(false, over("08:00", LocalTime.of(23, 0), today.plusDays(1)))
    }

    @Test
    fun `a planned meal is passed over for the next empty one`() {
        val today = sunday.plusDays(2)
        val slot = week(listOf(note(1, today, 2), note(2, today, 1))).nextOpenMeal(today, LocalTime.of(12, 0))
        assertEquals(today.plusDays(1), slot?.date)
        assertEquals("Breakfast", slot?.section?.name)
    }

    @Test
    fun `without sections the next empty day is the slot`() {
        val today = sunday.plusDays(1)
        val slot = week(listOf(note(1, today, null)), withSections = false).nextOpenMeal(today, LocalTime.NOON)
        assertEquals(today.plusDays(1), slot?.date)
        assertNull(slot?.section)
    }

    @Test
    fun `a week that's over has no slot`() {
        assertNull(week(emptyList()).nextOpenMeal(sunday.plusWeeks(1), LocalTime.NOON))
    }

    @Test
    fun `entries keep their day and section for moving`() {
        val entry = week(listOf(note(7, sunday.plusDays(3), 2))).days[3].sections.single().entries.single()
        assertEquals(sunday.plusDays(3), entry.day)
        assertEquals(2, entry.sectionId)
    }

    @Test
    fun `meal times read from Grocy's free text`() {
        assertEquals(LocalTime.of(18, 0), parseMealTime("18:00"))
        assertEquals(LocalTime.of(18, 30), parseMealTime("6:30 pm"))
        assertEquals(LocalTime.of(19, 0), parseMealTime("around 7pm"))
        assertEquals(LocalTime.of(0, 15), parseMealTime("12:15am"))
        assertNull(parseMealTime("for 4 people"))
        assertNull(parseMealTime("late"))
    }

    @Test
    fun `a section answers the meal question`() {
        assertEquals(MealRequest("Dinner", MealRequest.EVERYONE), MealRequest.forSection("Dinner", MealRequest("Lunch", "Kids")))
        assertEquals(MealRequest("Breakfast", "Kids"), MealRequest.forSection("Kids Breakfast"))
        assertEquals(MealRequest("Lunch", "Adults", "quick"), MealRequest.forSection("adult lunch", MealRequest("Dinner", note = "quick")))
        assertEquals(MealRequest("Brunch", "Kids"), MealRequest.forSection("Brunch", MealRequest("Dinner", "Kids")))
    }
}
