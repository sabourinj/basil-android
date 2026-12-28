package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.ActivityDto
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.domain.model.Activity
import com.basil.grocyscanner.domain.model.StockHistory
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** A product's stock History with Undo (sabourinj/Basil#20), as Basil Web's stock.js has it. */
class StockHistoryTest {

    // grocy's stock_log for one product, as /objects/stock_log sends it (numbers as strings, as grocy does)
    private val log = """
        [{"id": "1", "transaction_id": "a", "transaction_type": "purchase", "amount": "3", "spoiled": "0", "undone": "0",
          "row_created_timestamp": "2026-12-20 10:00:00", "user_id": "1", "location_id": "2"},
         {"id": "2", "transaction_id": "b", "transaction_type": "consume", "amount": "-1", "spoiled": "0", "undone": "0",
          "row_created_timestamp": "2026-12-21 12:00:00", "user_id": "2", "location_id": "2"},
         {"id": "3", "transaction_id": "b", "transaction_type": "consume", "amount": "-0.5", "spoiled": "0", "undone": "0",
          "row_created_timestamp": "2026-12-21 12:00:01", "user_id": "2", "location_id": "2"},
         {"id": "4", "transaction_id": "c", "transaction_type": "transfer_from", "amount": "-1", "spoiled": "0", "undone": "1",
          "row_created_timestamp": "2026-12-22 08:00:00", "user_id": "1", "location_id": "2"},
         {"id": "5", "transaction_id": "c", "transaction_type": "transfer_to", "amount": "1", "spoiled": "0", "undone": "1",
          "row_created_timestamp": "2026-12-22 08:00:00", "user_id": "1", "location_id": "3"},
         {"id": "6", "transaction_id": "d", "transaction_type": "consume", "amount": "-1", "spoiled": "1", "undone": "0",
          "row_created_timestamp": "2026-12-23 09:00:00", "user_id": null, "location_id": "3"},
         {"id": "7", "transaction_id": null, "transaction_type": "inventory-correction", "amount": "-2", "spoiled": "0", "undone": "0",
          "row_created_timestamp": "2026-12-23 09:30:00", "user_id": "1", "location_id": "3"}]
    """.trimIndent()

    private val bookings = (GrocyJson.parseToJsonElement(log) as JsonArray).mapNotNull { StockHistory.booking(it.jsonObject) }
    private val lines = StockHistory.lines(bookings)
    private val places = mapOf(2 to "Fridge", 3 to "Freezer")
    private fun words(i: Int) = StockHistory.words(lines[i], unit = { n -> if (n == 1.0) "Piece" else "Pieces" }, location = { places[it] }, locale = Locale.US)

    @Test
    fun `one line a transaction, newest first, a move once`() {
        // The move's from half (4) is left to its to half (5)
        assertEquals(listOf(7, 6, 5, 2, 1), lines.map { it.id })
        // A use taken from two entries is one line, added up, Undo by its transaction from its first booking
        val used = lines.first { it.transactionId == "b" }
        assertEquals(-1.5, used.amount, 0.0)
        assertEquals(2, used.id)
        assertEquals("2026-12-21 12:00:01", used.at)
    }

    @Test
    fun `worded as Basil Web words them`() {
        assertEquals("Corrected" to "−2 Pieces · Freezer", words(0))
        assertEquals("Threw out" to "1 Piece · Freezer", words(1))
        assertEquals("Moved" to "1 Piece to Freezer", words(2))
        assertEquals("Used" to "1.5 Pieces · Fridge", words(3))
        assertEquals("Added" to "3 Pieces · Fridge", words(4))
    }

    @Test
    fun `undone and spoiled read from grocy's flags`() {
        assertTrue(lines.first { it.type == "transfer_to" }.undone)
        assertFalse(lines.first { it.transactionId == "b" }.undone)
        assertTrue(lines.first { it.transactionId == "d" }.spoiled)
        // grocy kept no transaction: Undo takes the booking by itself
        assertNull(lines.first().transactionId)
    }

    @Test
    fun `when it happened`() {
        assertEquals("Sun, Dec 20, 10:00 AM", StockHistory.whenText("2026-12-20 10:00:00", Locale.US))
        assertEquals("soon", StockHistory.whenText("soon", Locale.US))
    }

    @Test
    fun `Activity's stock entries undo by their transaction, or by their booking`() {
        val page = Activity.from(GrocyJson.decodeFromString<ActivityDto>("""
            {"sources": [], "items": [
              {"id": "stock_log:812", "source": "stock", "at": "2026-12-24 09:05:00", "text": "Used Chili", "undone": false, "transaction_id": "x1"},
              {"id": "stock_log:9", "source": "stock", "at": "2026-12-24 09:00:00", "text": "Added Milk", "undone": false},
              {"id": "stock_log:5", "source": "stock", "at": "2026-12-24 08:00:00", "text": "Added Eggs", "undone": true, "transaction_id": "x0"},
              {"id": "chores_log:5", "source": "chores", "at": "2026-12-22 19:30:00", "text": "Did the trash", "undone": false}
            ]}
        """.trimIndent()))
        val (chili, milk, eggs, trash) = page.items
        assertEquals("x1", chili.transactionId)
        assertNull(milk.transactionId)
        assertEquals(9, milk.bookingId)
        assertNull(trash.bookingId)
        assertTrue(Activity.undoable(chili, canEditStock = true))
        assertTrue(Activity.undoable(milk, canEditStock = true))
        assertFalse(Activity.undoable(chili, canEditStock = false))
        assertFalse(Activity.undoable(eggs, canEditStock = true))
        assertFalse(Activity.undoable(trash, canEditStock = true))
    }
}
