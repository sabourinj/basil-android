package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.ItemCategory
import com.basil.grocyscanner.domain.model.ProductSearch
import com.basil.grocyscanner.domain.model.StockGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Stock's search (sabourinj/Basil#65): the brand counts, and apostrophes and accents don't. */
class ProductSearchTest {

    private fun item(id: String, name: String, brand: String? = null, barcode: String? = null) = InventoryItem(
        id = id,
        name = name,
        brand = brand,
        barcode = barcode,
        category = ItemCategory.entries.first(),
        quantity = 1,
        unit = "Piece",
        lowStockThreshold = 0,
        locationName = "Pantry",
    )

    private val ramen = item("1", "Shiitake Ramen", brand = "Annie Chun\u2019s")
    private val noodles = item("2", "Chunky Noodles")
    private val creme = item("3", "Cr\u00E8me Fra\u00EEche")
    private val grocy = item("4", "Rice Noodles") // grocy: no brand

    @Test
    fun `the brand matches, whatever its case`() {
        assertTrue(ProductSearch.matches(ramen, "annie"))
        assertTrue(ProductSearch.matches(ramen, "ANNIE CHUN"))
        assertFalse(ProductSearch.matches(noodles, "annie"))
    }

    @Test
    fun `apostrophes are ignored on both sides`() {
        assertTrue(ProductSearch.matches(ramen, "annie chuns"))
        assertTrue(ProductSearch.matches(ramen, "Annie Chun's"))
        assertTrue(ProductSearch.matches(ramen, "annie chun\u2019s"))
    }

    @Test
    fun `accents are ignored`() {
        assertTrue(ProductSearch.matches(creme, "creme fraiche"))
        assertTrue(ProductSearch.matches(creme, "cr\u00E8me"))
    }

    @Test
    fun `every word must match, in the name or the brand`() {
        assertTrue(ProductSearch.matches(ramen, "chuns ramen"))
        assertFalse(ProductSearch.matches(ramen, "chuns udon"))
    }

    @Test
    fun `a product without a brand still matches by name, group, place and barcode`() {
        assertTrue(ProductSearch.matches(grocy, "rice"))
        assertTrue(ProductSearch.matches(grocy, "pantry"))
        assertTrue(ProductSearch.matches(item("5", "Salt", barcode = "0041234"), "41234"))
        assertFalse(ProductSearch.matches(grocy, "annie"))
        assertTrue(ProductSearch.matches(grocy, "  "))
    }

    @Test
    fun `suggestions find a brand after the names that match`() {
        val stock = listOf(ramen, noodles, creme, grocy)
        assertEquals(listOf("Chunky Noodles", "Shiitake Ramen"), StockGroup.suggest(stock, "chun").map { it.primary.name })
        assertEquals(listOf("Shiitake Ramen"), StockGroup.suggest(stock, "annie chuns").map { it.primary.name })
        assertEquals(listOf("Cr\u00E8me Fra\u00EEche"), StockGroup.suggest(stock, "creme").map { it.primary.name })
    }
}
