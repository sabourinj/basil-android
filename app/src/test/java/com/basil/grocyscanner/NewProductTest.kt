package com.basil.grocyscanner

import com.basil.grocyscanner.data.NewProductGemini
import com.basil.grocyscanner.domain.model.NewProduct
import com.basil.grocyscanner.domain.model.NewProductChoice
import com.basil.grocyscanner.domain.model.NewProductOptions
import com.basil.grocyscanner.domain.model.NewProductOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

// New product, with no barcode: which label it prints, what its button says, the amount and
// days typed, and what it says once it's saved
class NewProductTest {

    @Test
    fun `the stock entry's label when it goes into stock, the product's when not, none without a printer`() {
        assertEquals(NewProduct.LabelTarget.STOCK_ENTRY, NewProduct.printTarget(addToStock = true, printsLabels = true))
        assertEquals(NewProduct.LabelTarget.PRODUCT, NewProduct.printTarget(addToStock = false, printsLabels = true))
        assertEquals(NewProduct.LabelTarget.NONE, NewProduct.printTarget(addToStock = true, printsLabels = false))
        assertEquals(NewProduct.LabelTarget.NONE, NewProduct.printTarget(addToStock = false, printsLabels = false))
    }

    @Test
    fun `the button says when it'll print`() {
        assertEquals("Add & print label", NewProduct.buttonLabel(addToStock = true, printsLabels = true))
        assertEquals("Add & print label", NewProduct.buttonLabel(addToStock = false, printsLabels = true))
        assertEquals("Add to stock", NewProduct.buttonLabel(addToStock = true, printsLabels = false))
        assertEquals("Create", NewProduct.buttonLabel(addToStock = false, printsLabels = false))
    }

    @Test
    fun `an amount is a number above 0, with a comma or a point`() {
        assertEquals(1.0, NewProduct.parseAmount("1")!!, 0.0)
        assertEquals(2.5, NewProduct.parseAmount(" 2,5 ")!!, 0.0)
        assertEquals(0.75, NewProduct.parseAmount("0.75")!!, 0.0)
        assertNull(NewProduct.parseAmount("0"))
        assertNull(NewProduct.parseAmount("-1"))
        assertNull(NewProduct.parseAmount(""))
        assertNull(NewProduct.parseAmount("lots"))
        assertNotNull(NewProduct.amountError(""))
        assertNull(NewProduct.amountError("3"))
    }

    @Test
    fun `due after is days from today, blank for never`() {
        assertEquals(7, NewProduct.parseDays("7"))
        assertEquals(0, NewProduct.parseDays("0"))
        assertNull(NewProduct.parseDays(""))
        assertNull(NewProduct.daysError(""))
        assertNotNull(NewProduct.daysError("99999"))
        assertNull(NewProduct.daysError("180"))
        val today = LocalDate.of(2026, 12, 25)
        assertEquals(LocalDate.of(2027, 1, 1), NewProduct.dueDate(today, 7))
        assertEquals(today, NewProduct.dueDate(today, 0))
        assertNull(NewProduct.dueDate(today, null))
    }

    @Test
    fun `the sheet starts with the name searched for and Create product's choices`() {
        val options = NewProductOptions(
            groups = listOf(NewProductChoice(1, "Meat")),
            locations = listOf(NewProductChoice(10, "Freezer"), NewProductChoice(11, "Fridge")),
            units = listOf(NewProductChoice(20, "Piece")),
        )
        val draft = NewProduct.startingDraft("  Beef roast ", options, deviceLocationId = 10)
        assertEquals("", draft.barcode)
        assertEquals("Beef roast", draft.name)
        assertEquals(10, draft.locationId)
        assertEquals(20, draft.unitId)
        assertNull(draft.groupId)
        assertEquals(10, NewProduct.startingDraft("", options, null).locationId)
    }

    @Test
    fun `the message says what went where, when it's due and whether the label printed`() {
        val fmt: (LocalDate) -> String = { it.toString() }
        val due = LocalDate.of(2027, 1, 1)
        assertEquals(
            "Added 2 Beef roast to Freezer, due 2027-01-01 · label printing",
            NewProduct.message(NewProductOutcome(1, "Beef roast", added = 2.0, locationName = "Freezer", due = due, labelPrinted = true), fmt),
        )
        assertEquals(
            "Added 1.5 Sausages, due 2027-01-01 · the label didn't print",
            NewProduct.message(NewProductOutcome(1, "Sausages", added = 1.5, due = due, labelPrinted = false), fmt),
        )
        assertEquals("Created Brisket", NewProduct.message(NewProductOutcome(1, "Brisket"), fmt))
        assertEquals(
            "Created Brisket · label printing",
            NewProduct.message(NewProductOutcome(1, "Brisket", labelPrinted = true), fmt),
        )
    }

    @Test
    fun `Gemini keeps the shelf life typed, and fills in the rest`() {
        val gemini = mapOf<String, Any>("default_best_before_days" to 4, "default_best_before_days_after_freezing" to 180, "product_group_id" to 3)
        assertEquals(gemini, NewProductGemini.update(gemini, keepShelfLife = false))
        assertEquals(
            mapOf<String, Any>("default_best_before_days_after_freezing" to 180, "product_group_id" to 3),
            NewProductGemini.update(gemini, keepShelfLife = true),
        )
    }
}
