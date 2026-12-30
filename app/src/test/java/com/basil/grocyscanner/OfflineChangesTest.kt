package com.basil.grocyscanner

import com.basil.grocyscanner.data.ConnectionState
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocyLocationStockEntryDto
import com.basil.grocyscanner.data.remote.GrocyMealPlanEntryDto
import com.basil.grocyscanner.data.remote.GrocyProductDto
import com.basil.grocyscanner.data.remote.GrocyShoppingListItemDto
import com.basil.grocyscanner.data.remote.GrocyStockEntryDto
import com.basil.grocyscanner.data.repository.InventoryCacheBundle
import com.basil.grocyscanner.data.repository.MealPlanCacheBundle
import com.basil.grocyscanner.data.repository.OfflineChanges
import com.basil.grocyscanner.data.repository.PendingChange
import com.basil.grocyscanner.data.repository.PendingChangeQueue
import com.basil.grocyscanner.ui.components.offlineChipLabel
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class OfflineChangesTest {

    private val server = "https://basil.example/"
    private var n = 0
    private fun id() = "c${n++}"

    private fun add(productId: Int, amount: Double, location: Int? = null, due: String? = null) =
        PendingChange.StockAdd(id(), server, 1, "Buying", productId, amount, location, due, "2026-12-29")

    private fun consume(productId: Int, amount: Double, location: Int? = null, entry: String? = null) =
        PendingChange.StockConsume(id(), server, 1, "Using", productId, amount, location, stockEntryId = entry)

    private fun shopAdd(tempId: Int, productId: Int? = null, note: String? = null, amount: Double = 1.0) =
        PendingChange.ShoppingAdd(id(), server, 1, "Adding", tempId, productId, note, amount)

    private fun edit(itemId: Int, amount: Double, note: String = "", baseAmount: Double? = null, baseNote: String? = null) =
        PendingChange.ShoppingEdit(id(), server, 1, "Changing", itemId, amount, note, baseAmount, baseNote)

    private fun entry(id: Int, product: Int, amount: Double, location: Int, due: String, open: Int = 0) =
        GrocyLocationStockEntryDto(id = id, productId = product, amount = amount, locationId = location, stockId = "s$id", bestBeforeDate = due, open = open)

    private fun bundle(
        stock: List<GrocyStockEntryDto> = emptyList(),
        entries: List<GrocyLocationStockEntryDto> = emptyList(),
        shopping: List<GrocyShoppingListItemDto> = emptyList(),
    ) = InventoryCacheBundle(
        serverUrl = server,
        stock = stock,
        products = listOf(GrocyProductDto(id = 7, name = "Milk", locationId = 2)),
        locations = emptyList(),
        groups = emptyList(),
        units = emptyList(),
        barcodes = emptyList(),
        shoppingListEntries = shopping,
        shoppingLists = emptyList(),
        locationStockEntries = entries,
    )

    // ------------------------------------------------------------------ stock

    @Test
    fun aPurchaseShowsInStockAtTheProductsLocation() {
        val shown = OfflineChanges.overlayInventory(bundle(), listOf(add(7, 2.0, due = "2027-01-05")))
        assertEquals(2.0, shown.stock.single().amount!!, 0.0)
        val e = shown.locationStockEntries.single()
        assertEquals(2, e.locationId)
        assertEquals("2027-01-05", e.bestBeforeDate)
        assertTrue(OfflineChanges.isOfflineEntry(e.stockId))
    }

    @Test
    fun aPurchaseAddsToStockAlreadyThere() {
        val raw = bundle(stock = listOf(GrocyStockEntryDto(productId = 7, amount = 3.0, amountAggregated = 3.0)))
        val shown = OfflineChanges.overlayInventory(raw, listOf(add(7, 2.0)))
        assertEquals(5.0, shown.stock.single().amount!!, 0.0)
        assertEquals(5.0, shown.stock.single().amountAggregated!!, 0.0)
    }

    @Test
    fun usingUpTakesOpenedFirstThenTheSoonestDue() {
        val raw = bundle(
            stock = listOf(GrocyStockEntryDto(productId = 7, amount = 4.0)),
            entries = listOf(
                entry(1, 7, 2.0, 2, "2027-02-01"),
                entry(2, 7, 1.0, 2, "2027-03-01", open = 1),
                entry(3, 7, 1.0, 2, "2027-01-01"),
            ),
        )
        val shown = OfflineChanges.overlayInventory(raw, listOf(consume(7, 2.0)))
        assertEquals(2.0, shown.stock.single().amount!!, 0.0)
        // The opened one and the soonest due are gone; the February one is left whole
        assertEquals(listOf(1), shown.locationStockEntries.map { it.id })
        assertEquals(2.0, shown.locationStockEntries.single().amount!!, 0.0)
    }

    @Test
    fun usingUpFromALocationLeavesOtherLocationsAlone() {
        val raw = bundle(
            stock = listOf(GrocyStockEntryDto(productId = 7, amount = 3.0)),
            entries = listOf(entry(1, 7, 2.0, 2, "2027-01-01"), entry(2, 7, 1.0, 5, "2027-01-01")),
        )
        val shown = OfflineChanges.overlayInventory(raw, listOf(consume(7, 1.0, location = 5)))
        assertEquals(listOf(1), shown.locationStockEntries.map { it.id })
    }

    @Test
    fun usingUpNeverGoesBelowNothing() {
        val raw = bundle(stock = listOf(GrocyStockEntryDto(productId = 7, amount = 1.0)), entries = listOf(entry(1, 7, 1.0, 2, "2027-01-01")))
        val shown = OfflineChanges.overlayInventory(raw, listOf(consume(7, 3.0)))
        assertEquals(0.0, shown.stock.single().amount!!, 0.0)
        assertTrue(shown.locationStockEntries.isEmpty())
    }

    @Test
    fun boughtThenUsedOfflineCancelsOutOnScreen() {
        val shown = OfflineChanges.overlayInventory(bundle(), listOf(add(7, 1.0), consume(7, 1.0)))
        assertEquals(0.0, shown.stock.single().amount!!, 0.0)
        assertTrue(shown.locationStockEntries.isEmpty())
    }

    @Test
    fun openingPartOfAnEntrySplitsIt() {
        val raw = bundle(entries = listOf(entry(1, 7, 3.0, 2, "2027-01-01")))
        val change = PendingChange.StockOpen(id(), server, 1, "Opening", 7, 1.0)
        val shown = OfflineChanges.overlayInventory(raw, listOf(change)).locationStockEntries
        assertEquals(1.0, shown.filter { it.open == 1 }.sumOf { it.amount!! }, 0.0)
        assertEquals(2.0, shown.filter { it.open != 1 }.sumOf { it.amount!! }, 0.0)
    }

    @Test
    fun anotherServersChangesDontShow() {
        val other = add(7, 2.0).copy(serverUrl = "https://other.example/")
        assertEquals(bundle(), OfflineChanges.overlayInventory(bundle(), listOf(other)))
    }

    // ------------------------------------------------------------------ shopping list

    @Test
    fun anItemAddedOfflineShowsWithItsTemporaryId() {
        val shown = OfflineChanges.overlayInventory(bundle(), listOf(shopAdd(-1, note = "Bread"))).shoppingListEntries
        assertEquals(-1, shown.single().id)
        assertEquals("Bread", shown.single().note)
    }

    @Test
    fun aProductAlreadyOnTheListGetsTheAmountAdded() {
        val raw = bundle(shopping = listOf(GrocyShoppingListItemDto(id = 4, productId = 7, amount = 1.0, shoppingListId = 1, done = 0)))
        val shown = OfflineChanges.overlayInventory(raw, listOf(shopAdd(-1, productId = 7, amount = 2.0))).shoppingListEntries
        assertEquals(3.0, shown.single().amount!!, 0.0)
    }

    @Test
    fun temporaryIdsKeepGoingDown() {
        assertEquals(-1, OfflineChanges.nextTempId(emptyList()))
        assertEquals(-3, OfflineChanges.nextTempId(listOf(shopAdd(-2))))
    }

    @Test
    fun editingAnItemAddedOfflineChangesTheAdd() {
        val queue = OfflineChanges.enqueue(listOf(shopAdd(-1, note = "Bread")), edit(-1, 3.0, "Rye"))
        val single = queue.single() as PendingChange.ShoppingAdd
        assertEquals(3.0, single.amount, 0.0)
        assertEquals("Rye", single.note)
    }

    @Test
    fun removingAnItemAddedOfflineLeavesNothingToSend() {
        val queue = OfflineChanges.enqueue(listOf(shopAdd(-1, note = "Bread")), PendingChange.ShoppingRemove(id(), server, 1, "Removing", -1))
        assertTrue(queue.isEmpty())
    }

    @Test
    fun aSecondEditReplacesTheFirstButKeepsItsBase() {
        var queue = OfflineChanges.enqueue(emptyList(), edit(4, 2.0, baseAmount = 1.0, baseNote = ""))
        queue = OfflineChanges.enqueue(queue, edit(4, 5.0, baseAmount = 2.0, baseNote = ""))
        val single = queue.single() as PendingChange.ShoppingEdit
        assertEquals(5.0, single.amount, 0.0)
        assertEquals(1.0, single.baseAmount!!, 0.0)
    }

    @Test
    fun removingDropsEditsBeforeIt() {
        val queue = OfflineChanges.enqueue(listOf(edit(4, 2.0)), PendingChange.ShoppingRemove(id(), server, 1, "Removing", 4))
        assertTrue(queue.single() is PendingChange.ShoppingRemove)
    }

    @Test
    fun clearingDoneSendsOnlyItemsTheServerHas() {
        val queue = OfflineChanges.enqueue(
            listOf(shopAdd(-1, note = "Bread")),
            PendingChange.ShoppingClearDone(id(), server, 1, "Clearing", listOf(-1, 4)),
        )
        assertEquals(listOf(4), (queue.single() as PendingChange.ShoppingClearDone).itemIds)
    }

    @Test
    fun tickingAnItemAddedOfflineMarksTheAdd() {
        val queue = OfflineChanges.tickAdded(listOf(shopAdd(-1, note = "Bread")), -1, true)
        assertTrue((queue.single() as PendingChange.ShoppingAdd).done)
    }

    // ------------------------------------------------------------------ conflicts with other devices

    private fun serverRow(amount: Double, note: String?) = GrocyShoppingListItemDto(id = 4, amount = amount, note = note)

    @Test
    fun anEditGoesWhenNobodyElseChangedTheItem() {
        assertNull(OfflineChanges.shoppingEditConflict(edit(4, 3.0, "x", 1.0, ""), serverRow(1.0, null)))
    }

    @Test
    fun anEditIsDroppedWhenAnotherDeviceChangedTheAmount() {
        assertNotNull(OfflineChanges.shoppingEditConflict(edit(4, 3.0, "", 1.0, ""), serverRow(2.0, null)))
    }

    @Test
    fun anEditIsDroppedWhenAnotherDeviceChangedTheNote() {
        assertNotNull(OfflineChanges.shoppingEditConflict(edit(4, 1.0, "oat", 1.0, ""), serverRow(1.0, "soy")))
    }

    @Test
    fun theSameChangeOnBothDevicesIsNoConflict() {
        assertNull(OfflineChanges.shoppingEditConflict(edit(4, 3.0, "", 1.0, ""), serverRow(3.0, "")))
    }

    @Test
    fun anEditOfAnItemRemovedElsewhereIsDropped() {
        assertNotNull(OfflineChanges.shoppingEditConflict(edit(4, 3.0), null))
    }

    private fun obj(vararg pairs: Pair<String, Any?>) = OfflineChanges.fieldsOf(mapOf(*pairs))

    private fun mealEdit(fields: JsonObject, base: JsonObject) =
        PendingChange.MealEdit(id(), server, 1, "Changing", 9, fields, base)

    @Test
    fun aMealFieldNobodyElseChangedIsSent() {
        // The server sends numbers as strings: "0" is the 0 it had
        val result = OfflineChanges.mealEditFields(mealEdit(obj("done" to 1), obj("done" to 0)), JsonObject(mapOf("done" to JsonPrimitive("0"))))!!
        assertEquals(obj("done" to 1), result.first)
        assertTrue(result.second.isEmpty())
    }

    @Test
    fun aMealFieldChangedElsewhereKeepsTheirValue() {
        val edit = mealEdit(obj("day" to "2027-01-02", "done" to 1), obj("day" to "2027-01-01", "done" to 0))
        val now = obj("day" to "2027-01-04", "done" to 0)
        val (send, kept) = OfflineChanges.mealEditFields(edit, now)!!
        assertEquals(obj("done" to 1), send)
        assertEquals(listOf("day"), kept)
    }

    @Test
    fun aMealDeletedElsewhereIsNoEdit() {
        assertNull(OfflineChanges.mealEditFields(mealEdit(obj("done" to 1), obj("done" to 0)), null))
    }

    @Test
    fun laterMealEditsMergeAndKeepTheFirstBase() {
        var queue = OfflineChanges.enqueue(emptyList(), mealEdit(obj("done" to 1), obj("done" to 0)))
        queue = OfflineChanges.enqueue(queue, mealEdit(obj("done" to 0, "note" to "Tacos"), obj("done" to 1, "note" to "Pasta")))
        val single = queue.single() as PendingChange.MealEdit
        assertEquals(obj("done" to 0, "note" to "Tacos"), single.fields)
        assertEquals(obj("done" to 0, "note" to "Pasta"), single.base)
    }

    @Test
    fun mealEditsAndDeletionsShowOnThePlan() {
        val week = MealPlanCacheBundle(
            serverUrl = server, start = "2027-01-01",
            entries = listOf(GrocyMealPlanEntryDto(id = 9, day = "2027-01-01", note = "Pasta"), GrocyMealPlanEntryDto(id = 10, day = "2027-01-02")),
            sections = emptyList(), recipes = emptyList(), fulfillment = emptyList(), products = emptyList(), units = emptyList(),
        )
        val shown = OfflineChanges.overlayMealPlan(
            week,
            listOf(mealEdit(obj("done" to 1, "note" to "Tacos"), JsonObject(emptyMap())), PendingChange.MealDelete(id(), server, 1, "Deleting", 10)),
        )
        assertEquals(1, shown.entries.single().done)
        assertEquals("Tacos", shown.entries.single().note)
    }

    // ------------------------------------------------------------------ sending

    @Test
    fun howTheServersAnswerIsTaken() {
        assertEquals(OfflineChanges.Answer.SENT, OfflineChanges.answerFor(204))
        assertEquals(OfflineChanges.Answer.REFUSED, OfflineChanges.answerFor(400))
        assertEquals(OfflineChanges.Answer.REFUSED, OfflineChanges.answerFor(500))
        assertEquals(OfflineChanges.Answer.RETRY, OfflineChanges.answerFor(502))
        assertEquals(OfflineChanges.Answer.RETRY, OfflineChanges.answerFor(530))
        assertEquals(OfflineChanges.Answer.RETRY, OfflineChanges.answerFor(429))
    }

    @Test
    fun queuedChangesSurviveARestart() {
        val file = Files.createTempDirectory("offline").resolve("changes.json").toFile()
        val queue = PendingChangeQueue(file)
        queue.add(add(7, 2.0))
        queue.add(mealEdit(obj("done" to 1), obj("done" to 0)))
        queue.noteRefused(listOf("Using 1 Milk: not enough in stock"))
        val again = PendingChangeQueue(file)
        assertEquals(queue.all(), again.all())
        assertEquals(listOf("Using 1 Milk: not enough in stock"), again.takeRefused())
        assertTrue(again.takeRefused().isEmpty())
    }

    @Test
    fun aScanUndoneBeforeItsSentIsTakenOff() {
        val queue = PendingChangeQueue(null)
        val change = add(7, 1.0)
        queue.add(change)
        assertTrue(queue.removeId(change.id))
        assertTrue(queue.all().isEmpty())
    }

    @Test
    fun theChangesRoundTripAsJson() {
        val all: List<PendingChange> = listOf(add(7, 1.0), consume(7, 1.0), shopAdd(-1, note = "x"), edit(4, 2.0), mealEdit(obj("done" to 1), obj()))
        assertEquals(all, GrocyJson.decodeFromString<List<PendingChange>>(GrocyJson.encodeToString(all)))
    }

    @Test
    fun theHeaderPillCountsWhatsWaiting() {
        assertEquals("Offline", offlineChipLabel(ConnectionState.NO_NETWORK, 0))
        assertEquals("Offline · 3 waiting", offlineChipLabel(ConnectionState.SERVER_UNREACHABLE, 3))
        assertEquals("Sending 2", offlineChipLabel(ConnectionState.ONLINE, 2))
    }
}
