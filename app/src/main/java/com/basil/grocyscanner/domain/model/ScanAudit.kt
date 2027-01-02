package com.basil.grocyscanner.domain.model

/**
 * The scan audit, the swipe audit's sibling: the rows of stock to find are listed, and each
 * barcode scanned ticks one off. A scan that matches nothing on the list is kept aside, to be
 * bought in on the spot. At the end, what was never found is reviewed like the swipe audit's
 * gone pile: nothing reaches Grocy until then, and only what's left ticked is removed.
 *
 * A row is one product at one location, as on the Stock screen, so one scan finds one row
 * whatever its quantity. A product stocked in two places needs two scans.
 *
 * @property expected every row to find, in the order listed
 * @property found the ids of the rows found so far, in the order found
 * @property unexpected scans that matched nothing left on the list, latest first
 * @property excluded rows never found, then unticked in the review
 * @property last what the latest scan (or tick by hand) did, for the screen's feedback
 */
data class ScanAudit(
    val expected: List<InventoryItem>,
    val found: List<String> = emptyList(),
    val unexpected: List<UnexpectedScan> = emptyList(),
    val excluded: Set<String> = emptySet(),
    val reviewing: Boolean = false,
    val last: ScanAuditResult? = null,
    // Counts every scan, so the same answer twice still sounds twice
    val scans: Int = 0,
) {
    /** The rows still to find, in list order. */
    val remaining: List<InventoryItem>
        get() = found.toSet().let { done -> expected.filter { it.id !in done } }

    val foundItems: List<InventoryItem>
        get() = found.mapNotNull { id -> expected.firstOrNull { it.id == id } }

    val foundCount: Int get() = found.size
    val isComplete: Boolean get() = expected.isNotEmpty() && remaining.isEmpty()

    /** What the review will remove: every row not found, minus anything unticked. */
    val toRemove: List<InventoryItem>
        get() = remaining.filter { it.id !in excluded }

    /**
     * A scanned [barcode]. [productKey] is Grocy's product id for it (from every barcode the
     * product has, not just the first), null when Basil doesn't know the code; [productName]
     * names it in the feedback. It finds the first row of that product still on the list.
     */
    fun scan(barcode: String, productKey: String?, productName: String? = null): ScanAudit {
        val code = barcode.trim()
        if (code.isEmpty()) return this
        return scanned(code, productKey, productName).copy(scans = scans + 1)
    }

    private fun scanned(code: String, productKey: String?, productName: String?): ScanAudit {
        // Without a product for it, a row showing exactly this barcode still counts
        val key = productKey ?: expected.firstOrNull { it.barcode?.trim() == code }?.productKey
        val match = key?.let { k -> remaining.firstOrNull { it.productKey == k } }
        if (match != null) {
            val left = remaining.count { it.productKey == key } - 1
            return copy(found = found + match.id, last = ScanAuditResult.Found(match, left))
        }
        val already = key?.let { k -> foundItems.lastOrNull { it.productKey == k } }
        if (already != null) return copy(last = ScanAuditResult.AlreadyFound(already))
        // Not on the list: kept once per code, counting repeats
        val before = unexpected.firstOrNull { it.barcode == code }
        val scan = before?.copy(count = before.count + 1)
            ?: UnexpectedScan(barcode = code, productKey = key, name = productName ?: expected.firstOrNull { it.productKey == key }?.name)
        return copy(
            unexpected = listOf(scan) + unexpected.filter { it.barcode != code },
            last = ScanAuditResult.Unexpected(scan),
        )
    }

    /** Ticks a row off by hand: a leftover or anything else without a barcode. */
    fun markFound(itemId: String): ScanAudit {
        val item = expected.firstOrNull { it.id == itemId } ?: return this
        if (itemId in found) return this
        return copy(found = found + itemId, excluded = excluded - itemId, last = ScanAuditResult.Found(item, -1))
    }

    /** Puts a found row back on the list. */
    fun unfind(itemId: String): ScanAudit {
        if (itemId !in found) return this
        val lastCleared = (last as? ScanAuditResult.Found)?.item?.id == itemId
        return copy(found = found - itemId, last = if (lastCleared) null else last)
    }

    /** An unexpected scan was sent to be bought in. */
    fun markAdded(barcode: String): ScanAudit = copy(
        unexpected = unexpected.map { if (it.barcode == barcode) it.copy(added = true) else it },
        last = (last as? ScanAuditResult.Unexpected)
            ?.takeIf { it.scan.barcode == barcode }
            ?.let { ScanAuditResult.Unexpected(it.scan.copy(added = true)) }
            ?: last,
    )

    fun toggleExcluded(itemId: String): ScanAudit =
        copy(excluded = if (itemId in excluded) excluded - itemId else excluded + itemId)

    /** Ticks every row not found, or unticks them all when they're all ticked. */
    fun toggleAllExcluded(): ScanAudit {
        val ids = remaining.map { it.id }.toSet()
        return copy(excluded = if (ids.none { it in excluded }) excluded + ids else excluded - ids)
    }

    companion object {
        /**
         * What to find: every row of [items] still in stock, once each, by location and then
         * name, the order one walks the shelves in. [items] is what the Stock screen shows, so
         * the audit covers exactly that.
         */
        fun listFrom(items: List<InventoryItem>): List<InventoryItem> =
            items.filter { it.quantity > 0 }
                .distinctBy { it.id }
                .sortedWith(compareBy({ it.effectiveLocationName.lowercase() }, { it.name.lowercase() }))
    }
}

/** A scan that matched nothing left on the list. [productKey] is null for a code Basil doesn't know. */
data class UnexpectedScan(
    val barcode: String,
    val productKey: String?,
    val name: String?,
    val count: Int = 1,
    val added: Boolean = false,
) {
    val label: String get() = name ?: barcode
}

/** What one scan did. */
sealed interface ScanAuditResult {
    /** [item] was ticked off; [left] more rows of the product are still on the list (-1: ticked by hand). */
    data class Found(val item: InventoryItem, val left: Int) : ScanAuditResult

    /** Every row of the product was already found. */
    data class AlreadyFound(val item: InventoryItem) : ScanAuditResult

    data class Unexpected(val scan: UnexpectedScan) : ScanAuditResult
}
