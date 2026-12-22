package com.basil.grocyscanner.domain.model

enum class ItemCategory(
    val displayName: String,
    val defaultUnit: String,
    val defaultLowThreshold: Int,
) {
    PANTRY("Pantry & Dry Goods", "item", 2),
    DAIRY_EGGS("Dairy & Eggs", "item", 1),
    PRODUCE("Fresh Produce", "item", 2),
    BEVERAGES("Beverages", "bottle", 2),
    SNACKS("Snacks & Bars", "pack", 2),
    FROZEN("Frozen", "box", 1),
    CONDIMENTS("Condiments & Spices", "jar", 1),
    OTHER_GROCERY("Other Groceries", "item", 2),
}

enum class ScanMode(val label: String) {
    ADD("Purchase (+1)"),
    REMOVE("Consume (-1)"),
}

const val UNGROUPED_CATEGORY_ID = "__ungrouped__"

/**
 * Stock's group for leftovers. Being a leftover wins over any product group (leftovers are
 * usually ungrouped), and the group comes first since leftovers need eating soon.
 */
const val LEFTOVERS_CATEGORY_ID = "__leftovers__"
const val LEFTOVERS_LABEL = "Leftovers"

/** Shown where an item or event has no Grocy location attached. */
const val NO_LOCATION_LABEL = "No location"

data class InventoryCategoryOption(
    val id: String,
    val name: String,
    val itemCount: Int = 0,
    val lowCount: Int = 0,
    /** A product group's due date rule when scanned in (ai_estimate, user_entry, not_required); null when unset. */
    val expirationStrategy: String? = null,
)

data class InventoryLocationOption(
    val id: String,
    val name: String,
    val description: String = "",
    val itemCount: Int = 0,
    val lowCount: Int = 0,
    // Grocy's "is a freezer" on the location: shown with a snowflake, as in Settings
    val isFreezer: Boolean = false,
)

/** A Grocy shopping list's Notes, as Grocy keeps them: a bit of HTML (empty when none). */
data class ShoppingListNote(
    val listId: Int,
    val listName: String,
    val html: String,
) {
    /** The notes as plain text, for editing: paragraphs and line breaks become new lines. */
    val plainText: String get() = htmlToPlainText(html)

    val isEmpty: Boolean get() = plainText.isBlank()

    companion object {
        fun htmlToPlainText(html: String): String = html
            // A <br> closing a paragraph (Grocy's blank line is <p><br></p>) is that paragraph's end
            .replace(Regex("(?i)<br\\s*/?>\\s*</p>"), "</p>")
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(p|div|li|h[1-6])>"), "\n")
            .replace(Regex("(?i)<li[^>]*>"), "• ")
            .replace(Regex("<[^>]*>"), "")
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&amp;", "&")
            .lines()
            .joinToString("\n") { it.trimEnd() }
            .trim()

        /** Plain text back to the paragraphs Grocy's own editor writes, one per line. */
        fun plainTextToHtml(text: String): String = text.trim()
            .takeIf { it.isNotEmpty() }
            ?.lines()
            ?.joinToString("") { line ->
                if (line.isBlank()) {
                    "<p><br></p>"
                } else {
                    val escaped = line.trimEnd()
                        .replace("&", "&amp;")
                        .replace("<", "&lt;")
                        .replace(">", "&gt;")
                    "<p>$escaped</p>"
                }
            }
            .orEmpty()
    }
}

data class ShoppingListItem(
    val id: Int,
    val productId: Int? = null,
    val productName: String? = null,
    val note: String = "",
    val amount: Double = 1.0,
    val unit: String = "",
    val shoppingListId: Int = 1,
    val shoppingListName: String? = null,
    val isDone: Boolean = false,
    val imageUrl: String? = null,
    val currentStock: Int? = null,
    val locationName: String? = null,
    val doNotBuy: Boolean = false,
    // The product's group in Grocy; null for notes and ungrouped products
    val productGroupName: String? = null,
    /** A leftover (the product's `leftover` flag): listed under Leftovers whatever its group. */
    val leftover: Boolean = false,
    /** The product's default store, when it has one that exists; null for notes. */
    val storeId: Int? = null,
) {
    /** The heading the shopping list puts this under: Leftovers, its product group, or null for Other. */
    val shopGroupName: String?
        get() = if (leftover) LEFTOVERS_LABEL else productGroupName

    val displayTitle: String
        get() = productName?.takeIf { it.isNotBlank() }
            ?: note.takeIf { it.isNotBlank() }
            ?: "Shopping Item #$id"

    val formattedAmount: String
        get() {
            val rounded = kotlin.math.round(amount)
            val numberText = if (kotlin.math.abs(amount - rounded) < 0.001) {
                rounded.toInt().toString()
            } else {
                String.format(java.util.Locale.US, "%.1f", amount)
            }
            return if (unit.isNotBlank()) "$numberText $unit" else numberText
        }
}

data class InventoryItem(
    val id: String = "",
    val barcode: String? = null,
    val name: String,
    val category: ItemCategory,
    val quantity: Int,
    val unit: String,
    val lowStockThreshold: Int,
    val locationId: String? = null,
    val locationName: String? = null,
    val productGroupId: String? = null,
    val productGroupName: String? = null,
    val imageUrl: String? = null,
    val notes: String = "",
    val autoCategorizedReason: String = "",
    val doNotBuy: Boolean = false,
    /** A cooked leftover Basil put in Grocy (the product's `leftover` flag). */
    val leftover: Boolean = false,
    /** The product's brand; Basil Server only (grocy has none). */
    val brand: String? = null,
    val bestBeforeDate: String? = null,
    /** Purchase date of the stock entry that [bestBeforeDate] came from, when Grocy reports it. */
    val purchasedDate: String? = null,
    /** How much of [quantity] Grocy has marked opened. */
    val openedQuantity: Int = 0,
    /** The product's stock across every location; -1 when only this row is known. */
    val productQuantity: Int = -1,
    /** The stock unit's own names, for showing a total that isn't this row's [quantity]. */
    val unitSingular: String = "",
    val unitPlural: String = "",
    val lastScannedAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val effectiveLocationName: String
        get() = locationName?.takeIf { it.isNotBlank() } ?: NO_LOCATION_LABEL

    val effectiveCategoryName: String
        get() = if (leftover) LEFTOVERS_LABEL else productGroupName?.takeIf { it.isNotBlank() } ?: category.displayName

    /**
     * Where Stock groups this product on a Grocy-style server: [LEFTOVERS_CATEGORY_ID] for a
     * leftover whatever its product group says, else its product group, else [UNGROUPED_CATEGORY_ID].
     */
    val stockGroupId: String
        get() = if (leftover) LEFTOVERS_CATEGORY_ID else productGroupId ?: UNGROUPED_CATEGORY_ID

    val hasDefinedMinimum: Boolean
        get() = lowStockThreshold > 0

    val isOutOfStock: Boolean
        get() = quantity <= 0

    /** Grocy's min stock is for the product, so a product split across locations is judged on its total. */
    val isLowStock: Boolean
        get() = lowStockThreshold > 0 && (if (productQuantity >= 0) productQuantity else quantity) <= lowStockThreshold

    /**
     * How many to buy to get back above the minimum, judged like [isLowStock] on the
     * product's total. At least one, since stock at the minimum already counts as low.
     */
    val restockAmount: Int
        get() = (lowStockThreshold - (if (productQuantity >= 0) productQuantity else quantity)).coerceAtLeast(1)

    /** Grocy's product id: rows for other locations carry it before an "@". */
    val productKey: String
        get() = id.substringBefore('@')

    fun unitFor(amount: Int): String = when {
        amount == 1 && unitSingular.isNotBlank() -> unitSingular
        amount != 1 && unitPlural.isNotBlank() -> unitPlural
        unitSingular.isNotBlank() -> unitSingular
        else -> unit
    }
}

object ExpirationHelper {
    private val ISO_DATE_REGEX = Regex("^(\\d{4})-(\\d{2})-(\\d{2}).*")
    private const val MILLIS_PER_DAY = 86_400_000L

    fun normalizeIsoDate(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val match = ISO_DATE_REGEX.matchEntire(trimmed) ?: return null
        val year = match.groupValues[1].toIntOrNull() ?: return null
        val month = match.groupValues[2].toIntOrNull() ?: return null
        val day = match.groupValues[3].toIntOrNull() ?: return null
        // Grocy uses 2999-12-31 as a "never expires" sentinel.
        if (year < 1970 || year >= 2900 || month !in 1..12 || day !in 1..31) return null
        return "%04d-%02d-%02d".format(java.util.Locale.US, year, month, day)
    }

    fun isValidExpirationDate(isoDate: String?): Boolean = normalizeIsoDate(isoDate) != null

    fun earliestValidDate(dates: Iterable<String?>): String? {
        return dates
            .mapNotNull { normalizeIsoDate(it) }
            .minOrNull()
    }

    fun daysUntilExpiration(
        isoDate: String?,
        todayMillis: Long = System.currentTimeMillis(),
    ): Int? {
        val clean = normalizeIsoDate(isoDate) ?: return null
        val parts = clean.split('-')
        val year = parts[0].toInt()
        val month = parts[1].toInt()
        val day = parts[2].toInt()

        val targetCal = java.util.Calendar.getInstance().apply {
            clear()
            set(year, month - 1, day, 12, 0, 0)
        }
        val todayCal = java.util.Calendar.getInstance().apply {
            timeInMillis = todayMillis
            val y = get(java.util.Calendar.YEAR)
            val m = get(java.util.Calendar.MONTH)
            val d = get(java.util.Calendar.DAY_OF_MONTH)
            clear()
            set(y, m, d, 12, 0, 0)
        }

        val diffMillis = targetCal.timeInMillis - todayCal.timeInMillis
        return kotlin.math.round(diffMillis.toDouble() / MILLIS_PER_DAY).toInt()
    }

    fun isExpiringSoon(
        item: InventoryItem,
        windowDays: Int,
        todayMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        if (item.quantity <= 0) return false
        val days = daysUntilExpiration(item.bestBeforeDate, todayMillis) ?: return false
        return days <= windowDays.coerceIn(0, 365)
    }

    fun isExpired(
        item: InventoryItem,
        todayMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        if (item.quantity <= 0) return false
        val days = daysUntilExpiration(item.bestBeforeDate, todayMillis) ?: return false
        return days < 0
    }

    fun formatExpirationLabel(daysUntil: Int): String = when {
        daysUntil < -1 -> "Expired ${-daysUntil}d ago"
        daysUntil == -1 -> "Expired yesterday"
        daysUntil == 0 -> "Expires today"
        daysUntil == 1 -> "Expires tomorrow"
        else -> "Expires in ${daysUntil}d"
    }

    fun formatCompactBadge(daysUntil: Int): String = when {
        daysUntil < 0 -> "EXPIRED"
        daysUntil == 0 -> "TODAY"
        daysUntil == 1 -> "1D LEFT"
        else -> "${daysUntil}D LEFT"
    }
}

data class ScanEvent(
    val id: String = "",
    val itemId: String,
    val itemName: String,
    val barcode: String?,
    val delta: Int,
    val resultingQuantity: Int,
    val timestamp: Long,
    val locationName: String? = null,
) {
    val effectiveLocationName: String
        get() = locationName?.takeIf { it.isNotBlank() } ?: NO_LOCATION_LABEL
}

data class CategorizationResult(
    val category: ItemCategory,
    val suggestedUnit: String,
    val suggestedThreshold: Int,
    val reason: String,
)

sealed interface LookupSource {
    data object LocalDatabase : LookupSource
    data object Grocy : LookupSource
    data object OpenFoodFacts : LookupSource
    data object OpenProductsFacts : LookupSource
    data object UpcItemDb : LookupSource
    data object ManualEntry : LookupSource
}

data class NewItemDraft(
    val barcode: String?,
    val name: String,
    val category: ItemCategory,
    val quantity: Int,
    val unit: String,
    val lowStockThreshold: Int,
    val imageUrl: String?,
    val notes: String,
    val categorizationReason: String,
    val source: LookupSource,
    val lookupWarning: String? = null,
    val locationId: String? = null,
    val locationName: String? = null,
    val productGroupId: String? = null,
    val productGroupName: String? = null,
    /** From the barcode catalogs, or typed in; saved on Basil Server only (grocy has no brand). */
    val brand: String = "",
)

sealed interface ScanOutcome {
    data class Incremented(val item: InventoryItem) : ScanOutcome
    data class Decremented(val item: InventoryItem, val triggeredLowStock: Boolean) : ScanOutcome
    data class DoNotBuyWarning(val item: InventoryItem) : ScanOutcome
    data class UnknownForRemove(val barcode: String) : ScanOutcome
    data class NewItemDraftReady(val draft: NewItemDraft) : ScanOutcome
}

/**
 * The shopping list's headings in order, each with its items: Leftovers first, then the product
 * groups A to Z, then notes and ungrouped products under Other (a null name).
 */
fun shoppingGroups(items: List<ShoppingListItem>): List<Pair<String?, List<ShoppingListItem>>> =
    items.groupBy { it.shopGroupName }
        .entries
        .sortedWith(compareBy({ it.key != LEFTOVERS_LABEL }, { it.key == null }, { it.key?.lowercase() }))
        .map { it.key to it.value }
