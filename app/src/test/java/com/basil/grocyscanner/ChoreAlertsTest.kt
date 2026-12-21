package com.basil.grocyscanner

import com.basil.grocyscanner.data.local.ChoreAlerts
import com.basil.grocyscanner.domain.model.Chore
import com.basil.grocyscanner.notifications.ChoreCheckWorker
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class ChoreAlertsTest {
    private val now = LocalDateTime.of(2026, 12, 20, 18, 0)

    private fun chore(id: Int, name: String, due: LocalDateTime?, who: Int? = null, whoName: String? = null) = Chore(
        id = id, name = name, description = "", schedule = "", lastTracked = null, nextDue = due,
        dateOnly = false, assigneeId = who, assigneeName = whoName, listed = null,
    )

    private val chores = listOf(
        chore(1, "Pack snacks", now.minusHours(3), who = 7, whoName = "Cooper"),
        chore(2, "Pack snacks", now.minusDays(1), who = 8, whoName = "Connor"),
        chore(3, "Trash", now.plusHours(2), who = 7, whoName = "Cooper"),
        chore(4, "Water plants", now.minusDays(2)),
        chore(5, "Whenever", null),
    )

    @Test
    fun onlyMineIsTheChoresWhoseTurnIsMine() {
        assertEquals(listOf(1), ChoreCheckWorker.overdue(chores, ChoreAlerts.MINE, me = 7, now = now).map { it.id })
        // Without knowing who you are, none are yours
        assertEquals(emptyList<Int>(), ChoreCheckWorker.overdue(chores, ChoreAlerts.MINE, me = null, now = now).map { it.id })
    }

    @Test
    fun everyonesIsEveryOverdueChoreOldestFirst() {
        assertEquals(listOf(4, 2, 1), ChoreCheckWorker.overdue(chores, ChoreAlerts.EVERYONE, me = 7, now = now).map { it.id })
        assertEquals(emptyList<Int>(), ChoreCheckWorker.overdue(chores, ChoreAlerts.OFF, me = 7, now = now))
    }

    @Test
    fun theMessageNamesTheChoresAndWhoseTurnForEveryone() {
        val late = ChoreCheckWorker.overdue(chores, ChoreAlerts.EVERYONE, me = 7, now = now)
        assertEquals(
            "3 chores are overdue" to "Water plants, Pack snacks (Connor), Pack snacks (Cooper)",
            ChoreCheckWorker.message(late, ChoreAlerts.EVERYONE),
        )
        assertEquals("Pack snacks is overdue" to "Tap to open Chores", ChoreCheckWorker.message(late.takeLast(1), ChoreAlerts.MINE))
        assertEquals("Pack snacks is overdue" to "Cooper's turn", ChoreCheckWorker.message(late.takeLast(1), ChoreAlerts.EVERYONE))
    }

    @Test
    fun theSameChoreLateAgainIsANewAlert() {
        val a = chore(1, "Pack snacks", now.minusHours(3))
        val b = a.copy(nextDue = now.plusDays(1).minusHours(3))
        assert(ChoreCheckWorker.key(a) != ChoreCheckWorker.key(b))
    }
}
