package com.basil.grocyscanner.domain.model

/** One of a product's barcodes, as Edit product lists it. */
data class ProductBarcode(
    val id: Int,
    val productId: Int,
    val barcode: String,
    // How much one scan counts as; null for one of the stock unit
    val amount: Double? = null,
    // The unit [amount] is in; null for the product's stock unit
    val unitId: Int? = null,
    val note: String = "",
    val autoPrint: Boolean = false,
)

/** A quantity unit a barcode can scan as. */
data class BarcodeUnit(val id: Int, val name: String, val plural: String? = null)

/** Every barcode on the server (to catch a duplicate) and the units to choose from. */
data class ProductBarcodeData(
    val barcodes: List<ProductBarcode>,
    val units: List<BarcodeUnit>,
    val productNames: Map<Int, String> = emptyMap(),
)

/** What the barcode dialog saves. */
data class BarcodeEdit(
    val barcode: String,
    val amount: Double?,
    val unitId: Int?,
    val note: String,
    val autoPrint: Boolean,
)

/**
 * Why [code] can't be saved on product [productId], or null when it can: it's blank, or
 * another barcode row already has it ([editingId] is the row being edited, which may keep it).
 */
fun barcodeProblem(
    code: String,
    productId: Int,
    editingId: Int?,
    data: ProductBarcodeData,
): String? {
    val clean = code.trim()
    if (clean.isEmpty()) return "Give the barcode."
    val clash = data.barcodes.firstOrNull { it.barcode.trim() == clean && it.id != editingId } ?: return null
    if (clash.productId == productId) return "That barcode is already on this product."
    val other = data.productNames[clash.productId]
    return if (other != null) "That barcode is already on $other." else "That barcode is already on another product."
}

/** The row's second line: "Scans as 6 Cans · 6-pack · Prints a label"; null when there's nothing to say. */
fun barcodeSubtitle(barcode: ProductBarcode, units: List<BarcodeUnit>): String? {
    val parts = buildList {
        barcode.amount?.takeIf { it > 0 }?.let { amount ->
            val unit = barcode.unitId?.let { id -> units.firstOrNull { it.id == id } }
            val number = if (amount % 1.0 == 0.0) amount.toLong().toString() else amount.toString()
            val name = unit?.let { if (amount == 1.0) it.name else it.plural?.takeIf(String::isNotBlank) ?: it.name }
            add(if (name != null) "Scans as $number $name" else "Scans as $number")
        }
        barcode.note.trim().takeIf { it.isNotEmpty() }?.let(::add)
        if (barcode.autoPrint) add("Prints a label")
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}
