package com.basil.grocyscanner

import com.basil.grocyscanner.data.ConnectionState
import com.basil.grocyscanner.data.Connectivity
import com.basil.grocyscanner.data.remote.GrocyShoppingListItemDto
import com.basil.grocyscanner.data.remote.GrocyMealPlanEntryDto
import com.basil.grocyscanner.data.repository.MealPlanCacheBundle
import com.basil.grocyscanner.data.repository.PendingTick
import com.basil.grocyscanner.data.repository.mergeMealPlanWeeks
import org.junit.Assert.assertNull
import com.basil.grocyscanner.data.repository.ShoppingTickQueue
import com.basil.grocyscanner.data.repository.ShoppingTicks
import com.basil.grocyscanner.data.repository.TickDecision
import com.basil.grocyscanner.ui.components.isErrorMessage
import com.basil.grocyscanner.ui.components.isOfflineMessage
import com.basil.grocyscanner.ui.components.offlineMessage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class OfflineShoppingTest {

    private val server = "https://basil.example/"

    private fun tick(id: Int, done: Boolean, base: Boolean = !done, at: Long = 1L, url: String = server) =
        PendingTick(serverUrl = url, itemId = id, done = done, baseDone = base, at = at)

    private fun row(id: Int, done: Boolean) = GrocyShoppingListItemDto(id = id, done = if (done) 1 else 0, note = "item $id")

    // ------------------------------------------------------------------ queue rules

    @Test
    fun aTickIsQueued() {
        val queue = ShoppingTicks.enqueue(emptyList(), tick(1, done = true))
        assertEquals(listOf(tick(1, done = true)), queue)
    }

    @Test
    fun tickingAndUntickingOfflineCancelsOut() {
        val ticked = ShoppingTicks.enqueue(emptyList(), tick(1, done = true))
        // The screen now shows it ticked, so the untick's own base is "done"
        val unticked = ShoppingTicks.enqueue(ticked, tick(1, done = false, base = true, at = 2))
        assertTrue(unticked.isEmpty())
    }

    @Test
    fun aSecondTapKeepsTheServersOriginalValue() {
        // Unticked, ticked, unticked, ticked: one entry, still based on the server's "not done"
        var queue = emptyList<PendingTick>()
        queue = ShoppingTicks.enqueue(queue, tick(1, done = true, base = false, at = 1))
        queue = ShoppingTicks.enqueue(queue, tick(1, done = false, base = true, at = 2))
        queue = ShoppingTicks.enqueue(queue, tick(1, done = true, base = false, at = 3))
        assertEquals(listOf(tick(1, done = true, base = false, at = 3)), queue)
    }

    @Test
    fun ticksOnOtherItemsAndServersStayApart() {
        var queue = emptyList<PendingTick>()
        queue = ShoppingTicks.enqueue(queue, tick(1, done = true))
        queue = ShoppingTicks.enqueue(queue, tick(2, done = true))
        queue = ShoppingTicks.enqueue(queue, tick(1, done = true, url = "https://other.example/"))
        assertEquals(3, queue.size)
    }

    @Test
    fun queuedTicksAreLaidOverTheServersRows() {
        val rows = listOf(row(1, done = false), row(2, done = true), row(3, done = false))
        val queue = listOf(tick(1, done = true), tick(2, done = false), tick(3, done = true, url = "https://other.example/"))
        val shown = ShoppingTicks.overlay(rows, queue, server)
        assertEquals(listOf(1, 0, 0), shown.map { it.done })
        // Nothing else about the row changes
        assertEquals(rows.map { it.note }, shown.map { it.note })
    }

    @Test
    fun aRowWithNoQueuedTickIsLeftAlone() {
        val rows = listOf(row(1, done = true))
        assertEquals(rows, ShoppingTicks.overlay(rows, emptyList(), server))
    }

    // ------------------------------------------------------------------ merging with the server

    @Test
    fun anUnchangedRowGetsTheTick() {
        val decision = ShoppingTicks.decide(tick(1, done = true, base = false), mapOf(1 to row(1, done = false)))
        assertEquals(TickDecision.SEND, decision)
    }

    @Test
    fun aRowDeletedOnTheServerDropsTheTick() {
        assertEquals(TickDecision.GONE, ShoppingTicks.decide(tick(1, done = true), mapOf(2 to row(2, done = false))))
    }

    @Test
    fun aRowTheServerAlreadyChangedTheSameWayNeedsNothing() {
        // Ticked on another phone while this one was offline
        val decision = ShoppingTicks.decide(tick(1, done = true, base = false), mapOf(1 to row(1, done = true)))
        assertEquals(TickDecision.ALREADY_THERE, decision)
    }

    @Test
    fun anUntickIsSentWhenTheServerStillHasItTicked() {
        val decision = ShoppingTicks.decide(tick(1, done = false, base = true), mapOf(1 to row(1, done = true)))
        assertEquals(TickDecision.SEND, decision)
    }

    @Test
    fun aMissingDoneCountsAsNotDone() {
        val noDone = GrocyShoppingListItemDto(id = 1, done = null)
        assertEquals(TickDecision.SEND, ShoppingTicks.decide(tick(1, done = true, base = false), mapOf(1 to noDone)))
    }

    // ------------------------------------------------------------------ on disk

    private val dir: File = Files.createTempDirectory("basil-ticks").toFile()

    @After
    fun cleanUp() {
        dir.deleteRecursively()
        Connectivity.reset()
    }

    @Test
    fun queuedTicksSurviveARestart() {
        val file = File(dir, "offline/shopping_ticks.json")
        ShoppingTickQueue(file).apply {
            add(tick(1, done = true))
            add(tick(2, done = false))
        }
        val reopened = ShoppingTickQueue(file)
        assertEquals(listOf(tick(1, done = true), tick(2, done = false)), reopened.all())
        assertEquals(2, reopened.size.value)
    }

    @Test
    fun removingASentTickKeepsANewerTapOnTheSameItem() {
        val queue = ShoppingTickQueue(File(dir, "ticks.json"))
        val sent = tick(1, done = true, base = false, at = 1)
        queue.add(sent)
        // Tapped again while the first was on its way: unticked, then ticked
        queue.add(tick(1, done = false, base = true, at = 2))
        queue.add(tick(1, done = true, base = false, at = 3))
        queue.remove(sent)
        assertEquals(listOf(tick(1, done = true, base = false, at = 3)), queue.all())
    }

    @Test
    fun removingTakesTheTickOff() {
        val file = File(dir, "ticks.json")
        val queue = ShoppingTickQueue(file)
        queue.add(tick(1, done = true))
        queue.remove(tick(1, done = true))
        assertTrue(queue.all().isEmpty())
        assertTrue(ShoppingTickQueue(file).all().isEmpty())
        assertEquals(0, queue.size.value)
    }

    @Test
    fun ticksForAnotherServerAreForgotten() {
        val queue = ShoppingTickQueue(File(dir, "ticks.json"))
        queue.add(tick(1, done = true))
        queue.add(tick(2, done = true, url = "https://old.example/"))
        queue.keepOnly(server)
        assertEquals(listOf(1), queue.all().map { it.itemId })
        assertTrue(queue.hasPending(server))
        assertFalse(queue.hasPending("https://old.example/"))
    }

    @Test
    fun anUnreadableFileIsAnEmptyQueue() {
        val file = File(dir, "ticks.json").apply { writeText("{not json") }
        assertTrue(ShoppingTickQueue(file).all().isEmpty())
    }

    @Test
    fun withNoFileTheQueueStillWorksInMemory() {
        val queue = ShoppingTickQueue(null)
        queue.add(tick(1, done = true))
        assertEquals(1, queue.all().size)
    }

    // ------------------------------------------------------------------ connectivity

    @Test
    fun aFailedRequestToTheServerIsOffline() {
        Connectivity.reset()
        Connectivity.serverUrl = "https://basil.example"
        Connectivity.failed("https://basil.example/api/objects/shopping_list")
        assertEquals(ConnectionState.SERVER_UNREACHABLE, Connectivity.state.value)
        assertFalse(Connectivity.isOnline)

        val reconnects = Connectivity.reconnects.value
        Connectivity.answered("https://basil.example/api/system/info", 200)
        assertTrue(Connectivity.isOnline)
        assertEquals(reconnects + 1, Connectivity.reconnects.value)
    }

    @Test
    fun aProxyThatCantReachTheServerIsOffline() {
        Connectivity.reset()
        Connectivity.serverUrl = "https://basil.example"
        Connectivity.answered("https://basil.example/api/stock", 502)
        assertFalse(Connectivity.isOnline)
        // A refusal is still an answer
        Connectivity.answered("https://basil.example/api/stock", 403)
        assertTrue(Connectivity.isOnline)
        // A Cloudflare tunnel whose server is off
        Connectivity.answered("https://basil.example/api/stock", 530)
        assertFalse(Connectivity.isOnline)
    }

    @Test
    fun anotherServerDoesntCount() {
        Connectivity.reset()
        Connectivity.serverUrl = "https://basil.example"
        Connectivity.failed("https://elsewhere.example/api/system/info")
        assertTrue(Connectivity.isOnline)
    }

    @Test
    fun offlineMessagesHaveTheirOwnLook() {
        val message = offlineMessage("Changing stock")
        assertEquals("Offline · Changing stock needs a connection", message)
        assertTrue(isOfflineMessage(message))
        assertFalse(isErrorMessage(message))
        assertFalse(isOfflineMessage("Failed to sync"))
    }

    // ------------------------------------------------------------------ the plan offline

    private fun week(start: String, vararg days: Pair<Int, String>) = MealPlanCacheBundle(
        serverUrl = server, start = start,
        entries = days.map { (id, day) -> GrocyMealPlanEntryDto(id = id, day = day) },
        sections = emptyList(), recipes = emptyList(), fulfillment = emptyList(), products = emptyList(), units = emptyList(),
    )

    @Test
    fun nextSevenDaysIsPiecedTogetherFromSavedWeeks() {
        // Today is the 20th. Saved most recently: the week from the 14th (it covers the 13th to the
        // 20th); before that, the week from the 19th (the 18th to the 25th)
        val newest = week("2026-12-14", 3 to "2026-12-19", 4 to "2026-12-20")
        val older = week("2026-12-19", 1 to "2026-12-20", 2 to "2026-12-25")
        val merged = mergeMealPlanWeeks(listOf(newest, older), "2026-12-20")!!
        assertEquals("2026-12-20", merged.start)
        // The 19th and 20th come from the newest save alone, so a meal moved since isn't doubled
        assertEquals(listOf(3, 4, 2), merged.entries.map { it.id })
    }

    @Test
    fun noSavedWeekNearByIsNoPlan() {
        assertNull(mergeMealPlanWeeks(listOf(week("2026-11-01", 1 to "2026-11-02")), "2026-12-20"))
        assertNull(mergeMealPlanWeeks(emptyList(), "2026-12-20"))
    }
}
