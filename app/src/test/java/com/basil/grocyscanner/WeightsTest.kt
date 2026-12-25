package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocyStockConsumeRequest
import com.basil.grocyscanner.domain.model.WeightConversion
import com.basil.grocyscanner.domain.model.WeightUnit
import com.basil.grocyscanner.domain.model.Weights
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Weighed products: which units are weights, factors from the server's conversions (standard
// ones only without), and a weighed entry's label using up the whole entry in Consume
class WeightsTest {

    @Test
    fun `weights are known by name or plural, case ignored`() {
        assertEquals(WeightUnit.OUNCE, Weights.unitOf("Ounce"))
        assertEquals(WeightUnit.OUNCE, Weights.unitOf("Unze", "ounces"))
        assertEquals(WeightUnit.POUND, Weights.unitOf("LB"))
        assertEquals(WeightUnit.POUND, Weights.unitOf(" pounds "))
        assertEquals(WeightUnit.GRAM, Weights.unitOf("Gram", "Grams"))
        assertEquals(WeightUnit.KILOGRAM, Weights.unitOf("kg"))
        assertTrue(Weights.isWeight("Kilogram"))
        assertFalse(Weights.isWeight("Piece", "Pieces"))
        assertFalse(Weights.isWeight("Pack"))
        assertFalse(Weights.isWeight(null))
    }

    @Test
    fun `the server's conversion comes first, either way round`() {
        val oz = 1
        val lb = 2
        // A server that rounds to 16.1: its factor wins over the standard 16
        val server = listOf(WeightConversion(null, lb, oz, 16.1))
        assertEquals(16.1, Weights.factor(lb, oz, server, WeightUnit.POUND, WeightUnit.OUNCE)!!, 1e-9)
        assertEquals(1 / 16.1, Weights.factor(oz, lb, server, WeightUnit.OUNCE, WeightUnit.POUND)!!, 1e-9)
        // The product's own before the general one
        val own = server + WeightConversion(7, lb, oz, 15.0)
        assertEquals(15.0, Weights.factor(lb, oz, own, WeightUnit.POUND, WeightUnit.OUNCE, productId = 7)!!, 1e-9)
        assertEquals(16.1, Weights.factor(lb, oz, own, WeightUnit.POUND, WeightUnit.OUNCE, productId = 8)!!, 1e-9)
        assertEquals(1.0, Weights.factor(oz, oz, server)!!, 0.0)
    }

    @Test
    fun `with no conversion on the server, the standard factors`() {
        assertEquals(16.0, Weights.factor(2, 1, emptyList(), WeightUnit.POUND, WeightUnit.OUNCE)!!, 0.001)
        assertEquals(1000.0, Weights.factor(4, 3, emptyList(), WeightUnit.KILOGRAM, WeightUnit.GRAM)!!, 0.0)
        assertEquals(28.3495, Weights.factor(1, 3, emptyList(), WeightUnit.OUNCE, WeightUnit.GRAM)!!, 1e-9)
        assertEquals(453.592, Weights.factor(2, 3, emptyList(), WeightUnit.POUND, WeightUnit.GRAM)!!, 1e-9)
        // Neither knows: none
        assertNull(Weights.factor(5, 6, emptyList()))
    }

    @Test
    fun `1 point 2 lb is 19 point 2 oz`() {
        val factor = Weights.factor(2, 1, listOf(WeightConversion(null, 2, 1, 16.0)), WeightUnit.POUND, WeightUnit.OUNCE)!!
        assertEquals(19.2, Weights.convert(1.2, factor), 0.0)
        assertEquals("19.2", Weights.format(Weights.convert(1.2, factor)))
        assertEquals("2", Weights.format(2.0))
    }

    @Test
    fun `a stock entry label names its entry, a product label doesn't`() {
        assertEquals("6123abc", Weights.stockEntryId("grcy:p:12:6123abc"))
        assertEquals("6123abc", Weights.stockEntryId(" GRCY:p:12:6123abc "))
        assertNull(Weights.stockEntryId("grcy:p:12"))
        assertNull(Weights.stockEntryId("grcy:b:3:x"))
        assertNull(Weights.stockEntryId("grcy:p:x:abc"))
        assertNull(Weights.stockEntryId("0123456789012"))
        assertNull(Weights.stockEntryId(null))
    }

    @Test
    fun `a weighed entry's label uses up the whole entry, anything else one`() {
        assertEquals(19.2, Weights.consumeAmount(weighed = true, entryLabel = true, entryAmount = 19.2), 0.0)
        // Counted in pieces, or the product's barcode: one, as before
        assertEquals(1.0, Weights.consumeAmount(weighed = false, entryLabel = true, entryAmount = 6.0), 0.0)
        assertEquals(1.0, Weights.consumeAmount(weighed = true, entryLabel = false, entryAmount = 19.2), 0.0)
        assertEquals(1.0, Weights.consumeAmount(weighed = true, entryLabel = true, entryAmount = null), 0.0)
        assertEquals(1.0, Weights.consumeAmount(weighed = true, entryLabel = true, entryAmount = 0.0), 0.0)
    }

    @Test
    fun `a consume from one entry names it, and an ordinary one doesn't`() {
        val one = GrocyJson.encodeToString(GrocyStockConsumeRequest(19.2, stockEntryId = "6123abc"))
        assertTrue(one, one.contains("\"stock_entry_id\":\"6123abc\""))
        val plain = GrocyJson.encodeToString(GrocyStockConsumeRequest(1.0))
        assertFalse(plain, plain.contains("stock_entry_id\":\""))
    }
}
