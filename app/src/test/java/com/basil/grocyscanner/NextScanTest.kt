package com.basil.grocyscanner

import com.basil.grocyscanner.viewmodel.NextScan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Scan's "Next scan only:" chips: one at a time, and a second tap turns it off. */
class NextScanTest {
    @Test fun tappingOneTurnsItOn() {
        assertEquals(NextScan.OPEN, NextScan.toggle(null, NextScan.OPEN))
        assertEquals(NextScan.DISCARD, NextScan.toggle(null, NextScan.DISCARD))
    }

    @Test fun tappingTheOtherSwitchesToIt() {
        assertEquals(NextScan.DISCARD, NextScan.toggle(NextScan.OPEN, NextScan.DISCARD))
    }

    @Test fun tappingTheChosenOneTurnsItOff() {
        assertNull(NextScan.toggle(NextScan.DISCARD, NextScan.DISCARD))
    }
}
