package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.GrocyMealPlanEntryDto
import com.basil.grocyscanner.data.remote.GrocyMealPlanSectionDto
import com.basil.grocyscanner.data.remote.GrocyProductDto
import com.basil.grocyscanner.data.remote.GrocyQuantityUnitDto
import com.basil.grocyscanner.data.remote.GrocyRecipeDto
import com.basil.grocyscanner.data.remote.GrocyRecipeFulfillmentDto
import com.basil.grocyscanner.data.remote.MealPlanMapper
import com.basil.grocyscanner.domain.model.MealPlanKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MealPlanMapperTest {

    private val monday = LocalDate.of(2026, 12, 7)

    private fun week(entries: List<GrocyMealPlanEntryDto>) = MealPlanMapper.toWeek(
        start = monday,
        entries = entries,
        sections = listOf(
            GrocyMealPlanSectionDto(id = 2, name = "Dinner", sortNumber = 3, timeInfo = "18:00"),
            GrocyMealPlanSectionDto(id = 1, name = "Breakfast", sortNumber = 1),
        ),
        recipes = listOf(GrocyRecipeDto(id = 10, name = "Lasagna", pictureFileName = "lasagna.jpg", baseServings = 4.0)),
        fulfillment = listOf(GrocyRecipeFulfillmentDto(recipeId = 10, missingProductsCount = 2)),
        products = listOf(
            GrocyProductDto(id = 5, name = "Milk"),
            GrocyProductDto(id = 7, name = "Costco Pizza+", pictureFileName = "box.jpg", leftoverColumn = 1),
        ),
        quantityUnits = listOf(GrocyQuantityUnitDto(id = 3, name = "Bottle", namePlural = "Bottles")),
        serverUrl = "https://grocy.example.com",
    )

    @Test
    fun `filters cover the seven days from the start, and the day before`() {
        assertEquals(listOf("day>=2026-12-06", "day<=2026-12-13"), MealPlanMapper.weekFilters(monday))
    }

    @Test
    fun `every day of the week is present, planned or not`() {
        val result = week(emptyList())
        assertEquals(7, result.days.size)
        assertEquals(monday, result.days.first().date)
        assertEquals(monday.plusDays(6), result.days.last().date)
        assertTrue(result.days.all { it.isEmpty })
        assertEquals(0, result.mealCount)
    }

    @Test
    fun `entries group by day and sort by Grocy's section order`() {
        val result = week(
            listOf(
                GrocyMealPlanEntryDto(id = 1, day = "2026-12-08", type = "recipe", recipeId = 10, recipeServings = 2.0, sectionId = 2),
                GrocyMealPlanEntryDto(id = 2, day = "2026-12-08", type = "product", productId = 5, productAmount = 2.0, productQuId = 3, sectionId = 1),
                GrocyMealPlanEntryDto(id = 3, day = "2026-12-08", type = "note", note = "  Eat out  "),
            ),
        )
        val tuesday = result.days[1]
        // No section first, then Breakfast (1), then Dinner (3)
        assertEquals(listOf(null, "Breakfast", "Dinner"), tuesday.sections.map { it.name })
        assertEquals("18:00", tuesday.sections[2].timeInfo)
        assertEquals(3, result.mealCount)

        val note = tuesday.sections[0].entries.single()
        assertEquals(MealPlanKind.NOTE, note.kind)
        assertEquals("Eat out", note.title)

        val milk = tuesday.sections[1].entries.single()
        assertEquals("2 Bottles", milk.detail)

        val lasagna = tuesday.sections[2].entries.single()
        assertEquals(MealPlanKind.RECIPE, lasagna.kind)
        assertEquals("2 servings", lasagna.detail)
        assertEquals(2, lasagna.missingCount)
        assertTrue(lasagna.imageUrl!!.contains("api/files/recipepictures/"))
    }

    @Test
    fun `a recipe without servings falls back to its base servings`() {
        val result = week(listOf(GrocyMealPlanEntryDto(id = 1, day = "2026-12-07", type = "recipe", recipeId = 10)))
        assertEquals("4 servings", result.days[0].sections.single().entries.single().detail)
    }

    @Test
    fun `rows Grocy can't resolve are dropped rather than shown blank`() {
        val result = week(
            listOf(
                GrocyMealPlanEntryDto(id = 1, day = "2026-12-07", type = "recipe", recipeId = 999),
                GrocyMealPlanEntryDto(id = 2, day = "2026-12-07", type = "note", note = "   "),
                GrocyMealPlanEntryDto(id = 3, day = "not a date", type = "note", note = "lost"),
                GrocyMealPlanEntryDto(id = 4, day = "2026-12-07", type = "something new"),
            ),
        )
        assertEquals(0, result.mealCount)
        assertTrue(result.days[0].isEmpty)
    }

    @Test
    fun `an unknown section is treated as no section`() {
        val result = week(listOf(GrocyMealPlanEntryDto(id = 1, day = "2026-12-07", type = "note", note = "Leftovers", sectionId = 42)))
        assertNull(result.days[0].sections.single().name)
    }

    @Test
    fun `done entries are marked`() {
        val result = week(listOf(GrocyMealPlanEntryDto(id = 1, day = "2026-12-07", type = "note", note = "Prep", done = 1)))
        assertTrue(result.days[0].sections.single().entries.single().done)
    }

    @Test
    fun `the AI Generated userfield marks an entry`() {
        val result = week(listOf(
            GrocyMealPlanEntryDto(id = 1, day = "2026-12-07", type = "note", note = "Chili", userfields = mapOf("ai_generated" to "1")),
            GrocyMealPlanEntryDto(id = 2, day = "2026-12-07", type = "note", note = "Tacos", userfields = mapOf("ai_generated" to "0")),
            GrocyMealPlanEntryDto(id = 3, day = "2026-12-07", type = "note", note = "Leftovers"),
        ))
        val byTitle = result.days[0].sections.single().entries.associateBy { it.title }
        assertTrue(byTitle.getValue("Chili").aiGenerated)
        assertFalse(byTitle.getValue("Tacos").aiGenerated)
        assertFalse(byTitle.getValue("Leftovers").aiGenerated)
    }

    @Test
    fun `Basil Server's meal plan columns carry the steps, AI mark and picture`() {
        val result = week(listOf(
            GrocyMealPlanEntryDto(
                id = 1, day = "2026-12-07", type = "note", note = "Chili",
                instructions = " Brown the beef. ", aiGeneratedColumn = 1, pictureFileName = "basil-chili.jpg",
            ),
            // The column says no, whatever an old userfield still holds
            GrocyMealPlanEntryDto(
                id = 2, day = "2026-12-07", type = "note", note = "Tacos", aiGeneratedColumn = 0,
                userfields = mapOf("ai_generated" to "1"),
            ),
        ))
        val byTitle = result.days[0].sections.single().entries.associateBy { it.title }
        val chili = byTitle.getValue("Chili")
        assertTrue(chili.aiGenerated)
        assertEquals("Brown the beef.", chili.instructions)
        // The plain name, base64-encoded, in the userfiles group
        assertTrue(chili.imageUrl!!.contains("api/files/userfiles/YmFzaWwtY2hpbGkuanBn"))
        assertFalse(byTitle.getValue("Tacos").aiGenerated)
        assertNull(byTitle.getValue("Tacos").imageUrl)
    }

    @Test
    fun `amounts drop needless decimals`() {
        assertEquals("1", MealPlanMapper.formatAmount(1.0))
        assertEquals("0.5", MealPlanMapper.formatAmount(0.5))
        assertEquals("1.25", MealPlanMapper.formatAmount(1.25))
        assertEquals("1 serving", MealPlanMapper.formatServings(1.0))
    }

    @Test
    fun `a planned leftover shows its leftover's picture`() {
        val days = week(
            listOf(
                // Linked to its leftover, as both apps plan one now
                GrocyMealPlanEntryDto(id = 1, day = "2026-12-08", type = "note", note = "Costco Pizza+", productId = 7),
                // Planned before the link: by name
                GrocyMealPlanEntryDto(id = 2, day = "2026-12-09", type = "note", note = "costco pizza+"),
                // Linked, once the leftover's all eaten and gone: still a leftover, with no picture
                GrocyMealPlanEntryDto(id = 3, day = "2026-12-10", type = "note", note = "Chili", productId = 99),
                GrocyMealPlanEntryDto(id = 4, day = "2026-12-11", type = "note", note = "Eat out"),
            ),
        ).days
        val (linked, named, gone, other) = (1..4).map { days[it].sections.single().entries.single() }
        assertTrue(linked.leftover && linked.imageUrl!!.contains("productpictures"))
        assertEquals(7, linked.productId)
        assertTrue(named.leftover && named.imageUrl!!.contains("productpictures"))
        assertTrue(gone.leftover)
        assertNull(gone.imageUrl)
        assertFalse(other.leftover)
        assertNull(other.imageUrl)
    }

    @Test
    fun `recipes on plan are those from today on, not done, at their first day`() {
        val today = LocalDate.of(2027, 1, 1)
        assertEquals(listOf("day>=2027-01-01"), MealPlanMapper.upcomingFilters(today))
        val planned = MealPlanMapper.plannedRecipes(
            listOf(
                GrocyMealPlanEntryDto(id = 1, day = "2026-12-31", type = "recipe", recipeId = 10),
                GrocyMealPlanEntryDto(id = 2, day = "2027-01-03", type = "recipe", recipeId = 11, sectionId = 2),
                GrocyMealPlanEntryDto(id = 3, day = "2027-01-01 00:00:00", type = "recipe", recipeId = 11, sectionId = -1),
                GrocyMealPlanEntryDto(id = 4, day = "2027-01-02", type = "recipe", recipeId = 12, done = 1),
                GrocyMealPlanEntryDto(id = 5, day = "2027-01-02", type = "note", note = "Leftovers"),
                GrocyMealPlanEntryDto(id = 6, day = "2027-01-02", type = "product", productId = 5),
                GrocyMealPlanEntryDto(id = 7, day = "2027-01-05", type = "recipe", recipeId = 13, sectionId = 2),
            ),
            today,
        )
        assertEquals(setOf(11, 13), planned.keys)
        assertEquals(today, planned.getValue(11).day)
        assertNull(planned.getValue(11).sectionId)
        assertEquals(2, planned.getValue(13).sectionId)
    }
}
