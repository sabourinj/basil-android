package com.basil.grocyscanner.domain.model

/**
 * One of the server's product groups, locations or units, as the Create product sheet lists it:
 * a group with its due date rule when scanned in ([strategy]: ai_estimate, user_entry,
 * not_required; null when unset), a location with whether it's a [freezer].
 */
data class NewProductChoice(
    val id: Int,
    val name: String,
    val plural: String? = null,
    val strategy: String? = null,
    val freezer: Boolean = false,
)

/** What the Create product sheet picks from: the server's groups, locations and units, by name. */
data class NewProductOptions(
    val groups: List<NewProductChoice>,
    val locations: List<NewProductChoice>,
    val units: List<NewProductChoice>,
    val rules: ManualProductRules = ManualProductRules(),
    // The server's unit conversions, for New product's weight helper (lb typed for an oz product)
    val conversions: List<WeightConversion> = emptyList(),
    // The user's Default location for new products (product_presets_location_id); null is unset
    val presetLocationId: Int? = null,
)

/**
 * A product made by hand on the Scan screen, for a barcode no lookup knew: its [name], and the
 * product group, default location and stock unit picked for it. A null [groupId] is no group,
 * which Gemini fills in when it's on.
 */
data class ManualProductDraft(
    val barcode: String,
    val name: String,
    val groupId: Int? = null,
    val locationId: Int? = null,
    val unitId: Int? = null,
    // Saved only where the server has brands (product_brand); blank is none
    val brand: String = "",
)

/**
 * What the Create product sheet may offer on this server: a Brand where it has brands
 * (product_brand), and whether a name another product has is allowed (duplicate_names, Basil
 * Server 0.8.38) or refused (grocy). [existingNames] are the product names as last read.
 */
data class ManualProductRules(
    val brand: Boolean = false,
    val duplicateNames: Boolean = false,
    val existingNames: List<String> = emptyList(),
    // The brands products have, for suggestions as one is typed (ManualProduct.brands)
    val existingBrands: List<String> = emptyList(),
)

/**
 * The rules of making a product by hand when a scanned barcode is unknown and the barcode
 * lookup found nothing: when it's offered, what the sheet starts with, and what Gemini may
 * still fill in. Basil Web's Create product asks for the same fields.
 */
object ManualProduct {
    // Grocy's product names; the data layer cuts a longer one to this too
    const val NAME_MAX = 120
    const val BARCODE_MAX = 64
    const val BRAND_MAX = 80

    // A count unit, the usual choice for a scanned product
    private val COUNT_UNITS = listOf("piece", "pieces", "pc", "pcs", "each", "unit", "units", "item", "items", "count")

    /**
     * Whether a barcode nobody knows may be made into a product here: a purchase (the one scan
     * that looks barcodes up), by someone who may add products (Edit on Stock on Basil Server;
     * anyone on grocy), with a way to make one.
     */
    fun offered(purchasing: Boolean, mayAddProducts: Boolean, canCreate: Boolean): Boolean =
        purchasing && mayAddProducts && canCreate

    /**
     * The brands products already have, each once however it's cased (as first seen), the most
     * used first. Basil Web suggests the same list.
     */
    fun brands(all: List<String?>): List<String> =
        all.mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
            .groupBy { it.lowercase() }
            .values
            .sortedWith(compareByDescending<List<String>> { it.size }.thenBy { it.first().lowercase() })
            .map { it.first() }

    /**
     * The brands to suggest for what's typed in a Brand field: those holding it, the ones starting
     * with it first. Nothing until something's typed, nor once it's typed in full.
     */
    fun brandSuggestions(typed: String, brands: List<String>, max: Int = 6): List<String> {
        val t = typed.trim().lowercase()
        if (t.isEmpty()) return emptyList()
        return brands
            .filter { it.lowercase().contains(t) && it.lowercase() != t }
            .sortedBy { if (it.lowercase().startsWith(t)) 0 else 1 }
            .take(max)
    }

    /** What's wrong with [name] as a new product's name; null when it'll do. */
    fun nameError(name: String): String? = when {
        name.isBlank() -> "Give the product a name."
        name.trim().length > NAME_MAX -> "Keep the name under $NAME_MAX characters."
        else -> null
    }

    /**
     * The name a product of that name already has, ignoring case and spaces at the ends, from
     * [existing]; grocy refuses a second product with the same name. Null when it's new.
     */
    fun sameName(name: String, existing: Collection<String>): String? =
        existing.firstOrNull { it.trim().equals(name.trim(), ignoreCase = true) }

    /**
     * Why [name] can't be used, when another product in [existing] has it and the server wants
     * names unique ([duplicateNames] false, as on grocy); null when it may be used.
     */
    fun nameRefusal(name: String, existing: Collection<String>, duplicateNames: Boolean): String? {
        if (duplicateNames) return null
        val taken = sameName(name, existing) ?: return null
        return "There's already a product called $taken. Give this one another name."
    }

    /**
     * A soft note under the name where two products may share one: that another product already
     * has it, so the user can add a brand or a size to tell them apart. Null when it's new, or
     * where the name is refused instead.
     */
    fun nameHint(name: String, rules: ManualProductRules): String? {
        if (!rules.duplicateNames || name.isBlank()) return null
        val taken = sameName(name, rules.existingNames) ?: return null
        return "Another product is already called $taken." +
            if (rules.brand) " A brand or size can tell them apart." else " A size can tell them apart."
    }

    /** [draft] cleaned for the server: the name, barcode and brand trimmed and cut to length. */
    fun clean(draft: ManualProductDraft): ManualProductDraft = draft.copy(
        barcode = draft.barcode.trim().take(BARCODE_MAX),
        name = draft.name.trim().take(NAME_MAX),
        brand = draft.brand.trim().take(BRAND_MAX),
    )

    /**
     * Where the sheet starts: the device's purchase location when it has one, else where a new
     * product goes ([NewProductLocation]); a count unit (Piece) when there is one, else the
     * first; and no group.
     */
    fun startingDraft(barcode: String, options: NewProductOptions, deviceLocationId: Int?): ManualProductDraft =
        ManualProductDraft(
            barcode = barcode,
            name = "",
            groupId = null,
            locationId = options.locations.firstOrNull { it.id == deviceLocationId }?.id
                ?: NewProductLocation.pick(options.locations.map { it.id to it.name }, options.presetLocationId, produce = false),
            unitId = defaultUnit(options.units)?.id,
        )

    fun defaultUnit(units: List<NewProductChoice>): NewProductChoice? =
        COUNT_UNITS.firstNotNullOfOrNull { word -> units.firstOrNull { it.name.trim().equals(word, ignoreCase = true) } }
            ?: units.firstOrNull()

    /** Choices sorted by name, as the sheet lists them. */
    fun sorted(choices: List<NewProductChoice>): List<NewProductChoice> =
        choices.filter { it.name.isNotBlank() }.sortedBy { it.name.lowercase() }

    /**
     * What Gemini may still decide for a product made from [draft], once it's made: its group
     * when none was picked, and never the location picked. Shelf life is always Gemini's, as
     * for a looked-up product.
     */
    fun geminiKeepsGroup(draft: ManualProductDraft): Boolean = draft.groupId != null
    fun geminiKeepsLocation(draft: ManualProductDraft): Boolean = draft.locationId != null
}

/** New product's stock: [amount] of it, due [dueDays] from today (null: never due). */
data class NewProductStock(
    val amount: Double,
    val dueDays: Int?,
    // How the due date is settled when no days were typed (see NewProduct.dueRule)
    val rule: NewProduct.DueRule = if (dueDays != null) NewProduct.DueRule.TYPED else NewProduct.DueRule.NONE,
    // The date asked for (DueRule.ASK)
    val askedDate: java.time.LocalDate? = null,
    // Gemini's shelf life (DueRule.GEMINI)
    val estimate: NewProductShelfLife? = null,
)

/** A shelf life Gemini estimated: [days] as bought, [frozenDays] once frozen (0 when it gave none). */
data class NewProductShelfLife(val days: Int, val frozenDays: Int = 0)

/** A save's due date, and the product's shelf lives it writes (field to days). */
data class NewProductDue(val date: java.time.LocalDate, val productFields: Map<String, Int>)

/**
 * What New product did: the product made, [added] of it in stock at [locationName] (null when
 * it wasn't added), due [due], and whether its label printed (null when none was asked for).
 */
data class NewProductOutcome(
    val productId: Int,
    val name: String,
    val added: Double? = null,
    val locationName: String? = null,
    val due: java.time.LocalDate? = null,
    val labelPrinted: Boolean? = null,
    // The shelf lives the save wrote on the product, which Gemini's fill afterwards leaves alone
    val savedFields: Set<String> = emptySet(),
)

/**
 * The rules of New product, a product with no barcode (a roast for the freezer, meat from the
 * butcher) made from the Scan or Stock screen: the Create product sheet with no barcode, plus how
 * many, when it's due and whether it goes into stock, and a label printed where label printing is
 * set up. Basil Web and iOS ask for the same.
 */
object NewProduct {
    const val DEFAULT_AMOUNT = 1.0
    const val DEFAULT_DUE_DAYS = 7
    const val MAX_DUE_DAYS = 3650
    const val MAX_AMOUNT = 99999.0

    // Grocy's "never due"
    val NEVER_DUE: java.time.LocalDate = java.time.LocalDate.of(2999, 12, 31)

    /** Which label a save prints: the new stock entry's, the product's, or none. */
    enum class LabelTarget { STOCK_ENTRY, PRODUCT, NONE }

    /**
     * The stock entry's label when it goes into stock, which is what's scanned later; the
     * product's when it doesn't; none where label printing isn't set up.
     */
    fun printTarget(addToStock: Boolean, printsLabels: Boolean): LabelTarget = when {
        !printsLabels -> LabelTarget.NONE
        addToStock -> LabelTarget.STOCK_ENTRY
        else -> LabelTarget.PRODUCT
    }

    /** The save button's words: it says when it'll print. */
    fun buttonLabel(addToStock: Boolean, printsLabels: Boolean): String = when {
        printsLabels -> if (addToStock) "Add & print label" else "Create & print label"
        addToStock -> "Add to stock"
        else -> "Create"
    }

    /** The amount typed, when it's a number above 0 (a comma for the decimal point too); else null. */
    fun parseAmount(text: String): Double? =
        text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 && it <= MAX_AMOUNT }

    /** What's wrong with the amount typed; null when it'll do. */
    fun amountError(text: String): String? =
        if (parseAmount(text) == null) "Enter an amount above 0." else null

    /** Days typed for Due after: blank is never due (null); otherwise 0 (today) up to ten years. */
    fun parseDays(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in 0..MAX_DUE_DAYS }

    /** What's wrong with the days typed; null when they'll do, blank included. */
    fun daysError(text: String): String? =
        if (text.isNotBlank() && parseDays(text) == null) "Enter days from 0 to $MAX_DUE_DAYS, or leave it blank." else null

    /**
     * How a save settles the due date. Days typed win ([TYPED]). Left blank, the group's rule
     * decides, as for a Purchase scan: User entry asks for a date before anything is made
     * ([ASK]); AI estimate, the rule when none is set, has Gemini estimate the shelf life
     * ([GEMINI]), or asks without Gemini; Not required is never due ([NONE]). Stock is never
     * booked without a date, which the server would take as due today.
     */
    enum class DueRule { TYPED, ASK, GEMINI, NONE }

    fun dueRule(typedDays: Int?, strategy: String?, geminiOn: Boolean): DueRule = when {
        typedDays != null -> DueRule.TYPED
        strategy == "user_entry" -> DueRule.ASK
        strategy == "not_required" || strategy == "" -> DueRule.NONE
        geminiOn -> DueRule.GEMINI
        else -> DueRule.ASK
    }

    /** Due after's hint when it's left blank: what happens on save for the chosen group. */
    fun dueHint(strategy: String?, geminiOn: Boolean): String = when (dueRule(null, strategy, geminiOn)) {
        DueRule.ASK -> "Ask when saving"
        DueRule.GEMINI -> "Gemini estimates"
        else -> "No due date"
    }

    /** The days Gemini's [estimate] books for: the frozen shelf life in a freezer when it gave one. */
    fun estimatedDays(estimate: NewProductShelfLife, freezer: Boolean): Int? =
        (if (freezer) estimate.frozenDays.takeIf { it > 0 } else null) ?: estimate.days.takeIf { it > 0 }

    /**
     * The due date [stock] books on [today], at a location that's a [freezer] or not, and the
     * shelf lives it saves on the product: days typed, also as the frozen shelf life in a
     * freezer; Gemini's estimate; for Not required -1 (never due) and 2999-12-31. A date asked
     * for saves nothing. Null when there's no date to book (ask instead).
     */
    fun due(stock: NewProductStock, today: java.time.LocalDate, freezer: Boolean): NewProductDue? = when (stock.rule) {
        DueRule.TYPED -> stock.dueDays?.let { days ->
            val fields = mutableMapOf("default_best_before_days" to days)
            if (freezer) fields["default_best_before_days_after_freezing"] = days
            NewProductDue(today.plusDays(days.toLong()), fields)
        }
        DueRule.ASK -> stock.askedDate?.let { NewProductDue(it, emptyMap()) }
        DueRule.GEMINI -> stock.estimate?.let { estimate ->
            estimatedDays(estimate, freezer)?.let { days ->
                val fields = mutableMapOf<String, Int>()
                if (estimate.days > 0) fields["default_best_before_days"] = estimate.days
                if (estimate.frozenDays > 0) fields["default_best_before_days_after_freezing"] = estimate.frozenDays
                NewProductDue(today.plusDays(days.toLong()), fields)
            }
        }
        DueRule.NONE -> NewProductDue(NEVER_DUE, mapOf("default_best_before_days" to -1))
    }

    /** The due date [days] from [today]; null for never due. */
    fun dueDate(today: java.time.LocalDate, days: Int?): java.time.LocalDate? = days?.let { today.plusDays(it.toLong()) }

    /** The sheet's start: the name searched for (Stock's empty state), with Create product's choices. */
    fun startingDraft(name: String, options: NewProductOptions, deviceLocationId: Int?): ManualProductDraft =
        ManualProduct.startingDraft("", options, deviceLocationId).copy(name = name.trim().take(ManualProduct.NAME_MAX))

    /** What the message says once it's saved: what went where, when it's due, and the label. */
    fun message(outcome: NewProductOutcome, formatDate: (java.time.LocalDate) -> String): String {
        val parts = mutableListOf<String>()
        parts += if (outcome.added != null) {
            val amount = outcome.added.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }
            "Added $amount ${outcome.name}" + (outcome.locationName?.let { " to $it" } ?: "")
        } else {
            "Created ${outcome.name}"
        }
        outcome.due?.let { parts += "due ${formatDate(it)}" }
        when (outcome.labelPrinted) {
            true -> parts += "label printing"
            false -> parts += "the label didn't print"
            null -> Unit
        }
        return parts.joinToString(", ").replaceFirst(", label", " · label").replaceFirst(", the label", " · the label")
    }
}
