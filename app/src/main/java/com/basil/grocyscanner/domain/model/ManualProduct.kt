package com.basil.grocyscanner.domain.model

/** One of the server's product groups, locations or units, as the Create product sheet lists it. */
data class NewProductChoice(val id: Int, val name: String)

/** What the Create product sheet picks from: the server's groups, locations and units, by name. */
data class NewProductOptions(
    val groups: List<NewProductChoice>,
    val locations: List<NewProductChoice>,
    val units: List<NewProductChoice>,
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

    /** [draft] cleaned for the server: the name and barcode trimmed and cut to length. */
    fun clean(draft: ManualProductDraft): ManualProductDraft = draft.copy(
        barcode = draft.barcode.trim().take(BARCODE_MAX),
        name = draft.name.trim().take(NAME_MAX),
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
