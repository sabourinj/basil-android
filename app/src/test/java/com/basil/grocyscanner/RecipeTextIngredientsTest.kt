package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.CountLabel
import com.basil.grocyscanner.domain.model.RecipeIngredient
import com.basil.grocyscanner.domain.model.RecipeIngredients
import com.basil.grocyscanner.domain.model.TextIngredient
import com.basil.grocyscanner.ui.more.ProductSearch
import com.basil.grocyscanner.domain.model.ImportProduct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeTextIngredientsTest {
    @Test
    fun chipsAreEachWordThenThePhrase() {
        assertEquals(listOf("chicken", "nuggets", "chicken nuggets"), CountLabel.chips("6 chicken nuggets"))
        assertEquals(listOf("flour", "tortillas", "flour tortillas"), CountLabel.chips("1 1/2 flour tortillas"))
        assertEquals(listOf("large", "eggs", "large eggs"), CountLabel.chips("2-3 large eggs,"))
        assertEquals(listOf("small", "onions", "small onions"), CountLabel.chips("½ small onions"))
    }

    @Test
    fun noChipsWithoutAChoice() {
        // One word is already what it reads as
        assertEquals(emptyList<String>(), CountLabel.chips("6 tortillas"))
        // Not a count first
        assertEquals(emptyList<String>(), CountLabel.chips("a pinch of salt"))
        assertEquals(emptyList<String>(), CountLabel.chips("6"))
        assertEquals(emptyList<String>(), CountLabel.chips(null))
        assertEquals(emptyList<String>(), CountLabel.chips(""))
    }

    @Test
    fun aChipKeepsTheCount() {
        assertEquals("6 nuggets", CountLabel.apply("6 chicken nuggets", "nuggets"))
        assertEquals("1.5 chicken nuggets", CountLabel.apply("1.5 nuggets", "chicken nuggets"))
        assertEquals("2-3 eggs", CountLabel.apply("2-3 large eggs", "eggs"))
        // Not a count: as it was
        assertEquals("a pinch", CountLabel.apply("a pinch", "pinch"))
        assertEquals("chicken nuggets", CountLabel.current("6 chicken nuggets"))
        assertEquals("nuggets", CountLabel.current("6 nuggets"))
        assertNull(CountLabel.current("some"))
    }

    @Test
    fun onlyASingleUnitRowHasChips() {
        fun row(single: Boolean) = RecipeIngredient(
            id = 1, productId = 2, name = "Nuggets", amount = "6 chicken nuggets", note = null, group = null,
            inStock = true, onList = false, status = "1 in stock", singleUnit = single,
        )
        assertEquals(3, row(true).countChips.size)
        assertTrue(row(false).countChips.isEmpty())
    }

    @Test
    fun textIngredientsReadAsWritten() {
        val garlic = TextIngredient("garlic", "2 cloves", "minced")
        assertEquals("2 cloves", garlic.amount)
        assertEquals("2 cloves garlic", garlic.linkedLabel)
        assertEquals("saffron", TextIngredient("saffron").linkedLabel)
        assertEquals(TextIngredient.MAX_AMOUNT, TextIngredient("x".repeat(80), "2").linkedLabel.length)
        // A recipe with only text-only ingredients isn't empty
        assertFalse(RecipeIngredients(emptyList(), listOf(garlic)).isEmpty)
        assertTrue(RecipeIngredients(emptyList()).isEmpty)
    }

    @Test
    fun linkSearchPutsGenericFirst() {
        val products = listOf(ImportProduct("Large Brown Eggs", false), ImportProduct("Eggs", true), ImportProduct("Eggplant", false))
        assertEquals(listOf("Eggs", "Large Brown Eggs"), ProductSearch.matches(products, "eggs").map { it.name })
        // Nothing with every word: what has any
        assertEquals(listOf("Eggs", "Large Brown Eggs"), ProductSearch.matches(products, "free range eggs").map { it.name })
    }
}
