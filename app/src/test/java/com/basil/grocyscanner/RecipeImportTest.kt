package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.ImportProduct
import com.basil.grocyscanner.domain.model.MealIngredient
import com.basil.grocyscanner.domain.model.PluItem
import com.basil.grocyscanner.domain.model.RecipeImport
import com.basil.grocyscanner.domain.model.RecipePhoto
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
        val prompt = RecipeImport.buildPrompt(listOf(ImportProduct("Bananas", false), ImportProduct("Eggs", true)), listOf("Apples", "Peppers"))
        assertTrue(prompt.contains("\nBananas\n"))
        assertTrue(prompt.contains("\nEggs (generic)\n"))
        assertTrue(prompt.contains("Apples, Peppers"))
        assertTrue(prompt.contains("stock_item"))
        assertTrue(prompt.contains("\"photo\""))
        assertTrue(prompt.contains("Produce names:\nApples, Peppers\n"))
        // None to list says so, as on Basil Web
        assertTrue(RecipeImport.buildPrompt(emptyList()).contains("The household's products:\n(none)\n\nProduce names:\n(none)\n"))
        assertFalse(prompt.contains("(none)"))
    }

    @Test
    fun genericProductsAreParentsOrKeepNoStock() {
        val listed = RecipeImport.products(
            listOf(
                RecipeImport.ProductRow(1, "Eggs", active = true, parentId = null, noOwnStock = false),
                RecipeImport.ProductRow(2, "Large Brown Eggs", active = true, parentId = 1, noOwnStock = false),
                RecipeImport.ProductRow(3, "Water", active = true, parentId = null, noOwnStock = true),
                RecipeImport.ProductRow(4, "Old Flour", active = false, parentId = null, noOwnStock = false),
                // A parent only an inactive product points at isn't generic
                RecipeImport.ProductRow(5, "Milk", active = true, parentId = null, noOwnStock = false),
                RecipeImport.ProductRow(6, "Old Milk", active = false, parentId = 5, noOwnStock = false),
                // Basil's Parent Product mark, with no brands yet
                RecipeImport.ProductRow(7, "Cheese", active = true, parentId = null, noOwnStock = false, isParent = true),
            ),
        )
        assertEquals(
            listOf(ImportProduct("Cheese", true), ImportProduct("Eggs", true), ImportProduct("Large Brown Eggs", false), ImportProduct("Milk", false), ImportProduct("Water", true)),
            listed,
        )
    }

    @Test
    fun stockItemLosesTheGenericMark() {
        val read = RecipeImport.parse(
            """{"found": true, "title": "Eggs", "ingredients": [{"amount": 2, "unit": "", "name": "eggs", "stock_item": "Eggs (generic)", "from": "stock"}], "steps": ["Boil."]}""",
        )
        assertEquals("Eggs", read.ingredients.single().stockItem)
    }

    @Test
    fun readsThePhotosPlace() {
        val read = RecipeImport.parse(
            """{"found": true, "title": "Pie", "steps": ["Bake."], "photo": {"found": true, "page": 1, "box": [100, 200, 600, 900]}}""",
        )
        assertEquals(RecipePhoto(page = 1, top = 100, left = 200, bottom = 600, right = 900), read.photo)
        // Not found, an empty box or one the wrong way round: no photo
        listOf(
            """"photo": {"found": false, "page": 0, "box": [0, 0, 0, 0]}""",
            """"photo": {"found": true, "page": 0, "box": [0, 0, 0, 0]}""",
            """"photo": {"found": true, "page": 0, "box": [500, 0, 100, 1000]}""",
            """"photo": {"found": true, "page": 0, "box": [0, 0, 1000]}""",
            """"photo": {"found": true, "page": -1, "box": [0, 0, 1000, 1000]}""",
        ).forEach { photo ->
            assertNull(photo, RecipeImport.parse("""{"found": true, "title": "Pie", "steps": ["Bake."], $photo}""").photo)
        }
        // Out of range, clamped
        val wide = RecipeImport.parse("""{"found": true, "title": "Pie", "steps": ["Bake."], "photo": {"found": true, "page": 0, "box": [-5, 0, 1200, 1000]}}""")
        assertEquals(RecipePhoto(0, 0, 0, 1000, 1000), wide.photo)
    }

    @Test
    fun cropsThePhotoInPixels() {
        // The top half's right two thirds of a 3000 × 2000 picture
        val box = RecipePhoto(page = 0, top = 0, left = 333, bottom = 500, right = 1000).crop(3000, 2000)!!
        assertArrayEquals(intArrayOf(999, 0, 3000, 1000), box)
        // Rounding out, never past the edges
        assertArrayEquals(intArrayOf(0, 0, 1001, 1001), RecipePhoto(0, 0, 0, 1000, 1000).crop(1001, 1001))
        // A sliver, or a tiny picture, is no photo
        assertNull(RecipePhoto(0, 0, 0, 50, 1000).crop(2000, 2000))
        assertNull(RecipePhoto(0, 0, 0, 1000, 1000).crop(50, 50))
        assertNull(RecipePhoto(0, 0, 0, 1000, 1000).crop(0, 100))
    }

    @Test
    fun aPhotoInAPdfIsItsPage() {
        val pdf = "application/pdf"
        // One PDF alone: Gemini's number is its page
        assertEquals(0 to 2, RecipeImport.pdfPhoto(RecipePhoto(2, 0, 0, 500, 500), listOf(pdf)))
        // A PDF among pictures: that attachment, its first page
        assertEquals(1 to 0, RecipeImport.pdfPhoto(RecipePhoto(1, 0, 0, 500, 500), listOf("image/jpeg", pdf)))
        // A picture, text, or an attachment that isn't there: not a PDF's
        assertNull(RecipeImport.pdfPhoto(RecipePhoto(0, 0, 0, 500, 500), listOf("image/jpeg", pdf)))
        assertNull(RecipeImport.pdfPhoto(RecipePhoto(0, 0, 0, 500, 500), listOf("")))
        assertNull(RecipeImport.pdfPhoto(RecipePhoto(3, 0, 0, 500, 500), listOf("image/jpeg", pdf)))
    }

    @Test
    fun produceNamesOnceEach() {
        val items = listOf(
            PluItem("4011", "Fruits", "BANANAS", "Yellow", "", ""),
            PluItem("4237", "Fruits", "BANANAS", "Red", "", ""),
            PluItem("4088", "Vegetables", "PEPPERS (CAPSICUMS)", "Red", "", ""),
        )
        assertEquals(listOf("Bananas", "Peppers"), RecipeImport.produceNames(items))
    }
}
