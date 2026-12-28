package com.basil.grocyscanner.domain.model

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.text.NumberFormat
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** One row of grocy's stock_log: a booking of a product's stock. */
data class StockBooking(
    val id: Int,
    val transactionId: String?,
    // purchase, consume, product-opened, transfer_from, transfer_to, inventory-correction, stock-edit-old/new, self-production
    val type: String,
    val amount: Double,
    val spoiled: Boolean,
    val undone: Boolean,
    // "YYYY-MM-DD HH:MM:SS", server time
    val at: String,
    val userId: Int?,
    val locationId: Int?,
)

/**
 * A line of a product's History: one transaction's bookings of one kind, added up. Undo takes back the whole
 * [transactionId] (a use taken from two entries comes back whole), or the booking [id] where grocy kept none.
 */
data class StockHistoryLine(
    val id: Int,
    val transactionId: String?,
    val type: String,
    val amount: Double,
    val spoiled: Boolean,
    val undone: Boolean,
    val at: String,
    val userId: Int?,
    val locationId: Int?,
)

/** A product's stock history (sabourinj/Basil#20), worded as Basil Web's stock.js and Activity word it. */
object StockHistory {

    // A move's from half and an edit's before half: the other half says it
    private val SKIP = setOf("transfer_from", "stock-edit-old")

    /** A stock_log row as the server sends it; null for one without an id. */
    fun booking(row: JsonObject): StockBooking? {
        fun text(key: String) = (row[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
        fun number(key: String) = text(key)?.toDoubleOrNull()
        fun flag(key: String) = text(key).let { it == "1" || it.equals("true", ignoreCase = true) }
        val id = number("id")?.toInt() ?: return null
        return StockBooking(
            id = id,
            transactionId = text("transaction_id"),
            type = text("transaction_type").orEmpty(),
            amount = number("amount") ?: 0.0,
            spoiled = flag("spoiled"),
            undone = flag("undone"),
            at = text("row_created_timestamp").orEmpty(),
            userId = number("user_id")?.toInt(),
            locationId = number("location_id")?.toInt(),
        )
    }

    /** [bookings] as History's lines, newest first. */
    fun lines(bookings: List<StockBooking>): List<StockHistoryLine> {
        val lines = LinkedHashMap<String, StockHistoryLine>()
        for (b in bookings) {
            if (b.type in SKIP) continue
            val key = "${b.transactionId ?: "row${b.id}"}|${b.type}"
            val line = lines[key]
            lines[key] = if (line == null) {
                StockHistoryLine(b.id, b.transactionId, b.type, b.amount, b.spoiled, b.undone, b.at, b.userId, b.locationId)
            } else {
                line.copy(
                    id = minOf(line.id, b.id),
                    amount = line.amount + b.amount,
                    spoiled = line.spoiled || b.spoiled,
                    undone = line.undone || b.undone,
                    at = maxOf(line.at, b.at),
                )
            }
        }
        return lines.values.sortedWith(compareByDescending<StockHistoryLine> { it.at }.thenByDescending { it.id })
    }

    /**
     * What a line says: "Added" and "2 Pieces · Fridge". [unit] names the amount's unit for how many there are;
     * [location] a location by id.
     */
    fun words(
        line: StockHistoryLine,
        unit: (Double) -> String?,
        location: (Int?) -> String?,
        locale: Locale = Locale.getDefault(),
    ): Pair<String, String> {
        val n = abs(line.amount)
        val amount = listOfNotNull(NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 3 }.format(n), unit(n))
            .joinToString(" ")
        val where = location(line.locationId)?.takeIf { it.isNotBlank() }
        fun join(vararg parts: String?) = parts.filterNot { it.isNullOrBlank() }.joinToString(" · ")
        return when (line.type) {
            "purchase" -> "Added" to join(amount, where)
            "consume" -> (if (line.spoiled) "Threw out" else "Used") to join(amount, where)
            "product-opened" -> "Opened" to amount
            "transfer_to" -> "Moved" to (if (where != null) "$amount to $where" else amount)
            "inventory-correction" -> "Corrected" to join((if (line.amount < 0) "−" else "+") + amount, where)
            "stock-edit-new" -> "Edited an entry" to join(amount, where)
            "self-production" -> "Made" to join(amount, where)
            else -> line.type to amount
        }
    }

    /** When, as "Mon, Dec 28, 3:13 PM"; the server's text as it is when it can't be read. */
    fun whenText(at: String, locale: Locale = Locale.getDefault()): String =
        runCatching { LocalDateTime.parse(at.trim().replace(' ', 'T')).format(DateTimeFormatter.ofPattern("EEE, MMM d, h:mm a", locale)) }
            .getOrDefault(at)
}
