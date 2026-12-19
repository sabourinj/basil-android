package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.BarcodeLookupRepository
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocyProductDto
import com.basil.grocyscanner.data.remote.GrocySystemInfoDto
import com.basil.grocyscanner.data.remote.ProductFlag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Brand, Leftover and Do Not Buy: columns on Basil Server, userfields (or nothing) on grocy. */
class ProductFieldsTest {

    private fun product(json: String) = GrocyJson.decodeFromString<GrocyProductDto>(json)

    @Test
    fun basilServerColumnsWinOverOldUserfields() {
        // The migration left the old userfield behind; the column is what counts now
        val p = product("""{"id":1,"name":"Chili","brand":"Acme","leftover":0,"do_not_buy":1,"userfields":{"leftover":"1"}}""")
        assertTrue(p.hasFlagColumns)
        assertFalse(p.isFlagged(ProductFlag.LEFTOVER))
        assertTrue(p.isFlagged(ProductFlag.DO_NOT_BUY))
        assertEquals("Acme", p.brand)
    }

    @Test
    fun grocyKeepsFlagsInUserfields() {
        val p = product("""{"id":1,"name":"Chili","userfields":{"leftover":"1","do_not_buy":null}}""")
        assertFalse(p.hasFlagColumns)
        assertTrue(p.isFlagged(ProductFlag.LEFTOVER))
        assertFalse(p.isFlagged(ProductFlag.DO_NOT_BUY))
        assertEquals(null, p.brand)
    }

    @Test
    fun featuresSayWhetherTheServerHasThem() {
        val basil = GrocyJson.decodeFromString<GrocySystemInfoDto>(
            """{"server":{"name":"basil-server","features":["product_brand","product_flags"]}}""",
        )
        assertTrue(basil.productBrand && basil.productFlags)
        val grocy = GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"grocy_version":{"Version":"4.5.0"}}""")
        assertFalse(grocy.productBrand || grocy.productFlags)
    }

    @Test
    fun theFirstCatalogBrandIsTheMaker() {
        assertEquals("Ferrero", BarcodeLookupRepository.firstBrand("Ferrero, Nutella"))
        assertEquals("Life Wtr", BarcodeLookupRepository.firstBrand(" Life Wtr "))
        assertEquals("", BarcodeLookupRepository.firstBrand(" , "))
    }
}
