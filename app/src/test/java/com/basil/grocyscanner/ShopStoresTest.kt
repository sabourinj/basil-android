package com.basil.grocyscanner

import com.basil.grocyscanner.data.local.BasilSettings
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocyMapper
import com.basil.grocyscanner.data.repository.InventoryCacheBundle
import kotlinx.serialization.encodeToString
import com.basil.grocyscanner.data.remote.GrocyProductDto
import com.basil.grocyscanner.data.remote.GrocyProductGroupDto
import com.basil.grocyscanner.data.remote.GrocyShoppingListDto
import com.basil.grocyscanner.data.remote.GrocyShoppingListItemDto
import com.basil.grocyscanner.data.remote.GrocyShoppingLocationDto
import com.basil.grocyscanner.domain.model.ShopStore
import com.basil.grocyscanner.domain.model.ShopStoreFilter
import com.basil.grocyscanner.domain.model.ShoppingListItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShopStoresTest {

    private val stores = listOf(ShopStore(1, "Costco"), ShopStore(2, "Aldi"), ShopStore(3, "Target"))

    private val milk = ShoppingListItem(id = 1, productId = 10, productName = "Milk", storeId = 2)
    private val towels = ShoppingListItem(id = 2, productId = 11, productName = "Paper towels", storeId = 1)
    private val chips = ShoppingListItem(id = 3, productId = 12, productName = "Chips")
    private val candles = ShoppingListItem(id = 4, note = "Birthday candles")
    private val items = listOf(milk, towels, chips, candles)

    @Test
    fun noStorePicked_showsEverything() {
        assertEquals(items, ShopStoreFilter.apply(items, emptySet()))
    }

    @Test
    fun aStore_showsOnlyItsProducts() {
        assertEquals(listOf(towels), ShopStoreFilter.apply(items, setOf("1")))
    }

    @Test
    fun severalStores_showAnyOfThem_andNoStoreTakesNotes() {
        assertEquals(listOf(milk, chips, candles), ShopStoreFilter.apply(items, setOf("2", ShopStoreFilter.NONE)))
    }

    @Test
    fun choices_areTheListsStoresAToZ_thenNoStore_keepingOnesPicked() {
        assertEquals(listOf("2", "1", "none"), ShopStoreFilter.choices(items, emptySet(), stores))
        // Target has nothing on the list, but stays while picked so it can be unpicked
        assertEquals(listOf("1", "3"), ShopStoreFilter.choices(listOf(towels), setOf("3"), stores))
        // Every item has a store: no No store
        assertEquals(listOf("2", "1"), ShopStoreFilter.choices(listOf(milk, towels), emptySet(), stores))
    }

    @Test
    fun offered_onceAnItemHasAStore_orWhileOn() {
        assertTrue(ShopStoreFilter.offered(items, emptySet()))
        assertFalse(ShopStoreFilter.offered(listOf(chips, candles), emptySet()))
        assertTrue(ShopStoreFilter.offered(listOf(chips), setOf("1")))
    }

    @Test
    fun active_dropsStoresDeletedSince() {
        assertEquals(setOf("1", "none"), ShopStoreFilter.active(setOf("1", "9", "none"), stores))
        assertEquals(setOf("none"), ShopStoreFilter.active(setOf("1", "none"), emptyList()))
    }

    @Test
    fun summary_namesTwo_thenCounts() {
        assertEquals("Costco", ShopStoreFilter.summary(setOf("1"), stores))
        assertEquals("Aldi, No store", ShopStoreFilter.summary(setOf("none", "2"), stores))
        assertEquals("Aldi, Costco +2", ShopStoreFilter.summary(setOf("3", "1", "none", "2"), stores))
    }

    @Test
    fun keptAsBasilWebKeepsIt() {
        val saved = ShopStoreFilter.encode(setOf("3", "none"))
        assertEquals("""["3","none"]""", saved)
        assertEquals(setOf("3", "none"), ShopStoreFilter.decode(saved))
        assertEquals(emptySet<String>(), ShopStoreFilter.decode(null))
        assertEquals(emptySet<String>(), ShopStoreFilter.decode("not json"))
        assertEquals(emptySet<String>(), ShopStoreFilter.decode("""{"1":["3"]}"""))
    }

    @Test
    fun mapper_givesEachProductItsStore_whenTheStoreExists() {
        val products = listOf(
            GrocyProductDto(id = 10, name = "Milk", shoppingLocationId = 2),
            GrocyProductDto(id = 11, name = "Glue", shoppingLocationId = 7),
            GrocyProductDto(id = 12, name = "Chips"),
        )
        val entries = listOf(
            GrocyShoppingListItemDto(id = 100, productId = 10, shoppingListId = 1, done = 0),
            GrocyShoppingListItemDto(id = 101, productId = 11, shoppingListId = 1, done = 0),
            GrocyShoppingListItemDto(id = 102, productId = 12, shoppingListId = 1, done = 0),
            GrocyShoppingListItemDto(id = 103, productId = null, note = "Candles", shoppingListId = 1, done = 0),
        )
        val mapped = GrocyMapper.toShoppingListItems(
            entries = entries,
            shoppingLists = listOf(GrocyShoppingListDto(id = 1, name = "Main")),
            products = products,
            stockEntries = emptyList(),
            locations = emptyList(),
            quantityUnits = emptyList(),
            settings = BasilSettings(grocyServerUrl = "https://grocy.example.com/"),
            stores = listOf(GrocyShoppingLocationDto(1, "Costco"), GrocyShoppingLocationDto(2, "Aldi")),
        ).associateBy { it.id }

        assertEquals(2, mapped.getValue(100).storeId)
        // A store deleted since is no store
        assertNull(mapped.getValue(101).storeId)
        assertNull(mapped.getValue(102).storeId)
        assertNull(mapped.getValue(103).storeId)
    }

    @Test
    fun mapper_givesANoteTheGroupAndStoreItWasGiven_andAProductItsProducts() {
        val entries = listOf(
            GrocyShoppingListItemDto(id = 100, productId = null, note = "Oat milk", shoppingListId = 1, done = 0, productGroupId = 3, shoppingLocationId = 2),
            // A product's own group and store win over anything on its row
            GrocyShoppingListItemDto(id = 101, productId = 10, shoppingListId = 1, done = 0, productGroupId = 4, shoppingLocationId = 1),
            GrocyShoppingListItemDto(id = 102, productId = null, note = "Candles", shoppingListId = 1, done = 0),
        )
        val mapped = GrocyMapper.toShoppingListItems(
            entries = entries,
            shoppingLists = listOf(GrocyShoppingListDto(id = 1, name = "Main")),
            products = listOf(GrocyProductDto(id = 10, name = "Milk", shoppingLocationId = 2, productGroupId = 3)),
            stockEntries = emptyList(),
            locations = emptyList(),
            quantityUnits = emptyList(),
            settings = BasilSettings(grocyServerUrl = "https://grocy.example.com/"),
            productGroups = listOf(GrocyProductGroupDto(id = 3, name = "Dairy"), GrocyProductGroupDto(id = 4, name = "Bakery")),
            stores = listOf(GrocyShoppingLocationDto(1, "Costco"), GrocyShoppingLocationDto(2, "Aldi")),
        ).associateBy { it.id }

        assertEquals("Dairy", mapped.getValue(100).productGroupName)
        assertEquals(2, mapped.getValue(100).storeId)
        assertEquals("Dairy", mapped.getValue(101).productGroupName)
        assertEquals(2, mapped.getValue(101).storeId)
        assertNull(mapped.getValue(102).productGroupName)
        assertNull(mapped.getValue(102).storeId)
    }

    @Test
    fun aCacheFromBeforeStores_stillReads_withNone() {
        val old = """{"serverUrl":"https://grocy.example.com/","stock":[],"products":[],"locations":[],"groups":[],"units":[],"barcodes":[],
            "shoppingListEntries":[],"shoppingLists":[],"locationStockEntries":[]}"""
        val bundle = GrocyJson.decodeFromString<InventoryCacheBundle>(old)
        assertEquals(emptyList<GrocyShoppingLocationDto>(), bundle.stores)
        val withStores = bundle.copy(stores = listOf(GrocyShoppingLocationDto(1, "Costco")))
        assertEquals(withStores, GrocyJson.decodeFromString<InventoryCacheBundle>(GrocyJson.encodeToString(withStores)))
    }

    @Test
    fun stores_readAToZ_withANameForABlankOne() {
        assertEquals(
            listOf(ShopStore(2, "Aldi"), ShopStore(1, "Costco"), ShopStore(4, "Store 4")),
            GrocyMapper.toShopStores(listOf(GrocyShoppingLocationDto(1, "Costco"), GrocyShoppingLocationDto(2, "Aldi"), GrocyShoppingLocationDto(4, " "), GrocyShoppingLocationDto(0, "Bad"))),
        )
    }
}
