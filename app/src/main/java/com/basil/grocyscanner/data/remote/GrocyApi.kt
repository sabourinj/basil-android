package com.basil.grocyscanner.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.basil.grocyscanner.data.local.UnknownBarcodeLookup
import com.basil.grocyscanner.data.Connectivity

@Serializable
data class GrocySystemInfoDto(
    @SerialName("grocy_version") val grocyVersion: GrocyVersionDto? = null,
    // Basil Server's own; grocy sends none
    val server: BasilServerInfoDto? = null,
) {
    /** The server holds a Gemini key that this API key's user may use. */
    val serverGemini: Boolean get() = server?.features.orEmpty().contains("gemini")

    /** Basil Server, rather than grocy: Gemini goes through it, never straight from this device. */
    val basilServer: Boolean get() = server != null

    /** Products have a brand of their own (Basil Server); grocy has no such field. */
    val productBrand: Boolean get() = server?.features.orEmpty().contains("product_brand")

    /** Two products may share a name (Basil Server 0.8.38); grocy wants product names unique. */
    val duplicateNames: Boolean get() = server?.features.orEmpty().contains("duplicate_names")

    /** Leftover and Do Not Buy are product columns (Basil Server), not userfields as on grocy. */
    val productFlags: Boolean get() = server?.features.orEmpty().contains("product_flags")

    /**
     * Parent Product, a group's Expiration Strategy and a barcode's Auto Print Label are columns
     * (Basil Server), not userfields as on grocy.
     */
    val productFields: Boolean get() = server?.features.orEmpty().contains("product_fields")

    /**
     * A meal plan entry's Instructions, AI Generated and Picture are columns (Basil Server 0.8.42),
     * not userfields as on grocy.
     */
    val mealFields: Boolean get() = server?.features.orEmpty().contains("meal_fields")

    /** Basil Server says what an admin set for this user (/basil/me): scan-only, AI allowed. */
    val userOptions: Boolean get() = server?.features.orEmpty().contains("user_options")

    /** Each user's menu order, kept by the server so it follows them (Basil Server's /basil/me/nav). */
    val navOrder: Boolean get() = server?.features.orEmpty().contains("nav_order")

    /** The menu item each user opens on, kept by the server (Basil Server's /basil/me/start). */
    val startScreen: Boolean get() = server?.features.orEmpty().contains("start_screen")

    /** Each user's sort, Chores view and list views, kept by the server (Basil Server's /basil/me/views). */
    val viewPrefs: Boolean get() = server?.features.orEmpty().contains("view_prefs")

    /**
     * Recipes keep their instructions as steps (Basil Server's /basil/recipes/{id}/steps), and a meal
     * idea becomes a recipe with its ingredients matched to products (POST /basil/recipes).
     */
    val recipeSteps: Boolean get() = server?.features.orEmpty().contains("recipe_steps")
    // Ingredient amounts that look like the wrong unit, asked about (Basil Server's /basil/recipes/amount-checks)
    val recipeAmountChecks: Boolean get() = server?.features.orEmpty().contains("recipe_amount_checks")
    // Recipes people asked to have made, once each, until marked done on the plan (/basil/recipes/requests)
    val recipeRequests: Boolean get() = server?.features.orEmpty().contains("recipe_requests")
    // A recipe can have a public link anyone can open without signing in (/basil/recipes/{id}/share)
    val recipeShare: Boolean get() = server?.features.orEmpty().contains("recipe_share")
    // A recipe's ingredients linked to no product (/basil/recipes/{id}/text-ingredients); POST /basil/recipes
    // takes "create_products": false and keeps what no product matches as those
    val recipeTextIngredients: Boolean get() = server?.features.orEmpty().contains("recipe_text_ingredients")
    // The household's pantry staples for meal ideas and recipe import, one list for every app (/basil/pantry-staples)
    val pantryStaples: Boolean get() = server?.features.orEmpty().contains("pantry_staples")
    // A recipe's picture from a PDF's page: the largest photo on it (POST /basil/recipes/{id}/picture-from-pdf)
    val recipePdfPicture: Boolean get() = server?.features.orEmpty().contains("recipe_pdf_picture")
    // An admin may act as another user with the BASIL-ACT-AS header (ActAs)
    val actAs: Boolean get() = server?.features.orEmpty().contains(ActAs.FEATURE)

    /** A phone names its own API key after pairing (Basil Server's PUT /basil/me/key). */
    val keyNames: Boolean get() = server?.features.orEmpty().contains("key_names")

    /** Each user has a level per module (Basil Server's /basil/me/modules). */
    val moduleAccess: Boolean get() = server?.features.orEmpty().contains("module_access")

    /**
     * The Mine level, between View and Edit, on Chores and custom entities (Basil Server 0.8.39):
     * /basil/me/modules?mine=1 says "mine" where a user has it. Without it Mine reads as View.
     */
    val accessMine: Boolean get() = moduleAccess && server?.features.orEmpty().contains("access_mine")

    /** A custom field can have a scan button (Basil Server's userfields.scan_barcode). */
    val fieldScan: Boolean get() = server?.features.orEmpty().contains("field_scan")

    /** A custom field's code can be looked up to fill the others (userfields.lookup, /basil/lookup). */
    val fieldLookup: Boolean get() = server?.features.orEmpty().contains("field_lookup")

    /** The outside sources in use on the server, to credit in Attributions (/basil/attributions). */
    val attributions: Boolean get() = server?.features.orEmpty().contains("attributions")

    /** A custom field can be a Log, adding up entries with who and when (userfields.log, /basil/field-log). */
    val fieldLog: Boolean get() = server?.features.orEmpty().contains("field_log")

    /** A custom field can hold people: the ids of one or more users (type "user", /basil/userfields/{id}/as-people). */
    val userFields: Boolean get() = server?.features.orEmpty().contains("user_fields")

    /**
     * A custom entity's items carry codes of their own and print labels (Basil Server's
     * /basil/items/...: userentities.code_prefix, userfields.on_label, basil_code on each item).
     */
    val itemLabels: Boolean get() = server?.features.orEmpty().contains("item_labels")

    /** A custom entity's cards may leave out its items' codes (userentities.codes_on_cards). */
    val codesOnCards: Boolean get() = itemLabels && server?.features.orEmpty().contains("codes_on_cards")

    /** Figures over a period (Basil Server's /basil/dashboard), and a custom entity's Show on Dashboards. */
    val dashboards: Boolean get() = server?.features.orEmpty().contains("dashboards")

    /**
     * Gemini's short insights on a dashboard section (Basil Server's /basil/dashboard/insights): listed only
     * when the server has a Gemini key and this user is allowed AI.
     */
    val dashboardInsights: Boolean get() = server?.features.orEmpty().contains("dashboard_insights")

    /** A shopping list note can have a product group and a store (shopping_list.product_group_id and shopping_location_id). */
    val shoppingNoteDetails: Boolean get() = server?.features.orEmpty().contains("shopping_note_details")

    /** To review: new products waiting to be looked over (Basil Server's /basil/products/recent). */
    val productReview: Boolean get() = server?.features.orEmpty().contains("product_review")

    /** Share with Open Food Facts from To review: the server has an OFF account (Basil Server's /basil/off/products/{id}). */
    val offContribute: Boolean get() = server?.features.orEmpty().contains("off_contribute")

    /** Activity: what's happened across the household (Basil Server's /basil/activity, 0.8.32). */
    val activity: Boolean get() = server?.features.orEmpty().contains("activity")

    /** Activity can be filtered by who did something and on which device (user= and via=). */
    val activityFilters: Boolean get() = server?.features.orEmpty().contains("activity_filters")

    /** Activity's filters as a custom list's (0.8.50): several people and devices, none, days and words. */
    val activityFilters2: Boolean get() = server?.features.orEmpty().contains("activity_filters_2")
    // A purchase lowers or ticks its shopping list item, and undoing it puts the item back (sabourinj/Basil#40)
    val purchaseSettlesList: Boolean get() = server?.features.orEmpty().contains("purchase_settles_list")

    /** A chore can be paused for a stretch of days (Basil Server's chores.paused_from and paused_until). */
    val chorePause: Boolean get() = server?.features.orEmpty().contains("chore_pause")

    /** A meal period can stop being suggested on Plan (meal_plan_sections.suggest). */
    val mealSuggest: Boolean get() = server?.features.orEmpty().contains("meal_suggest")

    /** A custom list can turn its items' labels off (userentities.print_labels). */
    val labelSwitch: Boolean get() = itemLabels && server?.features.orEmpty().contains("label_switch")

    /**
     * How a barcode the server doesn't know is looked up: Basil Server asks the public catalogs
     * when its admin has that on, and otherwise it's added by hand; grocy has its own lookup.
     */
    val unknownBarcodeLookup: UnknownBarcodeLookup
        get() = when {
            server == null -> UnknownBarcodeLookup.GROCY
            "barcode_lookup" in server.features -> UnknownBarcodeLookup.BASIL
            else -> UnknownBarcodeLookup.OFF
        }
}

/** What Basil Server found about a barcode in Open Food Facts, Open Products Facts or UPCitemdb. */
@Serializable
data class CatalogHitDto(
    val source: String = "",
    val name: String = "",
    val brand: String = "",
    val categories: String = "",
    // "Package: 1 l" or "Size: 48 ct"
    val notes: String = "",
    @SerialName("image_url") val imageUrl: String = "",
)

/** Basil Server's /api/basil/attributions: the outside sources in use there, to credit. */
@Serializable
data class AttributionsDto(val attributions: List<AttributionDto> = emptyList())

@Serializable
data class AttributionDto(
    val id: String = "",
    val what: String = "",
    val who: String = "",
    val license: String = "",
    val url: String = "",
)

/** Basil Server's /api/basil/lookup: the databases a custom field's code can be looked up in. */
@Serializable
data class LookupSourcesDto(val sources: List<LookupSourceDto> = emptyList())

@Serializable
data class LookupSourceDto(
    val id: String = "",
    val name: String = "",
    val code: String = "",
    val hint: String = "",
    val attributes: List<LookupAttributeDto> = emptyList(),
)

@Serializable
data class LookupAttributeDto(val id: String = "", val name: String = "", val type: String = "text")

/** Basil Server's /api/basil/lookup/{source}/{code}: what the database knew, by attribute id. */
@Serializable
data class LookupResultDto(
    val source: String = "",
    val code: String = "",
    @SerialName("found_in") val foundIn: String = "",
    val values: Map<String, String?> = emptyMap(),
    // TMDB's logo and notice, when the answer uses its data (its terms ask for them)
    val attribution: LookupAttributionDto? = null,
)

@Serializable
data class LookupAttributionDto(val name: String = "", val notice: String = "", val logo: String = "", val url: String = "")

/** Basil Server's /api/basil/me: Scan only for this user, and whether AI is allowed at all. */
@Serializable
data class BasilMeDto(
    @SerialName("scan_only") val scanOnly: Boolean = false,
    @SerialName("ai_allowed") val aiAllowed: Boolean = true,
)

/** Basil Server's /api/basil/me/nav: this user's menu order, [] for the default. */
@Serializable
data class BasilNavDto(val items: List<String> = emptyList())

/** Basil Server's /api/basil/me/start: the menu item this user opens on, null for the default. */
@Serializable
data class BasilStartDto(val screen: String? = null)

@Serializable
data class BasilServerInfoDto(
    val name: String? = null,
    val version: String? = null,
    val features: List<String> = emptyList(),
)

@Serializable
data class GrocyVersionDto(
    @SerialName("Version") val version: String? = null,
    @SerialName("ReleaseDate") val releaseDate: String? = null,
)

@Serializable
data class GrocyLocationDto(
    val id: GrocyInt = 0,
    val name: String = "",
    val description: String? = null,
    // 1 for a freezer: stock put here gets the product's days-after-freezing
    @SerialName("is_freezer") val isFreezer: GrocyIntOrNull = null,
)

@Serializable
data class GrocyProductGroupDto(
    val id: GrocyInt = 0,
    val name: String = "",
    val description: String? = null,
    // Basil's expiration_strategy userfield lives here on grocy
    val userfields: GrocyFieldsOrNull = null,
    // Basil Server's own column for it
    @SerialName("expiration_strategy") val expirationStrategyColumn: String? = null,
) {
    /** How a scan-in gets its due date: the column on Basil Server, the userfield on grocy; null when unset. */
    val expirationStrategy: String?
        get() = expirationStrategyColumn ?: userfields?.get(EXPIRATION_STRATEGY) as? String

    companion object {
        const val EXPIRATION_STRATEGY = "expiration_strategy"
    }
}

@Serializable
data class GrocyQuantityUnitDto(
    val id: GrocyInt = 0,
    val name: String = "",
    @SerialName("name_plural") val namePlural: String? = null,
    // Settings shows and edits it, as Basil Web does (HTML on grocy)
    val description: String? = null,
)

@Serializable
data class GrocyProductDto(
    val id: GrocyInt = 0,
    val name: String = "",
    val description: String? = null,
    @SerialName("location_id") val locationId: GrocyIntOrNull = null,
    @SerialName("product_group_id") val productGroupId: GrocyIntOrNull = null,
    @SerialName("qu_id_stock") val quIdStock: GrocyIntOrNull = null,
    @SerialName("qu_id_purchase") val quIdPurchase: GrocyIntOrNull = null,
    @SerialName("qu_id_consume") val quIdConsume: GrocyIntOrNull = null,
    @SerialName("qu_id_price") val quIdPrice: GrocyIntOrNull = null,
    @SerialName("min_stock_amount") val minStockAmount: GrocyDoubleOrNull = null,
    @SerialName("default_best_before_days") val defaultBestBeforeDays: GrocyIntOrNull = null,
    @SerialName("default_best_before_days_after_open") val defaultBestBeforeDaysAfterOpen: GrocyIntOrNull = null,
    @SerialName("default_best_before_days_after_freezing") val defaultBestBeforeDaysAfterFreezing: GrocyIntOrNull = null,
    @SerialName("default_best_before_days_after_thawing") val defaultBestBeforeDaysAfterThawing: GrocyIntOrNull = null,
    @SerialName("due_type") val dueType: GrocyIntOrNull = null,
    @SerialName("should_not_be_frozen") val shouldNotBeFrozen: GrocyIntOrNull = null,
    @SerialName("default_consume_location_id") val defaultConsumeLocationId: GrocyIntOrNull = null,
    @SerialName("move_on_open") val moveOnOpen: GrocyIntOrNull = null,
    @SerialName("picture_file_name") val pictureFileName: String? = null,
    @SerialName("row_created_timestamp") val rowCreatedTimestamp: String? = null,
    val userfields: GrocyFieldsOrNull = null,
    @SerialName("shopping_location_id") val shoppingLocationId: GrocyIntOrNull = null,
    @SerialName("parent_product_id") val parentProductId: GrocyIntOrNull = null,
    @SerialName("no_own_stock") val noOwnStock: GrocyIntOrNull = null,
    @SerialName("qu_factor_purchase_to_stock") val quFactorPurchaseToStock: GrocyDoubleOrNull = null,
    @SerialName("default_price") val defaultPrice: GrocyDoubleOrNull = null,
    @SerialName("is_parent") val isParent: GrocyIntOrNull = null,
    // 0 when archived in Grocy; absent counts as active
    val active: GrocyIntOrNull = null,
    // Basil Server's own columns (grocy has none of them, and kept the flags in userfields)
    val brand: String? = null,
    @SerialName("leftover") val leftoverColumn: GrocyIntOrNull = null,
    @SerialName("do_not_buy") val doNotBuyColumn: GrocyIntOrNull = null,
    @SerialName("parent_product") val parentProductColumn: GrocyIntOrNull = null,
) {
    /** Not archived in Grocy (active = 0). */
    val isActive: Boolean get() = active != 0

    /** Whether the server keeps Leftover and Do Not Buy in columns of their own (Basil Server). */
    val hasFlagColumns: Boolean get() = leftoverColumn != null || doNotBuyColumn != null

    private fun column(flag: ProductFlag): Int? = when (flag) {
        ProductFlag.LEFTOVER -> leftoverColumn
        ProductFlag.DO_NOT_BUY -> doNotBuyColumn
        ProductFlag.PARENT_PRODUCT -> parentProductColumn
    }

    /**
     * Whether this server keeps [flag] in a column of its own. Each is asked on its own: a Basil
     * Server from before Parent Product's column (migration 9009) still has the other two.
     */
    fun hasColumn(flag: ProductFlag): Boolean = column(flag) != null

    /** A Basil product flag: its column on Basil Server, its checkbox userfield on grocy. */
    fun isFlagged(flag: ProductFlag): Boolean =
        column(flag)?.let { it != 0 } ?: GrocyMapper.parseBooleanUserfield(userfields, flag.key)
}

/** Basil's yes/no marks on a product. The column on Basil Server and the userfield on grocy share [key]. */
enum class ProductFlag(val key: String) {
    LEFTOVER("leftover"),
    DO_NOT_BUY("do_not_buy"),
    // A generic parent Basil made to group others; hidden from the Inventory list
    PARENT_PRODUCT("parent_product"),
}

@Serializable
data class GrocyProductBarcodeDto(
    val id: GrocyInt = 0,
    @SerialName("product_id") val productId: GrocyInt = 0,
    val barcode: String = "",
    val amount: GrocyDoubleOrNull = null,
    val note: String? = null,
    // The unit [amount] is in; null for the product's stock unit
    @SerialName("qu_id") val quId: GrocyIntOrNull = null,
    // Basil's auto_print_label userfield lives here on grocy (one barcode read on its own carries them)
    val userfields: GrocyFieldsOrNull = null,
    // Basil Server's own column for it
    @SerialName("auto_print_label") val autoPrintLabelColumn: GrocyIntOrNull = null,
) {
    /** A label prints whenever this barcode is scanned in: the column on Basil Server, the userfield on grocy. */
    val autoPrintLabel: Boolean
        get() = autoPrintLabelColumn?.let { it != 0 } ?: GrocyMapper.parseBooleanUserfield(userfields, AUTO_PRINT_LABEL)

    companion object {
        const val AUTO_PRINT_LABEL = "auto_print_label"
    }
}

@Serializable
data class GrocyStockEntryDto(
    @SerialName("product_id") val productId: GrocyInt = 0,
    val amount: GrocyDoubleOrNull = null,
    @SerialName("amount_aggregated") val amountAggregated: GrocyDoubleOrNull = null,
    @SerialName("best_before_date") val bestBeforeDate: String? = null,
    val product: GrocyProductDto? = null,
)

// One stock entry of a product: its numeric id prints its label
@Serializable
data class GrocyProductStockEntryDto(
    val id: GrocyInt = 0,
    val amount: GrocyDoubleOrNull = null,
    @SerialName("best_before_date") val bestBeforeDate: String? = null,
    val open: GrocyIntOrNull = null,
    @SerialName("location_id") val locationId: GrocyIntOrNull = null,
    @SerialName("stock_id") val stockId: String? = null,
    @SerialName("purchased_date") val purchasedDate: String? = null,
    @SerialName("opened_date") val openedDate: String? = null,
    val price: GrocyDoubleOrNull = null,
    @SerialName("shopping_location_id") val shoppingLocationId: GrocyIntOrNull = null,
    val note: String? = null,
)

// One booking an add or consume made. Every booking of one call shares a
// transaction_id; undoing it reverts them all.
@Serializable
data class GrocyStockLogEntryDto(
    val id: GrocyInt = 0,
    @SerialName("product_id") val productId: GrocyInt = 0,
    val amount: GrocyDouble = 0.0,
    @SerialName("best_before_date") val bestBeforeDate: String? = null,
    @SerialName("stock_id") val stockId: String? = null,
    @SerialName("transaction_id") val transactionId: String? = null,
    // Where the booking happened (which location a consume came from)
    @SerialName("location_id") val locationId: GrocyIntOrNull = null,
)

@Serializable
data class GrocyLocationStockEntryDto(
    val id: GrocyInt = 0,
    @SerialName("product_id") val productId: GrocyInt = 0,
    val amount: GrocyDoubleOrNull = null,
    @SerialName("location_id") val locationId: GrocyIntOrNull = null,
    @SerialName("stock_id") val stockId: String? = null,
    @SerialName("best_before_date") val bestBeforeDate: String? = null,
    @SerialName("purchased_date") val purchasedDate: String? = null,
    // 1 once opened in Grocy
    val open: GrocyIntOrNull = null,
)

@Serializable
data class GrocyStockProductDetailsDto(
    val product: GrocyProductDto? = null,
    @SerialName("stock_amount") val stockAmount: GrocyDoubleOrNull = null,
    @SerialName("stock_amount_aggregated") val stockAmountAggregated: GrocyDoubleOrNull = null,
    @SerialName("last_price") val lastPrice: GrocyDoubleOrNull = null,
    val barcode: GrocyProductBarcodeDto? = null,
    @SerialName("quantity_unit_stock") val quantityUnitStock: GrocyQuantityUnitDto? = null,
    val location: GrocyLocationDto? = null,
    @SerialName("product_barcodes") val productBarcodes: List<GrocyProductBarcodeDto>? = null,
)

@Serializable
data class GrocyStockAddRequest(
    val amount: GrocyDouble,
    @SerialName("best_before_date") val bestBeforeDate: String? = null,
    val price: GrocyDoubleOrNull = null,
    @SerialName("transaction_type") val transactionType: String? = null,
    @SerialName("location_id") val locationId: GrocyIntOrNull = null,
    val note: String? = null,
    // The day it was bought, for a purchase made offline and sent later (null: today, as the server has it)
    @SerialName("purchased_date") val purchasedDate: String? = null,
)

@Serializable
data class GrocyStockConsumeRequest(
    val amount: GrocyDouble,
    @SerialName("transaction_type") val transactionType: String? = "consume",
    val spoiled: Boolean = false,
    @SerialName("location_id") val locationId: GrocyIntOrNull = null,
    @SerialName("allow_subproduct_substitution") val allowSubproductSubstitution: Boolean? = null,
    // One stock entry, by its stock_id: the one a scanned stock entry label names
    @SerialName("stock_entry_id") val stockEntryId: String? = null,
)

@Serializable
data class GrocyStockInventoryRequest(
    @SerialName("new_amount") val newAmount: GrocyDouble,
    @SerialName("best_before_date") val bestBeforeDate: String? = null,
    @SerialName("location_id") val locationId: GrocyIntOrNull = null,
    val note: String? = null,
)

@Serializable
data class GrocyStockTransferRequest(
    val amount: GrocyDouble,
    @SerialName("location_id_from") val locationIdFrom: GrocyIntOrNull,
    @SerialName("location_id_to") val locationIdTo: GrocyInt,
    @SerialName("stock_entry_id") val stockEntryId: String? = null,
)

@Serializable
data class GrocyStockOpenRequest(
    val amount: GrocyDouble = 1.0,
    // A stock entry's stock_id, to open that one rather than the one Grocy picks
    @SerialName("stock_entry_id") val stockEntryId: String? = null,
)

@Serializable
data class GrocyCreateLocationRequest(
    val name: String,
    val description: String? = null,
)

@Serializable
data class GrocyCreateProductGroupRequest(
    val name: String,
    val description: String? = null,
)

@Serializable
data class GrocyUpsertProductRequest(
    val name: String,
    val description: String? = null,
    @SerialName("location_id") val locationId: GrocyInt,
    @SerialName("product_group_id") val productGroupId: GrocyIntOrNull = null,
    @SerialName("qu_id_purchase") val quIdPurchase: GrocyInt,
    @SerialName("qu_id_stock") val quIdStock: GrocyInt,
    @SerialName("qu_id_consume") val quIdConsume: GrocyIntOrNull = null,
    @SerialName("qu_id_price") val quIdPrice: GrocyIntOrNull = null,
    @SerialName("min_stock_amount") val minStockAmount: GrocyDouble = 0.0,
)

@Serializable
data class GrocyCreateBarcodeRequest(
    @SerialName("product_id") val productId: GrocyInt,
    val barcode: String,
    val amount: GrocyDouble = 1.0,
    val note: String? = null,
)

@Serializable
data class GrocyCreatedObjectResponse(
    @SerialName("created_object_id") val createdObjectId: GrocyIntOrNull = null,
)

// Meal planner: one entry is a recipe, a product or a note on a day
@Serializable
data class GrocyMealPlanEntryDto(
    val id: GrocyInt = 0,
    val day: String = "",
    val type: String? = null,
    @SerialName("recipe_id") val recipeId: GrocyIntOrNull = null,
    @SerialName("recipe_servings") val recipeServings: GrocyDoubleOrNull = null,
    val note: String? = null,
    @SerialName("product_id") val productId: GrocyIntOrNull = null,
    @SerialName("product_amount") val productAmount: GrocyDoubleOrNull = null,
    @SerialName("product_qu_id") val productQuId: GrocyIntOrNull = null,
    @SerialName("section_id") val sectionId: GrocyIntOrNull = null,
    val done: GrocyIntOrNull = null,
    // Grocy adds the entry's userfields, e.g. Basil's instructions and picture
    val userfields: GrocyFieldsOrNull = null,
    // Basil Server's own columns for those (null on grocy, which keeps them in the userfields)
    val instructions: String? = null,
    @SerialName("ai_generated") val aiGeneratedColumn: GrocyIntOrNull = null,
    // A file in the userfiles group, by its plain name
    @SerialName("picture_file_name") val pictureFileName: String? = null,
    // Basil Server's: a meal from the school's menu, which stays on its day (null on grocy)
    @SerialName("basil_school") val basilSchool: Boolean? = null,
    // Basil Server's: a school meal's school's users, and whether each is having it
    @SerialName("basil_school_kids") val basilSchoolKids: List<SchoolKidDto>? = null,
)

@Serializable
data class SchoolKidDto(
    val id: GrocyInt = 0,
    val name: String = "",
    val on: Boolean = true,
)

/** Basil Server's PUT /api/basil/school-meals/{id}/kids: who's having a school meal. */
@Serializable
data class SchoolKidsRequest(val kids: List<Int>)

/** Basil Server's /api/basil/field-log/{entity}: a custom entity's log fields, its people and their entries. */
@Serializable
data class FieldLogDto(
    val people: List<FieldLogPersonDto> = emptyList(),
    val entries: List<FieldLogEntryDto> = emptyList(),
    val me: Int? = null,
    // Basil Server 0.8.11: whether the caller manages the list, so logs for others; older servers leave it out
    val manage: Boolean = true,
)

/** Basil Server's /api/basil/userfields/{id}/as-people: items that would keep someone, and names that match no one. */
@Serializable
data class PeoplePreviewDto(val kept: Int = 0, val unmatched: List<String> = emptyList())

@Serializable
data class FieldLogPersonDto(val id: Int, val name: String = "")

@Serializable
data class FieldLogEntryDto(
    val id: Int,
    @SerialName("field_id") val fieldId: Int,
    @SerialName("object_id") val objectId: String,
    @SerialName("user_id") val userId: Int? = null,
    val amount: Double,
    val at: String = "",
    val note: String? = null,
)

@Serializable
data class FieldLogAddRequest(
    @SerialName("field_id") val fieldId: Int,
    @SerialName("object_id") val objectId: Int,
    @SerialName("user_id") val userId: Int?,
    val amount: Double,
)

@Serializable
data class FieldLogAddedDto(val entry: FieldLogEntryDto, val total: Double)

@Serializable
data class FieldLogRemovedDto(@SerialName("object_id") val objectId: String = "", val total: Double = 0.0)

/** Basil Server's /api/basil/dashboard: figures over a period, each beside the period before (Dashboards). */
@Serializable
data class DashboardDto(
    val days: Int = 30,
    val from: String = "",
    val to: String = "",
    val buckets: List<DashboardBucketDto> = emptyList(),
    val currency: String = "USD",
    val sections: List<DashboardSectionDto> = emptyList(),
)

@Serializable
data class DashboardBucketDto(val start: String = "", val end: String = "", val label: String = "")

@Serializable
data class DashboardSectionDto(
    val key: String = "",
    val title: String = "",
    @SerialName("entity_id") val entityId: Int? = null,
    val kpis: List<DashboardKpiDto> = emptyList(),
    val charts: List<DashboardChartDto> = emptyList(),
)

@Serializable
data class DashboardKpiDto(
    val key: String = "",
    val label: String = "",
    val kind: String = "count",
    val value: Double? = null,
    val previous: Double? = null,
    val better: String? = null,
    val unit: String? = null,
    val detail: String? = null,
)

@Serializable
data class DashboardChartDto(
    val key: String = "",
    val title: String = "",
    val type: String = "bars",
    val kind: String = "count",
    val unit: String? = null,
    val series: List<DashboardSeriesDto>? = null,
    val rows: List<DashboardRowDto>? = null,
)

@Serializable
data class DashboardSeriesDto(val label: String = "", val values: List<Double> = emptyList())

@Serializable
data class DashboardRowDto(val label: String = "", val value: Double = 0.0)

/** Basil Server's /api/basil/dashboard/insights: what Gemini made of one section's figures. */
@Serializable
data class DashboardInsightsDto(
    val section: String = "",
    val days: Int? = null,
    val from: String? = null,
    val to: String? = null,
    val insights: List<DashboardInsightDto> = emptyList(),
    val model: String? = null,
    @SerialName("generated_at") val generatedAt: String? = null,
    val cached: Boolean = false,
)

@Serializable
data class DashboardInsightDto(val tone: String? = null, val text: String = "")

/** Basil Server's /api/basil/school-meals/hidden: school meals hidden for their day, to show again. */
@Serializable
data class HiddenSchoolMealsDto(val meals: List<HiddenSchoolMealDto> = emptyList())

@Serializable
data class HiddenSchoolMealDto(
    val day: String = "",
    @SerialName("section_id") val sectionId: GrocyIntOrNull = null,
    val note: String = "",
)

@Serializable
data class ShowSchoolMealRequest(
    val day: String,
    @SerialName("section_id") val sectionId: Int,
)

// A note on a day of the meal planner, in a section or none
@Serializable
data class GrocyMealPlanNoteRequest(
    val day: String,
    val note: String,
    val type: String = "note",
    @SerialName("section_id") val sectionId: GrocyIntOrNull = null,
    // A planned leftover's product: its picture, and Basil Server marks the meal done when it's eaten
    @SerialName("product_id") val productId: GrocyIntOrNull = null,
    // Basil Server's columns for a meal idea's steps, AI mark and picture; left out (null) for grocy
    val instructions: String? = null,
    @SerialName("ai_generated") val aiGenerated: GrocyIntOrNull = null,
    @SerialName("picture_file_name") val pictureFileName: String? = null,
)

// A userfield's definition: which entity it's on and its name there
@Serializable
data class GrocyUserfieldDto(
    val id: GrocyInt = 0,
    val name: String = "",
    val entity: String = "",
    val caption: String? = null,
    // text-single-line, number-decimal, date, checkbox, preset-list, image...
    val type: String? = null,
    @SerialName("sort_number") val sortNumber: GrocyIntOrNull = null,
    @SerialName("input_required") val inputRequired: GrocyIntOrNull = null,
    @SerialName("default_value") val defaultValue: String? = null,
    // A preset list's options, one per line
    val config: String? = null,
    // Basil Server only: 1 when a scan button fills it, and the lookup its code fills the others with
    @SerialName("scan_barcode") val scanBarcode: GrocyIntOrNull = null,
    val lookup: JsonElement? = null,
    // Basil Server only (item_labels): 1 when it prints on the item's label
    @SerialName("on_label") val onLabel: GrocyIntOrNull = null,
    // Grocy's "Show as column in tables", which Basil words as "Show on cards"; missing, it shows
    @SerialName("show_as_column_in_tables") val showAsColumnInTables: GrocyIntOrNull = null,
    // Basil Server only (field_log): {"unit", "step"} on a Log field
    val log: JsonElement? = null,
)

/** One of Grocy's custom entities: a list of your own, like a library, with userfields as its fields. */
@Serializable
data class GrocyUserEntityDto(
    val id: GrocyInt = 0,
    val name: String = "",
    val caption: String? = null,
    val description: String? = null,
    @SerialName("show_in_sidebar_menu") val showInSidebarMenu: GrocyIntOrNull = null,
    // Basil Server only (item_labels): new items are numbered PREFIX-0001 on, from code_next
    @SerialName("code_prefix") val codePrefix: String? = null,
    @SerialName("code_next") val codeNext: GrocyIntOrNull = null,
    // Basil Server only (migration 9018): 0 when its cards leave out the items' codes
    @SerialName("codes_on_cards") val codesOnCards: GrocyIntOrNull = null,
    // Basil Server only (migration 9028): 1 when Dashboards shows it
    @SerialName("show_on_dashboard") val showOnDashboard: GrocyIntOrNull = null,
    // Basil Server (migration 9027): 0 when its items don't print labels
    @SerialName("print_labels") val printLabels: GrocyIntOrNull = null,
    // Its icon, a Font Awesome class ("fa-solid fa-book") that Grocy draws and Basil reads (ListIcons)
    @SerialName("icon_css_class") val iconCssClass: String? = null,
)

/** Who is signed in to Basil Server; [isAdmin] may add custom entities. */
@Serializable
data class BasilAdminMeDto(
    @SerialName("is_admin") val isAdmin: Boolean = false,
    val user: BasilPublicUserDto? = null,
    // The admin behind an Act as, or null
    @SerialName("acting_by") val actingBy: BasilPublicUserDto? = null,
    // The address its admin set for the server, which its admin page and phones use
    @SerialName("public_url") val publicUrl: String? = null,
)

@Serializable
data class BasilPublicUserDto(
    val id: GrocyInt = 0,
    val username: String? = null,
    @SerialName("first_name") val firstName: String? = null,
    @SerialName("last_name") val lastName: String? = null,
    @SerialName("display_name") val displayName: String? = null,
)

/** One of Basil Server's API keys, without its secret: [preview] is "****" and its last four characters. */
@Serializable
data class BasilApiKeyDto(
    val id: GrocyInt = 0,
    val description: String? = null,
    @SerialName("user_id") val userId: GrocyInt = 0,
    @SerialName("key_type") val keyType: String = "default",
    @SerialName("last_used") val lastUsed: String? = null,
    @SerialName("api_key_preview") val preview: String = "",
)

/** A row of Grocy's quantity_unit_conversions: 1 [fromQuId] is [factor] [toQuId], for one product or (null) every one. */
@Serializable
data class GrocyQuantityUnitConversionDto(
    val id: GrocyInt = 0,
    @SerialName("product_id") val productId: GrocyIntOrNull = null,
    @SerialName("from_qu_id") val fromQuId: GrocyInt = 0,
    @SerialName("to_qu_id") val toQuId: GrocyInt = 0,
    val factor: GrocyDoubleOrNull = null,
)

@Serializable
data class GrocyUserObjectCreateRequest(
    @SerialName("userentity_id") val userentityId: GrocyInt,
)

@Serializable
data class GrocyMealPlanSectionDto(
    val id: GrocyInt = 0,
    // Grocy leaves some blank, e.g. its built-in sections and meal plan helper recipes
    val name: String? = null,
    @SerialName("sort_number") val sortNumber: GrocyIntOrNull = null,
    @SerialName("time_info") val timeInfo: String? = null,
    // Basil Server (migration 9027): 0 when Plan doesn't offer to fill it; grocy has no such column
    val suggest: GrocyIntOrNull = null,
)

@Serializable
data class GrocyRecipeDto(
    val id: GrocyInt = 0,
    // Grocy leaves some blank, e.g. its built-in sections and meal plan helper recipes
    val name: String? = null,
    @SerialName("picture_file_name") val pictureFileName: String? = null,
    @SerialName("base_servings") val baseServings: GrocyDoubleOrNull = null,
    // What the ingredients, cooking and missing ones are scaled to
    @SerialName("desired_servings") val desiredServings: GrocyDoubleOrNull = null,
    // The instructions, as HTML
    val description: String? = null,
    // "normal" for a recipe; Grocy keeps meal plan days and weeks as recipes too
    val type: String? = null,
)

@Serializable
data class GrocyRecipeFulfillmentDto(
    @SerialName("recipe_id") val recipeId: GrocyInt = 0,
    @SerialName("need_fulfilled") val needFulfilled: GrocyIntOrNull = null,
    // Everything is in stock or on the shopping list
    @SerialName("need_fulfilled_with_shopping_list") val needFulfilledWithShoppingList: GrocyIntOrNull = null,
    @SerialName("missing_products_count") val missingProductsCount: GrocyIntOrNull = null,
    // At last prices, for the desired servings
    val costs: GrocyDoubleOrNull = null,
    // Higher when ingredients are due soon
    @SerialName("due_score") val dueScore: GrocyDoubleOrNull = null,
    // Null for a recipe with no ingredients yet; left out by an older cache or server
    @SerialName("product_names_comma_separated") val productNames: String? = NOT_SENT,
) {
    /** Grocy calls a recipe with no ingredients fulfilled, though there's nothing to have in stock. */
    val hasIngredients: Boolean get() = !productNames.isNullOrBlank()

    companion object {
        const val NOT_SENT = "?"
    }
}

/** One ingredient of a recipe with what stock has of it (Grocy's recipes_pos_resolved). */
@Serializable
data class GrocyRecipeIngredientDto(
    val id: GrocyInt = 0,
    @SerialName("recipe_id") val recipeId: GrocyInt = 0,
    @SerialName("product_id") val productId: GrocyIntOrNull = null,
    // In the product's stock unit, scaled to the recipe's desired servings
    @SerialName("recipe_amount") val recipeAmount: GrocyDoubleOrNull = null,
    // The unit the recipe gives it in
    @SerialName("qu_id") val quId: GrocyIntOrNull = null,
    // Free text instead of an amount, e.g. "a pinch"
    @SerialName("recipe_variable_amount") val variableAmount: String? = null,
    @SerialName("stock_amount") val stockAmount: GrocyDoubleOrNull = null,
    @SerialName("need_fulfilled") val needFulfilled: GrocyIntOrNull = null,
    @SerialName("need_fulfilled_with_shopping_list") val needFulfilledWithShoppingList: GrocyIntOrNull = null,
    @SerialName("missing_amount") val missingAmount: GrocyDoubleOrNull = null,
    @SerialName("amount_on_shopping_list") val amountOnShoppingList: GrocyDoubleOrNull = null,
    val note: String? = null,
    @SerialName("ingredient_group") val ingredientGroup: String? = null,
    @SerialName("product_name") val productName: String? = null,
)

/** How many of one unit make one of another, for a product (Grocy's quantity_unit_conversions_resolved). */
@Serializable
data class GrocyUnitConversionDto(
    @SerialName("product_id") val productId: GrocyIntOrNull = null,
    @SerialName("from_qu_id") val fromQuId: GrocyInt = 0,
    @SerialName("to_qu_id") val toQuId: GrocyInt = 0,
    val factor: GrocyDoubleOrNull = null,
)

/**
 * Basil Server's /api/basil/recipes/amount-checks: an ingredient whose amount, in its product's stock unit,
 * likely means a count of something smaller. "piece": the product has a unit for one piece ([fixQuId]), so
 * 2 Packs of eggs likely means 2 eggs; "bulk": 2 or more Bags or Loaves of a product with no such unit.
 */
@Serializable
data class BasilAmountCheckDto(
    @SerialName("recipe_pos_id") val recipePosId: Int,
    @SerialName("recipe_id") val recipeId: Int,
    @SerialName("product_id") val productId: Int? = null,
    val kind: String = "",
    // The number as stored, in [quId] (the stock unit)
    val amount: Double = 0.0,
    @SerialName("qu_id") val quId: Int? = null,
    @SerialName("fix_qu_id") val fixQuId: Int? = null,
)

@Serializable
data class BasilAmountChecksDto(val checks: List<BasilAmountCheckDto> = emptyList())

/** Basil Server's recipe requests: how many asked for a recipe, who else did, and whether the caller did. */
@Serializable
data class BasilRecipeRequestDto(
    @SerialName("recipe_id") val recipeId: Int,
    val count: Int = 0,
    val mine: Boolean = false,
    val by: List<String> = emptyList(),
)

/** Basil Server's /api/basil/recipes/{id}/share: the recipe's public link, if it has one. */
@Serializable
data class BasilRecipeShareDto(
    val shared: Boolean = false,
    val token: String? = null,
    val path: String? = null,
    val url: String? = null,
)

/** Basil Server's /api/basil/activity: a page of what's happened across the household, newest first. */
@Serializable
data class ActivityDto(
    val sources: List<ActivitySourceDto> = emptyList(),
    val items: List<ActivityItemDto> = emptyList(),
    // Pass as before for the page after this one; null on the last
    val next: String? = null,
    // How many new products wait on To review, for someone with Manage on Stock; null for anyone else
    val waiting: Int? = null,
    // activity_filters(_2): who can be picked (people first, then service accounts) and the devices ("Basil Web",
    // "Basil Capture · Kitchen", an API key's name, "School menus")
    val people: List<ActivityPersonDto> = emptyList(),
    val devices: List<String> = emptyList(),
)

/** Someone Activity can be filtered by: a person or a service account. */
@Serializable
data class ActivityPersonDto(val id: Int, val name: String = "")

/** A source the caller may see: products, stock, shopping, recipes, meal_plan, chores, entity:{id}, admin. */
@Serializable
data class ActivitySourceDto(val id: String, val label: String = "")

@Serializable
data class ActivityItemDto(
    val id: String,
    val source: String = "",
    // "YYYY-MM-DD HH:MM:SS", server time
    val at: String = "",
    // "Added Milk", "Did Take out the trash", "Signed in"
    val text: String = "",
    // "2 Pieces · Fridge", "For Fri, Dec 26 · Dinner"
    val detail: String? = null,
    @SerialName("user_id") val userId: Int? = null,
    @SerialName("user_name") val userName: String? = null,
    // "Basil Capture · Kitchen", "Basil Web", an API key's name
    val via: String? = null,
    val undone: Boolean = false,
    @SerialName("needs_review") val needsReview: Boolean? = null,
    @SerialName("product_id") val productId: Int? = null,
    // Stock only (Basil Server 0.8.45): the transaction Undo takes back
    @SerialName("transaction_id") val transactionId: String? = null,
    @SerialName("recipe_id") val recipeId: Int? = null,
)

/** Basil Server's /api/basil/products/recent: To review, the products waiting to be looked over. */
@Serializable
data class RecentProductsDto(val count: Int = 0, val items: List<RecentProductDto> = emptyList())

@Serializable
data class RecentProductDto(
    val id: Int,
    val name: String = "",
    val brand: String? = null,
    @SerialName("product_group_id") val productGroupId: Int? = null,
    @SerialName("location_id") val locationId: Int? = null,
    @SerialName("picture_file_name") val pictureFileName: String? = null,
    val active: Boolean = true,
    // When it was made, "YYYY-MM-DD HH:MM:SS" in the server's time
    val created: String = "",
    @SerialName("created_by") val createdBy: Int? = null,
    @SerialName("created_by_name") val createdByName: String? = null,
    // How they were connected: "Basil Capture · Kitchen", a phone's key name, "Basil Web"
    @SerialName("created_via") val createdVia: String? = null,
)

@Serializable
data class RecentCountDto(val count: Int = 0)

@Serializable
data class ProductsReviewedRequest(@SerialName("product_ids") val productIds: List<Int>)

@Serializable
data class ProductsReviewedDto(val reviewed: Int = 0, val count: Int = 0)

/**
 * Basil Server's /api/basil/off/products/{id}: what Open Food Facts has for a product's barcodes, and what
 * Basil would fill (feature "off_contribute").
 */
@Serializable
data class OffPreviewDto(
    @SerialName("product_id") val productId: Int = 0,
    val name: String? = null,
    val server: String = "",
    val prefill: OffFieldsDto = OffFieldsDto(),
    val barcodes: List<OffBarcodeDto> = emptyList(),
    val offer: Boolean = false,
)

@Serializable
data class OffFieldsDto(
    @SerialName("product_name") val productName: String? = null,
    val brands: String? = null,
    val quantity: String? = null,
)

@Serializable
data class OffProductStateDto(
    val fields: Map<String, String?> = emptyMap(),
    val images: Map<String, Boolean> = emptyMap(),
)

@Serializable
data class OffContributionDto(
    val id: Int = 0,
    val status: String = "",
    val created: String = "",
    @SerialName("created_by_name") val createdByName: String? = null,
    val error: String? = null,
)

@Serializable
data class OffBarcodeDto(
    val barcode: String,
    val reachable: Boolean = true,
    val error: String? = null,
    val known: Boolean? = null,
    val off: OffProductStateDto? = null,
    @SerialName("missing_fields") val missingFields: List<String> = emptyList(),
    @SerialName("missing_images") val missingImages: List<String> = emptyList(),
    @SerialName("would_fill") val wouldFill: Map<String, String> = emptyMap(),
    val contributions: List<OffContributionDto> = emptyList(),
    val declined: Boolean = false,
    val offer: Boolean = false,
)

/** What POST /api/basil/off/products/{id} answers. */
@Serializable
data class OffSentDto(
    val status: String = "",
    val barcode: String = "",
    val created: Boolean = false,
    val images: List<String> = emptyList(),
    val skipped: List<String> = emptyList(),
    val error: String? = null,
)

@Serializable
data class BasilRecipeRequestsDto(val requests: List<BasilRecipeRequestDto> = emptyList())

/** Basil Server's /api/basil/recipes/{id}/steps: a recipe's instructions as steps. */
@Serializable
data class BasilRecipeStepsDto(
    val steps: List<String> = emptyList(),
    // Basil's saved steps; false when read from the description
    val saved: Boolean = false,
)

/** One ingredient of a meal idea for Basil Server's POST /api/basil/recipes. */
@Serializable
data class BasilIdeaIngredientDto(
    val name: String,
    val amount: Double? = null,
    val unit: String = "",
    @SerialName("stock_item") val stockItem: String = "",
    // stock, staple or buy
    val from: String = "stock",
    // The rest of the recipe's line: "finely chopped"
    val note: String = "",
)

/** A meal idea to make into a recipe (Basil Server's POST /api/basil/recipes). */
@Serializable
data class BasilRecipeFromIdeaDto(
    val name: String,
    val servings: Double,
    val steps: List<String>,
    val ingredients: List<BasilIdeaIngredientDto>,
    // false (recipe_text_ingredients): make no products, and keep what none matches as text-only; null isn't sent
    @SerialName("create_products") val createProducts: Boolean? = null,
)

@Serializable
data class BasilMadeIngredientDto(
    val name: String = "",
    @SerialName("product_id") val productId: Int? = null,
    @SerialName("product_name") val productName: String? = null,
    // A new product was made for it
    val created: Boolean = false,
    // Left out: a pantry staple no product matches
    val skipped: Boolean = false,
    // Kept as a text-only ingredient, linked to no product (create_products false)
    val text: Boolean = false,
)

/** One of Basil Server's /api/basil/recipes/{id}/text-ingredients: an ingredient linked to no product. */
@Serializable
data class BasilTextIngredientDto(
    val name: String = "",
    @SerialName("amount_text") val amountText: String? = null,
    val note: String? = null,
)

/** Basil Server's POST /api/basil/recipes/{id}/picture-from-pdf: the recipe's picture now. */
@Serializable
data class BasilRecipePictureDto(@SerialName("picture_file_name") val pictureFileName: String? = null)

/** Basil Server's /api/basil/pantry-staples: the household's pantry staples, and the common items to tick. */
@Serializable
data class BasilPantryStaplesDto(
    val staples: List<String> = emptyList(),
    val choices: List<String> = emptyList(),
    val saved: Boolean = false,
)

@Serializable
data class BasilPantryStaplesChangeDto(val staples: List<String>)

@Serializable
data class BasilTextIngredientsDto(val ingredients: List<BasilTextIngredientDto> = emptyList())

@Serializable
data class BasilRecipeMadeDto(
    @SerialName("created_object_id") val createdObjectId: Int = 0,
    val ingredients: List<BasilMadeIngredientDto> = emptyList(),
)

@Serializable
data class GrocyRecipeShoppingListRequest(
    val excludedProductIds: List<Int> = emptyList(),
)

@Serializable
data class GrocyMealPlanRecipeRequest(
    val day: String,
    @SerialName("recipe_id") val recipeId: GrocyInt,
    @SerialName("recipe_servings") val recipeServings: GrocyDouble,
    val type: String = "recipe",
    @SerialName("section_id") val sectionId: GrocyIntOrNull = null,
)

// A product on a day of the meal planner, linked to it: its amount in [productQuId]
@Serializable
data class GrocyMealPlanProductRequest(
    val day: String,
    @SerialName("product_id") val productId: GrocyInt,
    @SerialName("product_amount") val productAmount: GrocyDouble,
    @SerialName("product_qu_id") val productQuId: GrocyIntOrNull = null,
    val type: String = "product",
    @SerialName("section_id") val sectionId: GrocyIntOrNull = null,
)

/** A chore as Grocy's /chores lists it: when it was last done and is next due, and whose turn. */
@Serializable
data class GrocyChoreCurrentDto(
    @SerialName("chore_id") val choreId: GrocyInt = 0,
    @SerialName("chore_name") val choreName: String? = null,
    @SerialName("last_tracked_time") val lastTrackedTime: String? = null,
    // "2999-12-31 23:59:59" for a chore with no schedule
    @SerialName("next_estimated_execution_time") val nextEstimatedExecutionTime: String? = null,
    @SerialName("track_date_only") val trackDateOnly: GrocyIntOrNull = null,
    @SerialName("next_execution_assigned_to_user_id") val nextExecutionAssignedToUserId: GrocyIntOrNull = null,
    @SerialName("next_execution_assigned_user") val nextExecutionAssignedUser: GrocyUserDto? = null,
    // Basil Server (chore_pause): a pause that hasn't ended (from null: from now), and whether it's on today.
    // What falls in it is due after it, so next_estimated_execution_time already allows for it.
    @SerialName("paused_from") val pausedFrom: String? = null,
    @SerialName("paused_until") val pausedUntil: String? = null,
    @SerialName("is_paused") val isPaused: GrocyIntOrNull = null,
    // Grocy's reschedule: the next time only is on another day (rescheduled) or someone else's turn (reassigned)
    @SerialName("is_rescheduled") val isRescheduled: GrocyIntOrNull = null,
    @SerialName("is_reassigned") val isReassigned: GrocyIntOrNull = null,
)

/** A chore's own definition: its schedule and description. */
@Serializable
data class GrocyChoreDto(
    val id: GrocyInt = 0,
    val name: String? = null,
    val description: String? = null,
    @SerialName("period_type") val periodType: String? = null,
    @SerialName("period_interval") val periodInterval: GrocyIntOrNull = null,
    // Weekly: the days, e.g. "monday,thursday"
    @SerialName("period_config") val periodConfig: String? = null,
    // Monthly: the day of the month
    @SerialName("period_days") val periodDays: GrocyIntOrNull = null,
    @SerialName("track_date_only") val trackDateOnly: GrocyIntOrNull = null,
    val active: GrocyIntOrNull = null,
    @SerialName("assignment_type") val assignmentType: String? = null,
    // The user ids who take turns, e.g. "1,2"
    @SerialName("assignment_config") val assignmentConfig: String? = null,
    @SerialName("consume_product_on_execution") val consumeProductOnExecution: GrocyIntOrNull = null,
    @SerialName("product_id") val productId: GrocyIntOrNull = null,
    @SerialName("product_amount") val productAmount: GrocyDoubleOrNull = null,
)

/** One time a chore was done or skipped. */
@Serializable
data class GrocyChoreLogDto(
    val id: GrocyInt = 0,
    @SerialName("chore_id") val choreId: GrocyInt = 0,
    @SerialName("tracked_time") val trackedTime: String? = null,
    @SerialName("done_by_user_id") val doneByUserId: GrocyIntOrNull = null,
    val undone: GrocyIntOrNull = null,
    val skipped: GrocyIntOrNull = null,
)

@Serializable
data class GrocyChoreExecuteRequest(
    // "yyyy-MM-dd HH:mm:ss"; now when left out
    @SerialName("tracked_time") val trackedTime: String? = null,
    val skipped: Boolean = false,
)

@Serializable
data class GrocyUserDto(
    val id: GrocyInt = 0,
    val username: String? = null,
    @SerialName("first_name") val firstName: String? = null,
    @SerialName("last_name") val lastName: String? = null,
    @SerialName("display_name") val displayName: String? = null,
) {
    /** The name Grocy shows for them: the display name, else first and last, else the username. */
    val shownName: String
        get() = displayName?.trim()?.takeIf { it.isNotEmpty() }
            ?: listOfNotNull(firstName?.trim(), lastName?.trim()).filter { it.isNotEmpty() }.joinToString(" ").takeIf { it.isNotEmpty() }
            ?: username.orEmpty()
}

@Serializable
data class GrocyShoppingListDto(
    val id: GrocyInt = 0,
    val name: String = "",
    val description: String? = null,
)

// A store: grocy's shopping location, a product's default store
@Serializable
data class GrocyShoppingLocationDto(
    val id: GrocyInt = 0,
    val name: String = "",
    // Settings shows and edits it (HTML on grocy)
    val description: String? = null,
)

@Serializable
data class GrocyShoppingListNotesRequest(
    val description: String,
)

@Serializable
data class GrocyShoppingListItemDto(
    val id: GrocyInt = 0,
    @SerialName("product_id") val productId: GrocyIntOrNull = null,
    val note: String? = null,
    val amount: GrocyDoubleOrNull = null,
    @SerialName("shopping_list_id") val shoppingListId: GrocyIntOrNull = null,
    val done: GrocyIntOrNull = null,
    @SerialName("qu_id") val quId: GrocyIntOrNull = null,
    @SerialName("row_created_timestamp") val rowCreatedTimestamp: String? = null,
    // Basil Server: a note's product group and store (a product's row goes by its product's)
    @SerialName("product_group_id") val productGroupId: GrocyIntOrNull = null,
    @SerialName("shopping_location_id") val shoppingLocationId: GrocyIntOrNull = null,
)

@Serializable
data class GrocyShoppingListCreateRequest(
    @SerialName("product_id") val productId: GrocyIntOrNull = null,
    val note: String? = null,
    val amount: GrocyDouble = 1.0,
    @SerialName("shopping_list_id") val shoppingListId: GrocyInt = 1,
    val done: GrocyInt = 0,
    // Basil Server only (shopping_note_details); null isn't sent, so Grocy never sees them
    @SerialName("product_group_id") val productGroupId: GrocyIntOrNull = null,
    @SerialName("shopping_location_id") val shoppingLocationId: GrocyIntOrNull = null,
)

@Serializable
data class GrocyShoppingListUpdateRequest(
    val done: GrocyIntOrNull = null,
    val amount: GrocyDoubleOrNull = null,
    val note: String? = null,
)

@Serializable
data class GrocyShoppingListAddProductRequest(
    @SerialName("product_id") val productId: GrocyInt,
    @SerialName("list_id") val listId: GrocyInt = 1,
    @SerialName("product_amount") val productAmount: GrocyDoubleOrNull = null,
    val note: String? = null,
)

@Serializable
data class GrocyShoppingListClearRequest(
    @SerialName("list_id") val listId: GrocyInt = 1,
    @SerialName("done_only") val doneOnly: Boolean = true,
)

/** Grocy's answer to a call whose reply Basil reads itself: its status, body and type. */
class GrocyReply(val code: Int, val text: String, val contentType: String?) {
    val isSuccessful: Boolean get() = code in 200..299

    /** This reply, or a [GrocyHttpException] for an error status. */
    fun orThrow(): GrocyReply {
        if (!isSuccessful) throw GrocyHttpException(code, text)
        return this
    }

    inline fun <reified T> decode(): T = GrocyJson.decodeFromString<T>(text)
}

/** Grocy answered with an error status; [body] is what it said. */
class GrocyHttpException(val code: Int, val body: String) : RuntimeException(
    if (GrocyClientFactory.unreachableCode(code)) {
        GrocyClientFactory.UNREACHABLE
    } else {
        "HTTP $code" + (GrocyClientFactory.extractErrorMessage(body)?.let { ": $it" } ?: "")
    },
) {
    /** A proxy in front of the server answered for it: the server itself couldn't be reached. */
    val unreachable: Boolean get() = GrocyClientFactory.unreachableCode(code)
}

/**
 * Activity's query: the sources picked (comma-separated); user repeated for each person (a users.id, or "none"
 * for entries with no one); via repeated for each device (a label such as "Basil Capture · Kitchen") and
 * via_none=1 for entries with none; since and until as YYYY-MM-DD; q for words; and the page to start before.
 * Left out where not picked; the client URL-encodes each value.
 */
internal fun activityQuery(q: com.basil.grocyscanner.domain.model.ActivityQuery, before: String?): List<Pair<String, String>> = buildList {
    val none = com.basil.grocyscanner.domain.model.Activity.NONE
    if (q.sources.isNotEmpty()) add("sources" to q.sources.joinToString(","))
    q.users.filter { it.isNotBlank() }.distinct().forEach { add("user" to it) }
    q.vias.filter { it.isNotBlank() && it != none }.distinct().forEach { add("via" to it) }
    if (none in q.vias) add("via_none" to "1")
    q.since?.let { add("since" to it.toString()) }
    q.until?.let { add("until" to it.toString()) }
    q.words.trim().takeIf { it.isNotEmpty() }?.let { add("q" to it) }
    before?.let { add("before" to it) }
}

/**
 * Grocy's REST API, on the app's one HTTP client ([GrocyHttp.shared]). Calls that return
 * Grocy's data throw [GrocyHttpException] for an error status; the ones returning a
 * [GrocyReply] leave the status to the caller.
 */
class GrocyApi(baseUrl: String, private val apiKey: String, private val client: HttpClient = GrocyHttp.shared) {

    private val base = baseUrl.trimEnd('/') + "/api/"

    suspend fun getSystemInfo(): GrocySystemInfoDto = get("system/info")

    /** What an admin set for this user that the app follows (Basil Server). */
    suspend fun getMe(): BasilMeDto = get("basil/me")

    /** Names the key this app signs in with, if the server named it when pairing (Basil Server). */
    suspend fun nameMyKey(name: String): GrocyReply =
        send(HttpMethod.Put, "basil/me/key", json(JsonObject(mapOf("name" to JsonPrimitive(name)))))

    /** This user's menu order (Basil Server). */
    suspend fun getMyNav(): BasilNavDto = get("basil/me/nav")

    suspend fun setMyNav(items: List<String>): GrocyReply =
        send(HttpMethod.Put, "basil/me/nav", json(BasilNavDto(items)))

    /** The menu item this user opens on (Basil Server). */
    suspend fun getMyStart(): BasilStartDto = get("basil/me/start")

    /** Saves it; null clears it, so the screen is sent even when it's null. */
    suspend fun setMyStart(screen: String?): GrocyReply =
        send(HttpMethod.Put, "basil/me/start", json(JsonObject(mapOf("screen" to (screen?.let { JsonPrimitive(it) } ?: JsonNull)))))

    /** How this user likes their lists shown (Basil Server, view_prefs). */
    suspend fun getMyViews(): com.basil.grocyscanner.data.BasilViewsDto = get("basil/me/views")

    /** Changes the keys in [patch] (null resets one) and returns the whole object. */
    suspend fun setMyViews(patch: JsonObject): com.basil.grocyscanner.data.BasilViewsDto =
        send(HttpMethod.Put, "basil/me/views", json(patch)).orThrow().decode()

    /**
     * This user's level for each module and custom entity: "none", "view", "edit" or "manage" (Basil
     * Server); with [mine], "mine" too where they have it (access_mine), which otherwise reads as "view".
     */
    suspend fun getMyModules(mine: Boolean = false): Map<String, String> =
        if (mine) send(HttpMethod.Get, "basil/me/modules", query = listOf("mine" to "1")).orThrow().decode()
        else get("basil/me/modules")

    /** Whether the signed-in user is an admin (Basil Server): only an admin adds a custom entity. */
    suspend fun getAdminMe(): BasilAdminMeDto = get("admin/me")

    /** The caller's API keys (every key, for an admin), without their secrets (Basil Server). */
    suspend fun getApiKeys(): List<BasilApiKeyDto> = get("admin/api-keys")

    /** Revokes a key: whatever uses it is signed out at once (Basil Server). */
    suspend fun revokeApiKey(id: Int): GrocyReply = send(HttpMethod.Delete, "admin/api-keys/$id")

    suspend fun getCurrentStock(): List<GrocyStockEntryDto> = get("stock")

    /**
     * What's in stock, or null when Basil Server refuses it (this user's Stock is None). Products, units
     * and locations stay readable, so Shop, Recipes and the rest still load without it.
     */
    suspend fun getCurrentStockIfAllowed(): List<GrocyStockEntryDto>? =
        try {
            getCurrentStock()
        } catch (e: GrocyHttpException) {
            if (e.code == 403) null else throw e
        }

    suspend fun getLocationStockEntries(locationId: Int): List<GrocyLocationStockEntryDto> =
        get("stock/locations/$locationId/entries")

    suspend fun getProducts(): List<GrocyProductDto> = get("objects/products")

    suspend fun getLocations(): List<GrocyLocationDto> = get("objects/locations")

    suspend fun createLocation(body: GrocyCreateLocationRequest): GrocyCreatedObjectResponse =
        send(HttpMethod.Post, "objects/locations", json(body)).orThrow().decode()

    suspend fun getProductGroups(): List<GrocyProductGroupDto> = get("objects/product_groups")

    suspend fun createProductGroup(body: GrocyCreateProductGroupRequest): GrocyCreatedObjectResponse =
        send(HttpMethod.Post, "objects/product_groups", json(body)).orThrow().decode()

    suspend fun getQuantityUnits(): List<GrocyQuantityUnitDto> = get("objects/quantity_units")

    // Basil Server only: the public catalogs, asked by the server
    suspend fun lookUpInCatalogs(barcode: String): CatalogHitDto =
        get("basil/barcode-lookup/${barcode.encodeURLPathPart()}")

    /** The databases a custom field's code can be looked up in (Basil Server). */
    suspend fun getLookupSources(): LookupSourcesDto = get("basil/lookup")

    suspend fun getAttributions(): AttributionsDto = get("basil/attributions")

    /** [code] looked up in [source] (Basil Server); 400, 404 and 502 come back with the reason, not thrown. */
    suspend fun lookUpCode(source: String, code: String): GrocyReply =
        send(HttpMethod.Get, "basil/lookup/${source.encodeURLPathPart()}/${code.encodeURLPathPart()}", socketTimeoutMillis = 30_000)

    // One of Grocy's per-user settings, like stock_due_soon_days, which Grocy's own pages follow
    // too. Grocy answers {"value": ...}, a string or a number depending on how it was saved.
    suspend fun getUserSetting(key: String): String? =
        get<JsonObject>("user/settings/$key")["value"]?.let { it as? JsonPrimitive }?.content

    suspend fun setUserSetting(key: String, value: String): GrocyReply =
        send(HttpMethod.Put, "user/settings/$key", json(JsonObject(mapOf("value" to JsonPrimitive(value)))))

    // Any of Grocy's objects by its entity name (locations, product_groups, meal_plan_sections):
    // what Settings adds, renames and deletes in Grocy
    suspend fun createObject(entity: String, body: JsonObject): GrocyReply =
        send(HttpMethod.Post, "objects/$entity", json(body))

    suspend fun updateObject(entity: String, id: Int, body: JsonObject): GrocyReply =
        send(HttpMethod.Put, "objects/$entity/$id", json(body))

    suspend fun deleteObject(entity: String, id: Int): GrocyReply = send(HttpMethod.Delete, "objects/$entity/$id")

    // Grocy filters, e.g. "barcode=0123"; none lists every barcode
    suspend fun getProductBarcodes(filters: List<String> = emptyList()): List<GrocyProductBarcodeDto> =
        get("objects/product_barcodes", filters)

    // One barcode, with its userfields on grocy
    suspend fun getProductBarcode(id: Int): GrocyProductBarcodeDto = get("objects/product_barcodes/$id")

    suspend fun updateProductBarcode(id: Int, body: JsonObject): GrocyReply =
        send(HttpMethod.Put, "objects/product_barcodes/$id", json(body))

    suspend fun createProductBarcode(body: GrocyCreateBarcodeRequest): GrocyCreatedObjectResponse =
        send(HttpMethod.Post, "objects/product_barcodes", json(body)).orThrow().decode()

    suspend fun deleteProductBarcode(id: Int): GrocyReply = send(HttpMethod.Delete, "objects/product_barcodes/$id")

    suspend fun createProductBarcodeRaw(body: JsonObject): GrocyReply =
        send(HttpMethod.Post, "objects/product_barcodes", json(body))

    /** Turns Auto print label on or off for barcode [id]: its column on Basil Server, its userfield on grocy. */
    suspend fun setBarcodeAutoPrint(id: Int, on: Boolean): GrocyReply =
        if (getProductBarcode(id).autoPrintLabelColumn != null) {
            updateProductBarcode(id, buildJsonObject { put(GrocyProductBarcodeDto.AUTO_PRINT_LABEL, if (on) 1 else 0) })
        } else {
            setUserfields("product_barcodes", id, mapOf(GrocyProductBarcodeDto.AUTO_PRINT_LABEL to if (on) "1" else "0"))
        }

    suspend fun createProductRaw(body: JsonObject): GrocyReply = send(HttpMethod.Post, "objects/products", json(body))

    suspend fun updateProductRaw(id: Int, body: JsonObject): GrocyReply =
        send(HttpMethod.Put, "objects/products/$id", json(body))

    suspend fun deleteProduct(id: Int): GrocyReply = send(HttpMethod.Delete, "objects/products/$id")

    // Any table's rows as plain JSON, e.g. objectRows("stock_log", listOf("product_id=5"))
    suspend fun objectRows(entity: String, filters: List<String> = emptyList()): List<kotlinx.serialization.json.JsonObject> =
        get("objects/$entity", filters)

    suspend fun getProduct(id: Int): GrocyProductDto = get("objects/products/$id")

    // The product as the server sends it, every field it has: Edit product's More settings shows only those
    suspend fun getProductObject(id: Int): kotlinx.serialization.json.JsonObject = get("objects/products/$id")

    /** Whether [flag] is set on product [id]; see [GrocyProductDto.isFlagged]. */
    suspend fun isProductFlagged(id: Int, flag: ProductFlag): Boolean = getProduct(id).isFlagged(flag)

    /**
     * Sets or clears [flag] on product [id]: its column on Basil Server, its userfield on grocy.
     * [product] saves reading the product again when the caller has it.
     */
    suspend fun setProductFlag(id: Int, flag: ProductFlag, on: Boolean, product: GrocyProductDto? = null): GrocyReply =
        if ((product ?: getProduct(id)).hasColumn(flag)) {
            updateProductRaw(id, buildJsonObject { put(flag.key, if (on) 1 else 0) })
        } else {
            setUserfields("products", id, mapOf(flag.key to if (on) "1" else "0"))
        }

    // Grocy's barcode lookup plugin; with add=false it only says what it found (or null)
    suspend fun externalBarcodeLookup(barcode: String, add: Boolean = false): GrocyReply =
        send(HttpMethod.Get, "stock/barcodes/external-lookup/${barcode.encodeURLPathPart()}", query = listOf("add" to add.toString()))

    // A GrocyStockProductDetailsDto, or 400 when no product has the barcode
    suspend fun getProductByBarcode(barcode: String): GrocyReply =
        send(HttpMethod.Get, "stock/products/by-barcode/${barcode.encodeURLPathPart()}")

    suspend fun getProductDetails(productId: Int): GrocyStockProductDetailsDto = get("stock/products/$productId")

    suspend fun openStock(productId: Int, body: GrocyStockOpenRequest): GrocyReply =
        send(HttpMethod.Post, "stock/products/$productId/open", json(body))

    // Reverts every booking in the transaction. Grocy answers 204 with no body.
    suspend fun undoTransaction(transactionId: String): GrocyReply =
        send(HttpMethod.Post, "stock/transactions/${transactionId.encodeURLPathPart()}/undo")

    // One booking, for one grocy kept no transaction for. Grocy answers 204 with no body.
    suspend fun undoBooking(bookingId: Int): GrocyReply = send(HttpMethod.Post, "stock/bookings/$bookingId/undo")

    // Grocy replaces the whole entry, so send every field, not just the changed ones
    suspend fun updateStockEntry(entryId: Int, body: JsonObject): GrocyReply =
        send(HttpMethod.Put, "stock/entry/$entryId", json(body))

    // Grocy sends the product's label to its label printer webhook
    suspend fun printProductLabel(productId: Int): GrocyReply = send(HttpMethod.Get, "stock/products/$productId/printlabel")

    // The user the API key belongs to (an object, or a one-item list on some versions)
    suspend fun getCurrentUser(): GrocyReply = send(HttpMethod.Get, "user")

    suspend fun addStock(productId: Int, body: GrocyStockAddRequest): GrocyReply =
        send(HttpMethod.Post, "stock/products/$productId/add", json(body))

    suspend fun consumeStock(productId: Int, body: GrocyStockConsumeRequest): GrocyReply =
        send(HttpMethod.Post, "stock/products/$productId/consume", json(body))

    suspend fun setInventory(productId: Int, body: GrocyStockInventoryRequest): GrocyReply =
        send(HttpMethod.Post, "stock/products/$productId/inventory", json(body))

    suspend fun transferStock(productId: Int, body: GrocyStockTransferRequest): GrocyReply =
        send(HttpMethod.Post, "stock/products/$productId/transfer", json(body))

    // Grocy filters, e.g. "day>=2026-12-07"
    suspend fun getMealPlan(filters: List<String>): List<GrocyMealPlanEntryDto> = get("objects/meal_plan", filters)

    suspend fun getMealPlanSections(): List<GrocyMealPlanSectionDto> = get("objects/meal_plan_sections")

    suspend fun createMealPlanEntry(body: GrocyMealPlanNoteRequest): GrocyReply =
        send(HttpMethod.Post, "objects/meal_plan", json(body))

    // Some of an entry's fields: done, day, section_id
    suspend fun updateMealPlanEntry(id: Int, body: JsonObject): GrocyReply =
        send(HttpMethod.Put, "objects/meal_plan/$id", json(body))

    suspend fun deleteMealPlanEntry(id: Int): GrocyReply = send(HttpMethod.Delete, "objects/meal_plan/$id")

    /** School meals hidden from [from] to [to] (Basil Server; grocy has no such route). */
    suspend fun getHiddenSchoolMeals(from: String, to: String): HiddenSchoolMealsDto =
        send(HttpMethod.Get, "basil/school-meals/hidden", query = listOf("from" to from, "to" to to)).orThrow().decode()

    /** Figures over the last [days] days, each beside the days before (Basil Server's dashboards). */
    suspend fun getDashboard(days: Int): DashboardDto =
        send(HttpMethod.Get, "basil/dashboard", query = listOf("days" to "$days")).orThrow().decode()

    /**
     * Gemini's insights on dashboard [section] ("stock" or "entity:<id>") over the last [days] days; [refresh]
     * asks for new ones rather than the server's cached answer. An error the server explains (400, 403, 404,
     * or 424 for anything Gemini got wrong) throws its error_message.
     */
    suspend fun getDashboardInsights(section: String, days: Int, refresh: Boolean = false): DashboardInsightsDto {
        val query = listOfNotNull("section" to section, "days" to "$days", ("refresh" to "1").takeIf { refresh })
        val reply = send(HttpMethod.Get, "basil/dashboard/insights", query = query)
        if (!reply.isSuccessful) {
            GrocyClientFactory.extractErrorMessage(reply.text)?.let { throw IllegalStateException(it) }
            reply.orThrow()
        }
        return reply.decode()
    }

    /** A custom entity's log, of one item or all (Basil Server's field_log). */
    suspend fun getFieldLog(entityId: Int, objectId: Int? = null): FieldLogDto =
        send(HttpMethod.Get, "basil/field-log/$entityId", query = listOfNotNull(objectId?.let { "object_id" to "$it" })).orThrow().decode()

    suspend fun addFieldLog(body: FieldLogAddRequest): FieldLogAddedDto =
        send(HttpMethod.Post, "basil/field-log", json(body)).orThrow().decode()

    suspend fun deleteFieldLog(entryId: Int): FieldLogRemovedDto =
        send(HttpMethod.Delete, "basil/field-log/$entryId").orThrow().decode()

    /** What a field changed into a People field would keep (Basil Server's user_fields). */
    suspend fun getPeoplePreview(fieldId: Int): PeoplePreviewDto =
        send(HttpMethod.Get, "basil/userfields/$fieldId/as-people").orThrow().decode()

    /** Puts a hidden school meal back in the plan. */
    suspend fun showSchoolMeal(body: ShowSchoolMealRequest): GrocyReply =
        send(HttpMethod.Post, "basil/school-meals/show", json(body))

    /** Who's having a school meal: some of its school's users (Basil Server). */
    suspend fun setSchoolMealKids(entryId: Int, body: SchoolKidsRequest): GrocyReply =
        send(HttpMethod.Put, "basil/school-meals/$entryId/kids", json(body))

    // A product's stock entries, each with its numeric id for printing its label
    suspend fun getProductStockEntries(productId: Int): List<GrocyProductStockEntryDto> =
        get("stock/products/$productId/entries")

    // Grocy sends the stock entry's label to its label printer webhook
    suspend fun printStockEntryLabel(entryId: Int): GrocyReply = send(HttpMethod.Get, "stock/entry/$entryId/printlabel")

    suspend fun createUserfieldRaw(body: JsonObject): GrocyReply = send(HttpMethod.Post, "objects/userfields", json(body))

    // Userfield definitions, e.g. "entity=meal_plan"
    suspend fun getUserfieldDefinitions(filters: List<String>): List<GrocyUserfieldDto> = get("objects/userfields", filters)

    // An object's userfield values by name; unset ones are null
    suspend fun getUserfields(entity: String, objectId: Int): Map<String, Any?> {
        val reply = send(HttpMethod.Get, "userfields/${entity.encodeURLPathPart()}/$objectId").orThrow()
        return GrocyJson.parseToJsonElement(reply.text).toFields() ?: emptyMap()
    }

    // Null values are left out, so they leave those userfields as they are
    suspend fun setUserfields(entity: String, objectId: Int, values: Map<String, Any?>): GrocyReply =
        send(HttpMethod.Put, "userfields/${entity.encodeURLPathPart()}/$objectId", json(jsonFields(values, keepNulls = false)))

    // A file in one of Grocy's file groups; the name is base64, as Grocy wants it.
    // Pictures take a while on a slow connection, so the wait is longer.
    suspend fun uploadFile(group: String, fileNameBase64: String, bytes: ByteArray): GrocyReply =
        send(
            HttpMethod.Put,
            "files/${group.encodeURLPathPart()}/${fileNameBase64.encodeURLPathPart()}",
            ByteArrayContent(bytes, ContentType.Application.OctetStream),
            socketTimeoutMillis = 60_000,
        )

    /**
     * A picture from this server's files, e.g. a meal's, at its full size. Refuses a URL on
     * any other site, since it goes with the API key.
     */
    suspend fun downloadPicture(url: String): ByteArray {
        require(url.startsWith(base + "files/")) { "Not a picture on this server" }
        val full = io.ktor.http.URLBuilder(url).apply {
            parameters.remove("best_fit_width")
            parameters.remove("best_fit_height")
        }.buildString()
        val response = client.request(full) {
            method = HttpMethod.Get
            header(GrocyHttp.API_KEY_HEADER, apiKey)
            ActAs.headerFor(apiKey)?.let { header(ActAs.HEADER, it) }
            timeout { socketTimeoutMillis = 60_000 }
        }
        if (!response.status.isSuccess()) throw java.io.IOException("HTTP ${response.status.value} fetching the picture")
        return response.bodyAsBytes()
    }

    /** A product's picture, at the size it was saved (grocy names a file by its base64 name). */
    suspend fun productPicture(fileName: String): ByteArray = downloadPicture(
        base + "files/productpictures/" + java.util.Base64.getEncoder().encodeToString(fileName.toByteArray(Charsets.UTF_8)) +
            "?force_serve_as=picture",
    )

    suspend fun getRecipes(): List<GrocyRecipeDto> = get("objects/recipes")

    suspend fun getRecipesFulfillment(): List<GrocyRecipeFulfillmentDto> = get("recipes/fulfillment")

    // Grocy's feature flags (FEATURE_FLAG_RECIPES, FEATURE_FLAG_CHORES...) and other settings
    suspend fun getSystemConfig(): JsonObject = get("system/config")

    suspend fun getRecipeIngredients(recipeId: Int): List<GrocyRecipeIngredientDto> =
        get("objects/recipes_pos_resolved", listOf("recipe_id=$recipeId"))

    suspend fun getUnitConversions(): List<GrocyUnitConversionDto> = get("objects/quantity_unit_conversions_resolved")

    // Takes the ingredients for the recipe's desired servings out of stock
    suspend fun consumeRecipe(recipeId: Int): GrocyReply = send(HttpMethod.Post, "recipes/$recipeId/consume")

    suspend fun addRecipeMissingToShoppingList(recipeId: Int): GrocyReply =
        send(
            HttpMethod.Post,
            "recipes/$recipeId/add-not-fulfilled-products-to-shoppinglist",
            json(GrocyRecipeShoppingListRequest()),
        )

    // Basil Server: a recipe's steps, and a meal idea as a recipe
    suspend fun getRecipeSteps(recipeId: Int): BasilRecipeStepsDto = get("basil/recipes/$recipeId/steps")

    /** [recipeId]'s ingredients linked to no product (recipe_text_ingredients). */
    suspend fun getTextIngredients(recipeId: Int): BasilTextIngredientsDto = get("basil/recipes/$recipeId/text-ingredients")

    /** The household's pantry staples (pantry_staples). */
    suspend fun getPantryStaples(): BasilPantryStaplesDto = get("basil/pantry-staples")

    suspend fun putPantryStaples(staples: List<String>): BasilPantryStaplesDto =
        send(HttpMethod.Put, "basil/pantry-staples", json(BasilPantryStaplesChangeDto(staples))).orThrow().decode()

    /**
     * The largest photo embedded in [pdf] (or in its [page], from 0) becomes [recipeId]'s picture (recipe_pdf_picture);
     * a 404 when there's none. A PDF can be big, so the wait is longer.
     */
    suspend fun recipePictureFromPdf(recipeId: Int, page: Int?, pdf: ByteArray): BasilRecipePictureDto =
        send(
            HttpMethod.Post,
            "basil/recipes/$recipeId/picture-from-pdf",
            ByteArrayContent(pdf, ContentType.Application.Pdf),
            query = if (page != null) listOf("page" to "$page") else emptyList(),
            socketTimeoutMillis = 120_000,
        ).orThrow().decode()

    /** Saves [recipeId]'s text-only ingredients: the whole list, in order. */
    suspend fun putTextIngredients(recipeId: Int, ingredients: List<BasilTextIngredientDto>): BasilTextIngredientsDto =
        send(HttpMethod.Put, "basil/recipes/$recipeId/text-ingredients", json(BasilTextIngredientsDto(ingredients))).orThrow().decode()

    suspend fun putRecipeSteps(recipeId: Int, steps: List<String>): BasilRecipeStepsDto =
        send(HttpMethod.Put, "basil/recipes/$recipeId/steps", json(JsonObject(mapOf("steps" to JsonArray(steps.map { JsonPrimitive(it) })))))
            .orThrow().decode()

    /** Recipes people asked for, most wanted first. */
    suspend fun getRecipeRequests(): BasilRecipeRequestsDto = get("basil/recipes/requests")

    /** Activity: a page of what's happened, newest first, as [query] narrows it; [before] a page's next. */
    suspend fun getActivity(query: com.basil.grocyscanner.domain.model.ActivityQuery, before: String?): ActivityDto =
        send(HttpMethod.Get, "basil/activity", query = activityQuery(query, before)).orThrow().decode()

    /** To review: the products waiting to be looked over, newest first (Basil Server's product_review). */
    suspend fun getRecentProducts(): RecentProductsDto = get("basil/products/recent")

    /** How many products are waiting to be looked over, for the menu. */
    suspend fun getRecentProductsCount(): RecentCountDto = get("basil/products/recent/count")

    /** Takes [productIds] off To review, for everyone. */
    suspend fun markProductsReviewed(productIds: List<Int>): ProductsReviewedDto =
        send(HttpMethod.Post, "basil/products/recent/reviewed", json(ProductsReviewedRequest(productIds))).orThrow().decode()

    /** What Open Food Facts has for [productId]'s barcodes, and what Basil would fill (one OFF read each). */
    suspend fun getOffPreview(productId: Int): OffPreviewDto = get("basil/off/products/$productId")

    /** Sends Open Food Facts what the package says ([body]: barcode, fields, photos as data: URLs, confirmed). */
    suspend fun sendToOff(productId: Int, body: JsonObject): OffSentDto =
        send(HttpMethod.Post, "basil/off/products/$productId", json(body), socketTimeoutMillis = 120_000).orThrow().decode()

    /** Not this one: stops offering [barcode] of [productId]. */
    suspend fun declineOff(productId: Int, barcode: String): GrocyReply =
        send(HttpMethod.Post, "basil/off/products/$productId/decline", json(JsonObject(mapOf("barcode" to JsonPrimitive(barcode))))).orThrow()

    /** Asks for [recipeId] to be made ([on]), once, or takes the caller's request back. -> its requests now */
    suspend fun setRecipeRequest(recipeId: Int, on: Boolean): BasilRecipeRequestDto =
        send(if (on) HttpMethod.Put else HttpMethod.Delete, "basil/recipes/$recipeId/request").orThrow().decode()

    /** [recipeId]'s public link, if it has one. */
    suspend fun getRecipeShare(recipeId: Int): BasilRecipeShareDto = get("basil/recipes/$recipeId/share")

    /** Shares [recipeId] as a public link ([on]: the same link every time), or stops sharing it for good. */
    suspend fun setRecipeShare(recipeId: Int, on: Boolean): BasilRecipeShareDto =
        send(if (on) HttpMethod.Put else HttpMethod.Delete, "basil/recipes/$recipeId/share").orThrow().decode()

    suspend fun createRecipeFromIdea(body: BasilRecipeFromIdeaDto): BasilRecipeMadeDto =
        send(HttpMethod.Post, "basil/recipes", json(body)).orThrow().decode()

    /** Ingredient amounts that look like the wrong unit: [recipeId]'s, or every recipe's. */
    suspend fun getAmountChecks(recipeId: Int? = null): BasilAmountChecksDto =
        send(HttpMethod.Get, "basil/recipes/amount-checks", query = listOfNotNull(recipeId?.let { "recipe_id" to "$it" })).orThrow().decode()

    /** Fixes an ingredient's amount as its check says ("fix"), or keeps it ("keep"). -> its recipe's checks left */
    suspend fun settleAmountCheck(recipePosId: Int, action: String): BasilAmountChecksDto =
        send(HttpMethod.Post, "basil/recipes/amount-checks/$recipePosId", json(JsonObject(mapOf("action" to JsonPrimitive(action)))))
            .orThrow().decode()

    suspend fun createMealPlanRecipe(body: GrocyMealPlanRecipeRequest): GrocyReply =
        send(HttpMethod.Post, "objects/meal_plan", json(body))

    suspend fun createMealPlanProduct(body: GrocyMealPlanProductRequest): GrocyReply =
        send(HttpMethod.Post, "objects/meal_plan", json(body))

    // What's due, with whose turn it is
    suspend fun getChores(): List<GrocyChoreCurrentDto> = get("chores")

    suspend fun getChoreDefinitions(): List<GrocyChoreDto> = get("objects/chores")

    suspend fun getChoreLog(choreId: Int): List<GrocyChoreLogDto> =
        get("objects/chores_log", listOf("chore_id=$choreId", "undone=0"))

    // Done (or skipped) now or at tracked_time; the answer is the log row, whose id undoes it
    suspend fun executeChore(choreId: Int, body: GrocyChoreExecuteRequest): GrocyReply =
        send(HttpMethod.Post, "chores/$choreId/execute", json(body))

    suspend fun undoChoreExecution(logId: Int): GrocyReply = send(HttpMethod.Post, "chores/executions/$logId/undo")

    /** Grocy works out whose turn [choreId] is next, as it does after a chore changes. */
    suspend fun calculateChoreAssignments(choreId: Int): GrocyReply =
        send(HttpMethod.Post, "chores/executions/calculate-next-assignments", json(buildJsonObject { put("chore_id", choreId) }))

    // Custom entities and their items ("userobjects"); an item's values are the userfields of
    // "userentity-<name>". Basil Server sends them with the list, Grocy needs one request each.
    suspend fun getUserEntities(): List<GrocyUserEntityDto> = get("objects/userentities")

    suspend fun getUserObjects(entityId: Int): JsonArray = get("objects/userobjects", listOf("userentity_id=$entityId"))

    suspend fun createUserObject(body: GrocyUserObjectCreateRequest): GrocyCreatedObjectResponse =
        send(HttpMethod.Post, "objects/userobjects", json(body)).orThrow().decode()

    suspend fun deleteUserObject(id: Int): GrocyReply = send(HttpMethod.Delete, "objects/userobjects/$id")

    // The entities themselves and their fields, as Basil Web's Custom entities page changes them
    suspend fun createUserEntity(body: JsonObject): GrocyCreatedObjectResponse =
        send(HttpMethod.Post, "objects/userentities", json(body)).orThrow().decode()

    suspend fun updateUserEntity(id: Int, body: JsonObject): GrocyReply = send(HttpMethod.Put, "objects/userentities/$id", json(body))

    suspend fun deleteUserEntity(id: Int): GrocyReply = send(HttpMethod.Delete, "objects/userentities/$id")

    suspend fun updateUserfield(id: Int, body: JsonObject): GrocyReply = send(HttpMethod.Put, "objects/userfields/$id", json(body))

    suspend fun deleteUserfield(id: Int): GrocyReply = send(HttpMethod.Delete, "objects/userfields/$id")

    // Basil Server only (item_labels): a custom entity's items' own codes and labels

    /** The item whose label holds [code]: {entity: {id, name, caption}, object}; 404 when none does. */
    suspend fun getItemByCode(code: String): GrocyReply = send(HttpMethod.Get, "basil/items/by-code/${code.encodeURLPathPart()}")

    /** {"code": "..."} a sticker's code, {} the entity's next number, {"code": null} none; answers {"code"}. */
    suspend fun setItemCode(objectId: Int, body: JsonObject): GrocyReply = send(HttpMethod.Put, "basil/items/$objectId/code", json(body))

    /** Prints the item's label, numbering it first if it has no code; answers what was sent to the printer. */
    suspend fun printItemLabel(objectId: Int): GrocyReply = send(HttpMethod.Get, "basil/items/$objectId/printlabel")

    // Needs Grocy's user admin permission; without it, chores still carry their assignee's name
    suspend fun getUsers(): List<GrocyUserDto> = get("users")

    suspend fun getShoppingList(): List<GrocyShoppingListItemDto> = get("objects/shopping_list")

    suspend fun getShoppingLists(): List<GrocyShoppingListDto> = get("objects/shopping_lists")

    suspend fun getShoppingLocations(): List<GrocyShoppingLocationDto> = get("objects/shopping_locations")

    // The conversions as set, with their ids, for Settings to change (not the resolved ones)
    suspend fun getQuantityUnitConversions(): List<GrocyQuantityUnitConversionDto> = get("objects/quantity_unit_conversions")

    // A shopping list's own fields; Basil writes only its Notes (description)
    suspend fun updateShoppingListNotes(id: Int, body: GrocyShoppingListNotesRequest): GrocyReply =
        send(HttpMethod.Put, "objects/shopping_lists/$id", json(body))

    suspend fun createShoppingListItem(body: GrocyShoppingListCreateRequest): GrocyCreatedObjectResponse =
        send(HttpMethod.Post, "objects/shopping_list", json(body)).orThrow().decode()

    suspend fun updateShoppingListItem(id: Int, body: GrocyShoppingListUpdateRequest): GrocyReply =
        send(HttpMethod.Put, "objects/shopping_list/$id", json(body))

    suspend fun deleteShoppingListItem(id: Int): GrocyReply = send(HttpMethod.Delete, "objects/shopping_list/$id")

    suspend fun addProductToShoppingList(body: GrocyShoppingListAddProductRequest): GrocyReply =
        send(HttpMethod.Post, "stock/shoppinglist/add-product", json(body))

    suspend fun clearShoppingList(body: GrocyShoppingListClearRequest): GrocyReply =
        send(HttpMethod.Post, "stock/shoppinglist/clear", json(body))

    // --- plumbing ---

    private suspend inline fun <reified T> get(path: String, filters: List<String> = emptyList()): T =
        send(HttpMethod.Get, path, query = filters.map { "query[]" to it }).orThrow().decode()

    // Exactly "application/json": Grocy refuses it with "; charset=..." added
    private inline fun <reified T> json(body: T): OutgoingContent =
        TextContent(GrocyJson.encodeToString(body), ContentType.Application.Json)

    private suspend fun send(
        method: HttpMethod,
        path: String,
        body: OutgoingContent? = null,
        query: List<Pair<String, String>> = emptyList(),
        socketTimeoutMillis: Long? = null,
    ): GrocyReply {
        val url = base + path
        // A read's last answer is kept, and stands in for the server when it can't be reached
        val kept = if (method == HttpMethod.Get && ReplyCache.dir != null && ReplyCache.keeps(path) && Connectivity.tracks(url)) {
            ReplyCache.key(ActAs.account(apiKey), url, query)
        } else {
            null
        }
        // Known to be offline: the last answer at once, rather than waiting for a timeout
        if (kept != null && !Connectivity.isOnline) ReplyCache.read(kept)?.let { return it }
        // Every answer, or the lack of one, tells Basil whether it's online
        try {
            val response = client.request(url) {
                this.method = method
                header(GrocyHttp.API_KEY_HEADER, apiKey)
                // An admin acting as someone else (Basil Server): every request is theirs
                ActAs.headerFor(apiKey)?.let { header(ActAs.HEADER, it) }
                header(HttpHeaders.Accept, "application/json")
                query.forEach { (name, value) -> parameter(name, value) }
                if (body != null) setBody(body)
                if (socketTimeoutMillis != null) timeout { this.socketTimeoutMillis = socketTimeoutMillis }
            }
            val reply = GrocyReply(
                code = response.status.value,
                text = response.bodyAsText(),
                contentType = response.headers[HttpHeaders.ContentType],
            )
            Connectivity.answered(url, reply.code)
            if (kept != null) {
                val json = reply.contentType?.contains("json", ignoreCase = true) != false
                when {
                    reply.isSuccessful && json -> ReplyCache.write(kept, reply.text)
                    // A proxy answering for a server that's down: what the server said last
                    GrocyClientFactory.unreachableCode(reply.code) -> ReplyCache.read(kept)?.let { return it }
                }
            }
            return reply
        } catch (e: GrocyRedirectException) {
            // The server answered, just not usefully
            throw e
        } catch (e: java.io.IOException) {
            // Timeouts (Ktor's are IOExceptions too), no route, connection refused or reset
            Connectivity.failed(url)
            kept?.let(ReplyCache::read)?.let { return it }
            throw e
        }
    }
}

object GrocyClientFactory {

    /** A client for the Grocy at [serverUrl]; throws IllegalArgumentException for a bad URL or empty key. */
    fun create(serverUrl: String, apiKey: String): GrocyApi {
        val baseUrl = when (val validated = GrocyUrlValidator.validateAndNormalize(serverUrl)) {
            is GrocyUrlValidator.ValidationResult.Valid -> validated.normalizedBaseUrl
            is GrocyUrlValidator.ValidationResult.Invalid -> throw IllegalArgumentException(validated.reason)
        }
        val cleanKey = apiKey.trim()
        require(cleanKey.isNotEmpty()) { "An API key is required." }
        return GrocyApi(baseUrl, cleanKey)
    }

    /**
     * What the server said went wrong, from an error body: Basil's and Grocy's error_message, a message, or a
     * problem-details detail or title. Null for anything else: a raw body is never shown.
     */
    fun extractErrorMessage(rawBody: String?): String? {
        if (rawBody.isNullOrBlank()) return null
        val parsed = runCatching { GrocyJson.parseToJsonElement(rawBody).toFields() }.getOrNull()
        fun field(name: String) = (parsed?.get(name) as? String)?.trim()?.takeIf { it.isNotEmpty() }
        return field("error_message") ?: field("message") ?: field("detail") ?: field("title")
    }

    /** The one message for a server that can't be reached, as Basil Web has it: no codes, no bodies. */
    const val UNREACHABLE = "Can't reach the server right now."

    /**
     * A proxy in front of the server answering for it because it couldn't reach it: 502-504 (nginx, Home
     * Assistant's ingress) or 520-530 (Cloudflare, such as a tunnel's 530 when the server is off).
     */
    fun unreachableCode(code: Int): Boolean = code in 502..504 || code in 520..530

    /**
     * Whether [e] means the server couldn't be reached: no answer at all (refused, timed out, no route, no
     * such host), or a proxy answering for it. Not a certificate or cleartext refusal, which say what to fix.
     */
    fun unreachable(e: Throwable?): Boolean = when (e) {
        null -> false
        is GrocyHttpException -> e.unreachable
        is java.net.ConnectException, is java.net.SocketTimeoutException, is java.net.UnknownHostException,
        is java.net.NoRouteToHostException, is java.net.PortUnreachableException -> true
        is io.ktor.client.plugins.HttpRequestTimeoutException -> true
        else -> e.javaClass.name.endsWith("ConnectTimeoutException") || (e.cause !== e && unreachable(e.cause))
    }
}
