package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.RecipeSteps
import org.junit.Assert.assertEquals
import org.junit.Test

class RecipeStepsTest {

    @Test
    fun `a numbered list in the description is its steps`() {
        assertEquals(
            listOf("Boil the water", "Add the pasta & salt", "Drain"),
            RecipeSteps.split("<ol><li>Boil the water</li><li>Add the pasta &amp; salt</li><li>Drain</li></ol>"),
        )
    }

    @Test
    fun `paragraphs, lines and their own numbers or bullets`() {
        assertEquals(
            listOf("Heat the oil", "Fry the onion", "Serve"),
            RecipeSteps.split("<p>1. Heat the oil</p><p>Step 2: Fry the onion<br></p><p>• Serve</p>"),
        )
        assertEquals(listOf("Chop", "Stir"), RecipeSteps.split("1) Chop\r\n\r\n- Stir\n"))
        assertEquals(emptyList<String>(), RecipeSteps.split(null))
        assertEquals(emptyList<String>(), RecipeSteps.split("<p><br></p>"))
    }

    @Test
    fun `a step's own number in the middle of it stays`() {
        assertEquals(listOf("Bake for 20 minutes at 180 C"), RecipeSteps.split("Bake for 20 minutes at 180 C"))
    }

    @Test
    fun `steps are written as Basil Server writes them, and read back the same`() {
        val steps = listOf("Mix <a> & <b>", "Rest\nthen bake")
        val html = RecipeSteps.render(steps)
        assertEquals("<ol><li>Mix &lt;a&gt; &amp; &lt;b&gt;</li><li>Rest<br>then bake</li></ol>", html)
        assertEquals(listOf("Mix <a> & <b>", "Rest", "then bake"), RecipeSteps.split(html))
        assertEquals("", RecipeSteps.render(emptyList()))
    }

    @Test
    fun `saving drops blank steps and trims the rest`() {
        assertEquals(listOf("Chop", "Stir"), RecipeSteps.clean(listOf("  Chop ", "", "   ", "Stir\r")))
    }
}
