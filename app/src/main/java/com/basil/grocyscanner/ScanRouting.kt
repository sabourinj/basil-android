package com.basil.grocyscanner

import com.basil.grocyscanner.ui.BasilTab

/** Where a scan goes: the hardware scanner's broadcast, a keyboard-style scanner, or the camera. */
enum class ScanRoute {
    /** First run, before Basil is connected: the Grocy sheet (a scanned QR code fills it). */
    GROCY_SETUP,
    /** The setup extras sheet, or the Gemini sheet over the app: a scanned key fills it. */
    EXTRAS_SHEET,
    /** Stock's search: the product is looked up. */
    STOCK_SEARCH,
    /** A custom entity's screen: its search finds the items that have the code. */
    LIST_SEARCH,
    /** Scan only's Stock mode: the product's stock sheet. */
    STOCK_SHEET,
    /** Mid-audit: dropped, so a stray scan can't jump away and buy or consume. */
    IGNORE,
    /** The scan audit: ticks the product off its list. */
    AUDIT_SCAN,
    /** Over to Scan, which acts on it in its current mode (Purchase, Consume...). */
    SCAN,
}

/**
 * Decides where each scan goes, from what's on screen. Plain Kotlin, so it can be unit tested;
 * [MainActivity] acts on the answer.
 */
object ScanRouting {

    /**
     * @param screen MainActivity's screen: "welcome", "extras" or "scanner" (the app itself).
     * @param tab the open tab.
     * @param listShown a custom entity's screen is showing (More › Books).
     * @param scanOnlyStock Scan only, in its Stock mode.
     */
    fun route(
        screen: String,
        tab: BasilTab,
        geminiSheetOpen: Boolean = false,
        listShown: Boolean = false,
        scanOnlyStock: Boolean = false,
    ): ScanRoute = when (screen) {
        "welcome" -> ScanRoute.GROCY_SETUP
        "extras" -> ScanRoute.EXTRAS_SHEET
        else -> when {
            geminiSheetOpen -> ScanRoute.EXTRAS_SHEET
            tab == BasilTab.INVENTORY -> ScanRoute.STOCK_SEARCH
            tab == BasilTab.AUDIT -> ScanRoute.IGNORE
            tab == BasilTab.SCAN_AUDIT -> ScanRoute.AUDIT_SCAN
            // A list's screen searches it: a book scanned there must never be bought as groceries
            tab == BasilTab.MORE && listShown -> ScanRoute.LIST_SEARCH
            scanOnlyStock -> ScanRoute.STOCK_SHEET
            else -> ScanRoute.SCAN
        }
    }
}
