package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.MoreSettings
import com.basil.grocyscanner.domain.model.MoreSettingsData
import com.basil.grocyscanner.domain.model.ProductChoice
import com.basil.grocyscanner.domain.model.ProductMoreSettings
import com.basil.grocyscanner.domain.model.QuantityUnit
import com.basil.grocyscanner.domain.model.UnitConversion
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Edit product's More settings, as Basil Web's: read from the server's product, and only what changed is sent. */
class ProductMoreSettingsTest {

    private fun product(json: String) = ProductMoreSettings.fromProduct(Json.parseToJsonElement(json).jsonObject)

    // Grocy sends numbers as text; Basil Server as numbers
    private val grocy = product(
        """{"id":"5","name":"Milk","qu_id_stock":"2","qu_id_purchase":"3","qu_id_consume":"2","qu_id_price":"2",
           "shopping_location_id":null,"parent_product_id":"","quick_consume_amount":"1","quick_open_amount":"1",
           "calories":null,"enable_tare_weight_handling":"0","tare_weight":"0","treat_opened_as_out_of_stock":"1",
           "cumulate_min_stock_amount_with_sub_products":"0","not_check_stock_fulfillment_for_recipes":"0",
           "disable_open":"0","no_own_stock":"0","hide_on_stock_overview":"0","default_stock_label_type":"0",
           "auto_reprint_stock_label":"0"}""",
    )

    @Test
    fun `reads each field's current value`() {
        assertEquals(2, grocy.id("qu_id_stock"))
        assertEquals(3, grocy.id("qu_id_purchase"))
        assertEquals(null, grocy.id(MoreSettings.STORE))
        assertEquals(null, grocy.id(MoreSettings.PARENT))
        assertEquals(1.0, grocy["quick_consume_amount"])
        assertEquals(null, grocy["calories"])
        assertTrue(grocy.isOn("treat_opened_as_out_of_stock"))
        assertFalse(grocy.isOn("disable_open"))
        val server = product("""{"qu_id_stock":4,"bulk":1,"calories":120.5,"hide_on_stock_overview":true}""")
        assertEquals(4, server.id("qu_id_stock"))
        assertTrue(server.isOn("bulk"))
        assertEquals(120.5, server["calories"])
        assertTrue(server.isOn("hide_on_stock_overview"))
    }

    @Test
    fun `a field the server's product lacks is hidden and never sent`() {
        // grocy has no bulk column (it's a custom field there)
        assertFalse(grocy.has("bulk"))
        val edited = grocy.withSwitch("bulk", true)
        assertFalse(edited.has("bulk"))
        assertEquals(emptyMap<String, Any?>(), edited.changesFrom(grocy))
        // Nor a field Basil doesn't edit
        assertFalse(grocy.has("name"))
    }

    @Test
    fun `nothing changed sends nothing`() {
        assertEquals(emptyMap<String, Any?>(), grocy.changesFrom(grocy))
        // Changed and changed back
        val back = grocy.withSwitch("disable_open", true).withSwitch("disable_open", false)
            .with("quick_consume_amount", 2.0).with("quick_consume_amount", 1.0)
            .withId("qu_id_stock", 7).withId("qu_id_stock", 2)
        assertEquals(emptyMap<String, Any?>(), back.changesFrom(grocy))
    }

    @Test
    fun `only what changed is sent, typed as Grocy takes it`() {
        val edited = grocy
            .withId("qu_id_purchase", 9)
            .withId(MoreSettings.STORE, 4)
            .with("calories", 250.0)
            .with("quick_open_amount", null)
            .withSwitch("disable_open", true)
            .withSwitch("treat_opened_as_out_of_stock", false)
            .with(MoreSettings.LABEL_TYPE, 2.0)
        assertEquals(
            mapOf(
                "qu_id_purchase" to 9,
                "shopping_location_id" to 4,
                "calories" to 250.0,
                "quick_open_amount" to null,
                "disable_open" to 1,
                "treat_opened_as_out_of_stock" to 0,
                "default_stock_label_type" to 2,
            ),
            edited.changesFrom(grocy),
        )
    }

    @Test
    fun `a store or parent taken away is sent as none`() {
        val withStore = product("""{"shopping_location_id":"3","parent_product_id":"8"}""")
        val changes = withStore.withId(MoreSettings.STORE, null).withId(MoreSettings.PARENT, null).changesFrom(withStore)
        assertEquals(mapOf("shopping_location_id" to null, "parent_product_id" to null), changes)
        assertTrue(changes.containsKey("shopping_location_id"))
    }

    @Test
    fun `an empty switch reads as off, so switching it off again sends nothing`() {
        val empty = product("""{"disable_open":null}""")
        assertFalse(empty.isOn("disable_open"))
        assertEquals(emptyMap<String, Any?>(), empty.withSwitch("disable_open", false).changesFrom(empty))
        assertEquals(mapOf("disable_open" to 1), empty.withSwitch("disable_open", true).changesFrom(empty))
    }

    @Test
    fun `amounts as typed`() {
        assertEquals(null, ProductMoreSettings.parseAmount("  ").getOrThrow())
        assertEquals(0.5, ProductMoreSettings.parseAmount("0,5").getOrThrow())
        assertEquals(12.0, ProductMoreSettings.parseAmount("12").getOrThrow())
        assertTrue(ProductMoreSettings.parseAmount("abc").isFailure)
        assertTrue(ProductMoreSettings.parseAmount("-1").isFailure)
        assertEquals("6", ProductMoreSettings.amountText(6.0))
        assertEquals("0.25", ProductMoreSettings.amountText(0.25))
        assertEquals("", ProductMoreSettings.amountText(null))
    }

    @Test
    fun `parent product offers other products that aren't sub-products, by name`() {
        val products = listOf(
            ProductChoice(1, "milk"),
            ProductChoice(2, "Cheese"),
            ProductChoice(3, "Cheddar", parentId = 2),
            ProductChoice(5, "Apples"),
        )
        assertEquals(listOf(5, 2), MoreSettings.parentChoices(products, productId = 1).map { it.id })
    }

    @Test
    fun `the product's own conversions, and what one sends`() {
        val all = listOf(
            UnitConversion(1, null, 3, 2, 6.0),
            UnitConversion(2, 5, 3, 2, 12.0),
            UnitConversion(3, 6, 3, 2, 4.0),
        )
        assertEquals(listOf(2), MoreSettings.conversionsOf(all, 5).map { it.id })
        assertEquals(
            mapOf("from_qu_id" to 3, "to_qu_id" to 2, "factor" to 12.0, "product_id" to 5),
            MoreSettings.conversionFields(3, 2, 12.0, 5),
        )
        val data = MoreSettingsData(
            settings = grocy,
            units = listOf(QuantityUnit(2, "Can", "Cans"), QuantityUnit(3, "Pack", "Packs")),
        )
        assertEquals("1 Pack = 12 Cans", data.conversionText(all[1]))
    }

    @Test
    fun `usual store needs price tracking, labels need the label printer`() {
        val data = MoreSettingsData(settings = grocy)
        assertTrue(data.showsStore())
        assertTrue(data.showsLabels())
        assertFalse(data.copy(priceTracking = false).showsStore())
        assertFalse(data.copy(labelPrinter = false).showsLabels())
        // And the server's product has to have them
        val bare = MoreSettingsData(settings = product("""{"qu_id_stock":"1"}"""))
        assertFalse(bare.showsStore())
        assertFalse(bare.showsLabels())
    }

    @Test
    fun `every switch web has, Bulk included`() {
        assertEquals(
            listOf(
                "treat_opened_as_out_of_stock", "cumulate_min_stock_amount_with_sub_products",
                "not_check_stock_fulfillment_for_recipes", "disable_open", "no_own_stock", "hide_on_stock_overview", "bulk",
            ),
            MoreSettings.SWITCHES.map { it.key },
        )
        assertEquals(listOf("No label", "One label", "A label per unit"), MoreSettings.LABEL_TYPES.map { it.second })
    }
}
