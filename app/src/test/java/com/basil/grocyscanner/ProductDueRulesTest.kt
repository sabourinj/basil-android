package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.ProductDueRules
import org.junit.Assert.assertEquals
import org.junit.Test

/** A product's rules as Grocy's product object takes them, its consume location with them. */
class ProductDueRulesTest {

    @Test
    fun `where it's used up from is saved with the due rules`() {
        val fields = ProductDueRules(days = 5, consumeLocationId = 3, moveOnOpen = true).toGrocyFields()
        assertEquals(5, fields["default_best_before_days"])
        assertEquals(3, fields["default_consume_location_id"])
        assertEquals(1, fields["move_on_open"])
        // None set: Grocy's null
        val own = ProductDueRules().toGrocyFields()
        assertEquals(true, own.containsKey("default_consume_location_id"))
        assertEquals(null, own["default_consume_location_id"])
        assertEquals(0, own["move_on_open"])
    }

    @Test
    fun `with none set, Use First shows and keeps to the product's own location`() {
        val none = ProductDueRules()
        assertEquals(4, none.useFirstShown(productLocationId = 4))
        // Picking the product's own location keeps none set
        assertEquals(null, none.pickUseFirst(4, productLocationId = 4, wasSet = null).consumeLocationId)
        // Another sets it, and picking the product's own again goes back to none set
        val pantry = none.pickUseFirst(2, productLocationId = 4, wasSet = null)
        assertEquals(2, pantry.consumeLocationId)
        assertEquals(2, pantry.useFirstShown(productLocationId = 4))
        assertEquals(null, pantry.pickUseFirst(4, productLocationId = 4, wasSet = null).consumeLocationId)
    }

    @Test
    fun `once one is set, picking the product's own location sets that one`() {
        val pantry = ProductDueRules(consumeLocationId = 2)
        assertEquals(4, pantry.pickUseFirst(4, productLocationId = 4, wasSet = 2).consumeLocationId)
    }

    @Test
    fun `Move when opened with none set saves the product's own location`() {
        assertEquals(4, ProductDueRules(moveOnOpen = true).forSave(productLocationId = 4).consumeLocationId)
        assertEquals(2, ProductDueRules(consumeLocationId = 2, moveOnOpen = true).forSave(4).consumeLocationId)
        assertEquals(null, ProductDueRules().forSave(4).consumeLocationId)
    }
}
