package com.basil.grocyscanner.domain.model

/** What a code scanned on a custom entity's screen finds in its items. */
sealed interface EntityScanOutcome {
    /** One item has it: it opens. */
    data class Open(val item: EntityItem) : EntityScanOutcome
    /** Several do: the list shows them. */
    data class Several(val items: List<EntityItem>) : EntityScanOutcome
    /** None does: the screen says so and offers to add one with it. */
    data object None : EntityScanOutcome
}

/**
 * A code scanned on a custom entity's screen (Books, say) looks its items up, as a scan on Stock
 * looks a product up: by the item's label code (Basil Server's item_labels) and by the values of
 * its fields with Scan a barcode on. Plain Kotlin, read from the items already loaded, so it works
 * offline too.
 */
object EntityScan {

    /** The fields a barcode is scanned into, in the entity's order. */
    fun scannableFields(entity: UserEntity): List<UserField> =
        entity.fields.filter { it.scanBarcode && FieldLookup.holdsCode(it.type) }

    /** Whether [item] has [code]: as its label code or in a scannable field, case and spaces aside. */
    fun isMatch(entity: UserEntity, item: EntityItem, code: String): Boolean {
        val c = code.trim()
        if (c.isEmpty()) return false
        if (item.code?.trim()?.equals(c, ignoreCase = true) == true) return true
        return scannableFields(entity).any { sameCode(it, item.values[it.name].orEmpty(), c) }
    }

    /**
     * Whether [value], kept in [field], is [code]. A field with a lookup reads codes as its source
     * does, so an ISBN kept with hyphens (978-0-14-...) is the same book as the bare one scanned.
     */
    fun sameCode(field: UserField, value: String, code: String): Boolean {
        val v = value.trim()
        val c = code.trim()
        if (v.isEmpty() || c.isEmpty()) return false
        if (v.equals(c, ignoreCase = true)) return true
        val source = field.lookup?.source ?: return false
        val cleanValue = FieldCodes.clean(source, v) ?: return false
        val cleanCode = FieldCodes.clean(source, c) ?: return false
        return cleanValue.equals(cleanCode, ignoreCase = true)
    }

    /** The items that have [code], in the list's order. */
    fun matches(entity: UserEntity, items: List<EntityItem>, code: String): List<EntityItem> =
        items.filter { isMatch(entity, it, code) }

    fun outcome(entity: UserEntity, items: List<EntityItem>, code: String): EntityScanOutcome {
        val found = matches(entity, items, code)
        return when (found.size) {
            0 -> EntityScanOutcome.None
            1 -> EntityScanOutcome.Open(found.single())
            else -> EntityScanOutcome.Several(found)
        }
    }

    /**
     * Where a code nothing has goes in a new item: the first field a barcode is scanned into, as
     * the add form shows them. Null when none is (grocy, or no field has Scan a barcode).
     */
    fun addField(entity: UserEntity): UserField? = scannableFields(entity).firstOrNull()

    /**
     * Where a code scanned while an item's sheet is open goes: its first scan field still empty.
     * Null when each is filled, so a stray scan never overwrites the code an item has.
     */
    fun sheetField(entity: UserEntity, values: Map<String, String>): UserField? =
        scannableFields(entity).firstOrNull { values[it.name].isNullOrBlank() }

    /**
     * Whether [code] could be a code to look up by: a scanner's codes have no spaces. Typed words
     * ("science fiction") only filter the list.
     */
    fun looksLikeCode(code: String): Boolean {
        val c = code.trim()
        return c.isNotEmpty() && c.none { it.isWhitespace() }
    }
}
