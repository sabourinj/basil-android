package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.EntityItem
import com.basil.grocyscanner.domain.model.EntityScan
import com.basil.grocyscanner.domain.model.EntityScanOutcome
import com.basil.grocyscanner.domain.model.EntityValues
import com.basil.grocyscanner.domain.model.FieldLookupSetting
import com.basil.grocyscanner.domain.model.UserEntity
import com.basil.grocyscanner.domain.model.UserField
import com.basil.grocyscanner.ui.BasilTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A scan on a custom entity's screen: what it finds there, and where scans go. */
class EntityScanTest {

    private val isbn = UserField("isbn", "ISBN", UserField.TEXT, scanBarcode = true, lookup = FieldLookupSetting("books"))
    private val shelf = UserField("shelf", "Shelf code", UserField.TEXT, scanBarcode = true)
    private val title = UserField("title", "Title", UserField.TEXT)
    private val books = UserEntity(1, "books", "Books", null, listOf(title, isbn, shelf))

    private val dune = EntityItem(10, mapOf("title" to "Dune", "isbn" to "978-0-306-40615-7", "shelf" to "A1"), code = "BK-0001")
    private val emma = EntityItem(11, mapOf("title" to "Emma", "isbn" to "", "shelf" to "a1"))
    private val odyssey = EntityItem(12, mapOf("title" to "The Odyssey 9780306406157", "isbn" to "", "shelf" to "B2"))
    private val items = listOf(dune, emma, odyssey)

    @Test fun `a scanned ISBN finds the book kept with hyphens`() {
        assertEquals(EntityScanOutcome.Open(dune), EntityScan.outcome(books, items, "9780306406157"))
        assertEquals(EntityScanOutcome.Open(dune), EntityScan.outcome(books, items, " 978-0-306-40615-7 "))
    }

    @Test fun `an item's label code finds it, whatever the case`() {
        assertEquals(EntityScanOutcome.Open(dune), EntityScan.outcome(books, items, "bk-0001"))
    }

    @Test fun `a code several items have shows them all`() {
        assertEquals(EntityScanOutcome.Several(listOf(dune, emma)), EntityScan.outcome(books, items, "A1"))
    }

    @Test fun `a code in a field without Scan a barcode isn't a match`() {
        // The Odyssey's title holds the digits, but titles aren't scanned into
        assertEquals(EntityScanOutcome.None, EntityScan.outcome(books, listOf(odyssey), "9780306406157"))
        assertEquals(EntityScanOutcome.None, EntityScan.outcome(books, items, "nothing"))
        assertEquals(EntityScanOutcome.None, EntityScan.outcome(books, items, "  "))
    }

    @Test fun `grocy's fields have no scanning, so only label codes match`() {
        val plain = books.copy(fields = books.fields.map { it.copy(scanBarcode = false) })
        assertEquals(EntityScanOutcome.None, EntityScan.outcome(plain, items, "A1"))
        assertEquals(EntityScanOutcome.Open(dune), EntityScan.outcome(plain, items, "BK-0001"))
        assertNull(EntityScan.addField(plain))
    }

    @Test fun `a field without a lookup compares the code exactly`() {
        assertFalse(EntityScan.sameCode(shelf, "A-1", "A1"))
        assertTrue(EntityScan.sameCode(isbn, "978 0 306 40615 7", "9780306406157"))
    }

    @Test fun `typing a bare ISBN in the search finds the hyphenated one`() {
        val shown = EntityValues.search(books, items, "9780306406157")
        assertTrue(dune in shown)
        // Words still match anywhere, as before
        assertEquals(listOf(emma), EntityValues.search(books, items, "emma"))
    }

    @Test fun `a new item takes the code in its first scan field`() {
        assertEquals("isbn", EntityScan.addField(books)?.name)
    }

    @Test fun `an open sheet takes a scan only into an empty scan field`() {
        assertEquals("isbn", EntityScan.sheetField(books, mapOf("isbn" to "", "shelf" to ""))?.name)
        assertEquals("shelf", EntityScan.sheetField(books, mapOf("isbn" to "9780306406157", "shelf" to ""))?.name)
        assertNull(EntityScan.sheetField(books, mapOf("isbn" to "9780306406157", "shelf" to "A1")))
    }

    @Test fun `only codes are looked up on Enter, not typed words`() {
        assertTrue(EntityScan.looksLikeCode("BK-0001"))
        assertFalse(EntityScan.looksLikeCode("science fiction"))
        assertFalse(EntityScan.looksLikeCode(" "))
    }

    // ------------------------------------------------------------------ routing

    @Test fun `a scan on a list's screen searches it and never goes to Scan`() {
        assertEquals(ScanRoute.LIST_SEARCH, ScanRouting.route("scanner", BasilTab.MORE, listShown = true))
        // Even in Scan only's Stock mode, the list's screen keeps it
        assertEquals(ScanRoute.LIST_SEARCH, ScanRouting.route("scanner", BasilTab.MORE, listShown = true, scanOnlyStock = true))
    }

    @Test fun `other screens route as before`() {
        assertEquals(ScanRoute.SCAN, ScanRouting.route("scanner", BasilTab.MORE))
        assertEquals(ScanRoute.SCAN, ScanRouting.route("scanner", BasilTab.PLAN))
        assertEquals(ScanRoute.SCAN, ScanRouting.route("scanner", BasilTab.RESTOCK))
        assertEquals(ScanRoute.SCAN, ScanRouting.route("scanner", BasilTab.SCAN))
        assertEquals(ScanRoute.STOCK_SEARCH, ScanRouting.route("scanner", BasilTab.INVENTORY))
        assertEquals(ScanRoute.IGNORE, ScanRouting.route("scanner", BasilTab.AUDIT))
        assertEquals(ScanRoute.STOCK_SHEET, ScanRouting.route("scanner", BasilTab.PLAN, scanOnlyStock = true))
        // listShown only counts on More
        assertEquals(ScanRoute.SCAN, ScanRouting.route("scanner", BasilTab.SCAN, listShown = true))
    }

    @Test fun `setup and the Gemini sheet take scans first`() {
        assertEquals(ScanRoute.GROCY_SETUP, ScanRouting.route("welcome", BasilTab.MORE, listShown = true))
        assertEquals(ScanRoute.EXTRAS_SHEET, ScanRouting.route("extras", BasilTab.SCAN))
        assertEquals(ScanRoute.EXTRAS_SHEET, ScanRouting.route("scanner", BasilTab.MORE, geminiSheetOpen = true, listShown = true))
    }
}
