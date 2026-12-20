package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.BarcodeLookupRepository
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocyProductBarcodeDto
import com.basil.grocyscanner.data.remote.GrocyProductDto
import com.basil.grocyscanner.data.remote.GrocyProductGroupDto
import com.basil.grocyscanner.data.remote.GrocySystemInfoDto
import com.basil.grocyscanner.data.remote.ProductFlag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Brand, Leftover, Do Not Buy, Parent Product, a group's Expiration Strategy and a barcode's Auto
 * Print Label: columns on Basil Server, userfields (or nothing) on grocy.
 */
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
    fun parentProductHasItsOwnColumn() {
        // Basil Server since migration 9009: the column wins over the old userfield
        val basil = product("""{"id":1,"name":"Ketchup","leftover":0,"do_not_buy":0,"parent_product":1,"userfields":{"parent_product":"0"}}""")
        assertTrue(basil.hasColumn(ProductFlag.PARENT_PRODUCT))
        assertTrue(basil.isFlagged(ProductFlag.PARENT_PRODUCT))

        // A Basil Server from before it has the flag columns but not this one: the userfield counts
        val older = product("""{"id":1,"name":"Ketchup","leftover":0,"do_not_buy":0,"userfields":{"parent_product":"1"}}""")
        assertTrue(older.hasFlagColumns)
        assertFalse(older.hasColumn(ProductFlag.PARENT_PRODUCT))
        assertTrue(older.isFlagged(ProductFlag.PARENT_PRODUCT))

        val grocy = product("""{"id":1,"name":"Ketchup","userfields":{"parent_product":"1"}}""")
        assertFalse(grocy.hasColumn(ProductFlag.PARENT_PRODUCT))
        assertTrue(grocy.isFlagged(ProductFlag.PARENT_PRODUCT))
        assertFalse(product("""{"id":1,"name":"Ketchup","userfields":null}""").isFlagged(ProductFlag.PARENT_PRODUCT))
    }

    @Test
    fun expirationStrategyFromTheColumnOrTheUserfield() {
        fun group(json: String) = GrocyJson.decodeFromString<GrocyProductGroupDto>(json)
        assertEquals("not_required", group("""{"id":1,"name":"Bread","expiration_strategy":"not_required","userfields":{"expiration_strategy":"user_entry"}}""").expirationStrategy)
        assertEquals("user_entry", group("""{"id":1,"name":"Bread","userfields":{"expiration_strategy":"user_entry"}}""").expirationStrategy)
        assertNull(group("""{"id":1,"name":"Bread","userfields":null}""").expirationStrategy)
    }

    @Test
    fun autoPrintLabelFromTheColumnOrTheUserfield() {
        fun barcode(json: String) = GrocyJson.decodeFromString<GrocyProductBarcodeDto>(json)
        assertTrue(barcode("""{"id":1,"barcode":"012","auto_print_label":1}""").autoPrintLabel)
        assertFalse(barcode("""{"id":1,"barcode":"012","auto_print_label":"0","userfields":{"auto_print_label":"1"}}""").autoPrintLabel)
        assertTrue(barcode("""{"id":1,"barcode":"012","userfields":{"auto_print_label":"1"}}""").autoPrintLabel)
        assertFalse(barcode("""{"id":1,"barcode":"012","userfields":{"auto_print_label":"0"}}""").autoPrintLabel)
        assertFalse(barcode("""{"id":1,"barcode":"012"}""").autoPrintLabel)
    }

    @Test
    fun featuresSayWhetherTheServerHasThem() {
        val basil = GrocyJson.decodeFromString<GrocySystemInfoDto>(
            """{"server":{"name":"basil-server","features":["product_brand","product_flags"]}}""",
        )
        assertTrue(basil.productBrand && basil.productFlags)
        assertFalse(basil.productFields)
        val newer = GrocyJson.decodeFromString<GrocySystemInfoDto>(
            """{"server":{"name":"basil-server","features":["product_flags","product_fields"]}}""",
        )
        assertTrue(newer.productFields)
        val grocy = GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"grocy_version":{"Version":"4.5.0"}}""")
        assertFalse(grocy.productBrand || grocy.productFlags || grocy.productFields)
    }

    @Test
    fun theFirstCatalogBrandIsTheMaker() {
        assertEquals("Ferrero", BarcodeLookupRepository.firstBrand("Ferrero, Nutella"))
        assertEquals("Life Wtr", BarcodeLookupRepository.firstBrand(" Life Wtr "))
        assertEquals("", BarcodeLookupRepository.firstBrand(" , "))
    }
}
