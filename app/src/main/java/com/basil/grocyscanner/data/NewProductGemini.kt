package com.basil.grocyscanner.data

import com.basil.grocyscanner.work.EnrichmentWorker

/**
 * Gemini's part in New product, once the product is made: its shelf life, as for a scanned
 * product, and its group when none was picked ([keepGroup] false). The location picked always
 * stays, and with [keepShelfLife] (days typed for Due after) the shelf life typed does too; the
 * other shelf lives (opened, frozen, thawed) are still Gemini's.
 */
object NewProductGemini {
    suspend fun fill(
        api: GrocyScanApi,
        access: GeminiAccess,
        model: String,
        productId: Int,
        keepGroup: Boolean,
        keepShelfLife: Boolean,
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
        api.updateProduct(productId, update(EnrichmentWorker.productDetailsUpdate(json, locationId = null, groupId = groupId), keepShelfLife))
    }

    /** Gemini's product update, without the shelf life when the one typed stays. */
    fun update(gemini: Map<String, Any>, keepShelfLife: Boolean): Map<String, Any> =
        if (keepShelfLife) gemini - "default_best_before_days" else gemini
}
