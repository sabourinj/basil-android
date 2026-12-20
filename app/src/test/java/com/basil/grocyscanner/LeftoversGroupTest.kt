package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.ItemCategory
import com.basil.grocyscanner.domain.model.LEFTOVERS_CATEGORY_ID
import com.basil.grocyscanner.domain.model.ShoppingListItem
import com.basil.grocyscanner.domain.model.UNGROUPED_CATEGORY_ID
import com.basil.grocyscanner.domain.model.shoppingGroups
import org.junit.Assert.assertEquals
import org.junit.Test

class LeftoversGroupTest {

    private fun item(group: String? = null, groupName: String? = null, leftover: Boolean = false) = InventoryItem(
        id = "1",
        name = "Chili",
        category = ItemCategory.entries.first(),
        quantity = 1,
        unit = "Item",
        lowStockThreshold = 0,
        productGroupId = group,
        productGroupName = groupName,
        leftover = leftover,
    )

    @Test
    fun `a leftover is grouped under Leftovers, even with a product group`() {
        assertEquals(LEFTOVERS_CATEGORY_ID, item(leftover = true).stockGroupId)
        assertEquals(LEFTOVERS_CATEGORY_ID, item(group = "4", groupName = "Dairy", leftover = true).stockGroupId)
        assertEquals("Leftovers", item(group = "4", groupName = "Dairy", leftover = true).effectiveCategoryName)
    }

    @Test
    fun `other products keep their product group, or Ungrouped`() {
        assertEquals("4", item(group = "4", groupName = "Dairy").stockGroupId)
        assertEquals("Dairy", item(group = "4", groupName = "Dairy").effectiveCategoryName)
        assertEquals(UNGROUPED_CATEGORY_ID, item().stockGroupId)
    }

    private fun shop(id: Int, group: String? = null, leftover: Boolean = false) =
        ShoppingListItem(id = id, productId = id, productName = "P$id", productGroupName = group, leftover = leftover)

    @Test
    fun `the shopping list puts Leftovers first and Other last`() {
        val groups = shoppingGroups(
            listOf(shop(1, "Produce"), shop(2), shop(3, "Dairy", leftover = true), shop(4, "bakery"), shop(5, leftover = true)),
        )
        assertEquals(listOf("Leftovers", "bakery", "Produce", null), groups.map { it.first })
        assertEquals(listOf(3, 5), groups.first().second.map { it.id })
    }
}
