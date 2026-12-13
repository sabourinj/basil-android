package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocyProductDto
import com.basil.grocyscanner.data.remote.GrocyStockConsumeRequest
import com.basil.grocyscanner.data.remote.GrocyStockLogEntryDto
import com.basil.grocyscanner.data.repository.InventoryCacheBundle
import com.basil.grocyscanner.data.remote.jsonFields
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// Grocy's JSON read as Moshi's lenient adapters read it before
class GrocyJsonTest {

    private fun product(fields: String) = GrocyJson.decodeFromString<GrocyProductDto>("""{"id":1,"name":"P",$fields}""")

    @Test
    fun `numbers as strings, booleans and blanks`() {
        val p = product(""""location_id":" 3 ","product_group_id":"","min_stock_amount":"2.5","no_own_stock":true,"default_price":true""")
        assertEquals(3, p.locationId)
        // Blank where a field can be empty is no value, not 0
        assertNull(p.productGroupId)
        assertEquals(2.5, p.minStockAmount!!, 0.0)
        assertEquals(1, p.noOwnStock)
        // A boolean isn't a price
        assertNull(p.defaultPrice)
    }

    @Test
    fun `fields that can't be empty fall back to zero`() {
        val log = GrocyJson.decodeFromString<GrocyStockLogEntryDto>("""{"id":"","product_id":null,"amount":"x"}""")
        assertEquals(0, log.id)
        assertEquals(0, log.productId)
        assertEquals(0.0, log.amount, 0.0)
    }

    @Test
    fun `userfield values read as Moshi read them`() {
        val p = product(""""userfields":{"a":"1","b":2,"c":true,"d":null,"e":{"x":1}}""")
        val uf = p.userfields!!
        assertEquals("1", uf["a"])
        assertEquals(2.0, uf["b"])
        assertEquals(true, uf["c"])
        assertNull(uf["d"])
        assertEquals(mapOf("x" to 1.0), uf["e"])
    }

    @Test
    fun `requests send defaults and leave out nulls`() {
        assertEquals(
            """{"amount":1.0,"transaction_type":"consume","spoiled":false}""",
            GrocyJson.encodeToString(GrocyStockConsumeRequest(amount = 1.0)),
        )
        assertEquals("""{"a":1}""", jsonFields(mapOf("a" to 1, "b" to null), keepNulls = false).toString())
        assertEquals("""{"a":1,"b":null}""", jsonFields(mapOf("a" to 1, "b" to null), keepNulls = true).toString())
    }

    @Test
    fun `a cache Moshi wrote still reads`() {
        val moshiWritten = """{"serverUrl":"https://g/","stock":[{"product_id":7,"amount":2.0,"product":{"id":7,"name":"Ketchup",
            "userfields":{"do_not_buy":"1"}}}],"products":[{"id":7,"name":"Ketchup","location_id":2}],"locations":[{"id":2,"name":"Pantry"}],
            "groups":[],"units":[],"barcodes":[],"shoppingListEntries":[],"shoppingLists":[],"locationStockEntries":[]}"""
        val bundle = GrocyJson.decodeFromString<InventoryCacheBundle>(moshiWritten)
        assertEquals("https://g/", bundle.serverUrl)
        assertEquals("1", bundle.stock.single().product!!.userfields!!["do_not_buy"])
        assertEquals(2, bundle.products.single().locationId)
        // And what Basil writes now reads back the same
        assertEquals(bundle, GrocyJson.decodeFromString<InventoryCacheBundle>(GrocyJson.encodeToString(bundle)))
    }
}
