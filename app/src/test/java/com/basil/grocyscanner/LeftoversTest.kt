package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.ItemCategory
import com.basil.grocyscanner.domain.model.LeftoverMeal
import com.basil.grocyscanner.domain.model.Leftovers
import com.basil.grocyscanner.domain.model.MealPlanDay
import com.basil.grocyscanner.domain.model.MealPlanEntry
import com.basil.grocyscanner.domain.model.MealPlanKind
import com.basil.grocyscanner.domain.model.MealPlanSectionEntries
import com.basil.grocyscanner.domain.model.MealSuggestions
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class LeftoversTest {
    private val today = LocalDate.of(2026, 12, 11)

    private val meals = listOf(LeftoverMeal("Chili", "https://pantry/api/files/recipepictures/Y2hpbGk="), LeftoverMeal("Toast", null))

    @Test
    fun `a picked meal gives its picture`() {
        assertEquals(meals[0].imageUrl, Leftovers.pictureFor("Chili", custom = false, meals))
        // The name matches however it's spaced or cased
        assertEquals(meals[0].imageUrl, Leftovers.pictureFor(" chili ", custom = false, meals))
    }

    @Test
    fun `otherwise the takeout box`() {
        // A meal with no picture, Custom (even with a meal's name), or a name of your own
        assertNull(Leftovers.pictureFor("Toast", custom = false, meals))
        assertNull(Leftovers.pictureFor("Chili", custom = true, meals))
        assertNull(Leftovers.pictureFor("Soup", custom = false, meals))
        assertNull(Leftovers.pictureFor("Chili", custom = false, listOf(LeftoverMeal("Chili", " "))))
    }

    @Test
    fun `the last meals become one suggestion per name, with a picture when any has one`() {
        fun entry(id: Int, title: String, image: String?) =
            MealPlanEntry(id = id, kind = MealPlanKind.NOTE, title = title, detail = null, imageUrl = image, missingCount = null, done = false)
        val got = Leftovers.mealsFrom(listOf(entry(1, "Chili ", null), entry(2, "chili", "pic"), entry(3, " ", "x"), entry(4, "Toast", null)))
        assertEquals(listOf(LeftoverMeal("Chili", "pic"), LeftoverMeal("Toast", null)), got)
    }

    @Test
    fun `a new name is kept`() {
        assertEquals("Chili", Leftovers.uniqueName("Chili", listOf("Rice"), today))
    }

    @Test
    fun `a taken name gets the date`() {
        assertEquals("Chili (Dec 11)", Leftovers.uniqueName("Chili", listOf("chili "), today))
    }

    @Test
    fun `a taken name stays as is where the server allows duplicates`() {
        assertEquals("Pizza", Leftovers.uniqueName("Pizza", listOf("Pizza"), today, duplicateNames = true))
    }

    @Test
    fun `a taken dated name gets a number`() {
        assertEquals(
            "Chili (Dec 11) 3",
            Leftovers.uniqueName("Chili", listOf("Chili", "Chili (Dec 11)", "Chili (Dec 11) 2"), today),
        )
    }

    private fun item(id: String, name: String, due: String?, leftover: Boolean = true, qty: Int = 1) = InventoryItem(
        id = id, name = name, category = ItemCategory.entries.first(), quantity = qty, unit = "serving",
        lowStockThreshold = 0, leftover = leftover, bestBeforeDate = due,
    )

    @Test
    fun `still good leftovers, soonest first`() {
        val items = listOf(
            item("1", "Curry", "2026-12-15"),
            item("2", "Chili", "2026-12-12"),
            item("3", "Soup", "2026-12-10"),
            item("4", "Milk", "2026-12-12", leftover = false),
            item("5", "Rice", "2026-12-14", qty = 0),
            item("6", "Stew", "2026-12-13"),
        )
        assertEquals(listOf("Chili", "Stew", "Curry"), Leftovers.stillGood(items, today, planned = emptyList()).map { it.name })
        // Not good on Sunday any more, and Stew is already planned
        assertEquals(listOf("Curry"), Leftovers.stillGood(items, today.plusDays(2), planned = listOf("stew")).map { it.name })
    }

    @Test
    fun `only leftovers planned from today on count as planned`() {
        fun entry(id: Int, kind: MealPlanKind, title: String, school: Boolean = false) =
            MealPlanEntry(id = id, kind = kind, title = title, detail = null, imageUrl = null, missingCount = null, done = false, school = school)
        fun day(date: LocalDate, vararg entries: MealPlanEntry) =
            MealPlanDay(date, listOf(MealPlanSectionEntries(name = "Dinner", timeInfo = null, entries = entries.toList())))
        val days = listOf(
            day(today.minusDays(1), entry(1, MealPlanKind.NOTE, "Curry")),
            // Tonight's dinner is a recipe named like its leftovers; Stew is a planned leftover
            day(today, entry(2, MealPlanKind.RECIPE, "Chili"), entry(3, MealPlanKind.NOTE, "Stew"), entry(4, MealPlanKind.NOTE, "Pizza", school = true)),
        )
        val planned = Leftovers.plannedIn(days, today)
        assertEquals(listOf("Stew"), planned)
        val items = listOf(item("1", "Chili", "2026-12-14"), item("2", "Stew", "2026-12-14"), item("3", "Curry", "2026-12-14"))
        assertEquals(listOf("Chili", "Curry"), Leftovers.stillGood(items, today, planned).map { it.name })
    }

    @Test
    fun `gemini hears about leftovers, not expired ones`() {
        val prompt = MealSuggestions.buildPrompt(
            listOf(item("1", "Curry", "2026-12-13"), item("2", "Soup", "2026-12-09")),
            expiringSoonDays = 3,
            today = today,
        )
        assertTrue(prompt.contains("Curry (1 serving, a cooked leftover)"))
        assertTrue(prompt.contains("cooked leftover are dishes already made"))
        assertFalse(prompt.contains("Soup"))
    }

    @Test
    fun `a meal that's a leftover already`() {
        val stock = listOf(item("7", "Leftover Chili", null), item("8", "Chili Beans", null, leftover = false))
        fun entry(kind: MealPlanKind, title: String, productId: Int? = null, school: Boolean = false) =
            MealPlanEntry(id = 1, kind = kind, title = title, detail = null, imageUrl = null, missingCount = null, done = false, productId = productId, school = school)
        // Planned as a note named after it (however it's spaced or cased), or the leftover product itself
        assertTrue(entry(MealPlanKind.NOTE, " leftover chili ").isLeftover(stock))
        assertTrue(entry(MealPlanKind.PRODUCT, "Leftover Chili", productId = 7).isLeftover(stock))
        // Not another product, a recipe of the same name, a school meal, or a note of another name
        assertFalse(entry(MealPlanKind.PRODUCT, "Chili Beans", productId = 8).isLeftover(stock))
        assertFalse(entry(MealPlanKind.RECIPE, "Leftover Chili").isLeftover(stock))
        assertFalse(entry(MealPlanKind.NOTE, "Leftover Chili", school = true).isLeftover(stock))
        assertFalse(entry(MealPlanKind.NOTE, "Pizza night").isLeftover(stock))
    }
}
