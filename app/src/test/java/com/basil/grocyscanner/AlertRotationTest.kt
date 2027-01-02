package com.basil.grocyscanner

import com.basil.grocyscanner.notifications.AlertRotation
import org.junit.Assert.assertEquals
import org.junit.Test

class AlertRotationTest {
    private val keys = listOf("a", "b", "c", "d", "e")

    @Test
    fun theFirstAlertLeadsWithTheMostUrgent() {
        val turn = AlertRotation.next(keys, emptySet(), slots = 3)
        assertEquals(listOf("a", "b", "c", "d", "e"), turn.order)
        assertEquals(setOf("a", "b", "c"), turn.shown)
    }

    @Test
    fun theNextAlertLeadsWithWhatHasNotHadATurn() {
        val turn = AlertRotation.next(keys, setOf("a", "b", "c"), slots = 3)
        assertEquals(listOf("d", "e", "a", "b", "c"), turn.order)
        // Round complete: "a" filled in, so it has had its turn in the new round
        assertEquals(setOf("a"), turn.shown)
    }

    @Test
    fun everyItemLeadsBeforeAnyLeadsTwice() {
        var shown = emptySet<String>()
        val leads = mutableListOf<String>()
        repeat(keys.size * 3) {
            val turn = AlertRotation.next(keys, shown, slots = 1)
            leads += turn.order.first()
            shown = turn.shown
        }
        assertEquals(keys + keys + keys, leads)
    }

    @Test
    fun noItemShowsAgainUntilEveryOtherHasShown() {
        var shown = emptySet<String>()
        val shownOrder = mutableListOf<String>()
        repeat(10) {
            val turn = AlertRotation.next(keys, shown, slots = 3)
            shownOrder += turn.order.take(3)
            shown = turn.shown
        }
        // Reading the shown items in order, each five in a row are all different
        shownOrder.windowed(keys.size).forEach { assertEquals(keys.toSet(), it.toSet()) }
    }

    @Test
    fun itemsThatNoLongerQualifyDropOut() {
        // "c" was used up; "f" is new
        val turn = AlertRotation.next(listOf("a", "b", "d", "f"), setOf("a", "c"), slots = 2)
        assertEquals(listOf("b", "d", "f", "a"), turn.order)
        assertEquals(setOf("a", "b", "d"), turn.shown)
    }

    @Test
    fun aNewItemKeepsItsPlaceByUrgency() {
        val turn = AlertRotation.next(listOf("new", "a", "b"), setOf("a"), slots = 1)
        assertEquals(listOf("new", "b", "a"), turn.order)
    }

    @Test
    fun aSingleItemAlwaysLeads() {
        val turn = AlertRotation.next(listOf("a"), setOf("a"), slots = 3)
        assertEquals(listOf("a"), turn.order)
        assertEquals(setOf("a"), turn.shown)
    }

    @Test
    fun nothingQualifyingForgetsTheRound() {
        val turn = AlertRotation.next(emptyList(), setOf("a", "b"), slots = 3)
        assertEquals(emptyList<String>(), turn.order)
        assertEquals(emptySet<String>(), turn.shown)
    }
}
