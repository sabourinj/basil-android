package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.DeleteImpact
import org.junit.Assert.assertEquals
import org.junit.Test

class DeleteImpactTest {
    @Test
    fun nothingElse_isTheBasicWarning() {
        assertEquals("This removes the product and all its stock. It can't be undone.", DeleteImpact().warning())
        assertEquals(DeleteImpact().warning(), DeleteImpact.BASIC)
    }

    @Test
    fun namesRecipesAndCountsTheRest() {
        assertEquals(
            "This removes the product and all its stock. It also comes out of 4 recipes (Chili, Soup, Tacos and 1 more), " +
                "takes its 12 purchases out of your history, comes off the meal plan and comes off the shopping list. It can't be undone.",
            DeleteImpact(listOf("Chili", "Soup", "Tacos", "Wraps"), purchases = 12, mealPlan = 2, shopping = 1).warning(),
        )
        assertEquals(
            "This removes the product and all its stock. It also takes its purchase out of your history. It can't be undone.",
            DeleteImpact(purchases = 1).warning(),
        )
        assertEquals(
            "This removes the product and all its stock. It also comes out of 1 recipe (Chili) and comes off the shopping list. It can't be undone.",
            DeleteImpact(listOf("Chili"), shopping = 3).warning(),
        )
    }

    @Test
    fun toReview_startsWithWhatsInStock() {
        assertEquals("2 gallons", DeleteImpact.stockText(2.0, "gallon", "gallons"))
        assertEquals("1 gallon", DeleteImpact.stockText(1.0, "gallon", "gallons"))
        assertEquals("1.5 Pack", DeleteImpact.stockText(1.5, "Pack", ""))
        assertEquals("3", DeleteImpact.stockText(3.0, null, null))
        assertEquals(null, DeleteImpact.stockText(0.0, "gallon", "gallons"))
        assertEquals(
            "Milk has 2 gallons in stock. This removes the product and all its stock. It also comes off the shopping list. It can't be undone.",
            DeleteImpact(shopping = 1, stock = "2 gallons").warning("Milk"),
        )
        // None in stock: the plain warning
        assertEquals(DeleteImpact.BASIC, DeleteImpact().warning("Milk"))
    }
}
