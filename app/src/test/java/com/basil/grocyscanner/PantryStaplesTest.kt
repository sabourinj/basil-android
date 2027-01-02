package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.ImportProduct
import com.basil.grocyscanner.domain.model.PantryStaples
import com.basil.grocyscanner.domain.model.RecipeImport
import com.basil.grocyscanner.domain.model.Staples
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The household's pantry staples (sabourinj/Basil#85): one list for meal ideas and recipe import. */
class PantryStaplesTest {

    @Test
    fun wordsReadAsAList() {
        assertEquals("salt, pepper, cooking oil and water", Staples.words(Staples.DEFAULT))
        assertEquals("salt", Staples.words(listOf("salt")))
        assertEquals("nothing (none are listed)", Staples.words(emptyList()))
    }

    @Test
    fun chipsTickAndAdd() {
        val s = PantryStaples(staples = listOf("salt", "smoked paprika"), choices = listOf("salt", "pepper"))
        assertEquals(listOf("salt", "pepper", "smoked paprika"), Staples.shown(s))
        assertEquals(listOf("smoked paprika"), Staples.toggle(s.staples, "salt"))
        assertEquals(listOf("salt", "smoked paprika", "pepper"), Staples.toggle(s.staples, "pepper"))
        assertEquals(listOf("salt", "smoked paprika", "olive oil"), Staples.add(s.staples, "  Olive   Oil "))
        assertEquals(s.staples, Staples.add(s.staples, "SALT"))
        assertEquals(s.staples, Staples.add(s.staples, "   "))
    }

    @Test
    fun theImportPromptNamesTheHouseholdsStaples() {
        val products = listOf(ImportProduct("Eggs", generic = true))
        assertTrue(RecipeImport.buildPrompt(products).contains("\"staple\" for salt, pepper, cooking oil and water;"))
        assertTrue(RecipeImport.buildPrompt(products, staples = listOf("salt", "butter")).contains("\"staple\" for salt and butter;"))
    }
}
