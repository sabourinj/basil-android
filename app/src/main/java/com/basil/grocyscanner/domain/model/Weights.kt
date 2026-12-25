package com.basil.grocyscanner.domain.model

/** A weight unit Basil knows by name, with its size in grams for the standard factors. */
enum class WeightUnit(val grams: Double, val short: String, private val names: Set<String>) {
    OUNCE(28.3495, "oz", setOf("ounce", "ounces", "oz", "ozs")),
    POUND(453.592, "lb", setOf("pound", "pounds", "lb", "lbs")),
    GRAM(1.0, "g", setOf("gram", "grams", "g", "gr", "gramme", "grammes")),
    KILOGRAM(1000.0, "kg", setOf("kilogram", "kilograms", "kg", "kgs", "kilo", "kilos", "kilogramme", "kilogrammes"));

    fun matches(name: String): Boolean = name.trim().lowercase() in names

    /** The unit typed beside this one in New product's helper: pounds for ounces, grams for kilograms. */
    val companion: WeightUnit
        get() = when (this) {
            OUNCE -> POUND
            POUND -> OUNCE
            GRAM -> KILOGRAM
            KILOGRAM -> GRAM
        }
}

/** One of the server's unit conversions (quantity_unit_conversions_resolved): one [fromId] is [factor] [toId]. */
data class WeightConversion(val productId: Int?, val fromId: Int, val toId: Int, val factor: Double)

/**
 * Weighed products: a stock unit that's a weight (Ounce, Pound, Gram, Kilogram, by name or plural,
 * case ignored), factors between units from the server's conversions, and the stock entry a
 * printed stock entry label names. A weighed product's entry label, scanned in Consume, uses up
 * the whole entry (a 19.2 oz tenderloin), where a product counted in pieces uses one.
 */
object Weights {
    /** The weight unit called [name] or [plural]; null when it isn't one. */
    fun unitOf(name: String?, plural: String? = null): WeightUnit? =
        WeightUnit.entries.firstOrNull { unit -> listOfNotNull(name, plural).any { unit.matches(it) } }

    fun isWeight(name: String?, plural: String? = null): Boolean = unitOf(name, plural) != null

    /**
     * How many [toId] make one [fromId]: the server's conversion, the product's own ([productId])
     * before a general one, either way round; else, between two weights, the standard factor
     * (16 oz to the lb, 1000 g to the kg, 28.3495 g to the oz, 453.592 g to the lb). Null when
     * neither knows.
     */
    fun factor(
        fromId: Int,
        toId: Int,
        conversions: List<WeightConversion>,
        fromUnit: WeightUnit? = null,
        toUnit: WeightUnit? = null,
        productId: Int? = null,
    ): Double? {
        if (fromId == toId) return 1.0
        fun direct(owner: Int?) = conversions.firstOrNull { it.productId == owner && it.fromId == fromId && it.toId == toId && it.factor > 0 }?.factor
        fun inverse(owner: Int?) = conversions.firstOrNull { it.productId == owner && it.fromId == toId && it.toId == fromId && it.factor > 0 }?.factor?.let { 1.0 / it }
        val owners = listOfNotNull(productId) + listOf(null)
        owners.forEach { owner -> (direct(owner) ?: inverse(owner))?.let { return it } }
        // A conversion only some other product has still tells the factor between two general units
        conversions.firstOrNull { it.fromId == fromId && it.toId == toId && it.factor > 0 }?.let { return it.factor }
        conversions.firstOrNull { it.fromId == toId && it.toId == fromId && it.factor > 0 }?.let { return 1.0 / it.factor }
        if (fromUnit != null && toUnit != null) return fromUnit.grams / toUnit.grams
        return null
    }

    /** [amount] times [factor], to three places: 1.2 lb is 19.2 oz, not 19.200000000000003. */
    fun convert(amount: Double, factor: Double): Double = Math.round(amount * factor * 1000) / 1000.0

    /**
     * The stock entry a printed stock entry label names: grocy's grocycode grcy:p:<product>:<stock
     * id>. Null for a product's own label (grcy:p:<product>) or any other code.
     */
    fun stockEntryId(code: String?): String? {
        val parts = code?.trim()?.split(':') ?: return null
        if (parts.size < 4 || !parts[0].equals("grcy", ignoreCase = true) || parts[1] != "p") return null
        if (parts[2].toIntOrNull() == null) return null
        return parts[3].trim().takeIf { it.isNotEmpty() }
    }

    /**
     * How much a Consume scan uses: a weighed product's whole stock entry when its own label was
     * scanned ([entryAmount], what's left of it), else one, as before.
     */
    fun consumeAmount(weighed: Boolean, entryLabel: Boolean, entryAmount: Double?): Double =
        if (weighed && entryLabel && entryAmount != null && entryAmount > 0.0) entryAmount else 1.0

    /** An amount as it's shown: 19.2, 2, 0.5. */
    fun format(amount: Double): String =
        if (amount % 1.0 == 0.0) amount.toLong().toString() else amount.toBigDecimal().stripTrailingZeros().toPlainString()
}
