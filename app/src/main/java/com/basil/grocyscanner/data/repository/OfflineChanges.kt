package com.basil.grocyscanner.data.repository

import android.util.Log
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocyLocationStockEntryDto
import com.basil.grocyscanner.data.remote.GrocyMealPlanEntryDto
import com.basil.grocyscanner.data.remote.GrocyShoppingListItemDto
import com.basil.grocyscanner.data.remote.GrocyStockEntryDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import java.io.File

/**
 * A change made while the server couldn't be reached, kept until it can be sent. Each one is
 * what Basil would have asked the server for, so it's sent as it would have been then, in the
 * order it was made. [label] says what it was, for the message if the server refuses it.
 * Shopping list ticks have their own queue ([ShoppingTickQueue]), which goes first.
 */
@Serializable
sealed class PendingChange {
    abstract val id: String
    abstract val serverUrl: String
    // When it was made, in epoch millis
    abstract val at: Long
    abstract val label: String

    /** Bought: [amount] of [productId], due [bestBeforeDate], bought on [purchasedDate] (yyyy-MM-dd). */
    @Serializable
    @SerialName("stock_add")
    data class StockAdd(
        override val id: String,
        override val serverUrl: String,
        override val at: Long,
        override val label: String,
        val productId: Int,
        val amount: Double,
        val locationId: Int? = null,
        val bestBeforeDate: String? = null,
        val purchasedDate: String? = null,
        val price: Double? = null,
    ) : PendingChange()

    /** Used up (or thrown out, [spoiled]): [amount] of [productId], from [locationId] or one stock entry. */
    @Serializable
    @SerialName("stock_consume")
    data class StockConsume(
        override val id: String,
        override val serverUrl: String,
        override val at: Long,
        override val label: String,
        val productId: Int,
        val amount: Double,
        val locationId: Int? = null,
        val spoiled: Boolean = false,
        val stockEntryId: String? = null,
    ) : PendingChange()

    /** Opened: [amount] of [productId], or of one stock entry. */
    @Serializable
    @SerialName("stock_open")
    data class StockOpen(
        override val id: String,
        override val serverUrl: String,
        override val at: Long,
        override val label: String,
        val productId: Int,
        val amount: Double = 1.0,
        val stockEntryId: String? = null,
    ) : PendingChange()

    /**
     * Put on shopping list [listId]: a product, or a note. Until it's sent it shows with [tempId]
     * (below zero, so never a server's id), which later changes to it name.
     */
    @Serializable
    @SerialName("shopping_add")
    data class ShoppingAdd(
        override val id: String,
        override val serverUrl: String,
        override val at: Long,
        override val label: String,
        val tempId: Int,
        val productId: Int? = null,
        val note: String? = null,
        val amount: Double = 1.0,
        val listId: Int = 1,
        val groupId: Int? = null,
        val storeId: Int? = null,
        // Ticked before it was ever sent
        val done: Boolean = false,
    ) : PendingChange()

    /**
     * A shopping list item's new amount and note. [baseAmount] and [baseNote] are what the
     * server had when it was changed, so a sync can tell whether another device changed it since.
     */
    @Serializable
    @SerialName("shopping_edit")
    data class ShoppingEdit(
        override val id: String,
        override val serverUrl: String,
        override val at: Long,
        override val label: String,
        val itemId: Int,
        val amount: Double,
        val note: String,
        val baseAmount: Double? = null,
        val baseNote: String? = null,
    ) : PendingChange()

    @Serializable
    @SerialName("shopping_remove")
    data class ShoppingRemove(
        override val id: String,
        override val serverUrl: String,
        override val at: Long,
        override val label: String,
        val itemId: Int,
    ) : PendingChange()

    /** Clear done: the ticked items the user saw, by id, so what someone ticks meanwhile stays. */
    @Serializable
    @SerialName("shopping_clear_done")
    data class ShoppingClearDone(
        override val id: String,
        override val serverUrl: String,
        override val at: Long,
        override val label: String,
        val itemIds: List<Int>,
    ) : PendingChange()

    /**
     * Some of a meal plan entry's fields: done, note, day, section_id. [base] holds what the
     * server had in those fields when they were changed (empty when Basil hadn't saved the meal),
     * so a sync can tell which another device changed since.
     */
    @Serializable
    @SerialName("meal_edit")
    data class MealEdit(
        override val id: String,
        override val serverUrl: String,
        override val at: Long,
        override val label: String,
        val entryId: Int,
        val fields: JsonObject,
        val base: JsonObject = JsonObject(emptyMap()),
    ) : PendingChange()

    /**
     * A chore done (or [skipped]) at [trackedTime] (Grocy's "yyyy-MM-dd HH:mm:ss"; null: when
     * it's sent). [baseLastTracked] is when the server last had it done, so a sync can tell
     * whether another device did it meanwhile.
     */
    @Serializable
    @SerialName("chore_done")
    data class ChoreDone(
        override val id: String,
        override val serverUrl: String,
        override val at: Long,
        override val label: String,
        val choreId: Int,
        val trackedTime: String? = null,
        val skipped: Boolean = false,
        val baseLastTracked: String? = null,
    ) : PendingChange()

    @Serializable
    @SerialName("meal_delete")
    data class MealDelete(
        override val id: String,
        override val serverUrl: String,
        override val at: Long,
        override val label: String,
        val entryId: Int,
    ) : PendingChange()
}

/**
 * The rules for queued changes, apart from the disk and the network so they can be tested:
 * how a new change joins the queue, and how the queue shows on what Basil saved from the
 * server, so Stock, Shop and Plan look as the user left them until the server has it all.
 */
object OfflineChanges {

    /** The id for the next item put on the shopping list offline: below every one used so far. */
    fun nextTempId(queue: List<PendingChange>): Int =
        (queue.filterIsInstance<PendingChange.ShoppingAdd>().minOfOrNull { it.tempId } ?: 0).coerceAtMost(0) - 1

    /**
     * [queue] with [change] added. Changes to an item added offline change that item instead,
     * so the server never hears of an id it didn't give; a later edit of the same thing
     * replaces the earlier one, and a removal drops the edits before it.
     */
    fun enqueue(queue: List<PendingChange>, change: PendingChange): List<PendingChange> = when (change) {
        is PendingChange.ShoppingEdit -> {
            val added = queue.addedAs(change.itemId)
            if (added != null) {
                queue.map { if (it === added) added.copy(amount = change.amount, note = change.note.ifBlank { null }) else it }
            } else {
                // The server's values from the first edit: what it had before any of them
                val earlier = queue.firstOrNull { it is PendingChange.ShoppingEdit && it.itemId == change.itemId } as PendingChange.ShoppingEdit?
                val based = if (earlier == null) change else change.copy(baseAmount = earlier.baseAmount, baseNote = earlier.baseNote)
                queue.filterNot { it is PendingChange.ShoppingEdit && it.itemId == change.itemId } + based
            }
        }
        is PendingChange.ShoppingRemove -> {
            val added = queue.addedAs(change.itemId)
            if (added != null) {
                queue.filterNot { it === added }
            } else {
                queue.filterNot { it is PendingChange.ShoppingEdit && it.itemId == change.itemId } + change
            }
        }
        is PendingChange.ShoppingClearDone -> {
            // Ticked items that were only ever offline just go; the rest are cleared on the server
            val local = change.itemIds.filter { it < 0 }.toSet()
            val kept = queue.filterNot { it is PendingChange.ShoppingAdd && it.tempId in local }
            val real = change.itemIds.filter { it >= 0 }
            if (real.isEmpty()) kept else kept + change.copy(itemIds = real)
        }
        is PendingChange.MealEdit -> {
            val earlier = queue.lastOrNull { it is PendingChange.MealEdit && it.entryId == change.entryId } as PendingChange.MealEdit?
            if (earlier != null) {
                // A field's base is what the server had before the first edit of it
                queue.filterNot { it === earlier } + change.copy(
                    fields = JsonObject(earlier.fields + change.fields),
                    base = JsonObject(change.base + earlier.base),
                )
            } else {
                queue + change
            }
        }
        is PendingChange.MealDelete ->
            queue.filterNot { it is PendingChange.MealEdit && it.entryId == change.entryId } + change
        else -> queue + change
    }

    /** [queue] with the offline item [tempId] ticked ([done]) or not; unchanged if it's no longer there. */
    fun tickAdded(queue: List<PendingChange>, tempId: Int, done: Boolean): List<PendingChange> =
        queue.map { if (it is PendingChange.ShoppingAdd && it.tempId == tempId) it.copy(done = done) else it }

    private fun List<PendingChange>.addedAs(itemId: Int): PendingChange.ShoppingAdd? =
        if (itemId >= 0) null else filterIsInstance<PendingChange.ShoppingAdd>().firstOrNull { it.tempId == itemId }

    /** [raw] as the user left it: each queued change to stock and the shopping list laid over it. */
    fun overlayInventory(raw: InventoryCacheBundle, queue: List<PendingChange>): InventoryCacheBundle {
        val mine = queue.filter { it.serverUrl == raw.serverUrl }
        if (mine.isEmpty()) return raw
        var stock = raw.stock
        var entries = raw.locationStockEntries
        var shopping = raw.shoppingListEntries
        val productsById = raw.products.associateBy { it.id }
        for (change in mine) {
            when (change) {
                is PendingChange.StockAdd -> {
                    stock = stock.withAmount(change.productId, change.amount, change.bestBeforeDate)
                    val location = change.locationId ?: productsById[change.productId]?.locationId
                    entries = entries + GrocyLocationStockEntryDto(
                        id = localEntryId(change.id),
                        productId = change.productId,
                        amount = change.amount,
                        locationId = location,
                        stockId = OFFLINE_STOCK_PREFIX + change.id,
                        bestBeforeDate = change.bestBeforeDate,
                        purchasedDate = change.purchasedDate,
                        open = 0,
                    )
                }
                is PendingChange.StockConsume -> {
                    val (left, taken) = entries.taking(change.productId, change.amount, change.locationId, change.stockEntryId)
                    entries = left
                    // Without stock entries to take from (an older cache), the product's total still drops
                    stock = stock.withAmount(change.productId, -(if (taken > 0.0) taken else change.amount), null)
                }
                is PendingChange.StockOpen -> entries = entries.opening(change.productId, change.amount, change.stockEntryId)
                is PendingChange.ShoppingAdd -> shopping = shopping.adding(change)
                is PendingChange.ShoppingEdit -> shopping = shopping.map {
                    if (it.id == change.itemId) it.copy(amount = change.amount, note = change.note.ifBlank { null }) else it
                }
                is PendingChange.ShoppingRemove -> shopping = shopping.filterNot { it.id == change.itemId }
                is PendingChange.ShoppingClearDone -> shopping = shopping.filterNot { it.id in change.itemIds }
                is PendingChange.MealEdit, is PendingChange.MealDelete, is PendingChange.ChoreDone -> Unit
            }
        }
        return raw.copy(stock = stock, locationStockEntries = entries, shoppingListEntries = shopping)
    }

    /** [bundle]'s meals as the user left them: queued edits and deletions laid over it. */
    fun overlayMealPlan(bundle: MealPlanCacheBundle, queue: List<PendingChange>): MealPlanCacheBundle {
        val mine = queue.filter { it.serverUrl == bundle.serverUrl && (it is PendingChange.MealEdit || it is PendingChange.MealDelete) }
        if (mine.isEmpty()) return bundle
        var entries = bundle.entries
        for (change in mine) {
            entries = when (change) {
                is PendingChange.MealEdit -> entries.map { if (it.id == change.entryId) it.withFields(change.fields) else it }
                is PendingChange.MealDelete -> entries.filterNot { it.id == change.entryId }
                else -> entries
            }
        }
        return bundle.copy(entries = entries)
    }

    /** A queued purchase's stock entry, as it shows until the server gives it its own. */
    fun isOfflineEntry(stockId: String?): Boolean = stockId?.startsWith(OFFLINE_STOCK_PREFIX) == true

    private const val OFFLINE_STOCK_PREFIX = "offline-"

    // Below zero, so it never matches a server's stock entry
    private fun localEntryId(changeId: String): Int = -1 - (changeId.hashCode() and 0x3fffffff)

    private fun List<GrocyStockEntryDto>.withAmount(productId: Int, delta: Double, bestBefore: String?): List<GrocyStockEntryDto> {
        val existing = firstOrNull { it.productId == productId }
        if (existing == null) {
            if (delta <= 0.0) return this
            return this + GrocyStockEntryDto(productId = productId, amount = delta, amountAggregated = delta, bestBeforeDate = bestBefore)
        }
        fun moved(value: Double?) = ((value ?: 0.0) + delta).coerceAtLeast(0.0)
        val soonest = listOfNotNull(existing.bestBeforeDate, bestBefore).minOrNull()
        return map {
            if (it !== existing) it
            else it.copy(amount = moved(it.amount), amountAggregated = moved(it.amountAggregated ?: it.amount), bestBeforeDate = soonest)
        }
    }

    /**
     * Takes [amount] of [productId] from its stock entries as the server would: the one entry
     * [stockEntryId] names, else (at [locationId], if given) opened ones first, then the soonest
     * due. Returns what's left and how much was taken.
     */
    private fun List<GrocyLocationStockEntryDto>.taking(
        productId: Int,
        amount: Double,
        locationId: Int?,
        stockEntryId: String?,
    ): Pair<List<GrocyLocationStockEntryDto>, Double> {
        val order = filter { entry ->
            entry.productId == productId && (entry.amount ?: 0.0) > 0.0 &&
                (stockEntryId == null || entry.stockId == stockEntryId) &&
                (locationId == null || stockEntryId != null || entry.locationId == locationId)
        }.sortedWith(compareByDescending<GrocyLocationStockEntryDto> { it.open == 1 }.thenBy { it.bestBeforeDate ?: "9999" })
        var left = amount
        // By identity: two entries can be equal
        val taken = java.util.IdentityHashMap<GrocyLocationStockEntryDto, Double>()
        for (entry in order) {
            if (left <= 0.0) break
            val take = minOf(entry.amount ?: 0.0, left)
            taken[entry] = take
            left -= take
        }
        val result = mapNotNull { entry ->
            val take = taken[entry] ?: return@mapNotNull entry
            val rest = (entry.amount ?: 0.0) - take
            if (rest <= 1e-9) null else entry.copy(amount = rest)
        }
        return result to (amount - left)
    }

    /** Marks [amount] of [productId]'s unopened stock opened, splitting an entry when only part of it is. */
    private fun List<GrocyLocationStockEntryDto>.opening(productId: Int, amount: Double, stockEntryId: String?): List<GrocyLocationStockEntryDto> {
        val order = filter { it.productId == productId && it.open != 1 && (it.amount ?: 0.0) > 0.0 && (stockEntryId == null || it.stockId == stockEntryId) }
            .sortedBy { it.bestBeforeDate ?: "9999" }
        var left = amount
        val opened = java.util.IdentityHashMap<GrocyLocationStockEntryDto, Double>()
        for (entry in order) {
            if (left <= 0.0) break
            val take = minOf(entry.amount ?: 0.0, left)
            opened[entry] = take
            left -= take
        }
        return flatMap { entry ->
            val take = opened[entry] ?: return@flatMap listOf(entry)
            val rest = (entry.amount ?: 0.0) - take
            listOfNotNull(
                entry.copy(amount = take, open = 1),
                entry.copy(id = entry.id.let { -1 - (it and 0x3fffffff) }, amount = rest).takeIf { rest > 1e-9 },
            )
        }
    }

    /**
     * The list with [add] on it: a product already on that list (and not ticked) gets the amount
     * added, as the server does; anything else is a new row.
     */
    private fun List<GrocyShoppingListItemDto>.adding(add: PendingChange.ShoppingAdd): List<GrocyShoppingListItemDto> {
        val same = add.productId?.let { productId ->
            firstOrNull { it.productId == productId && (it.shoppingListId ?: 1) == add.listId && (it.done ?: 0) == 0 }
        }
        if (same != null && !add.done) {
            return map { if (it === same) it.copy(amount = (it.amount ?: 0.0) + add.amount) else it }
        }
        return this + GrocyShoppingListItemDto(
            id = add.tempId,
            productId = add.productId,
            note = add.note,
            amount = add.amount,
            shoppingListId = add.listId,
            done = if (add.done) 1 else 0,
            productGroupId = add.groupId,
            shoppingLocationId = add.storeId,
        )
    }

    private fun GrocyMealPlanEntryDto.withFields(fields: JsonObject): GrocyMealPlanEntryDto = runCatching {
        val merged = JsonObject(GrocyJson.encodeToJsonElement(this).jsonObject + fields)
        GrocyJson.decodeFromJsonElement<GrocyMealPlanEntryDto>(merged)
    }.getOrDefault(this)

    /**
     * Whether another device changed the shopping list item [edit] is for since it was made
     * offline: [serverRow] is the item on the server now (null: removed there). Null when the
     * edit can go; otherwise why it can't, and it's dropped so the other device's change stays.
     * An edit with no base (made before Basil kept one) goes, as it always did.
     */
    fun shoppingEditConflict(edit: PendingChange.ShoppingEdit, serverRow: GrocyShoppingListItemDto?): String? {
        if (serverRow == null) return "it was removed from the list on another device"
        if (edit.baseAmount == null && edit.baseNote == null) return null
        val amountNow = serverRow.amount ?: 0.0
        val noteNow = serverRow.note.orEmpty().trim()
        val amountMoved = edit.baseAmount != null && !sameNumber(amountNow, edit.baseAmount) && !sameNumber(amountNow, edit.amount)
        val noteMoved = noteNow != edit.baseNote.orEmpty().trim() && noteNow != edit.note.trim()
        return if (amountMoved || noteMoved) "it was changed on another device meanwhile, so that change was kept" else null
    }

    /**
     * Which of [edit]'s fields can go, given the meal on the server now ([serverEntry], its fields
     * as the server sends them; null: deleted there). A field another device changed since the
     * edit (it no longer has its [PendingChange.MealEdit.base], nor this edit's value) keeps the
     * other device's value. Returns the fields to send and the names of those left as they are;
     * null when the meal is gone.
     */
    fun mealEditFields(edit: PendingChange.MealEdit, serverEntry: JsonObject?): Pair<JsonObject, List<String>>? {
        serverEntry ?: return null
        val send = mutableMapOf<String, kotlinx.serialization.json.JsonElement>()
        val kept = mutableListOf<String>()
        for ((name, value) in edit.fields) {
            val base = edit.base[name]
            val now = serverEntry[name]
            when {
                base == null -> send[name] = value
                sameValue(now, base) -> send[name] = value
                sameValue(now, value) -> Unit
                else -> kept += name
            }
        }
        return JsonObject(send) to kept
    }

    /**
     * Whether another device did the chore [done] is for since it was done offline: the server's
     * last time done ([serverLastTracked]) is no longer the one it had then. Null when it can go;
     * otherwise why not, and it's dropped so the chore isn't counted twice.
     */
    fun choreConflict(done: PendingChange.ChoreDone, serverLastTracked: String?): String? {
        fun norm(t: String?) = t?.replace('T', ' ')?.take(16)?.takeIf { it.isNotBlank() }
        return if (norm(serverLastTracked) != norm(done.baseLastTracked)) "it was already done on another device meanwhile" else null
    }

    /** The chores Basil should show as done but waiting to be sent, by chore id. */
    fun choresWaiting(queue: List<PendingChange>, serverUrl: String): Map<Int, PendingChange.ChoreDone> =
        queue.filterIsInstance<PendingChange.ChoreDone>().filter { it.serverUrl == serverUrl }.associateBy { it.choreId }

    private fun sameNumber(a: Double, b: Double) = kotlin.math.abs(a - b) < 1e-6

    // The server sends some numbers as strings ("2", "2.0") and nothing as null: compared as it means them
    private fun sameValue(a: kotlinx.serialization.json.JsonElement?, b: kotlinx.serialization.json.JsonElement?): Boolean {
        fun text(e: kotlinx.serialization.json.JsonElement?): String? =
            (e as? JsonPrimitive)?.takeIf { it !is kotlinx.serialization.json.JsonNull }?.content?.trim()?.takeIf { it.isNotEmpty() }
        val x = text(a)
        val y = text(b)
        if (x == null || y == null) return x == y
        val nx = x.toDoubleOrNull()
        val ny = y.toDoubleOrNull()
        return if (nx != null && ny != null) sameNumber(nx, ny) else x == y
    }

    /** What a sync does with a change, given how the server answered it. */
    enum class Answer {
        // Taken: off the queue
        SENT,
        // The server is there but won't take it (gone, not enough in stock, not allowed): off the queue, and said
        REFUSED,
        // The server couldn't be reached, or failed in itself: it stays, and the sync stops for now
        RETRY,
    }

    /**
     * What [code] means for a queued change. A proxy answering for a server it can't reach
     * (502-504, Cloudflare's 520-530), a timeout or "too many requests" is worth trying again;
     * any other error is the server's answer to this change, and trying again won't change it,
     * so it doesn't hold up the changes behind it.
     */
    fun answerFor(code: Int): Answer = when {
        code in 200..299 -> Answer.SENT
        code == 408 || code == 429 || code in 502..504 || code in 520..530 -> Answer.RETRY
        else -> Answer.REFUSED
    }

    /** A message's form of an amount: "2", "0.5". */
    fun amountText(amount: Double): String =
        if (amount % 1.0 == 0.0) amount.toLong().toString() else "%.2f".format(java.util.Locale.ROOT, amount).trimEnd('0').trimEnd('.')

    /** A JSON object of plain values, for [PendingChange.MealEdit.fields]. */
    fun fieldsOf(fields: Map<String, Any?>): JsonObject = JsonObject(
        fields.mapValues { (_, value) ->
            when (value) {
                null -> kotlinx.serialization.json.JsonNull
                is Number -> JsonPrimitive(value)
                is Boolean -> JsonPrimitive(value)
                else -> JsonPrimitive(value.toString())
            }
        },
    )
}

/**
 * The queued changes, kept on disk (not in the cache folder, which Android may clear) so they
 * survive Basil being closed or the phone restarting, beside what the server refused when
 * they were sent, for Basil to say. Nothing here throws: an unreadable file is an empty queue.
 */
class PendingChangeQueue(private val file: File?) {

    private val lock = Any()
    private var loaded: List<PendingChange>? = null
    private val _size = MutableStateFlow(0)

    /** How many changes are waiting, for the header. Known once the queue was first read. */
    val size: StateFlow<Int> = _size.asStateFlow()

    private val problemsFile: File? = file?.let { File(it.parentFile, "refused.json") }

    fun all(): List<PendingChange> = synchronized(lock) { load() }

    fun forServer(serverUrl: String): List<PendingChange> = all().filter { it.serverUrl == serverUrl }

    fun add(change: PendingChange) = update { OfflineChanges.enqueue(it, change) }

    fun nextTempId(): Int = synchronized(lock) { OfflineChanges.nextTempId(load()) }

    fun tickAdded(tempId: Int, done: Boolean) = update { OfflineChanges.tickAdded(it, tempId, done) }

    /** Takes [change] off the queue (sent, or refused); a change since made to it stays. */
    fun remove(change: PendingChange) = update { queue -> queue.filterNot { it == change } }

    /** Takes the change with [id] off, e.g. a scan undone before it was ever sent. True if it was there. */
    fun removeId(id: String): Boolean = synchronized(lock) {
        val current = load()
        val kept = current.filterNot { it.id == id }
        if (kept.size != current.size) save(kept)
        kept.size != current.size
    }

    /** Forgets every change for servers other than [serverUrl], e.g. after switching servers. */
    fun keepOnly(serverUrl: String) = update { queue -> queue.filter { it.serverUrl == serverUrl } }

    /** Notes that the server refused these, for Basil to say once it's in front. */
    fun noteRefused(messages: List<String>) = synchronized(lock) {
        if (messages.isEmpty()) return@synchronized
        val all = (readProblems() + messages).takeLast(MAX_PROBLEMS)
        writeFile(problemsFile, GrocyJson.encodeToString(all))
    }

    /** What the server refused since last asked, and forgets it. */
    fun takeRefused(): List<String> = synchronized(lock) {
        val problems = readProblems()
        if (problems.isNotEmpty()) problemsFile?.delete()
        problems
    }

    private fun readProblems(): List<String> = problemsFile?.takeIf { it.isFile }?.let { f ->
        runCatching { GrocyJson.decodeFromString<List<String>>(f.readText()) }.getOrNull()
    }.orEmpty()

    private fun update(change: (List<PendingChange>) -> List<PendingChange>) = synchronized(lock) {
        val current = load()
        val next = change(current)
        if (next != current) save(next)
    }

    private fun load(): List<PendingChange> {
        loaded?.let { return it }
        val read = file?.takeIf { it.isFile }?.let { f ->
            try {
                GrocyJson.decodeFromString<List<PendingChange>>(f.readText())
            } catch (e: Exception) {
                runCatching { Log.w(TAG, "Couldn't read queued changes: ${e.message}") }
                null
            }
        }.orEmpty()
        loaded = read
        _size.value = read.size
        return read
    }

    private fun save(queue: List<PendingChange>) {
        loaded = queue
        _size.value = queue.size
        writeFile(file, GrocyJson.encodeToString(queue))
    }

    private fun writeFile(target: File?, text: String) {
        target ?: return
        try {
            target.parentFile?.mkdirs()
            // Written beside it, then swapped in, so a half-written file is never read
            val temp = File(target.parentFile, "${target.name}.tmp")
            temp.writeText(text)
            if (!temp.renameTo(target)) {
                target.delete()
                temp.renameTo(target)
            }
        } catch (e: Exception) {
            runCatching { Log.w(TAG, "Couldn't save queued changes: ${e.message}") }
        }
    }

    private companion object {
        const val TAG = "PendingChangeQueue"
        const val MAX_PROBLEMS = 20
    }
}

/** A product as Basil last saved it, for a scan made offline: how many one scan counts for, and how many are in stock. */
data class OfflineProduct(
    val product: com.basil.grocyscanner.data.remote.GrocyProductDto,
    val barcodeAmount: Double,
    val stockAmount: Double,
)

/** The Scan screen's way to buy and use up while offline (the app's repository gives it). */
interface OfflineScans {
    suspend fun offlineProduct(barcode: String, gs1: Boolean = false): OfflineProduct?

    suspend fun queueScan(
        productId: Int,
        productName: String,
        amount: Double,
        consume: Boolean,
        open: Boolean = false,
        spoiled: Boolean = false,
        locationId: Int? = null,
        bestBeforeDate: String? = null,
    ): String

    suspend fun cancelQueuedChange(changeId: String): Boolean
}
