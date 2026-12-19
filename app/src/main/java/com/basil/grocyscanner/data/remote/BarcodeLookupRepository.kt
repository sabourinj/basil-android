package com.basil.grocyscanner.data.remote

import com.basil.grocyscanner.domain.model.ItemCategorizer
import com.basil.grocyscanner.domain.model.LookupSource
import com.basil.grocyscanner.domain.model.NewItemDraft
import kotlinx.coroutines.CancellationException

/**
 * A barcode the server doesn't know, looked up by Basil Server in the public catalogs (Open Food
 * Facts, Open Products Facts and UPCitemdb), and turned into a new product to fill in. The app no
 * longer asks the catalogs itself: the server does, when its admin has lookup on.
 */
class BarcodeLookupRepository {

    suspend fun lookupBarcode(api: GrocyApi, barcode: String): NewItemDraft {
        val cleanCode = barcode.trim()
        val warning = try {
            val hit = api.lookUpInCatalogs(cleanCode)
            if (hit.name.isNotBlank()) {
                return buildDraft(
                    barcode = cleanCode,
                    name = hit.name.trim(),
                    rawCategories = hit.categories,
                    notes = hit.notes,
                    imageUrl = hit.imageUrl.takeIf { it.startsWith("http") },
                    brand = firstBrand(hit.brand),
                    source = when (hit.source) {
                        "openfoodfacts" -> LookupSource.OpenFoodFacts
                        "openproductsfacts" -> LookupSource.OpenProductsFacts
                        else -> LookupSource.UpcItemDb
                    },
                )
            }
            NOT_FOUND
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: GrocyHttpException) {
            // 502: the server couldn't reach any catalog; 404 or 400: none knows it
            if (e.code >= 500) UNREACHABLE else NOT_FOUND
        } catch (_: Exception) {
            UNREACHABLE
        }

        val fallbackCat = ItemCategorizer.categorize(name = "")
        return NewItemDraft(
            barcode = cleanCode,
            name = "",
            category = fallbackCat.category,
            quantity = 1,
            unit = fallbackCat.suggestedUnit,
            lowStockThreshold = fallbackCat.suggestedThreshold,
            imageUrl = null,
            notes = "",
            categorizationReason = fallbackCat.reason,
            source = LookupSource.ManualEntry,
            lookupWarning = warning,
        )
    }

    private fun buildDraft(
        barcode: String,
        name: String,
        rawCategories: String,
        notes: String,
        imageUrl: String?,
        brand: String,
        source: LookupSource,
    ): NewItemDraft {
        val catResult = ItemCategorizer.categorize(
            name = name,
            rawCategories = rawCategories,
            notes = notes,
        )
        val initialQuantity = extractPackCount(name, notes)
        return NewItemDraft(
            barcode = barcode,
            name = name,
            category = catResult.category,
            quantity = initialQuantity,
            unit = catResult.suggestedUnit,
            lowStockThreshold = catResult.suggestedThreshold,
            imageUrl = imageUrl,
            notes = notes,
            categorizationReason = catResult.reason,
            source = source,
            brand = brand,
        )
    }

    private fun extractPackCount(name: String, notes: String): Int {
        val text = "$name $notes".lowercase()
        val match = Regex("""\b(\d{1,2})\s*(?:pack|pk|count|ct|pcs)\b""").find(text)
        val parsed = match?.groupValues?.getOrNull(1)?.toIntOrNull()
        return if (parsed != null && parsed in 2..48) parsed else 1
    }

    companion object {
        /** The catalogs list a product's brands with commas ("Ferrero, Nutella"): the first is the maker. */
        fun firstBrand(raw: String): String = raw.split(',').map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()


        private const val UNREACHABLE = "Barcode lookup is unavailable right now. Enter the item's name and Basil will sort it into a group."
        private const val NOT_FOUND = "No catalog knows this barcode. Enter the details once and Basil will remember it."
    }
}
