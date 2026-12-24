package com.basil.grocyscanner.data.repository

import com.basil.grocyscanner.data.local.UnknownBarcodeLookup

/** What the Scan screen needs to handle a barcode Grocy doesn't know. */
interface UnknownProductLookup {
    /** Which lookup Settings asks for. */
    suspend fun unknownBarcodeLookup(): UnknownBarcodeLookup

    /**
     * Looks [barcode] up in Basil's own sources and, when one names it, creates the
     * product in Grocy with that barcode (and no stock). Null when nothing was created.
     */
    suspend fun createProductFromBasilLookup(barcode: String): BasilLookupProduct?

    /**
     * Produce picked by its PLU code, the first time: a product called [name] with [plu]
     * as its barcode, in Grocy's Fresh Produce group.
     */
    suspend fun createProduceProduct(plu: String, name: String): Result<Int>

    /**
     * A product made by hand for a barcode no lookup knew ([draft]: its name, group, default
     * location and stock unit), with the barcode on it and no stock. Gives the product's id, or
     * what went wrong in words for the Create product sheet.
     */
    suspend fun createManualProduct(draft: com.basil.grocyscanner.domain.model.ManualProductDraft): Result<Int>

    /** What the Create product sheet may offer on this server: a Brand, names already taken, and whether that's allowed. */
    suspend fun manualProductRules(): com.basil.grocyscanner.domain.model.ManualProductRules
}

/** A product Basil's lookup just created; [imageUrl] is the source's picture, if it had one. */
data class BasilLookupProduct(val imageUrl: String?)
