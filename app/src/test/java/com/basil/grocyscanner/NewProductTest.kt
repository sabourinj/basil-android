package com.basil.grocyscanner

import com.basil.grocyscanner.data.NewProductGemini
import com.basil.grocyscanner.domain.model.NewProduct
import com.basil.grocyscanner.domain.model.NewProductChoice
import com.basil.grocyscanner.domain.model.NewProductOptions
import com.basil.grocyscanner.domain.model.NewProductOutcome
import com.basil.grocyscanner.domain.model.NewProductShelfLife
import com.basil.grocyscanner.domain.model.NewProductStock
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
        assertEquals("Create & print label", NewProduct.buttonLabel(addToStock = false, printsLabels = true))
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
        assertEquals(gemini, NewProductGemini.update(gemini, keep = emptySet()))
        assertEquals(
            mapOf<String, Any>("default_best_before_days_after_freezing" to 180, "product_group_id" to 3),
            NewProductGemini.update(gemini, keep = setOf("default_best_before_days")),
        )
        assertEquals(
            mapOf<String, Any>("product_group_id" to 3),
            NewProductGemini.update(gemini, keep = setOf("default_best_before_days", "default_best_before_days_after_freezing")),
        )
    }

    @Test
    fun `days typed win, and a blank Due after follows the group's rule`() {
        assertEquals(NewProduct.DueRule.TYPED, NewProduct.dueRule(5, "user_entry", geminiOn = true))
        assertEquals(NewProduct.DueRule.TYPED, NewProduct.dueRule(0, "not_required", geminiOn = false))
        assertEquals(NewProduct.DueRule.ASK, NewProduct.dueRule(null, "user_entry", geminiOn = true))
        assertEquals(NewProduct.DueRule.GEMINI, NewProduct.dueRule(null, "ai_estimate", geminiOn = true))
        assertEquals(NewProduct.DueRule.ASK, NewProduct.dueRule(null, "ai_estimate", geminiOn = false))
        // No group, or a group with no rule set, is AI estimate, as for a Purchase scan
        assertEquals(NewProduct.DueRule.GEMINI, NewProduct.dueRule(null, null, geminiOn = true))
        assertEquals(NewProduct.DueRule.ASK, NewProduct.dueRule(null, null, geminiOn = false))
        assertEquals(NewProduct.DueRule.NONE, NewProduct.dueRule(null, "not_required", geminiOn = true))
        assertEquals(NewProduct.DueRule.NONE, NewProduct.dueRule(null, "", geminiOn = true))
    }

    @Test
    fun `the hint says what a blank Due after does`() {
        assertEquals("Ask when saving", NewProduct.dueHint("user_entry", geminiOn = true))
        assertEquals("Gemini estimates", NewProduct.dueHint("ai_estimate", geminiOn = true))
        assertEquals("Ask when saving", NewProduct.dueHint(null, geminiOn = false))
        assertEquals("No due date", NewProduct.dueHint("not_required", geminiOn = true))
    }

    @Test
    fun `days typed are booked and saved, in a freezer as the frozen shelf life too`() {
        val today = LocalDate.of(2026, 12, 25)
        val stock = NewProductStock(1.0, 30, NewProduct.DueRule.TYPED)
        val fridge = NewProduct.due(stock, today, freezer = false)!!
        assertEquals(LocalDate.of(2027, 1, 24), fridge.date)
        assertEquals(mapOf("default_best_before_days" to 30), fridge.productFields)
        val freezer = NewProduct.due(stock, today, freezer = true)!!
        assertEquals(
            mapOf("default_best_before_days" to 30, "default_best_before_days_after_freezing" to 30),
            freezer.productFields,
        )
    }

    @Test
    fun `Gemini's estimate books the frozen shelf life in a freezer, and both are saved`() {
        val today = LocalDate.of(2026, 12, 25)
        val stock = NewProductStock(1.0, null, NewProduct.DueRule.GEMINI, estimate = NewProductShelfLife(4, 180))
        val freezer = NewProduct.due(stock, today, freezer = true)!!
        assertEquals(today.plusDays(180), freezer.date)
        assertEquals(
            mapOf("default_best_before_days" to 4, "default_best_before_days_after_freezing" to 180),
            freezer.productFields,
        )
        assertEquals(today.plusDays(4), NewProduct.due(stock, today, freezer = false)!!.date)
        // No frozen estimate: the freezer falls back to the normal one
        val noFrozen = stock.copy(estimate = NewProductShelfLife(4, 0))
        assertEquals(today.plusDays(4), NewProduct.due(noFrozen, today, freezer = true)!!.date)
        assertEquals(mapOf("default_best_before_days" to 4), NewProduct.due(noFrozen, today, freezer = true)!!.productFields)
    }

    @Test
    fun `Not required is never due, and a date asked for saves no shelf life`() {
        val today = LocalDate.of(2026, 12, 25)
        val none = NewProduct.due(NewProductStock(1.0, null, NewProduct.DueRule.NONE), today, freezer = false)!!
        assertEquals(NewProduct.NEVER_DUE, none.date)
        assertEquals(mapOf("default_best_before_days" to -1), none.productFields)
        val asked = NewProduct.due(NewProductStock(1.0, null, NewProduct.DueRule.ASK, askedDate = LocalDate.of(2027, 2, 1)), today, freezer = true)!!
        assertEquals(LocalDate.of(2027, 2, 1), asked.date)
        assertEquals(emptyMap<String, Int>(), asked.productFields)
    }

    @Test
    fun `there's never a booking without a date`() {
        val today = LocalDate.of(2026, 12, 25)
        // Not asked yet, or Gemini gave nothing: no date, so the save asks instead of booking today
        assertNull(NewProduct.due(NewProductStock(1.0, null, NewProduct.DueRule.ASK), today, freezer = false))
        assertNull(NewProduct.due(NewProductStock(1.0, null, NewProduct.DueRule.GEMINI), today, freezer = false))
        assertNull(
            NewProduct.due(
                NewProductStock(1.0, null, NewProduct.DueRule.GEMINI, estimate = NewProductShelfLife(0, 0)),
                today,
                freezer = true,
            ),
        )
    }
}
