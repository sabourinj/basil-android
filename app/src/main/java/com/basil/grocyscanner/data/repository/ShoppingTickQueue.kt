package com.basil.grocyscanner.data.repository

import android.util.Log
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocyShoppingListItemDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import java.io.File

/**
 * A shopping list item ticked ([done]) or unticked while the server couldn't be told.
 * [baseDone] is what the server had when it was tapped, so a later sync can tell
 * whether the server's copy changed in the meantime.
 */
@Serializable
data class PendingTick(
    val serverUrl: String,
    val itemId: Int,
    val done: Boolean,
    val baseDone: Boolean,
    // When it was tapped, in epoch millis
    val at: Long,
)

/** What a sync does with one [PendingTick], given the server's copy of its item. */
enum class TickDecision {
    // The server still has what it had when the item was tapped: send the tap
    SEND,
    // The server already shows the same tick (ticked on another phone too): nothing to send
    ALREADY_THERE,
    // The item is gone from the list on the server: the tap has nothing to land on
    GONE,
}

/** The rules for queued ticks, kept apart from the disk and the network so they can be tested. */
object ShoppingTicks {

    fun isDone(row: GrocyShoppingListItemDto): Boolean = (row.done ?: 0) != 0

    /**
     * [queue] with [tick] added. One entry per item: a second tap on the same item replaces
     * the first but keeps its [PendingTick.baseDone]; a tap that puts the item back as the
     * server has it cancels the entry altogether.
     */
    fun enqueue(queue: List<PendingTick>, tick: PendingTick): List<PendingTick> {
        val existing = queue.firstOrNull { it.serverUrl == tick.serverUrl && it.itemId == tick.itemId }
        val others = queue.filterNot { it === existing }
        val base = existing?.baseDone ?: tick.baseDone
        return if (tick.done == base) others else others + tick.copy(baseDone = base)
    }

    /** [entries] as the user last saw them: each queued tick laid over the server's row. */
    fun overlay(entries: List<GrocyShoppingListItemDto>, queue: List<PendingTick>, serverUrl: String): List<GrocyShoppingListItemDto> {
        val pending = queue.filter { it.serverUrl == serverUrl }.associateBy { it.itemId }
        if (pending.isEmpty()) return entries
        return entries.map { row ->
            val tick = pending[row.id] ?: return@map row
            row.copy(done = if (tick.done) 1 else 0)
        }
    }

    /**
     * What to do with [tick], given the server's rows now. Grocy keeps no time an item was
     * last changed, so the server's row is compared with [PendingTick.baseDone]: if it no
     * longer matches, someone changed it there after Basil last looked, and as a tick is
     * only on or off, that change already says what this tap would ([TickDecision.ALREADY_THERE]).
     * Only a row still as it was gets the tap sent. A row gone from the list drops the tap.
     */
    fun decide(tick: PendingTick, serverRows: Map<Int, GrocyShoppingListItemDto>): TickDecision {
        val row = serverRows[tick.itemId] ?: return TickDecision.GONE
        return if (isDone(row) == tick.done) TickDecision.ALREADY_THERE else TickDecision.SEND
    }
}

/**
 * The queued ticks, kept on disk (not in the cache folder, which Android may clear) so
 * they survive Basil being closed or the phone restarting. Nothing here throws: an
 * unreadable file is an empty queue.
 */
class ShoppingTickQueue(private val file: File?) {

    private val lock = Any()
    private var loaded: List<PendingTick>? = null
    private val _size = MutableStateFlow(0)

    /** How many ticks are waiting, for an indicator. Known once the queue was first read. */
    val size: StateFlow<Int> = _size.asStateFlow()

    fun all(): List<PendingTick> = synchronized(lock) { load() }

    fun forServer(serverUrl: String): List<PendingTick> = all().filter { it.serverUrl == serverUrl }

    fun hasPending(serverUrl: String): Boolean = forServer(serverUrl).isNotEmpty()

    fun add(tick: PendingTick) = synchronized(lock) { save(ShoppingTicks.enqueue(load(), tick)) }

    /** Takes [tick] off the queue, unless the item was tapped again since (a newer entry stays). */
    fun remove(tick: PendingTick) = synchronized(lock) {
        val current = load()
        val kept = current.filterNot { it == tick }
        if (kept.size != current.size) save(kept)
    }

    /** Forgets every tick for servers other than [serverUrl], e.g. after switching servers. */
    fun keepOnly(serverUrl: String) = synchronized(lock) {
        val current = load()
        val kept = current.filter { it.serverUrl == serverUrl }
        if (kept.size != current.size) save(kept)
    }

    private fun load(): List<PendingTick> {
        loaded?.let { return it }
        val read = file?.takeIf { it.isFile }?.let { f ->
            try {
                GrocyJson.decodeFromString<List<PendingTick>>(f.readText())
            } catch (e: Exception) {
                runCatching { Log.w(TAG, "Couldn't read queued ticks: ${e.message}") }
                null
            }
        }.orEmpty()
        loaded = read
        _size.value = read.size
        return read
    }

    private fun save(queue: List<PendingTick>) {
        loaded = queue
        _size.value = queue.size
        val target = file ?: return
        try {
            target.parentFile?.mkdirs()
            // Written beside it, then swapped in, so a half-written file is never read
            val temp = File(target.parentFile, "${target.name}.tmp")
            temp.writeText(GrocyJson.encodeToString(queue))
            if (!temp.renameTo(target)) {
                target.delete()
                temp.renameTo(target)
            }
        } catch (e: Exception) {
            runCatching { Log.w(TAG, "Couldn't save queued ticks: ${e.message}") }
        }
    }

    private companion object {
        const val TAG = "ShoppingTickQueue"
    }
}
