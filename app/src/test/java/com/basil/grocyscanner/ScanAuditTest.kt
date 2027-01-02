package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.ItemCategory
import com.basil.grocyscanner.domain.model.ScanAudit
import com.basil.grocyscanner.domain.model.ScanAuditResult
import com.basil.grocyscanner.ui.BasilTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanAuditTest {

    private fun item(
        id: String,
        name: String = "Item $id",
        quantity: Int = 1,
        location: String? = null,
        barcode: String? = null,
    ) = InventoryItem(
        id = id,
        name = name,
        category = ItemCategory.entries.first(),
        quantity = quantity,
        unit = "Piece",
        lowStockThreshold = 0,
        locationName = location,
        barcode = barcode,
    )

    private val milk = item("1", "Milk", location = "Fridge")
    private val butter = item("2", "Butter", location = "Fridge")
    private val rice = item("3", "Rice", location = "Pantry")
    // Rice kept in two places: a second row for product 3
    private val riceFreezer = item("3@9", "Rice", location = "Freezer")

    @Test
    fun `listFrom keeps rows in stock, once each, by location then name`() {
        val list = ScanAudit.listFrom(listOf(rice, milk, item("4", quantity = 0), butter, milk))
        assertEquals(listOf("2", "1", "3"), list.map { it.id })
    }

    @Test
    fun `a scan of a product on the list ticks its row off`() {
        val audit = ScanAudit(listOf(milk, butter)).scan("0123", productKey = "1")
        assertEquals(listOf("1"), audit.found)
        assertEquals(listOf(butter), audit.remaining)
        assertEquals(ScanAuditResult.Found(milk, 0), audit.last)
        assertEquals(1, audit.scans)
    }

    @Test
    fun `a product in two places needs two scans`() {
        val start = ScanAudit(listOf(rice, riceFreezer))
        val once = start.scan("rice", productKey = "3")
        assertEquals(listOf(riceFreezer), once.remaining)
        assertEquals(ScanAuditResult.Found(rice, 1), once.last)
        val twice = once.scan("rice", productKey = "3")
        assertTrue(twice.remaining.isEmpty())
        assertTrue(twice.isComplete)
    }

    @Test
    fun `scanning a product already found says so and changes nothing else`() {
        val found = ScanAudit(listOf(milk)).scan("0123", productKey = "1")
        val again = found.scan("0123", productKey = "1")
        assertEquals(found.found, again.found)
        assertTrue(again.unexpected.isEmpty())
        assertEquals(ScanAuditResult.AlreadyFound(milk), again.last)
        assertEquals(2, again.scans)
    }

    @Test
    fun `a code Basil can't place still matches a row that shows it`() {
        val tagged = item("5", "Jam", barcode = "777")
        val audit = ScanAudit(listOf(tagged)).scan(" 777 ", productKey = null)
        assertEquals(listOf("5"), audit.found)
    }

    @Test
    fun `a scan not on the list is kept aside, once per code`() {
        val audit = ScanAudit(listOf(milk))
            .scan("999", productKey = null)
            .scan("888", productKey = "42", productName = "Soup")
            .scan("999", productKey = null)
        assertTrue(audit.found.isEmpty())
        assertEquals(listOf("999", "888"), audit.unexpected.map { it.barcode })
        assertEquals(2, audit.unexpected.first().count)
        assertEquals("Soup", audit.unexpected.last().label)
        assertEquals("999", audit.unexpected.first().label)
        assertTrue(audit.last is ScanAuditResult.Unexpected)
    }

    @Test
    fun `a blank scan is ignored`() {
        val audit = ScanAudit(listOf(milk))
        assertEquals(audit, audit.scan("  ", productKey = null))
    }

    @Test
    fun `marking added flags the unexpected scan and its feedback`() {
        val audit = ScanAudit(listOf(milk)).scan("999", productKey = null).markAdded("999")
        assertTrue(audit.unexpected.single().added)
        assertTrue((audit.last as ScanAuditResult.Unexpected).scan.added)
    }

    @Test
    fun `rows without a barcode are ticked off by hand, and can be put back`() {
        val audit = ScanAudit(listOf(milk, butter)).markFound("2")
        assertEquals(listOf(milk), audit.remaining)
        val back = audit.unfind("2")
        assertEquals(listOf(milk, butter), back.remaining)
        assertNull(back.last)
        // Ticking off twice, or something not on the list, changes nothing
        assertEquals(audit, audit.markFound("2"))
        assertEquals(audit, audit.markFound("nope"))
    }

    @Test
    fun `the review removes every row not found, minus what's unticked`() {
        val audit = ScanAudit(listOf(milk, butter, rice))
            .scan("m", productKey = "1")
            .toggleExcluded("3")
        assertEquals(listOf(butter, rice), audit.remaining)
        assertEquals(listOf(butter), audit.toRemove)
    }

    @Test
    fun `untick all then tick all`() {
        val audit = ScanAudit(listOf(milk, butter))
        val unticked = audit.toggleAllExcluded()
        assertTrue(unticked.toRemove.isEmpty())
        assertEquals(listOf(milk, butter), unticked.toggleAllExcluded().toRemove)
        // One unticked: the toggle ticks them all again
        assertEquals(listOf(milk, butter), audit.toggleExcluded("1").toggleAllExcluded().toRemove)
    }

    @Test
    fun `found rows don't count as complete when nothing was expected`() {
        assertFalse(ScanAudit(emptyList()).isComplete)
    }

    @Test
    fun `scans on the scan audit go to it`() {
        assertEquals(ScanRoute.AUDIT_SCAN, ScanRouting.route("scanner", BasilTab.SCAN_AUDIT))
    }
}
