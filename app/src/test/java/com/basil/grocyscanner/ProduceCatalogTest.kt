package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.ProduceCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ProduceCatalogTest {
    // The list Basil ships, so a bad update to it fails here
    private val items = ProduceCatalog.parse(File("src/main/assets/${ProduceCatalog.ASSET}").readText())

    private fun item(code: String) = items.first { it.code == code }

    @Test
    fun `the bundled list reads in full`() {
        assertTrue("only ${items.size} codes", items.size > 1_000)
        assertTrue(items.all { it.code.length == 4 && it.commodityLabel.isNotBlank() })
    }

    @Test
    fun `names read like a shopper would say them`() {
        assertEquals("Bananas", item("4011").commodityLabel)
        assertEquals("Bananas (Yellow)", item("4011").productName(organic = false))
        assertEquals("Organic Avocados (Hass, Large)", item("4225").productName(organic = true))
        assertEquals("Peppers", item("4088").commodityLabel)
    }

    @Test
    fun `codes find their produce, organic ones too`() {
        assertEquals("4011", ProduceCatalog.search(items, "4011").first().code)
        assertEquals("4011", ProduceCatalog.search(items, "94011").first().code)
        assertEquals("4011", ProduceCatalog.organicCode("94011"))
        assertNull(ProduceCatalog.organicCode("4011"))
        assertEquals("94011", item("4011").barcode(organic = true))
    }

    @Test
    fun `words find produce in any order and plural`() {
        val hass = ProduceCatalog.search(items, "hass avocados")
        assertTrue(hass.isNotEmpty() && hass.all { it.commodity == "AVOCADOS" && "Hass" in it.variety })
        assertTrue(ProduceCatalog.search(items, "red bell").any { it.code == "4088" })
        assertTrue(ProduceCatalog.search(items, "potatoes").any { it.commodity == "POTATO" })
        // Accents don't matter either way
        assertTrue(ProduceCatalog.search(items, "jalapeño").any { "Jalapeno" in it.variety })
        assertEquals("BANANAS", ProduceCatalog.search(items, "banana").first().commodity)
    }

    @Test
    fun `each kind gets its own picture`() {
        assertEquals("🍌", item("4011").emoji)
        assertEquals("🫑", item("4088").emoji)
        assertEquals("🥑", item("4225").emoji)
        assertEquals("🍍", items.first { it.commodity == "PINEAPPLE" }.emoji)
        assertEquals("🌶️", items.first { "Jalapeno" in it.variety }.emoji)
    }
}
