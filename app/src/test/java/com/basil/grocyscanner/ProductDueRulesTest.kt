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
        // Its own location: Grocy's null
        val own = ProductDueRules().toGrocyFields()
        assertEquals(true, own.containsKey("default_consume_location_id"))
        assertEquals(null, own["default_consume_location_id"])
        assertEquals(0, own["move_on_open"])
    }
}
