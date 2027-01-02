package com.basil.grocyscanner.domain.model

import com.basil.grocyscanner.data.remote.OffBarcodeDto
import com.basil.grocyscanner.data.remote.OffPreviewDto
import com.basil.grocyscanner.data.remote.OffSentDto
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** What Open Food Facts has for a product's barcodes (Basil Server's /basil/off/products/{id}). */
data class OffPreview(
    val productId: Int,
    val name: String,
    // Basil's own name and brand, to start the fields from; the quantity is left for the person
    val prefill: Map<String, String>,
    val barcodes: List<OffBarcode>,
)

data class OffBarcode(
    val barcode: String,
    val reachable: Boolean,
    val error: String?,
    val known: Boolean,
    // What OFF calls it, if it knows it
    val offName: String?,
    val missingFields: List<String>,
    val missingImages: List<String>,
    val wouldFill: Map<String, String>,
    val declined: Boolean,
    val offer: Boolean,
    // The last send or try, for "Sent today by Sam"
    val lastStatus: String?,
    val lastBy: String?,
)

/** A send in progress: the fields as printed on the package, and the photos taken now, as JPEGs. */
data class OffSend(
    val barcode: String,
    val fields: Map<String, String>,
    val photos: Map<String, ByteArray>,
    val confirmed: Boolean,
)

/** Share with Open Food Facts's words and rules, as Basil Web's activity.js has them. */
object OffShare {

    /** The fields Basil may send, with their labels, in order. */
    val FIELDS = listOf("product_name" to "Name", "brands" to "Brand", "quantity" to "Quantity")

    /** The photos, with their labels: the front one is required. */
    val PHOTOS = listOf("front" to "Front", "ingredients" to "Ingredients", "nutrition" to "Nutrition facts")

    const val TERMS = "https://world.openfoodfacts.org/terms-of-use"

    /** Said under the photos while the front one is the product's own picture. */
    const val PICTURE_NOTE = "The front photo is the product's picture in Basil. Retake it if you didn't take it."

    /** Whether a photo is big enough for Open Food Facts: at least 640 pixels on its long side, 160 on its short. */
    fun fitsOff(width: Int, height: Int): Boolean = maxOf(width, height) >= 640 && minOf(width, height) >= 160

    fun from(dto: OffPreviewDto): OffPreview = OffPreview(
        productId = dto.productId,
        name = dto.name.orEmpty(),
        prefill = listOfNotNull(
            dto.prefill.productName?.takeIf { it.isNotBlank() }?.let { "product_name" to it },
            dto.prefill.brands?.takeIf { it.isNotBlank() }?.let { "brands" to it },
        ).toMap(),
        barcodes = dto.barcodes.map(::barcode),
    )

    private fun barcode(b: OffBarcodeDto): OffBarcode {
        val last = b.contributions.firstOrNull { it.status != "declined" }
        return OffBarcode(
            barcode = b.barcode,
            reachable = b.reachable,
            error = b.error,
            known = b.known == true,
            offName = b.off?.fields?.get("product_name")?.takeIf { it.isNotBlank() },
            missingFields = b.missingFields.filter { f -> FIELDS.any { it.first == f } },
            missingImages = b.missingImages.filter { p -> PHOTOS.any { it.first == p } },
            wouldFill = b.wouldFill,
            declined = b.declined,
            offer = b.offer,
            lastStatus = last?.status,
            lastBy = last?.createdByName,
        )
    }

    /** The barcode to start on: the first still offered, else the first. */
    fun first(preview: OffPreview): OffBarcode? = preview.barcodes.firstOrNull { it.offer } ?: preview.barcodes.firstOrNull()

    /** What the fields start as: Basil's values for the ones OFF lacks. */
    fun startFields(preview: OffPreview, b: OffBarcode): Map<String, String> =
        b.missingFields.associateWith { f -> b.wouldFill[f] ?: preview.prefill[f] ?: "" }

    /** The photo tiles to show: the front one always (OFF keeps its own), the others only where OFF lacks them. */
    fun photosShown(b: OffBarcode): List<Pair<String, String>> = PHOTOS.filter { (id, _) -> id == "front" || id in b.missingImages }

    /** Whether OFF has everything Basil could send. */
    fun complete(b: OffBarcode): Boolean = b.missingFields.isEmpty() && b.missingImages.isEmpty()

    private fun words(list: List<String>): String = when (list.size) {
        0 -> ""
        1 -> list[0]
        else -> list.dropLast(1).joinToString(", ") + " and " + list.last()
    }

    /** The line at the top of the dialog. */
    fun intro(b: OffBarcode): String {
        val called = b.offName?.let { " as $it" } ?: ""
        if (!b.known) return "Open Food Facts doesn't know ${b.barcode} yet. Sharing adds it for everyone."
        if (complete(b)) return "Open Food Facts already has ${b.barcode}$called, with its name, brand, quantity and photos. There's nothing to add."
        val lacks = FIELDS.filter { it.first in b.missingFields }.map { it.second.lowercase() } +
            PHOTOS.filter { it.first in b.missingImages }.map { it.second.lowercase() + " photo" }
        return "Open Food Facts knows ${b.barcode}$called, but has no ${words(lacks)}. Basil adds only those: nothing it has is changed."
    }

    /** What happened before, or null. */
    fun history(b: OffBarcode): String? = listOfNotNull(
        "Someone chose Not this one before.".takeIf { b.declined },
        b.lastStatus?.let { s ->
            val what = when (s) { "failed" -> "A try failed"; "partial" -> "Some of it was sent"; else -> "It was sent" }
            what + (b.lastBy?.let { " by $it" } ?: "") + "."
        },
    ).joinToString(" ").takeIf { it.isNotEmpty() }

    /** Send needs the front photo and the confirmation, and a new product its name. */
    fun ready(b: OffBarcode, send: OffSend): Boolean =
        "front" in send.photos && send.confirmed && (b.known || !send.fields["product_name"].isNullOrBlank())

    /** The request body: the fields OFF lacks that aren't blank, the photos as JPEG data: URLs, and the confirmation. */
    fun body(send: OffSend): JsonObject {
        val encoder = java.util.Base64.getEncoder()
        val fields = send.fields.mapValues { it.value.trim() }.filterValues { it.isNotEmpty() }
        return JsonObject(
            mapOf("barcode" to JsonPrimitive(send.barcode), "confirmed" to JsonPrimitive(send.confirmed)) +
                fields.mapValues { JsonPrimitive(it.value) } +
                mapOf("photos" to JsonObject(send.photos.mapValues { JsonPrimitive("data:image/jpeg;base64," + encoder.encodeToString(it.value)) })),
        )
    }

    /** What the message says once it went. */
    fun sentText(name: String, sent: OffSentDto): String = when {
        sent.status == "partial" -> "Sent, but a photo didn't go: ${sent.error ?: "Open Food Facts refused it"}. Share again to retry it."
        sent.created -> "Added $name to Open Food Facts. Thank you!"
        else -> "Added to $name on Open Food Facts. Thank you!"
    }
}
