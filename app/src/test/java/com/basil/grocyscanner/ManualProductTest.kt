package com.basil.grocyscanner

import com.basil.grocyscanner.data.GrocyScanApi
import com.basil.grocyscanner.domain.model.ManualProduct
import com.basil.grocyscanner.domain.model.ManualProductDraft
import com.basil.grocyscanner.domain.model.ManualProductRules
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocySystemInfoDto
import com.basil.grocyscanner.domain.model.NewProductChoice
import com.basil.grocyscanner.domain.model.NewProductOptions
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Create product, for a scanned barcode no lookup knew: when it's offered, what the sheet
// starts with, and what's left to Gemini
class ManualProductTest {

    private val options = NewProductOptions(
        groups = listOf(NewProductChoice(1, "Dairy"), NewProductChoice(2, "Snacks")),
        locations = listOf(NewProductChoice(10, "Fridge"), NewProductChoice(11, "Pantry")),
        units = listOf(NewProductChoice(20, "Pack"), NewProductChoice(21, "Piece")),
    )

    @Test
    fun `offered only on a purchase, to someone who may add products, with a way to make one`() {
        assertTrue(ManualProduct.offered(purchasing = true, mayAddProducts = true, canCreate = true))
        assertFalse(ManualProduct.offered(purchasing = false, mayAddProducts = true, canCreate = true))
        // View on Stock on Basil Server: the scan says not found, as before
        assertFalse(ManualProduct.offered(purchasing = true, mayAddProducts = false, canCreate = true))
        assertFalse(ManualProduct.offered(purchasing = true, mayAddProducts = true, canCreate = false))
    }

    @Test
    fun `a name is required, and not too long`() {
        assertNotNull(ManualProduct.nameError(""))
        assertNotNull(ManualProduct.nameError("   "))
        assertNotNull(ManualProduct.nameError("x".repeat(ManualProduct.NAME_MAX + 1)))
        assertNull(ManualProduct.nameError("Oat milk"))
        // Spaces at the ends don't count against it
        assertNull(ManualProduct.nameError("  " + "x".repeat(ManualProduct.NAME_MAX) + "  "))
    }

    @Test
    fun `a name another product has is refused on grocy, allowed with duplicate_names`() {
        val names = listOf("Butter", "Oat Milk")
        assertNotNull(ManualProduct.nameRefusal("oat milk ", names, duplicateNames = false))
        assertNull(ManualProduct.nameRefusal("Oat milk", names, duplicateNames = true))
        assertNull(ManualProduct.nameRefusal("Rice", names, duplicateNames = false))
    }

    @Test
    fun `with duplicate_names a taken name gets a soft hint, mentioning a brand where there are brands`() {
        val rules = ManualProductRules(brand = true, duplicateNames = true, existingNames = listOf("Oat Milk"))
        val hint = ManualProduct.nameHint("oat milk", rules)
        assertNotNull(hint)
        assertTrue(hint!!.contains("brand"))
        assertFalse(ManualProduct.nameHint("oat milk", rules.copy(brand = false))!!.contains("brand"))
        assertNull(ManualProduct.nameHint("Rice", rules))
        assertNull(ManualProduct.nameHint("", rules))
        // On grocy it's refused instead, so no hint
        assertNull(ManualProduct.nameHint("oat milk", rules.copy(duplicateNames = false)))
    }

    @Test
    fun `the server lists duplicate_names, grocy doesn't`() {
        val basil = GrocyJson.decodeFromString<GrocySystemInfoDto>(
            """{"server":{"name":"basil-server","features":["product_brand","duplicate_names"]}}""",
        )
        assertTrue(basil.duplicateNames && basil.productBrand)
        val older = GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"server":{"name":"basil-server","features":["product_brand"]}}""")
        assertFalse(older.duplicateNames)
        val grocy = GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"grocy_version":{"Version":"4.5.0"}}""")
        assertFalse(grocy.duplicateNames)
    }

    @Test
    fun `cleaning trims the name and barcode`() {
        val clean = ManualProduct.clean(ManualProductDraft(" 0123 ", "  Oat milk ", 1, 10, 21, " Oatly "))
        assertEquals("Oatly", clean.brand)
        assertEquals("0123", clean.barcode)
        assertEquals("Oat milk", clean.name)
        assertEquals(1, clean.groupId)
        assertEquals(10, clean.locationId)
        assertEquals(21, clean.unitId)
    }

    @Test
    fun `a name already taken is found, whatever its case`() {
        assertEquals("Oat Milk", ManualProduct.sameName(" oat milk", listOf("Butter", "Oat Milk")))
        assertNull(ManualProduct.sameName("Oat milk", listOf("Oat milk 2")))
    }

    @Test
    fun `the sheet starts at the device's location, a count unit and no group`() {
        val draft = ManualProduct.startingDraft("0123", options, deviceLocationId = 11)
        assertEquals("0123", draft.barcode)
        assertEquals("", draft.name)
        assertNull(draft.groupId)
        assertEquals(11, draft.locationId)
        assertEquals(21, draft.unitId)
    }

    @Test
    fun `with no device location, or one the server no longer has, the first location`() {
        assertEquals(10, ManualProduct.startingDraft("1", options, deviceLocationId = null).locationId)
        assertEquals(10, ManualProduct.startingDraft("1", options, deviceLocationId = 99).locationId)
    }

    @Test
    fun `with no device location, the default for new products, else Default, else the first added`() {
        // Listed by name: Basement first, though it was added last
        val byName = options.copy(locations = listOf(NewProductChoice(30, "Basement"), NewProductChoice(11, "Pantry"), NewProductChoice(12, "Shelf")))
        assertEquals(11, ManualProduct.startingDraft("1", byName, deviceLocationId = null).locationId)
        assertEquals(12, ManualProduct.startingDraft("1", byName.copy(presetLocationId = 12), null).locationId)
        assertEquals(11, ManualProduct.startingDraft("1", byName.copy(presetLocationId = 99), null).locationId)
        val withDefault = byName.copy(locations = byName.locations + NewProductChoice(40, "Default"))
        assertEquals(40, ManualProduct.startingDraft("1", withDefault, null).locationId)
        // The device's location still comes first
        assertEquals(30, ManualProduct.startingDraft("1", withDefault.copy(presetLocationId = 12), deviceLocationId = 30).locationId)
        // Not produce: a fridge isn't picked for it
        val fridge = byName.copy(locations = byName.locations + NewProductChoice(50, "Fridge"))
        assertEquals(11, ManualProduct.startingDraft("1", fridge, null).locationId)
    }

    @Test
    fun `with no count unit, the first unit, and with no units, none`() {
        assertEquals(20, ManualProduct.defaultUnit(listOf(NewProductChoice(20, "Pack"), NewProductChoice(22, "Gram")))?.id)
        assertEquals(23, ManualProduct.defaultUnit(listOf(NewProductChoice(22, "Gram"), NewProductChoice(23, "each")))?.id)
        assertNull(ManualProduct.startingDraft("1", options.copy(units = emptyList()), null).unitId)
        assertNull(ManualProduct.startingDraft("1", options.copy(locations = emptyList()), null).locationId)
    }

    @Test
    fun `choices are listed by name, blank ones left out`() {
        val sorted = ManualProduct.sorted(listOf(NewProductChoice(1, "snacks"), NewProductChoice(2, ""), NewProductChoice(3, "Dairy")))
        assertEquals(listOf(3, 1), sorted.map { it.id })
    }

    @Test
    fun `Gemini picks the group only when none was picked, and never the location`() {
        val picked = ManualProductDraft("1", "Oat milk", groupId = 1, locationId = 10)
        assertTrue(ManualProduct.geminiKeepsGroup(picked))
        assertTrue(ManualProduct.geminiKeepsLocation(picked))
        val bare = ManualProductDraft("1", "Oat milk")
        assertFalse(ManualProduct.geminiKeepsGroup(bare))
        assertFalse(ManualProduct.geminiKeepsLocation(bare))
    }

    @Test
    fun `the sheet's units come from the server's quantity units`() = runBlocking {
        val server = MockWebServer().apply { start() }
        try {
            server.enqueue(
                MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                    .setBody("""[{"id":"3","name":"Piece","name_plural":"Pieces"},{"id":4,"name":"Pack"}]""")
            )
            val units = GrocyScanApi(server.url("/api/").toString(), "secret").getQuantityUnits()
            assertEquals("/api/objects/quantity_units", server.takeRequest().path)
            assertEquals(listOf(NewProductChoice(3, "Piece", "Pieces"), NewProductChoice(4, "Pack")), units)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `brands are suggested as they're typed`() {
        val brands = ManualProduct.brands(listOf("Oatly", " oatly", "Silk", null, "", "Califia", "Oatly", "Silk", "Pacific Oats"))
        assertEquals(listOf("Oatly", "Silk", "Califia", "Pacific Oats"), brands)
        assertEquals(listOf("Oatly", "Pacific Oats"), ManualProduct.brandSuggestions("oat", brands))
        assertEquals(emptyList<String>(), ManualProduct.brandSuggestions(" ", brands))
        assertEquals(emptyList<String>(), ManualProduct.brandSuggestions("silk", brands))
    }
}
