package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.EntityView
import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.ItemCategory
import com.basil.grocyscanner.domain.model.StockCards
import com.basil.grocyscanner.domain.model.StockGroup
import com.basil.grocyscanner.domain.model.StockStatus.Kind
import com.basil.grocyscanner.domain.model.StockTone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** The Stock list's one status at a time: which comes first, and how the rest read. */
class StockCardsTest {
    private val today = LocalDate.of(2026, 12, 27)

    private fun item(
        quantity: Int = 2,
        min: Int = 0,
        opened: Int = 0,
        dueInDays: Long? = null,
        boughtDaysAgo: Long? = null,
        doNotBuy: Boolean = false,
        leftover: Boolean = false,
        id: String = "1",
        location: String? = "Fridge",
    ) = InventoryItem(
        id = id,
        name = "Milk",
        category = ItemCategory.entries.first(),
        quantity = quantity,
        unit = "",
        lowStockThreshold = min,
        locationName = location,
        openedQuantity = opened,
        bestBeforeDate = dueInDays?.let { today.plusDays(it).toString() },
        purchasedDate = boughtDaysAgo?.let { today.minusDays(it).toString() },
        doNotBuy = doNotBuy,
        leftover = leftover,
    )

    private fun statuses(vararg rows: InventoryItem) = StockCards.statuses(StockGroup(rows.toList()), soonDays = 5, today = today)

    @Test
    fun theMostUrgentComesFirst() {
        val all = statuses(item(quantity = 3, min = 4, opened = 1, dueInDays = -6, boughtDaysAgo = 20, doNotBuy = true, leftover = true))
        assertEquals(listOf(Kind.DO_NOT_BUY, Kind.DUE, Kind.LOW_STOCK, Kind.OPENED, Kind.LEFTOVER), all.map { it.kind })
        assertEquals("6 days overdue", all[1].text)
        assertEquals(listOf(StockTone.RED, StockTone.RED, StockTone.AMBER, StockTone.GREEN, StockTone.PLAIN), all.map { it.tone })
        // Due soon is amber and comes before low stock
        assertEquals(listOf(Kind.DUE_SOON, Kind.LOW_STOCK), statuses(item(min = 2, dueInDays = 2, boughtDaysAgo = 16)).map { it.kind })
    }

    @Test
    fun outOfStockStandsForLowStockAndHasNoDueDate() {
        val all = statuses(item(quantity = 0, min = 2, dueInDays = -3))
        assertEquals(listOf(Kind.OUT_OF_STOCK), all.map { it.kind })
        assertEquals(listOf(Kind.DO_NOT_BUY, Kind.OUT_OF_STOCK), statuses(item(quantity = 0, doNotBuy = true)).map { it.kind })
    }

    @Test
    fun dueWordsAreTheCardsUsualOnes() {
        // With a purchase date, the lifespan's words; without, the plain expiry label
        assertEquals("Due today", statuses(item(dueInDays = 0, boughtDaysAgo = 5)).single().text)
        assertEquals(Kind.DUE, statuses(item(dueInDays = 0, boughtDaysAgo = 5)).single().kind)
        assertEquals("Due in 2 days", statuses(item(dueInDays = 2, boughtDaysAgo = 5)).single().text)
        assertEquals("Expires in 2d", statuses(item(dueInDays = 2)).single().text)
        assertEquals("Expired 3d ago", statuses(item(dueInDays = -3)).single().text)
        // Further out than due soon isn't a status
        assertEquals(emptyList<Kind>(), statuses(item(dueInDays = 335, boughtDaysAgo = 30)).map { it.kind })
    }

    @Test
    fun openedCountsWhenMoreThanOneIsOpen() {
        assertEquals("Opened", statuses(item(quantity = 3, opened = 1)).single().text)
        assertEquals("2 opened", statuses(item(quantity = 3, opened = 2)).single().text)
        // Across locations, the opened add up
        assertEquals("2 opened", statuses(item(opened = 1), item(id = "1@2", opened = 1, location = "Kitchen")).single().text)
    }

    @Test
    fun gridShowsHowManyMore() {
        assertNull(StockCards.more(emptyList()))
        assertNull(StockCards.more(statuses(item(opened = 1))))
        assertEquals("+2", StockCards.more(statuses(item(min = 2, opened = 1, dueInDays = -1))))
    }

    @Test
    fun rowsSayItInWords() {
        val group = StockGroup(listOf(item(opened = 1, dueInDays = -6, boughtDaysAgo = 20)))
        val all = StockCards.statuses(group, 5, today)
        assertEquals("6 days overdue · opened", StockCards.rowLine(all, StockCards.laterDue(group, 5, today)))
        assertEquals("Opened", StockCards.rowLine(statuses(item(opened = 1)), null))
        // A date further out still says when; nothing at all says so
        val later = StockGroup(listOf(item(dueInDays = 335, boughtDaysAgo = 30)))
        assertEquals("Due in 335 days", StockCards.laterDue(later, 5, today))
        assertEquals("Due in 335 days", StockCards.rowLine(emptyList(), StockCards.laterDue(later, 5, today)))
        assertNull(StockCards.laterDue(group, 5, today))
        assertEquals("No date", StockCards.rowLine(emptyList(), null))
    }

    @Test
    fun tilesPutTheOtherStatusesAfterThePlaces() {
        // The first sits on the picture, so the line has the rest
        assertEquals("Fridge · Opened", StockCards.tileLine("Fridge", statuses(item(opened = 1, dueInDays = 1))))
        assertEquals("Fridge", StockCards.tileLine("Fridge", statuses(item(opened = 1))))
        assertEquals("Leftover", StockCards.tileLine(null, statuses(item(opened = 1, leftover = true))))
    }

    @Test
    fun tilesAreAtLeast160Wide() {
        assertEquals(2, StockCards.columns(EntityView.TILES, 379))
        assertEquals(1, StockCards.columns(EntityView.TILES, 331))
        assertEquals(2, StockCards.columns(EntityView.TILES, 332))
        assertEquals(4, StockCards.columns(EntityView.TILES, 688))
        assertEquals(1, StockCards.columns(EntityView.TILES, 50))
        // Rows and cards as a custom list's
        assertEquals(1, StockCards.columns(EntityView.LIST, 688))
        assertEquals(1, StockCards.columns(EntityView.GRID, 379))
    }

    private fun group(vararg rows: InventoryItem) = StockGroup(rows.toList())

    @Test
    fun onlyStockWithADueDateHasTheTrack() {
        assertTrue(StockCards.hasDueDate(group(item(dueInDays = 30, boughtDaysAgo = 5))))
        // A due date with no purchase date still has the (empty) track
        assertTrue(StockCards.hasDueDate(group(item(dueInDays = 30))))
        // Never expires: no date, a blank one, grocy's 2999-12-31 (what a 0 default due days books on basil-server)
        assertFalse(StockCards.hasDueDate(group(item())))
        assertFalse(StockCards.hasDueDate(group(item().copy(bestBeforeDate = ""))))
        assertFalse(StockCards.hasDueDate(group(item(boughtDaysAgo = 5).copy(bestBeforeDate = "2999-12-31"))))
        assertFalse(StockCards.hasDueDate(group(item().copy(bestBeforeDate = "2999-12-31 23:59:59"))))
        // Out of stock shows no due date either
        assertFalse(StockCards.hasDueDate(group(item(quantity = 0, dueInDays = 3))))
        // One location with a date is enough
        assertTrue(StockCards.hasDueDate(group(item(id = "1").copy(bestBeforeDate = "2999-12-31"), item(id = "2", location = "Pantry", dueInDays = 9))))
    }

    @Test
    fun aRowKeepsTheTrackSpaceWhenAnyCardIsDue() {
        val due = group(item(dueInDays = 4, boughtDaysAgo = 2))
        val never = group(item().copy(bestBeforeDate = "2999-12-31"))
        assertTrue(StockCards.rowKeepsTrackSpace(listOf(never, due)))
        assertFalse(StockCards.rowKeepsTrackSpace(listOf(never, never)))
        assertFalse(StockCards.rowKeepsTrackSpace(listOf(never)))
    }
}
