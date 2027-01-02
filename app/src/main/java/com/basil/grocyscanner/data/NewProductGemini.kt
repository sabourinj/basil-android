package com.basil.grocyscanner.data

import com.basil.grocyscanner.domain.model.ManualProductDraft
import com.basil.grocyscanner.domain.model.NewProductOptions
import com.basil.grocyscanner.domain.model.NewProductShelfLife
import com.basil.grocyscanner.domain.model.ProductIdentify
import com.basil.grocyscanner.work.EnrichmentWorker
import com.basil.grocyscanner.work.ProductPictureWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Gemini's part in New product, once the product is made: its shelf life, as for a scanned
 * product, and its group when none was picked ([keepGroup] false). The location picked always
 * stays, and so do the shelf lives the save already wrote ([keep]: days typed for Due after,
 * Gemini's own estimate, Not required's -1); the others (opened, thawed...) are still Gemini's.
 */
object NewProductGemini {
    suspend fun fill(
        api: GrocyScanApi,
        access: GeminiAccess,
        model: String,
        productId: Int,
        keepGroup: Boolean,
        keep: Set<String>,
    ) {
        val product = api.getProductById(productId).product
        val groups = api.getProductGroups()
        val locations = api.getLocations()
        val prompt = EnrichmentWorker.buildPrompt(
            productName = product.name,
            parent = false,
            placement = !keepGroup,
            shelfLife = true,
            price = false,
            locationNames = locations.map { it.name },
            groupNames = groups.map { it.name },
            existingParents = emptyList(),
        )
        val json = EnrichmentWorker.askGemini(access, model, prompt)
        val groupId = if (keepGroup) null else groups.find { it.name.equals(json.optString("group"), ignoreCase = true) }?.id
        api.updateProduct(productId, update(EnrichmentWorker.productDetailsUpdate(json, locationId = null, groupId = groupId), keep))
    }

    /** Gemini's product update, without the fields the save already wrote. */
    fun update(gemini: Map<String, Any>, keep: Set<String>): Map<String, Any> = gemini - keep

    /**
     * Gemini's shelf life for a product named [name], before it's booked (AI estimate with Due
     * after blank): as bought, and once frozen. Null when it gave none, so the save asks instead.
     */
    suspend fun shelfLife(access: GeminiAccess, model: String, name: String): NewProductShelfLife? {
        val prompt = EnrichmentWorker.buildPrompt(
            productName = name,
            parent = false,
            placement = false,
            shelfLife = true,
            price = false,
            locationNames = emptyList(),
            groupNames = emptyList(),
            existingParents = emptyList(),
        )
        val json = EnrichmentWorker.askGemini(access, model, prompt)
        return NewProductShelfLife(
            days = json.optInt("default_best_before_days", 0),
            frozenDays = json.optInt("default_best_before_days_after_freezing", 0),
        ).takeIf { it.days > 0 || it.frozenDays > 0 }
    }

    /**
     * Identify with Gemini: the product in the photo at [photoPath], read into the sheet's fields
     * from [start] (ProductIdentify has the prompt). Both Create product (an unknown barcode) and
     * New product (none) ask this. Throws [IllegalArgumentException] when Gemini found no product.
     */
    suspend fun identify(
        access: GeminiAccess,
        model: String,
        photoPath: String,
        options: NewProductOptions,
        start: ManualProductDraft,
    ): ManualProductDraft {
        val jpeg = withContext(Dispatchers.IO) {
            ProductPictureWorker.shrink(File(photoPath).readBytes(), ProductIdentify.MAX_PHOTO_EDGE)
        } ?: throw IOException("The photo couldn't be read")
        val reply = GeminiClient.shared.generateText(
            access,
            model,
            ProductIdentify.buildPrompt(
                groups = options.groups.map { it.name },
                locations = options.locations.map { it.name },
                units = options.units.map { it.name },
            ),
            schema = ProductIdentify.SCHEMA,
            attachments = listOf(GeminiAttachment.Inline("image/jpeg", jpeg)),
        )
        return ProductIdentify.parse(reply, options, start)
    }
}
