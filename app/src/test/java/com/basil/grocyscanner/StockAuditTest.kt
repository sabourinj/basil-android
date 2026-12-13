package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.ItemCategory
import com.basil.grocyscanner.domain.model.StockAudit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class StockAuditTest {

    private fun item(
        id: String,
        name: String = "Item $id",
        quantity: Int = 1,
        purchased: String? = null,
        due: String? = null,
    ) = InventoryItem(
        id = id,
        name = name,
        category = ItemCategory.entries.first(),
        quantity = quantity,
        unit = "Piece",
        lowStockThreshold = 0,
        purchasedDate = purchased,
        bestBeforeDate = due,
    )

    @Test
    fun `deal deals every in-stock row once, in a shuffled order`() {
        val items = (1..20).map { item("i$it") }
        val deck = StockAudit.deal(items, Random(7))
        assertEquals(items.map { it.id }.toSet(), deck.map { it.id }.toSet())
        assertEquals(items.size, deck.size)
        assertNotEquals(items.map { it.id }, deck.map { it.id })
    }

    @Test
    fun `deal leaves out stock that has run out`() {
        val deck = StockAudit.deal(listOf(item("gone", quantity = 0), item("here")))
        assertEquals(listOf("here"), deck.map { it.id })
    }

    @Test
    fun `swipes move through the deck and count kept and gone`() {
        val audit = StockAudit(deck = listOf(item("a"), item("b"), item("c")))
            .swipe(isGone = true)
            .swipe(isGone = false)
        assertEquals("c", audit.current?.id)
        assertEquals(1, audit.goneCount)
        assertEquals(1, audit.keptCount)
        assertEquals(listOf("a"), audit.goneItems.map { it.id })
        assertFalse(audit.isFinished)

        val finished = audit.swipe(isGone = true)
        assertTrue(finished.isFinished)
        assertNull(finished.current)
        // Past the end, nothing more is counted
        assertEquals(finished, finished.swipe(isGone = true))
    }

    @Test
    fun `undo brings back the last card and its untick`() {
        val audit = StockAudit(deck = listOf(item("a"), item("b")))
            .swipe(isGone = false)
            .swipe(isGone = true)
            .toggleExcluded("b")
        val undone = audit.undo()
        assertEquals("b", undone.current?.id)
        assertTrue(undone.excluded.isEmpty())
        assertEquals(0, undone.goneCount)
    }

    @Test
    fun `the review removes only what is still ticked`() {
        val audit = StockAudit(deck = listOf(item("a"), item("b"), item("c")))
            .swipe(isGone = true)
            .swipe(isGone = true)
            .swipe(isGone = false)
            .toggleExcluded("a")
        assertEquals(listOf("b"), audit.toRemove.map { it.id })
        // Ticking it again puts it back
        assertEquals(listOf("a", "b"), audit.toggleExcluded("a").toRemove.map { it.id })
    }
}
