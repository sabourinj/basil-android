package com.basil.grocyscanner.data

import com.basil.grocyscanner.data.remote.GrocyApi
import com.basil.grocyscanner.data.remote.ProductFlag
import kotlinx.coroutines.async
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import com.basil.grocyscanner.data.remote.GrocyClientFactory
import com.basil.grocyscanner.data.remote.GrocyCreateBarcodeRequest
import com.basil.grocyscanner.data.remote.GrocyCreatedObjectResponse
import com.basil.grocyscanner.data.remote.GrocyLocationDto
import com.basil.grocyscanner.data.remote.GrocyProductBarcodeDto
import com.basil.grocyscanner.data.remote.GrocyProductDto
import com.basil.grocyscanner.data.remote.GrocyProductGroupDto
import com.basil.grocyscanner.data.remote.GrocyProductStockEntryDto
import com.basil.grocyscanner.data.remote.GrocyShoppingListAddProductRequest
import com.basil.grocyscanner.data.remote.GrocyStockAddRequest
import com.basil.grocyscanner.data.remote.GrocyStockConsumeRequest
import com.basil.grocyscanner.data.remote.GrocyStockLogEntryDto
import com.basil.grocyscanner.data.remote.GrocyStockOpenRequest
import com.basil.grocyscanner.data.remote.GrocyStockProductDetailsDto
import com.basil.grocyscanner.data.remote.GrocyStockTransferRequest
import com.basil.grocyscanner.data.remote.GrocyHttpException
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocyReply
import com.basil.grocyscanner.data.remote.GrocyUserfieldDto
import com.basil.grocyscanner.data.remote.jsonFields
import com.basil.grocyscanner.data.remote.toPlainValue

/**
 * The Scan screen's view of Grocy, on the app's one Grocy client ([GrocyApi]).
 * It hands the scanner its own models (ProductDetails, StockEntry, ...) and throws
 * [GrocyHttpException] for an error status.
 */
class GrocyScanApi(private val api: GrocyApi) {

    constructor(serverUrl: String, apiKey: String) : this(GrocyClientFactory.create(serverUrl, apiKey))

    // --- products ---

    /**
     * Every barcode Grocy knows, with how much of its product is in stock (0 for none).
     * A parent counts what its children hold.
     */
    suspend fun barcodeAmounts(): Map<String, Double> = kotlinx.coroutines.coroutineScope {
        val stock = async { api.getCurrentStock() }
        val barcodes = async { api.getProductBarcodes() }
        val amounts = stock.await()
            .associate { it.productId to ((it.amountAggregated ?: it.amount) ?: 0.0) }
            .filterValues { it > 0.0 }
        barcodes.await().associate { row -> row.barcode.trim() to (amounts[row.productId] ?: 0.0) }
    }

    suspend fun getProductByBarcode(barcode: String): ProductResponse =
        api.getProductByBarcode(barcode).orThrow().decode<GrocyStockProductDetailsDto>().toScanModel()

    /** The custom entity item whose label holds [code] (Basil Server's item_labels); null when none does. */
    suspend fun itemByCode(code: String): com.basil.grocyscanner.domain.model.FoundItem? =
        com.basil.grocyscanner.data.repository.GrocyHouseholdSource.findItemByCode(api, code)

    suspend fun getProductById(productId: Int): ProductResponse = api.getProductDetails(productId).toScanModel()

    suspend fun getProducts(): List<ProductDetails> = api.getProducts().map { it.toScanModel() }

    // Returns the new product's id
    suspend fun createProduct(productData: Map<String, Any>): Int? {
        return api.createProductRaw(jsonBody(productData)).orThrow().decode<GrocyCreatedObjectResponse>().createdObjectId
    }

    suspend fun updateProduct(productId: Int, productData: Map<String, Any>) {
        api.updateProductRaw(productId, jsonBody(productData)).orThrow()
    }

    suspend fun deleteProduct(productId: Int): GrocyReply = api.deleteProduct(productId)

    // Asks Grocy to look the barcode up (OpenFoodFacts) and, with add, create the product
    suspend fun externalBarcodeLookup(barcode: String, add: Boolean) {
        api.externalBarcodeLookup(barcode, add).orThrow()
    }

    // --- stock ---

    suspend fun getStockEntries(productId: Int): List<StockEntry> =
        api.getProductStockEntries(productId).map { it.toScanModel() }

    suspend fun addStock(productId: Int, request: GrocyStockAddRequest): List<GrocyStockLogEntryDto> =
        bookings(api.addStock(productId, request))

    suspend fun consumeStock(productId: Int, request: GrocyStockConsumeRequest): List<GrocyStockLogEntryDto> =
        bookings(api.consumeStock(productId, request))

    suspend fun transferStock(productId: Int, request: GrocyStockTransferRequest) {
        api.transferStock(productId, request).orThrow()
    }

    suspend fun openStock(productId: Int, request: GrocyStockOpenRequest): List<GrocyStockLogEntryDto> =
        bookings(api.openStock(productId, request))

    suspend fun undoTransaction(transactionId: String) {
        api.undoTransaction(transactionId).orThrow()
    }

    /** A product's stock_log, for its History (sabourinj/Basil#20). */
    suspend fun stockBookings(productId: Int): List<com.basil.grocyscanner.domain.model.StockBooking> =
        api.objectRows("stock_log", listOf("product_id=$productId")).mapNotNull(com.basil.grocyscanner.domain.model.StockHistory::booking)

    /** Takes back a History line: its whole transaction, or the booking alone where grocy kept no transaction. */
    suspend fun undoStock(transactionId: String?, bookingId: Int) {
        if (!transactionId.isNullOrBlank()) api.undoTransaction(transactionId).orThrow()
        else api.undoBooking(bookingId).orThrow()
    }

    /** The household's people by id, as History names who booked; empty where this user may not list them. */
    suspend fun userNames(): Map<Int, String> =
        runCatching { api.getUsers().associate { it.id to it.shownName } }.getOrDefault(emptyMap())

    /** A unit's name for an amount: its plural for more than one, where it has one. */
    suspend fun unitNames(): Map<Int, Pair<String, String?>> =
        api.getQuantityUnits().associate { it.id to (it.name to it.namePlural) }

    // Grocy replaces the whole entry, so send every field, not just the changed ones
    suspend fun updateStockEntry(entryId: Int, data: Map<String, Any>) {
        api.updateStockEntry(entryId, jsonBody(data)).orThrow()
    }

    suspend fun printLabel(productId: Int) {
        api.printProductLabel(productId).orThrow()
    }

    // entryId is the stock row's numeric id, not its stock_id UUID
    suspend fun printStockLabel(entryId: Int) {
        api.printStockEntryLabel(entryId).orThrow()
    }

    // --- barcodes ---

    // query is a Grocy filter, e.g. "barcode=0123"
    suspend fun getBarcodeDetails(query: String): List<BarcodeDetails> =
        api.getProductBarcodes(listOf(query)).map { it.toScanModel() }

    suspend fun addBarcode(request: GrocyCreateBarcodeRequest) {
        api.createProductBarcode(request)
    }

    suspend fun updateBarcode(id: Int, data: Map<String, Any>) {
        api.updateProductBarcode(id, jsonBody(data)).orThrow()
    }

    // --- locations, groups, shopping list ---

    suspend fun getLocations(): List<GrocyLocation> = api.getLocations().map { it.toScanModel() }

    suspend fun getProductGroups(): List<GrocyProductGroup> = api.getProductGroups().map { it.toScanModel() }

    /** The server's quantity units, for a new product's stock unit. */
    suspend fun getQuantityUnits(): List<com.basil.grocyscanner.domain.model.NewProductChoice> =
        api.getQuantityUnits().map { com.basil.grocyscanner.domain.model.NewProductChoice(it.id, it.name, it.namePlural) }

    suspend fun addToShoppingList(productId: Int, amount: Double = 1.0) {
        api.addProductToShoppingList(GrocyShoppingListAddProductRequest(productId = productId, productAmount = amount)).orThrow()
    }

    // --- userfields ---

    // Values by name: mostly strings ("1" for a ticked checkbox), null when unset
    suspend fun getProductUserfields(productId: Int): Map<String, Any?> = api.getUserfields("products", productId)

    /** A Basil flag on a product: its column on Basil Server, its userfield on grocy. */
    suspend fun isProductFlagged(productId: Int, flag: ProductFlag): Boolean = api.isProductFlagged(productId, flag)

    suspend fun setProductFlag(productId: Int, flag: ProductFlag, on: Boolean) {
        api.setProductFlag(productId, flag, on).orThrow()
    }

    /** Whether a label prints when this barcode is scanned in: its column on Basil Server, its userfield on grocy. */
    suspend fun isBarcodeAutoPrint(barcodeId: Int): Boolean = api.getProductBarcode(barcodeId).autoPrintLabel

    suspend fun getUserfieldDefinitions(): List<GrocyUserfieldDto> = api.getUserfieldDefinitions(emptyList())

    suspend fun createUserfield(request: UserfieldCreateRequest) {
        api.createUserfieldRaw(GrocyJson.encodeToJsonElement(request).jsonObject).orThrow()
    }

    // The name of the Grocy user the API key belongs to, if Grocy says
    suspend fun getCurrentUserName(): String? {
        val raw = api.getCurrentUser().orThrow().text.takeIf { it.isNotBlank() } ?: return null
        val parsed = GrocyJson.parseToJsonElement(raw).toPlainValue()
        val user = (if (parsed is List<*>) parsed.firstOrNull() else parsed) as? Map<*, *> ?: return null
        fun field(name: String) = (user[name] as? String)?.takeIf { it.isNotBlank() }
        return field("display_name") ?: field("username")
    }

    // --- plumbing ---

    private fun bookings(reply: GrocyReply): List<GrocyStockLogEntryDto> {
        if (reply.orThrow().text.isBlank()) return emptyList()
        return reply.decode()
    }

    private fun jsonBody(fields: Map<String, Any?>) = jsonFields(fields, keepNulls = false)
}

// --- Grocy's replies as the scanner's models ---

fun GrocyProductDto.toScanModel() = ProductDetails(
    id = id,
    name = name,
    description = description,
    location_id = locationId,
    shopping_location_id = shoppingLocationId,
    product_group_id = productGroupId,
    default_best_before_days = defaultBestBeforeDays ?: 0,
    default_price = defaultPrice,
    picture_file_name = pictureFileName,
    is_parent = isParent ?: 0,
    parent_product_id = parentProductId,
    no_own_stock = noOwnStock ?: 0,
    qu_id_purchase = quIdPurchase,
    qu_id_stock = quIdStock,
    qu_factor_purchase_to_stock = quFactorPurchaseToStock,
    default_best_before_days_after_freezing = defaultBestBeforeDaysAfterFreezing ?: 0,
    should_not_be_frozen = shouldNotBeFrozen ?: 0,
    brand = brand?.trim()?.takeIf { it.isNotEmpty() },
)

fun GrocyStockProductDetailsDto.toScanModel() = ProductResponse(
    product = (product ?: throw IllegalStateException("The server sent no product")).toScanModel(),
    last_price = lastPrice,
    stock_amount = stockAmount,
    stock_amount_aggregated = stockAmountAggregated,
    barcode = barcode?.toScanModel(),
)

fun GrocyProductBarcodeDto.toScanModel() = BarcodeDetails(
    id = id,
    barcode = barcode,
    product_id = productId,
    amount = amount,
)

fun GrocyProductStockEntryDto.toScanModel() = StockEntry(
    id = id,
    amount = amount ?: 0.0,
    best_before_date = bestBeforeDate,
    open = open ?: 0,
    location_id = locationId,
    stock_id = stockId,
    purchased_date = purchasedDate,
    opened_date = openedDate,
    price = price,
    shopping_location_id = shoppingLocationId,
    note = note,
)

fun GrocyLocationDto.toScanModel() = GrocyLocation(id = id, name = name, is_freezer = isFreezer ?: 0)

fun GrocyProductGroupDto.toScanModel() = GrocyProductGroup(
    id = id,
    name = name,
    userfields = ProductGroupUserfields(expiration_strategy = expirationStrategy),
)
