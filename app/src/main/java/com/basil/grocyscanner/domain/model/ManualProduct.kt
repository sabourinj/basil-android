package com.basil.grocyscanner.domain.model

/** One of the server's product groups, locations or units, as the Create product sheet lists it. */
data class NewProductChoice(val id: Int, val name: String)

/** What the Create product sheet picks from: the server's groups, locations and units, by name. */
data class NewProductOptions(
    val groups: List<NewProductChoice>,
    val locations: List<NewProductChoice>,
    val units: List<NewProductChoice>,
    val rules: ManualProductRules = ManualProductRules(),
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
     * Where the sheet starts: the device's purchase location when it has one, else the first
     * location; a count unit (Piece) when there is one, else the first; and no group.
     */
    fun startingDraft(barcode: String, options: NewProductOptions, deviceLocationId: Int?): ManualProductDraft =
        ManualProductDraft(
            barcode = barcode,
            name = "",
            groupId = null,
            locationId = options.locations.firstOrNull { it.id == deviceLocationId }?.id ?: options.locations.firstOrNull()?.id,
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
