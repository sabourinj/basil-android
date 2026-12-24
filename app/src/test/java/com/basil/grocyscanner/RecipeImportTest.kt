package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.MealIngredient
import com.basil.grocyscanner.domain.model.RecipeImport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeImportTest {
    @Test
    fun readsTitleIngredientsAndSteps() {
        val read = RecipeImport.parse(
            """
            {"found": true, "title": "GRANDMA'S APPLE PIE", "servings": 8,
             "ingredients": [
               {"amount": 2, "unit": "piece", "name": "bananas", "note": "large, ripe, mashed", "stock_item": "Bananas", "from": "stock"},
               {"amount": 1, "unit": "pinch", "name": "salt", "from": "staple"},
               {"name": "  "},
               {"amount": 0, "name": "cinnamon", "from": "weird"}
             ],
             "steps": ["1. Heat the oven.", "Step 2: Mix it.", "  ", null, "3) Bake."]}
            """.trimIndent(),
        )
        assertEquals("Grandma's Apple Pie", read.name)
        assertEquals(8, read.servings)
        assertEquals(listOf("Heat the oven.", "Mix it.", "Bake."), read.steps)
        assertEquals(3, read.ingredients.size)
        val bananas = read.ingredients[0]
        assertEquals("Bananas", bananas.stockItem)
        assertEquals("large, ripe, mashed", bananas.note)
        assertEquals(MealIngredient.FROM_STAPLE, read.ingredients[1].from)
        // No amount, and an unknown source is something to buy
        assertEquals(null, read.ingredients[2].amount)
        assertEquals(MealIngredient.FROM_BUY, read.ingredients[2].from)
    }

    @Test
    fun servingsOutOfRangeAreFour() {
        val read = RecipeImport.parse("""```json
            {"found": true, "title": "Soup", "servings": 0, "steps": ["Simmer."]}
            ```""")
        assertEquals(4, read.servings)
        assertEquals("Soup", read.name)
    }

    @Test
    fun notARecipeSaysWhy() {
        val e = assertThrows(IllegalArgumentException::class.java) {
            RecipeImport.parse("""{"found": false, "problem": "It's a photo of a cat."}""")
        }
        assertEquals("That doesn't look like a recipe: It's a photo of a cat.", e.message)
        assertThrows(IllegalArgumentException::class.java) { RecipeImport.parse("""{"found": true, "title": "Empty"}""") }
        assertThrows(IllegalArgumentException::class.java) { RecipeImport.parse("not json") }
    }

    @Test
    fun freeNameSkipsTakenNames() {
        assertEquals("Banana Bread (3)", RecipeImport.freeName("Banana Bread", listOf("banana bread", "Banana Bread (2)")))
        assertEquals("Soup", RecipeImport.freeName("Soup", listOf("Stew")))
    }

    @Test
    fun promptListsProductsAndShape() {
        val prompt = RecipeImport.buildPrompt(listOf("Bananas", "Flour"))
        assertTrue(prompt.contains("Bananas"))
        assertTrue(prompt.contains("stock_item"))
    }
}
