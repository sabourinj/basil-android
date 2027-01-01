package com.basil.grocyscanner.data

data class ProductResponse(
    val product: ProductDetails,
    val last_price: Double? = null,
    val stock_amount: Double? = null,
    val stock_amount_aggregated: Double? = null,
    val barcode: BarcodeDetails? = null
)

// Stock held by the scanned product's siblings (parent family total minus the scanned product)
data class ParentStock(
    val name: String,
    val otherAmount: Double
)

data class ProductDetails(
    val id: Int,
    val name: String,
    val description: String? = null,
    val location_id: Int? = null,
    val shopping_location_id: Int? = null,
    val product_group_id: Int? = null,
    val default_best_before_days: Int = 0,
    val default_price: Double? = null,
    val stock_amount: Double? = null,
    val picture_file_name: String? = null,
    val is_parent: Int? = 0,
    val parent_product_id: Int? = null,
    val no_own_stock: Int? = 0,
    val qu_id_purchase: Int? = null,
    val qu_id_stock: Int? = null,
    val qu_factor_purchase_to_stock: Double? = null,
    // Shelf life once frozen (0 = not set), and whether it shouldn't be frozen at all
    val default_best_before_days_after_freezing: Int = 0,
    val should_not_be_frozen: Int? = 0,
    // Basil Server only; grocy has no brand
    val brand: String? = null
)

data class BarcodeDetails(
    val id: Int? = null,
    val barcode: String,
    val product_id: Int? = null,
    val amount: Double? = null
)

data class GrocyLocation(
    val id: Int,
    val name: String,
    // 1 for a freezer: stock put here gets the product's days-after-freezing
    val is_freezer: Int? = 0
)

data class GrocyProductGroup(
    val id: Int,
    val name: String,
    val userfields: ProductGroupUserfields? = null
)

data class ProductGroupUserfields(
    val expiration_strategy: String? = null
)

@kotlinx.serialization.Serializable
data class UserfieldCreateRequest(
    val name: String = "expiration_strategy",
    val caption: String = "Expiration Strategy",
    val type: String = "preset-list",
    val entity: String = "product_groups",
    val config: String? = "{\"presets\":{\"not_required\":\"Not Required\",\"ai_estimate\":\"AI Estimate\",\"user_entry\":\"User Entry\"},\"default_value\":\"ai_estimate\"}"
)

data class StockEntry(
    val id: Int,
    val amount: Double,
    val best_before_date: String? = null,
    val open: Int = 0,
    val location_id: Int? = null,
    val stock_id: String? = null,
    val purchased_date: String? = null,
    val opened_date: String? = null,
    val price: Double? = null,
    val shopping_location_id: Int? = null,
    val note: String? = null
)
