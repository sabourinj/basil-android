package com.basil.grocyscanner

import com.basil.grocyscanner.notifications.ExpiringAlertMemory
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpiringAlertMemoryTest {
    private fun key(days: Int, id: String = "1") = ExpiringAlertMemory.key(id, "2026-12-22", days)

    @Test
    fun sameItemsAtTheSameStageStayQuiet() {
        // Due in 3 days yesterday, 2 days today: still "soon"
        assertFalse(ExpiringAlertMemory.shouldAlert(setOf(key(3)), setOf(key(2))))
    }

    @Test
    fun aNewItemOrANewStageAlerts() {
        assertTrue(ExpiringAlertMemory.shouldAlert(setOf(key(2)), setOf(key(2), key(4, id = "2"))))
        assertTrue(ExpiringAlertMemory.shouldAlert(setOf(key(1)), setOf(key(0))))
        assertTrue(ExpiringAlertMemory.shouldAlert(setOf(key(0)), setOf(key(-1))))
    }

    @Test
    fun anItemUsedUpDoesNotAlert() {
        assertFalse(ExpiringAlertMemory.shouldAlert(setOf(key(2), key(-3, id = "2")), setOf(key(2))))
    }

    @Test
    fun lowStockAlertsOnlyWhenSomethingRunsLowOrOut() {
        val low = ExpiringAlertMemory.lowStockKey("7", outOfStock = false)
        val out = ExpiringAlertMemory.lowStockKey("7", outOfStock = true)
        assertFalse(ExpiringAlertMemory.shouldAlert(setOf(low), setOf(low)))
        assertTrue(ExpiringAlertMemory.shouldAlert(setOf(low), setOf(out)))
        assertTrue(ExpiringAlertMemory.shouldAlert(setOf(low), setOf(low, ExpiringAlertMemory.lowStockKey("8", false))))
        assertFalse(ExpiringAlertMemory.shouldAlert(setOf(low, out), setOf(low)))
    }

    @Test
    fun expiredStaysQuietOnceSent() {
        assertFalse(ExpiringAlertMemory.shouldAlert(setOf(key(-1)), setOf(key(-5))))
    }
}
