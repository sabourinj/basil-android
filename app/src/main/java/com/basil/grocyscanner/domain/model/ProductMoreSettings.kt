package com.basil.grocyscanner.domain.model

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/** How a More settings field is kept and sent to Grocy. */
enum class MoreKind {
    // A quantity unit's id; always one set
    UNIT,

    // Another row's id (a store, the parent product), or null for none
    ID,

    // An amount; blank is null
    NUMBER,

    // 1 or 0
    SWITCH,

    // A whole number from a short list (the label type)
    CHOICE,
}

/** One of More settings' switches: its product field, what it says, and the line under it. */
data class MoreSwitch(val key: String, val label: String, val help: String)

/** A product Parent product can name, from the last sync. [parentId] is its own parent, if any. */
data class ProductChoice(val id: Int, val name: String, val parentId: Int? = null)

/**
 * Grocy's less used product settings, behind More settings in Edit product, as Basil Web's
 * `moreFields` shows them: the same fields, labels and choices.
 */
object MoreSettings {
    /** The four units: what stock is kept in, bought in, used in and priced per. */
    val UNITS = listOf(
        "qu_id_stock" to "Kept in",
        "qu_id_purchase" to "Bought in",
        "qu_id_consume" to "Used in",
        "qu_id_price" to "Priced per",
    )

    const val STORE = "shopping_location_id"
    const val PARENT = "parent_product_id"

    val AMOUNTS = listOf(
        "quick_consume_amount" to "Quick use amount",
        "quick_open_amount" to "Quick open amount",
        "calories" to "Calories per unit",
    )

    val TARE = MoreSwitch(
        "enable_tare_weight_handling",
        "Weigh it in its container",
        "Amounts are the scale reading, less the container’s weight",
    )
    const val TARE_WEIGHT = "tare_weight"
    const val TARE_WEIGHT_LABEL = "Container weight"

    /**
     * The Behaviour switches. Not Active: no list shows an inactive product, so there'd be no way
     * back to switch it on. Delete instead.
     */
    val SWITCHES = listOf(
        MoreSwitch("treat_opened_as_out_of_stock", "Opened counts as used up", "For the low alert, an opened one doesn’t count"),
        MoreSwitch("cumulate_min_stock_amount_with_sub_products", "Sub-products count toward the low alert", "For a generic product"),
        MoreSwitch("not_check_stock_fulfillment_for_recipes", "Don’t check stock for recipes", "Recipes treat it as always there, like salt"),
        MoreSwitch("disable_open", "Can’t be opened", "Hides Open for it"),
        MoreSwitch("no_own_stock", "No stock of its own", "A generic product that only gathers its sub-products"),
        MoreSwitch("hide_on_stock_overview", "Hide on Stock", "Left out of the stock overview"),
        // Basil Server's own column (product_fields); grocy keeps it in a custom field
        MoreSwitch("bulk", "Bulk", "Shows on Basil Bulk’s touch panel"),
    )

    const val LABEL_TYPE = "default_stock_label_type"
    val LABEL_TYPES = listOf(0 to "No label", 1 to "One label", 2 to "A label per unit")
    val REPRINT = MoreSwitch("auto_reprint_stock_label", "Reprint when it changes", "A new label when it’s opened, frozen or thawed")

    /** Every field More settings edits, and how it's sent. */
    val KINDS: Map<String, MoreKind> = buildMap {
        UNITS.forEach { put(it.first, MoreKind.UNIT) }
        put(STORE, MoreKind.ID)
        put(PARENT, MoreKind.ID)
        AMOUNTS.forEach { put(it.first, MoreKind.NUMBER) }
        put(TARE.key, MoreKind.SWITCH)
        put(TARE_WEIGHT, MoreKind.NUMBER)
        SWITCHES.forEach { put(it.key, MoreKind.SWITCH) }
        put(LABEL_TYPE, MoreKind.CHOICE)
        put(REPRINT.key, MoreKind.SWITCH)
    }

    /** What Parent product offers: any other product that isn't itself a sub-product, by name. */
    fun parentChoices(products: List<ProductChoice>, productId: Int): List<ProductChoice> =
        products.filter { it.id != productId && it.parentId == null }.sortedBy { it.name.lowercase() }

    /** The conversions of [productId]'s own; the ones for every product still apply, and Settings lists those. */
    fun conversionsOf(conversions: List<UnitConversion>, productId: Int): List<UnitConversion> =
        conversions.filter { it.productId == productId }

    /** What Grocy is sent for a conversion of [productId]'s own: 1 [fromId] is [factor] [toId]. */
    fun conversionFields(fromId: Int?, toId: Int?, factor: Double?, productId: Int): Map<String, Any?> =
        mapOf("from_qu_id" to fromId, "to_qu_id" to toId, "factor" to factor, "product_id" to productId)
}

/**
 * A product's More settings: the value of each field the server's product has. A field it lacks
 * (an older grocy, or grocy's custom field in place of Basil Server's `bulk`) isn't here, so it's
 * hidden and never sent. Values are numbers as Grocy keeps them: ids, amounts, 1 or 0.
 */
data class ProductMoreSettings(val values: Map<String, Double?> = emptyMap()) {
    fun has(key: String): Boolean = key in values

    operator fun get(key: String): Double? = values[key]

    fun id(key: String): Int? = values[key]?.toInt()

    fun isOn(key: String): Boolean = (values[key] ?: 0.0) != 0.0

    /** [key] set to [value]; a field the product lacks stays out. */
    fun with(key: String, value: Double?): ProductMoreSettings =
        if (has(key)) copy(values = values + (key to normalize(key, value))) else this

    fun withSwitch(key: String, on: Boolean): ProductMoreSettings = with(key, if (on) 1.0 else 0.0)

    fun withId(key: String, id: Int?): ProductMoreSettings = with(key, id?.toDouble())

    /**
     * What Save sends: only the fields that differ from [original], the product as the server has it,
     * typed as Grocy takes them. Nothing changed is an empty map, and nothing is sent.
     */
    fun changesFrom(original: ProductMoreSettings): Map<String, Any?> = buildMap {
        this@ProductMoreSettings.values.forEach { (key, value) ->
            if (original.has(key) && original[key] != value) put(key, sent(key, value))
        }
    }

    companion object {
        /** The fields More settings edits that [product], as the server sends it, has. */
        fun fromProduct(product: JsonObject): ProductMoreSettings = ProductMoreSettings(
            MoreSettings.KINDS.keys.filter { it in product }.associateWith { key -> normalize(key, number(product[key])) },
        )

        private fun number(element: Any?): Double? {
            val p = element as? JsonPrimitive ?: return null
            if (p is JsonNull) return null
            p.booleanOrNull?.let { return if (it) 1.0 else 0.0 }
            return p.contentOrNull?.trim()?.replace(',', '.')?.toDoubleOrNull()
        }

        // A switch left empty is off; an id of 0 is none
        private fun normalize(key: String, value: Double?): Double? = when (MoreSettings.KINDS[key]) {
            MoreKind.SWITCH -> if ((value ?: 0.0) != 0.0) 1.0 else 0.0
            MoreKind.ID, MoreKind.UNIT -> value?.takeIf { it > 0 }
            MoreKind.CHOICE -> value ?: 0.0
            else -> value
        }

        private fun sent(key: String, value: Double?): Any? = when (MoreSettings.KINDS[key]) {
            MoreKind.SWITCH -> if ((value ?: 0.0) != 0.0) 1 else 0
            MoreKind.ID, MoreKind.UNIT -> value?.toInt()
            MoreKind.CHOICE -> value?.toInt() ?: 0
            else -> value
        }

        /** An amount as typed: blank is none, a comma is a decimal point; null when it isn't a number. */
        fun parseAmount(text: String): Result<Double?> {
            val clean = text.trim().replace(',', '.')
            if (clean.isEmpty()) return Result.success(null)
            return clean.toDoubleOrNull()?.takeIf { it >= 0 }?.let { Result.success(it) }
                ?: Result.failure(IllegalArgumentException("Not an amount"))
        }

        /** An amount for its field: 6, 0.5, or blank for none. */
        fun amountText(value: Double?): String = when {
            value == null -> ""
            value % 1.0 == 0.0 -> value.toLong().toString()
            else -> value.toString()
        }
    }
}

/** What More settings shows besides the product's own values: the lists it picks from, and the server's features. */
data class MoreSettingsData(
    val settings: ProductMoreSettings,
    val units: List<QuantityUnit> = emptyList(),
    // Every conversion; More settings lists the product's own
    val conversions: List<UnitConversion> = emptyList(),
    val stores: List<NamedEntry> = emptyList(),
    val products: List<ProductChoice> = emptyList(),
    // Grocy's price tracking is on: Usual store shows
    val priceTracking: Boolean = true,
    // Grocy's label printer is set up: Labels shows
    val labelPrinter: Boolean = true,
) {
    fun showsStore(): Boolean = priceTracking && settings.has(MoreSettings.STORE)

    fun showsLabels(): Boolean = labelPrinter && settings.has(MoreSettings.LABEL_TYPE)

    /** "1 Pack = 6 Cans", as Basil Web writes a conversion. */
    fun conversionText(c: UnitConversion): String = ServerLists(units = units).conversionText(c)
}
