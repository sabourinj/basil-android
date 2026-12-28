package com.basil.grocyscanner

import com.basil.grocyscanner.ui.inventory.pendingStepsText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PendingStepsTest {
    @Test
    fun `taps on their way read as web and iOS do`() {
        assertEquals("+2 pending", pendingStepsText(2))
        assertEquals("\u22121 pending", pendingStepsText(-1))
    }

    @Test
    fun `nothing pending shows no chip`() {
        assertNull(pendingStepsText(0))
    }
}
