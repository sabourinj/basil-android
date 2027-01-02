package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.ManualProductDraft
import com.basil.grocyscanner.domain.model.ManualProductRules
import com.basil.grocyscanner.domain.model.NewProductChoice
import com.basil.grocyscanner.domain.model.NewProductOptions
import com.basil.grocyscanner.domain.model.ProductIdentify
import com.basil.grocyscanner.ui.scan.IdentifiedProduct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductIdentifyTest {
    private val options = NewProductOptions(
        groups = listOf(NewProductChoice(1, "Dairy"), NewProductChoice(2, "Pantry")),
        locations = listOf(NewProductChoice(10, "Fridge"), NewProductChoice(11, "Cabinet")),
        units = listOf(NewProductChoice(20, "Piece"), NewProductChoice(21, "Pound")),
        rules = ManualProductRules(brand = true),
    )
    private val start = ManualProductDraft(barcode = "0123", name = "", groupId = null, locationId = 11, unitId = 20)

    @Test
    fun fillsTheFieldsItNamed() {
        val draft = ProductIdentify.parse(
            """{"found": true, "problem": "", "name": "Oat Milk", "brand": "OATLY", "group": "dairy", "location": "Fridge", "unit": "Piece"}""",
            options,
            start,
        )
        assertEquals("0123", draft.barcode)
        assertEquals("Oat Milk", draft.name)
        assertEquals("Oatly", draft.brand)
        assertEquals(1, draft.groupId)
        assertEquals(10, draft.locationId)
        assertEquals(20, draft.unitId)
    }

    @Test
    fun keepsTheStartWhereItNamedNothingListed() {
        val draft = ProductIdentify.parse(
            """```json
            {"found": true, "name": "SHARP CHEDDAR CHEESE", "brand": "", "group": "Cheese", "location": "", "unit": "Crate"}
            ```""",
            options,
            start,
        )
        assertEquals("Sharp Cheddar Cheese", draft.name)
        assertEquals("", draft.brand)
        assertEquals(null, draft.groupId)
        assertEquals(11, draft.locationId)
        assertEquals(20, draft.unitId)
    }

    @Test
    fun noBrandWhereTheServerHasNone() {
        val draft = ProductIdentify.parse(
            """{"found": true, "name": "Oat Milk", "brand": "Oatly"}""",
            options.copy(rules = ManualProductRules(brand = false)),
            start,
        )
        assertEquals("", draft.brand)
    }

    @Test
    fun saysWhatItSawWhenItFoundNoProduct() {
        val e = assertThrows(IllegalArgumentException::class.java) {
            ProductIdentify.parse("""{"found": false, "problem": "It's a photo of a cat."}""", options, start)
        }
        assertEquals("Gemini couldn't tell what it is: It's a photo of a cat.", e.message)
        assertThrows(IllegalArgumentException::class.java) { ProductIdentify.parse("""{"found": true, "name": " "}""", options, start) }
        assertThrows(IllegalArgumentException::class.java) { ProductIdentify.parse("not json", options, start) }
    }

    @Test
    fun promptListsTheChoices() {
        val prompt = ProductIdentify.buildPrompt(listOf("Dairy", "Pantry"), listOf("Fridge"), emptyList())
        assertTrue(prompt.contains("[Dairy, Pantry]"))
        assertTrue(prompt.contains("[Fridge]"))
        assertTrue(prompt.contains("[(none)]"))
    }

    @Test
    fun failureSaysWhyAndToFillItIn() {
        assertEquals(
            "Gemini couldn't tell what it is: It's a cat. Fill it in yourself.",
            ProductIdentify.failure(IllegalArgumentException("Gemini couldn't tell what it is: It's a cat.")),
        )
        assertEquals(
            "Gemini couldn't identify it: timeout. Fill it in yourself.",
            ProductIdentify.failure(java.io.IOException("timeout")),
        )
        assertEquals("Gemini couldn't identify it. Fill it in yourself.", ProductIdentify.failure(RuntimeException()))
    }

    @Test
    fun eachIdentifyIsANewRunEvenForTheSameProduct() {
        val read = start.copy(name = "Oat Milk")
        val first = IdentifiedProduct.next(null, read)
        val second = IdentifiedProduct.next(first, read)
        assertEquals(1, first.run)
        assertEquals(2, second.run)
        assertTrue(first != second)
        assertEquals(read, second.draft)
    }
}
