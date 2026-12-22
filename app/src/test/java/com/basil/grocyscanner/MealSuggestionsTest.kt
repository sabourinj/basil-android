package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.ItemCategory
import com.basil.grocyscanner.domain.model.MealIngredient
import com.basil.grocyscanner.domain.model.MealRequest
import com.basil.grocyscanner.domain.model.MealSuggestion
import com.basil.grocyscanner.domain.model.MealSuggestions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MealSuggestionsTest {

    private val today = LocalDate.of(2026, 12, 11)

    private fun item(id: String, name: String, quantity: Int = 1, due: String? = null) = InventoryItem(
        id = id,
        name = name,
        category = ItemCategory.entries.first(),
        quantity = quantity,
        unit = "Piece",
        lowStockThreshold = 0,
        bestBeforeDate = due,
    )

    @Test
    fun `the prompt lists expiring items apart, soonest first, and leaves out empty stock`() {
        val prompt = MealSuggestions.buildPrompt(
            listOf(
                item("1", "Rice", due = "2027-06-01"),
                item("2", "Spinach", due = "2026-12-12"),
                item("3", "Chicken", due = "2026-12-10"),
                item("4", "Eggs", quantity = 0, due = "2026-12-12"),
            ),
            expiringSoonDays = 3,
            today = today,
        )
        val expiring = prompt.substringAfter("Expiring soon or already expired:").substringBefore("Everything else in stock:")
        val others = prompt.substringAfter("Everything else in stock:").substringBefore("Answer only")
        assertTrue(expiring.indexOf("Chicken") in 0 until expiring.indexOf("Spinach"))
        assertTrue("expired 1 days ago" in expiring)
        assertTrue("due tomorrow" in expiring)
        assertTrue("Rice" in others)
        assertFalse("Eggs" in prompt)
    }

    @Test
    fun `a product in two places is listed once, by its soonest due row`() {
        val prompt = MealSuggestions.buildPrompt(
            listOf(
                item("5", "Milk", due = "2027-01-20"),
                item("5@2", "Milk", due = "2026-12-12"),
            ),
            expiringSoonDays = 3,
            today = today,
        )
        assertEquals(1, Regex("Milk").findAll(prompt).count())
        assertTrue("due tomorrow" in prompt)
    }

    @Test
    fun `parse reads the reply and drops suggestions without a title`() {
        val reply = """
            {"suggestions": [
              {"title": "Chicken fried rice", "summary": "Uses the chicken today.", "uses": ["Chicken", " Rice ", ""],
               "uses_expiring": ["Chicken"], "missing": [], "steps": ["Cook rice", "Fry it all"]},
              {"title": "  ", "uses": ["Rice"]}
            ]}
        """.trimIndent()
        val suggestions = MealSuggestions.parse(reply)
        assertEquals(1, suggestions.size)
        val first = suggestions.single()
        assertEquals("Chicken fried rice", first.title)
        assertEquals(listOf("Chicken", "Rice"), first.uses)
        assertEquals(listOf("Chicken"), first.usesExpiring)
        assertEquals(listOf("Cook rice", "Fry it all"), first.steps)
    }

    @Test
    fun `parse copes with a reply wrapped in a code fence`() {
        val suggestions = MealSuggestions.parse("```json\n{\"suggestions\": [{\"title\": \"Omelette\"}]}\n```")
        assertEquals(listOf("Omelette"), suggestions.map { it.title })
    }

    @Test
    fun `the instructions give what it is and uses, then the steps after a blank line`() {
        val instructions = MealSuggestion(
            title = "Omelette",
            summary = "A quick omelette that uses up the spinach.",
            uses = listOf("Eggs", "Spinach"),
            missing = listOf("Feta"),
            steps = listOf("Whisk the eggs", "Cook with spinach"),
        ).asInstructions()
        assertEquals(
            "A quick omelette that uses up the spinach.\nUses: Eggs, Spinach\nAlso needs: Feta\n\n" +
                "1. Whisk the eggs\n2. Cook with spinach",
            instructions,
        )
    }

    @Test
    fun `instructions with only steps have no leading blank line`() {
        val instructions = MealSuggestion(title = "Toast", steps = listOf("Toast the bread")).asInstructions()
        assertEquals("1. Toast the bread", instructions)
    }

    @Test
    fun `parse reads each ingredient with its amount, unit and where it's from`() {
        val suggestions = MealSuggestions.parse(
            """{"suggestions": [{"title": "Omelette", "ingredients": [
                {"amount": 6, "unit": "", "name": "eggs", "stock_item": "Eggs", "from": "stock"},
                {"amount": 0.5, "unit": "tsp", "name": "salt", "stock_item": "", "from": "staple"},
                {"amount": null, "unit": "", "name": "pepper", "from": "staple"},
                {"amount": 100, "unit": "g", "name": "feta", "from": "buy"},
                {"amount": 2, "name": "tomatoes", "stock_item": "Tomatoes", "from": "somewhere"},
                {"amount": 1, "name": "  "}
            ], "steps": ["Whisk the eggs"]}]}""",
        )
        val ingredients = suggestions.single().ingredients
        assertEquals(listOf("eggs", "salt", "pepper", "feta", "tomatoes"), ingredients.map { it.name })
        assertEquals(MealIngredient(6.0, "", "eggs", "Eggs", "stock"), ingredients[0])
        assertEquals("½ tsp", ingredients[1].amountText)
        assertEquals("", ingredients[2].amountText)
        assertEquals("100 g feta (to buy)", ingredients[3].line)
        // A "from" Basil didn't ask for: from stock when it names a stock item
        assertEquals("stock", ingredients[4].from)
    }

    @Test
    fun `a reply from before ingredients were asked for has none`() {
        assertTrue(MealSuggestions.parse("""{"suggestions": [{"title": "Soup"}]}""").single().ingredients.isEmpty())
    }

    @Test
    fun `amounts read as a person writes them`() {
        assertEquals("1.5 cup", MealIngredient(1.5, "cup", "rice").amountText)
        assertEquals("0.33 l", MealIngredient(1.0 / 3, "l", "milk").amountText)
        assertEquals("¼ tsp", MealIngredient(0.25, "tsp", "cumin").amountText)
        assertEquals("2 eggs", MealIngredient(2.0, "", "eggs").line)
    }

    @Test
    fun `the prompt asks for amounts for the servings, and staples listed as staples`() {
        val prompt = MealSuggestions.buildPrompt(
            listOf(item("1", "Rice")),
            expiringSoonDays = 3,
            today = today,
            request = MealRequest(meal = "Dinner", servings = 2),
        )
        assertTrue(prompt.contains("They're planning dinner for the whole household, 2 servings."))
        assertTrue(prompt.contains("the amount needed for 2 servings"))
        assertTrue(prompt.contains("\"from\": \"staple\""))
        assertTrue(prompt.contains("\"ingredients\": [{\"amount\": 2"))
        assertTrue(MealSuggestions.buildPrompt(emptyList(), 3, today).contains("the amount needed for 4 servings"))
    }

    @Test
    fun `with ingredients the instructions list them for the servings instead of uses`() {
        val instructions = MealSuggestion(
            title = "Omelette",
            summary = "A quick omelette.",
            uses = listOf("Eggs"),
            missing = listOf("Feta"),
            steps = listOf("Whisk the eggs"),
            ingredients = listOf(MealIngredient(6.0, "", "eggs", "Eggs"), MealIngredient(100.0, "g", "feta", from = "buy")),
        ).asInstructions(servings = 2)
        assertEquals("A quick omelette.\n\nServes 2\n- 6 eggs\n- 100 g feta (to buy)\n\n1. Whisk the eggs", instructions)
    }
}
