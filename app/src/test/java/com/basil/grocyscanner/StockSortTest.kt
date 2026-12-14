package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.ItemCategory
import com.basil.grocyscanner.domain.model.StockGroup
import com.basil.grocyscanner.domain.model.StockSort
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class StockSortTest {
    private val today = LocalDate.of(2026, 12, 14)
    private val todayMillis = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 12 * 3_600_000L

    private fun item(
        name: String,
        quantity: Int = 2,
        min: Int = 0,
        dueInDays: Long? = null,
        boughtDaysAgo: Long? = null,
    ) = InventoryItem(
        id = name,
        name = name,
        category = ItemCategory.entries.first(),
        quantity = quantity,
        unit = "",
        lowStockThreshold = min,
        bestBeforeDate = dueInDays?.let { today.plusDays(it).toString() },
        purchasedDate = boughtDaysAgo?.let { today.minusDays(it).toString() },
    )

    private fun names(sort: StockSort, vararg items: InventoryItem) =
        sort.arrange(StockGroup.of(items.toList()), soonDays = 5, todayMillis = todayMillis).map { it.primary.name }

    @Test
    fun `needs attention puts expiring first, then low stock, then newest purchases`() {
        val order = names(
            StockSort.SMART,
            item("Old rice", dueInDays = 300, boughtDaysAgo = 40),
            item("Milk", dueInDays = 3, boughtDaysAgo = 2),
            item("Eggs", quantity = 1, min = 6, boughtDaysAgo = 10),
            item("Yogurt", dueInDays = 1, boughtDaysAgo = 5),
            item("Bread", boughtDaysAgo = 1),
            item("Butter", quantity = 1, min = 2, boughtDaysAgo = 3),
        )
        assertEquals(listOf("Yogurt", "Milk", "Eggs", "Butter", "Bread", "Old rice"), order)
    }

    @Test
    fun `out of stock items aren't counted as expiring`() {
        val order = names(
            StockSort.SMART,
            item("Fresh", boughtDaysAgo = 0),
            item("Gone", quantity = 0, dueInDays = 1, boughtDaysAgo = 9),
        )
        assertEquals(listOf("Fresh", "Gone"), order)
    }

    @Test
    fun `due date puts undated last`() {
        val order = names(StockSort.DUE, item("Salt"), item("Cheese", dueInDays = 20), item("Ham", dueInDays = 2))
        assertEquals(listOf("Ham", "Cheese", "Salt"), order)
    }

    @Test
    fun `name sorts a to z ignoring case`() {
        assertEquals(listOf("apple", "Banana", "cherry"), names(StockSort.NAME, item("cherry"), item("Banana"), item("apple")))
    }

    @Test
    fun `an unknown saved name falls back to the default`() {
        assertEquals(StockSort.SMART, StockSort.fromName("SOMETHING_OLD"))
        assertEquals(StockSort.NAME, StockSort.fromName("NAME"))
    }
}
