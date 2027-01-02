package com.basil.grocyscanner.data.repository

import com.basil.grocyscanner.domain.model.ProductDueRules
import com.basil.grocyscanner.domain.model.ManualProduct
import com.basil.grocyscanner.domain.model.DeleteImpact
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import com.basil.grocyscanner.domain.model.ManualProductDraft
import com.basil.grocyscanner.domain.model.ManualProductRules
import com.basil.grocyscanner.domain.model.NewProduct
import com.basil.grocyscanner.domain.model.NewProductChoice
import com.basil.grocyscanner.domain.model.NewProductLocation
import com.basil.grocyscanner.domain.model.NewProductOptions
import com.basil.grocyscanner.domain.model.NewProductOutcome
import com.basil.grocyscanner.domain.model.NewProductStock
import kotlinx.coroutines.launch
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CoroutineScope
import com.basil.grocyscanner.data.remote.GrocyShoppingListNotesRequest
import com.basil.grocyscanner.data.Connectivity
import com.basil.grocyscanner.domain.model.ShoppingListNote
import com.basil.grocyscanner.data.local.UnknownBarcodeLookup
import android.util.Log
import com.basil.grocyscanner.data.local.BasilSettings
import com.basil.grocyscanner.data.local.SettingsDataStore
import com.basil.grocyscanner.data.remote.BarcodeLookupRepository
import com.basil.grocyscanner.data.remote.GrocyApi
import com.basil.grocyscanner.data.remote.GrocyClientFactory
import com.basil.grocyscanner.data.remote.GrocyHttpException
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocyReply
import com.basil.grocyscanner.data.remote.GrocyStockProductDetailsDto
import com.basil.grocyscanner.data.remote.jsonFields
import com.basil.grocyscanner.data.remote.toFields
import com.basil.grocyscanner.data.remote.GrocyConnectionTestResult
import com.basil.grocyscanner.data.remote.GrocyCreateBarcodeRequest
import com.basil.grocyscanner.data.remote.GrocyCreatedObjectResponse
import com.basil.grocyscanner.data.remote.GrocyMapper
import com.basil.grocyscanner.data.remote.BasilIdeaIngredientDto
import com.basil.grocyscanner.data.remote.BasilRecipeFromIdeaDto
import com.basil.grocyscanner.data.remote.GrocyMealPlanNoteRequest
import com.basil.grocyscanner.data.remote.GrocyMealPlanEntryDto
import com.basil.grocyscanner.domain.model.MealSuggestion
import com.basil.grocyscanner.domain.model.RecipeIdeaOutcome
import com.basil.grocyscanner.data.remote.GrocyMealPlanProductRequest
import com.basil.grocyscanner.data.remote.GrocyMealPlanRecipeRequest
import com.basil.grocyscanner.data.remote.GrocyProductDto
import com.basil.grocyscanner.data.remote.ProductFlag
import com.basil.grocyscanner.data.remote.GrocyLocationStockEntryDto
import com.basil.grocyscanner.data.remote.GrocyShoppingListAddProductRequest
import com.basil.grocyscanner.data.remote.GrocyShoppingListClearRequest
import com.basil.grocyscanner.data.remote.GrocyShoppingListCreateRequest
import com.basil.grocyscanner.data.remote.GrocyShoppingListUpdateRequest
import com.basil.grocyscanner.data.remote.GrocySnapshot
import com.basil.grocyscanner.data.remote.GrocyStockAddRequest
import com.basil.grocyscanner.data.remote.GrocyStockConsumeRequest
import com.basil.grocyscanner.data.remote.GrocyStockInventoryRequest
import com.basil.grocyscanner.data.remote.GrocyStockTransferRequest
import com.basil.grocyscanner.data.remote.GrocyUrlValidator
import com.basil.grocyscanner.data.remote.MealPlanMapper
import com.basil.grocyscanner.domain.model.Leftovers
import com.basil.grocyscanner.domain.model.LeftoverOutcome
import com.basil.grocyscanner.domain.model.MealPlanWeek
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import com.basil.grocyscanner.domain.model.InventoryCategoryOption
import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.InventoryLocationOption
import com.basil.grocyscanner.domain.model.ItemCategorizer
import com.basil.grocyscanner.domain.model.ItemCategory
import com.basil.grocyscanner.domain.model.LookupSource
import com.basil.grocyscanner.domain.model.NewItemDraft
import com.basil.grocyscanner.domain.model.ScanEvent
import com.basil.grocyscanner.domain.model.ScanMode
import com.basil.grocyscanner.domain.model.ScanOutcome
import com.basil.grocyscanner.domain.model.ShoppingListItem
import com.basil.grocyscanner.domain.model.MealPlanIdeaOutcome
import com.basil.grocyscanner.domain.model.StockAuditOutcome
import com.basil.grocyscanner.domain.model.UNGROUPED_CATEGORY_ID
import com.basil.grocyscanner.notifications.LowStockNotifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID

class GrocyInventoryDataSource(
    private val lookupRepository: BarcodeLookupRepository,
    private val settingsStore: SettingsDataStore,
    private val lowStockNotifier: LowStockNotifier,
    // The last Grocy replies on disk, shown at once next time Basil opens
    private val cache: GrocyCache = GrocyCache(null),
    // Shopping list ticks the server hasn't heard about yet, kept on disk
    private val ticks: ShoppingTickQueue = ShoppingTickQueue(null),
    // Every other change made offline (stock, the shopping list, the plan), kept on disk
    private val changes: PendingChangeQueue = PendingChangeQueue(null),
    // Called when ticks or changes are left waiting for the connection, to sync them in the background
    private val onTicksWaiting: () -> Unit = {},
) {
    // The server's last answer behind Stock and Shop, before queued changes are laid over it
    @Volatile
    private var lastRaw: InventoryCacheBundle? = null
    private val syncMutex = Mutex()
    // Writes the disk cache without holding up the screens
    private val cacheScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val itemsFlow = MutableStateFlow<List<InventoryItem>>(emptyList())
    private val locationsFlow = MutableStateFlow<List<InventoryLocationOption>>(emptyList())
    private val categoriesFlow = MutableStateFlow<List<InventoryCategoryOption>>(emptyList())
    private val shoppingListFlow = MutableStateFlow<List<ShoppingListItem>>(emptyList())
    private val shoppingNotesFlow = MutableStateFlow<List<ShoppingListNote>>(emptyList())
    private val storesFlow = MutableStateFlow<List<com.basil.grocyscanner.domain.model.ShopStore>>(emptyList())
    private val scanEventsFlow = MutableStateFlow<List<ScanEvent>>(emptyList())

    @Volatile
    private var lastSnapshot: GrocySnapshot? = null

    /**
     * Stock's items: what Basil had last (in memory, or on disk from the last time it
     * ran) straight away, then fresh from Grocy. If Grocy can't be reached the last
     * items stay on screen; with none to show, the error goes to the screen instead.
     */
    fun observeItems(): Flow<List<InventoryItem>> = flow {
        if (itemsFlow.value.isEmpty()) publishCachedSnapshot()
        val cached = itemsFlow.value
        if (cached.isNotEmpty()) emit(cached)
        try {
            val snapshot = syncMutex.withLock {
                fetchAndStoreSnapshotLocked()
            }
            emit(snapshot.items)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            if (cached.isEmpty()) throw e
            Log.w(TAG, "Grocy unreachable, showing the last stock: ${e.message}")
        }
        emitAll(itemsFlow)
    }

    /** Puts the snapshot from the disk cache on the screens, if there is one for this server. */
    private suspend fun publishCachedSnapshot() {
        val settings = settingsStore.getCurrentSettings()
        val cached = withContext(Dispatchers.IO) {
            cache.readInventory(settings.grocyServerUrl)?.let { raw ->
                runCatching { raw to buildSnapshot(raw, settings) }
                    .onFailure { Log.w(TAG, "Cached stock unusable: ${it.message}") }
                    .getOrNull()
            }
        } ?: return
        syncMutex.withLock {
            // A fetch that finished first has newer data
            if (lastSnapshot == null) {
                lastRaw = cached.first
                publish(cached.second)
            }
        }
    }

    fun observeLocations(): Flow<List<InventoryLocationOption>> = locationsFlow.asStateFlow()

    fun observeCategories(): Flow<List<InventoryCategoryOption>> = categoriesFlow.asStateFlow()

    fun observeShoppingList(): Flow<List<ShoppingListItem>> = shoppingListFlow.asStateFlow()

    fun observeShoppingListNotes(): Flow<List<ShoppingListNote>> = shoppingNotesFlow.asStateFlow()

    /** The stores, for Shop's store filter. */
    fun observeStores(): Flow<List<com.basil.grocyscanner.domain.model.ShopStore>> = storesFlow.asStateFlow()

    fun observeRecentScanEvents(): Flow<List<ScanEvent>> = scanEventsFlow.asStateFlow()

    suspend fun refresh(): Result<Unit> {
        // What was done offline goes first, so the fresh read already has it
        if (hasPending() && syncPending().isSuccess) return Result.success(Unit)
        return try {
            syncMutex.withLock {
                fetchAndStoreSnapshotLocked()
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Grocy refresh failed: ${e.message}")
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    suspend fun testConnection(rawUrl: String, rawApiKey: String): Result<GrocyConnectionTestResult> {
        return withContext(Dispatchers.IO) {
            try {
                val validated = GrocyUrlValidator.validateAndNormalize(rawUrl)
                val valid = when (validated) {
                    is GrocyUrlValidator.ValidationResult.Valid -> validated
                    is GrocyUrlValidator.ValidationResult.Invalid -> {
                        return@withContext Result.failure(IllegalArgumentException(validated.reason))
                    }
                }
                val cleanKey = rawApiKey.trim()
                if (cleanKey.isEmpty()) {
                    return@withContext Result.failure(IllegalArgumentException("Enter your API key."))
                }

                val api = GrocyClientFactory.create(valid.normalizedBaseUrl, cleanKey)
                coroutineScope {
                    val infoDeferred = async { api.getSystemInfo() }
                    val productsDeferred = async { api.getProducts() }
                    val locationsDeferred = async { api.getLocations() }

                    val info = infoDeferred.await()
                    val products = productsDeferred.await()
                    val locations = locationsDeferred.await()

                    Result.success(
                        GrocyConnectionTestResult(
                            normalizedUrl = valid.normalizedBaseUrl,
                            serverLabel = info.server
                                ?.let { listOfNotNull("Basil Server", it.version?.takeIf { v -> v.isNotBlank() }).joinToString(" ") }
                                ?: info.grocyVersion?.version?.takeIf { it.isNotBlank() }?.let { "Grocy $it" }
                                ?: "a server",
                            productCount = products.size,
                            locations = locations,
                            isCleartextHttp = valid.isCleartextHttp,
                            serverGemini = info.serverGemini,
                            basilServer = info.basilServer,
                        ),
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Result.failure(IllegalStateException(formatErrorMessage(e), e))
            }
        }
    }

    suspend fun handleBarcodeScanned(
        barcode: String,
        mode: ScanMode,
    ): Result<ScanOutcome> {
        val cleanCode = barcode.trim().take(64)
        return try {
            val settings = settingsStore.getCurrentSettings()
            val (api, snapshot) = syncMutex.withLock {
                val client = createConfiguredClient(settings)
                val current = lastSnapshot ?: fetchAndStoreSnapshotLocked(client, settings)
                client to current
            }

            val byBarcodeResp = withContext(Dispatchers.IO) {
                runCatching { api.getProductByBarcode(cleanCode) }.getOrNull()
            }
            val matchedProductId: Int? = if (byBarcodeResp != null && byBarcodeResp.isSuccessful) {
                runCatching { byBarcodeResp.decode<GrocyStockProductDetailsDto>().product?.id }.getOrNull()
            } else {
                snapshot.barcodesByProductId.entries.firstOrNull { (_, list) ->
                    list.any { it.barcode.equals(cleanCode, ignoreCase = true) }
                }?.key
            }

            if (matchedProductId != null && matchedProductId > 0) {
                val productDefaultLocId = snapshot.productsById[matchedProductId]?.locationId?.toString()
                val existingItem = snapshot.items.firstOrNull {
                    grocyProductIdFromItemId(it.id) == matchedProductId && it.locationId == productDefaultLocId
                } ?: snapshot.items.firstOrNull { grocyProductIdFromItemId(it.id) == matchedProductId }
                    ?: syncMutex.withLock { fetchAndStoreSnapshotLocked(api, settings) }.items.firstOrNull {
                        grocyProductIdFromItemId(it.id) == matchedProductId
                    }

                if (existingItem != null) {
                    if (mode == ScanMode.ADD && existingItem.doNotBuy) {
                        return Result.success(ScanOutcome.DoNotBuyWarning(existingItem))
                    }
                    val delta = if (mode == ScanMode.ADD) 1 else -1
                    val targetLocId = existingItem.locationId?.toIntOrNull()?.takeIf { it > 0 }
                    val existingProduct = snapshot.productsById[matchedProductId]
                    if (mode == ScanMode.ADD) {
                        val outcome = withContext(Dispatchers.IO) {
                            addStockWithFallback(
                                api = api,
                                productId = matchedProductId,
                                amount = 1.0,
                                locationId = targetLocId,
                                product = existingProduct,
                            )
                        }
                        ensureWriteSuccess(outcome, "Failed to purchase stock")
                    } else if (existingItem.quantity > 0) {
                        val outcome = withContext(Dispatchers.IO) {
                            consumeStockWithLocationFallback(
                                api = api,
                                productId = matchedProductId,
                                amount = 1.0,
                                locationId = targetLocId,
                            )
                        }
                        ensureWriteSuccess(outcome, "Failed to consume stock")
                    }

                    val refreshed = syncMutex.withLock {
                        fetchAndStoreSnapshotLocked(api, settings)
                    }
                    val updatedItem = refreshed.items.firstOrNull { it.id == existingItem.id }
                        ?: refreshed.items.firstOrNull { grocyProductIdFromItemId(it.id) == matchedProductId }
                        ?: existingItem.copy(
                        quantity = (existingItem.quantity + delta).coerceAtLeast(0),
                        productQuantity = existingItem.productQuantity.takeIf { it >= 0 }?.let { (it + delta).coerceAtLeast(0) } ?: -1,
                    )

                    recordLocalScanEvent(
                        itemId = updatedItem.id,
                        itemName = updatedItem.name,
                        barcode = updatedItem.barcode ?: cleanCode,
                        delta = if (mode == ScanMode.REMOVE && existingItem.quantity == 0) 0 else delta,
                        resultingQuantity = updatedItem.quantity,
                        locationName = updatedItem.effectiveLocationName,
                    )

                    val outcome = if (mode == ScanMode.ADD) {
                        ScanOutcome.Incremented(updatedItem)
                    } else {
                        val triggeredLow = updatedItem.isLowStock && settings.notificationsEnabled
                        if (triggeredLow) {
                            lowStockNotifier.notifyItemLowStock(updatedItem)
                        }
                        ScanOutcome.Decremented(updatedItem, triggeredLow)
                    }
                    return Result.success(outcome)
                }
            }

            if (mode == ScanMode.REMOVE) {
                return Result.success(ScanOutcome.UnknownForRemove(cleanCode))
            }

            val draft = when (settings.unknownBarcodeLookup) {
                UnknownBarcodeLookup.BASIL -> lookupRepository.lookupBarcode(api, cleanCode)
                UnknownBarcodeLookup.GROCY -> grocyLookupDraft(api, cleanCode) ?: manualDraft(
                    cleanCode,
                    warning = "The server's barcode lookup didn't know it. Enter the details once and Basil will remember it.",
                )
                UnknownBarcodeLookup.OFF -> manualDraft(cleanCode)
            }

            // Where a new product goes when nothing chooses one, not the first by name
            val suggestedLoc = newProductLocationId(snapshot, produce = false)
                ?.let { id -> snapshot.locationOptions.firstOrNull { it.id == id.toString() } }
                ?: snapshot.locationOptions.firstOrNull()
            val suggestedGroup = GrocyMapper.suggestProductGroup(
                groups = snapshot.productGroups,
                category = draft.category,
                itemName = draft.name,
            )
            Result.success(
                ScanOutcome.NewItemDraftReady(
                    draft.copy(
                        locationId = suggestedLoc?.id,
                        locationName = suggestedLoc?.name,
                        productGroupId = suggestedGroup?.id?.toString(),
                        productGroupName = suggestedGroup?.name,
                    ),
                ),
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Grocy scan error: ${e.message}")
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /**
     * A new product for [barcode] from Basil Server's catalog lookup, or blank to fill in when the
     * server doesn't look barcodes up.
     */
    suspend fun lookupForDraft(barcode: String): NewItemDraft {
        val settings = settingsStore.getCurrentSettings()
        if (settings.unknownBarcodeLookup != UnknownBarcodeLookup.BASIL) return manualDraft(barcode)
        return lookupRepository.lookupBarcode(createConfiguredClient(settings), barcode)
    }

    /** A blank new product for [barcode], for the user to fill in. */
    private fun manualDraft(barcode: String, warning: String? = null): NewItemDraft {
        val cat = ItemCategorizer.categorize(name = "")
        return NewItemDraft(
            barcode = barcode,
            name = "",
            category = cat.category,
            quantity = 1,
            unit = cat.suggestedUnit,
            lowStockThreshold = cat.suggestedThreshold,
            imageUrl = null,
            notes = "",
            categorizationReason = cat.reason,
            source = LookupSource.ManualEntry,
            lookupWarning = warning,
        )
    }

    /**
     * Asks Grocy's barcode lookup plugin about [barcode] without adding anything: the
     * name and picture fill the new product sheet. Null when it found nothing.
     */
    private suspend fun grocyLookupDraft(api: GrocyApi, barcode: String): NewItemDraft? {
        val json = withContext(Dispatchers.IO) {
            runCatching {
                val resp = api.externalBarcodeLookup(barcode, add = false)
                if (resp.isSuccessful) resp.text else null
            }.getOrNull()
        } ?: return null
        val found = runCatching { GrocyJson.parseToJsonElement(json).toFields() }.getOrNull() ?: return null
        val name = (found["name"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val imageUrl = (found["__image_url"] as? String)?.trim()?.takeIf { it.startsWith("http") }
        val cat = ItemCategorizer.categorize(name = name)
        return NewItemDraft(
            barcode = barcode,
            name = name,
            category = cat.category,
            quantity = 1,
            unit = cat.suggestedUnit,
            lowStockThreshold = cat.suggestedThreshold,
            imageUrl = imageUrl,
            notes = "",
            categorizationReason = cat.reason,
            source = LookupSource.Grocy,
        )
    }

    /**
     * The Scan screen's "Basil" lookup: Basil's own sources name [barcode], then the
     * product goes in Grocy with that barcode and no stock, for the scan to buy. Null
     * when no source knew it. The source's picture comes back for the caller to queue:
     * downloading it here would keep the scan waiting.
     */
    suspend fun createProductFromBasilLookup(barcode: String): BasilLookupProduct? {
        val cleanCode = barcode.trim().take(64)
        val api = createConfiguredClient(settingsStore.getCurrentSettings())
        val draft = lookupRepository.lookupBarcode(api, cleanCode)
        if (draft.source == LookupSource.ManualEntry || draft.name.isBlank()) return null
        val saved = saveItem(
            barcode = cleanCode,
            name = draft.name,
            category = draft.category,
            quantity = 0,
            unit = draft.unit,
            // No minimum: a scanned product only warns about low stock once someone sets one
            lowStockThreshold = 0,
            notes = draft.notes,
            brand = draft.brand.ifBlank { null },
        )
        return if (saved.isSuccess) BasilLookupProduct(imageUrl = draft.imageUrl) else null
    }

    /**
     * Produce picked on the Scan screen, the first time it's used: [plu] (the sticker's
     * code, 9 in front for organic) becomes the barcode of a product called [name]. A
     * product by that name already in Grocy just gets the code; otherwise one is made in
     * the Fresh Produce group, which is made too if Grocy has none. Gives the product's id.
     */
    suspend fun createProduceProduct(plu: String, name: String): Result<Int> {
        return try {
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            val sameName = withContext(Dispatchers.IO) { api.getProducts() }
                .firstOrNull { it.name.trim().equals(name.trim(), ignoreCase = true) }
            if (sameName != null) {
                withContext(Dispatchers.IO) {
                    api.createProductBarcode(GrocyCreateBarcodeRequest(productId = sameName.id, barcode = plu, amount = 1.0))
                }
                syncMutex.withLock { fetchAndStoreSnapshotLocked(api, settings) }
                return Result.success(sameName.id)
            }
            val groupId = withContext(Dispatchers.IO) { produceGroupId(api) }
            saveItem(
                barcode = plu,
                name = name,
                category = ItemCategory.PRODUCE,
                quantity = 0,
                unit = "",
                // No minimum: produce only warns about low stock once someone sets one
                lowStockThreshold = 0,
                notes = "PLU $plu",
                productGroupId = groupId?.toString(),
                produce = true,
            ).mapCatching { item -> requireNotNull(grocyProductIdFromItemId(item.id)) { "The server didn't say which product $name is" } }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /**
     * A product made by hand on the Scan screen for a barcode no lookup knew: [draft]'s name,
     * group, default location and stock unit, with its barcode and no stock. A location or unit
     * the server no longer has falls back as a looked-up product's does; a group it no longer
     * has is left off. Refused, in words, when another product has the barcode, or the name
     * where the server wants names unique (grocy; Basil Server before duplicate_names). Its
     * brand is saved where the server has brands. Gives the product's id.
     */
    suspend fun createManualProduct(draft: ManualProductDraft): Result<Int> {
        return try {
            val clean = ManualProduct.clean(draft)
            ManualProduct.nameError(clean.name)?.let { throw IllegalArgumentException(it) }
            require(clean.barcode.isNotEmpty()) { "There's no barcode to add." }
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            val productId = syncMutex.withLock {
                // Fresh: the scan just found nothing, but someone may have added it since
                val snapshot = fetchAndStoreSnapshotLocked(api, settings)
                val id = createProductLocked(api, settings, snapshot, clean)
                fetchAndStoreSnapshotLocked(api, settings)
                id
            }
            Result.success(productId)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: IllegalArgumentException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /**
     * New product, with no barcode (a roast for the freezer, meat from the butcher): [draft]'s
     * product, made as Create product makes one, then with [stock] its amount added at its
     * location, due [NewProductStock.dueDays] from today, and with [print] a label: the new
     * stock entry's, which is what gets scanned later, or with no stock the product's. Stock
     * that can't be added takes the product back out, so trying again doesn't make two. A
     * label that won't print doesn't undo anything; the outcome says so.
     */
    suspend fun createNewProduct(draft: ManualProductDraft, stock: NewProductStock?, print: Boolean): Result<NewProductOutcome> {
        return try {
            val clean = ManualProduct.clean(draft.copy(barcode = ""))
            ManualProduct.nameError(clean.name)?.let { throw IllegalArgumentException(it) }
            stock?.let { require(it.amount > 0.0) { "The amount has to be more than 0." } }
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            val outcome = syncMutex.withLock {
                val snapshot = fetchAndStoreSnapshotLocked(api, settings)
                val productId = createProductLocked(api, settings, snapshot, clean)
                val locationId = resolveGrocyLocationId(snapshot, clean.locationId, null)
                val freezer = snapshot.locations.firstOrNull { it.id == locationId }?.isFreezer == 1
                // Never booked without a date: the server would take the new product's shelf life of 0 as today
                val planned = stock?.let { NewProduct.due(it, LocalDate.now(), freezer) }
                if (stock != null && planned == null) {
                    runCatching { withContext(Dispatchers.IO) { api.deleteProduct(productId).isSuccessful } }
                    throw IllegalArgumentException("Pick a due date for it first.")
                }
                val due = planned?.date?.takeIf { it != NewProduct.NEVER_DUE }
                withContext(Dispatchers.IO) {
                    // Its shelf life becomes the product's, for the next one bought
                    planned?.productFields?.takeIf { it.isNotEmpty() }?.let { fields ->
                        runCatching { api.updateProductRaw(productId, jsonFields(fields, keepNulls = false)).isSuccessful }
                    }
                    var entryId: Int? = null
                    if (stock != null) {
                        val added = readWriteOutcome(
                            api.addStock(
                                productId,
                                GrocyStockAddRequest(
                                    amount = stock.amount,
                                    bestBeforeDate = (planned?.date ?: NewProduct.NEVER_DUE).toString(),
                                    transactionType = "purchase",
                                    locationId = locationId,
                                ),
                            ),
                        )
                        if (!added.isSuccessful) {
                            runCatching { api.deleteProduct(productId).isSuccessful }
                            ensureWriteSuccess(added, "Couldn't add it to stock")
                        }
                        entryId = runCatching { api.getProductStockEntries(productId).firstOrNull()?.id }.getOrNull()
                    }
                    val printed = if (!print) null else runCatching {
                        val reply = when (NewProduct.printTarget(addToStock = stock != null, printsLabels = true)) {
                            NewProduct.LabelTarget.STOCK_ENTRY -> entryId?.let { api.printStockEntryLabel(it) }
                            NewProduct.LabelTarget.PRODUCT -> api.printProductLabel(productId)
                            NewProduct.LabelTarget.NONE -> null
                        }
                        reply?.let { readWriteOutcome(it).isSuccessful } ?: false
                    }.getOrDefault(false)
                    NewProductOutcome(
                        productId = productId,
                        name = clean.name,
                        added = stock?.amount,
                        locationName = snapshot.locations.firstOrNull { it.id == locationId }?.name,
                        due = due,
                        labelPrinted = printed,
                        savedFields = planned?.productFields?.keys.orEmpty(),
                    )
                }.also { fetchAndStoreSnapshotLocked(api, settings) }
            }
            Result.success(outcome)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: IllegalArgumentException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /** What the New product sheet picks from, from Grocy as last read (read now if it never was). */
    suspend fun newProductOptions(): Result<NewProductOptions> {
        return try {
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            val snapshot = syncMutex.withLock { lastSnapshot ?: fetchAndStoreSnapshotLocked(api, settings) }
            // For the weight helper; without them it falls back to the standard factors
            val conversions = withContext(Dispatchers.IO) { runCatching { api.getUnitConversions() }.getOrDefault(emptyList()) }
                .mapNotNull { c -> c.factor?.let { com.basil.grocyscanner.domain.model.WeightConversion(c.productId, c.fromQuId, c.toQuId, it) } }
            Result.success(
                NewProductOptions(
                    groups = ManualProduct.sorted(snapshot.productGroups.map { NewProductChoice(it.id, it.name, strategy = it.expirationStrategy) }),
                    locations = ManualProduct.sorted(snapshot.locations.map { NewProductChoice(it.id, it.name, freezer = it.isFreezer == 1) }),
                    units = ManualProduct.sorted(snapshot.quantityUnits.map { NewProductChoice(it.id, it.name, it.namePlural) }),
                    conversions = conversions,
                    presetLocationId = settingsStore.getCurrentSettings().newProductLocationId,
                    rules = ManualProductRules(
                        brand = settings.productBrand,
                        duplicateNames = settings.duplicateNames,
                        existingNames = snapshot.productsById.values.map { it.name },
                        existingBrands = ManualProduct.brands(snapshot.productsById.values.map { it.brand }),
                    ),
                ),
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /**
     * Makes [clean]'s product, under [syncMutex] with a fresh [snapshot], and its barcode when it
     * has one. A location or unit the server no longer has falls back as a looked-up product's
     * does; a group it no longer has is left off. Refused, in words, when another product has the
     * barcode, or the name where the server wants names unique (grocy; Basil Server before
     * duplicate_names). Its brand is saved where the server has brands. Gives the product's id.
     */
    private suspend fun createProductLocked(api: GrocyApi, settings: BasilSettings, snapshot: GrocySnapshot, clean: ManualProductDraft): Int {
        if (clean.barcode.isNotEmpty()) {
            val barcodeOwner = snapshot.barcodesByProductId.entries.firstOrNull { (_, codes) ->
                codes.any { it.barcode.trim().equals(clean.barcode, ignoreCase = true) }
            }?.key
            if (barcodeOwner != null) {
                val owner = snapshot.productsById[barcodeOwner]?.name ?: "another product"
                throw IllegalStateException("$owner already has this barcode.")
            }
        }
        ManualProduct.nameRefusal(clean.name, snapshot.productsById.values.map { it.name }, settings.duplicateNames)
            ?.let { throw IllegalStateException(it) }
        val locationId = resolveGrocyLocationId(snapshot, clean.locationId, null)
        val unitId = clean.unitId?.takeIf { id -> snapshot.quantityUnits.any { it.id == id } }
            ?: resolveQuantityUnitId("", null, snapshot.quantityUnits)
        val groupId = clean.groupId?.takeIf { id -> snapshot.productGroups.any { it.id == id } }
        val preferGrocy4 = snapshot.productsById.isEmpty() ||
            snapshot.productsById.values.any { it.quIdConsume != null || it.quIdPrice != null }
        val id = withContext(Dispatchers.IO) {
            createProductWithFallback(
                api = api,
                name = clean.name,
                description = null,
                locationId = locationId,
                productGroupId = groupId,
                quantityUnitId = unitId,
                // No minimum: a product made by hand only warns about low stock once someone sets one
                minStockAmount = 0,
                preferGrocy4Units = preferGrocy4,
                brand = clean.brand.takeIf { settings.productBrand },
            )
        }
        if (clean.barcode.isNotEmpty()) {
            try {
                withContext(Dispatchers.IO) {
                    api.createProductBarcode(GrocyCreateBarcodeRequest(productId = id, barcode = clean.barcode, amount = 1.0))
                }
            } catch (e: Exception) {
                // A product the scan can't find again is no use: take it back out
                if (e is CancellationException) throw e
                withContext(Dispatchers.IO) { runCatching { api.deleteProduct(id) } }
                throw e
            }
        }
        // Typed in by a person, so there's nothing for To review to catch: it starts looked over
        // (Basil Server's product_review; grocy has no such call, and its refusal is let go)
        withContext(Dispatchers.IO) { runCatching { api.markProductsReviewed(listOf(id)) } }
        return id
    }

    /** The Create product sheet's rules on this server, with the product names as last read. */
    suspend fun manualProductRules(): ManualProductRules {
        val settings = settingsStore.getCurrentSettings()
        return ManualProductRules(
            brand = settings.productBrand,
            duplicateNames = settings.duplicateNames,
            existingNames = lastSnapshot?.productsById?.values?.map { it.name }.orEmpty(),
            existingBrands = ManualProduct.brands(lastSnapshot?.productsById?.values?.map { it.brand }.orEmpty()),
        )
    }

    // Grocy's Fresh Produce group (or one just called Produce); made if there's neither
    private suspend fun produceGroupId(api: GrocyApi): Int? {
        fun find(groups: List<com.basil.grocyscanner.data.remote.GrocyProductGroupDto>) =
            groups.firstOrNull { it.name.trim().equals(PRODUCE_GROUP, ignoreCase = true) }
                ?: groups.firstOrNull { it.name.trim().equals("Produce", ignoreCase = true) }
        find(api.getProductGroups())?.let { return it.id }
        val made = readWriteOutcome(api.createObject("product_groups", jsonFields(mapOf("name" to PRODUCE_GROUP), keepNulls = false)), captureBody = true)
        if (!made.isSuccessful) return null
        return made.responseBodyText
            ?.let { runCatching { GrocyJson.decodeFromString<GrocyCreatedObjectResponse>(it) }.getOrNull() }
            ?.createdObjectId
            ?: find(api.getProductGroups())?.id
    }

    suspend fun saveItem(
        id: String = "",
        barcode: String?,
        name: String,
        category: ItemCategory,
        quantity: Int,
        unit: String,
        lowStockThreshold: Int,
        notes: String,
        locationId: String? = null,
        productGroupId: String? = null,
        // Made from the produce picker: with no location of its own, a new one goes in a fridge
        produce: Boolean = false,
        // The product's brand; null leaves it as it is. Saved on Basil Server only.
        brand: String? = null,
    ): Result<InventoryItem> {
        return try {
            val cleanName = name.trim().take(120)
            require(cleanName.isNotEmpty()) { "Item name cannot be blank" }
            val cleanUnit = unit.trim().ifBlank { category.defaultUnit }.take(30)
            val cleanNotes = notes.trim().take(300)
            val cleanBarcode = barcode?.trim()?.takeIf { it.isNotBlank() }?.take(64)
            val clampedQty = quantity.coerceIn(0, 100000)
            val clampedThreshold = lowStockThreshold.coerceIn(0, 10000)

            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            val cleanBrand = brand?.trim()?.take(80)?.takeIf { settings.productBrand }

            val savedItem = syncMutex.withLock {
                val snapshot = lastSnapshot ?: fetchAndStoreSnapshotLocked(api, settings)

                val existingByBarcodeId = if (id.isBlank() && cleanBarcode != null) {
                    snapshot.barcodesByProductId.entries.firstOrNull { (_, list) ->
                        list.any { it.barcode.equals(cleanBarcode, ignoreCase = true) }
                    }?.key
                } else {
                    null
                }

                val targetProductId = existingByBarcodeId ?: grocyProductIdFromItemId(id)
                val isNewProduct = targetProductId == null || targetProductId <= 0

                val existingProduct = targetProductId?.let { snapshot.productsById[it] }
                val resolvedLocationId = resolveGrocyLocationId(
                    snapshot = snapshot,
                    requestedLocationId = locationId?.toIntOrNull(),
                    fallbackLocationId = existingProduct?.locationId,
                    produce = produce,
                )
                val resolvedProductGroupId = resolveGrocyProductGroupId(
                    snapshot = snapshot,
                    requestedProductGroupId = productGroupId,
                    existingProductGroupId = existingProduct?.productGroupId,
                    isNewProduct = isNewProduct,
                    category = category,
                    itemName = cleanName,
                )
                val quantityUnitId = resolveQuantityUnitId(
                    unitLabel = cleanUnit,
                    existingUnitId = existingProduct?.quIdStock,
                    quantityUnits = snapshot.quantityUnits,
                )

                val encodedDescription = GrocyMapper.descriptionFromNotes(cleanNotes)
                val supportsGrocy4QuantityUnits = snapshot.productsById.values.any {
                    it.quIdConsume != null || it.quIdPrice != null
                }

                val productId: Int
                val eventDelta: Int

                if (isNewProduct) {
                    productId = withContext(Dispatchers.IO) {
                        createProductWithFallback(
                            api = api,
                            name = cleanName,
                            description = encodedDescription,
                            locationId = resolvedLocationId,
                            productGroupId = resolvedProductGroupId,
                            quantityUnitId = quantityUnitId,
                            minStockAmount = clampedThreshold,
                            preferGrocy4Units = supportsGrocy4QuantityUnits || snapshot.productsById.isEmpty(),
                            brand = cleanBrand,
                        )
                    }

                    if (cleanBarcode != null) {
                        withContext(Dispatchers.IO) {
                            api.createProductBarcode(
                                GrocyCreateBarcodeRequest(
                                    productId = productId,
                                    barcode = cleanBarcode,
                                    amount = 1.0,
                                ),
                            )
                        }
                    }

                    if (clampedQty > 0) {
                        val addOutcome = withContext(Dispatchers.IO) {
                            addStockWithFallback(
                                api = api,
                                productId = productId,
                                amount = clampedQty.toDouble(),
                                locationId = resolvedLocationId,
                                product = null,
                            )
                        }
                        ensureWriteSuccess(addOutcome, "Failed to set initial stock")
                    }
                    eventDelta = clampedQty
                } else if (existingByBarcodeId != null) {
                    productId = existingByBarcodeId
                    if (clampedQty > 0) {
                        val addOutcome = withContext(Dispatchers.IO) {
                            addStockWithFallback(
                                api = api,
                                productId = productId,
                                amount = clampedQty.toDouble(),
                                locationId = resolvedLocationId,
                                product = existingProduct,
                            )
                        }
                        ensureWriteSuccess(addOutcome, "Failed to purchase stock")
                    }
                    eventDelta = clampedQty
                } else {
                    productId = targetProductId
                    val existingItem = snapshot.items.firstOrNull { it.id == id }
                        ?: snapshot.items.firstOrNull { grocyProductIdFromItemId(it.id) == productId }
                    val currentQty = existingItem?.quantity ?: 0
                    // Editing a product sets its default location; stock stays where it is
                    val stockLocationId = existingItem?.locationId?.toIntOrNull()?.takeIf { it > 0 } ?: resolvedLocationId
                    val hasMultipleLocations = snapshot.items.count {
                        grocyProductIdFromItemId(it.id) == productId
                    } > 1
                    val productDefaultLocationId = resolvedLocationId

                    val explicitNewUnitId = findExplicitlyChangedUnitId(
                        unitLabel = cleanUnit,
                        existingProduct = existingProduct,
                        quantityUnits = snapshot.quantityUnits,
                    )
                    val updateOutcome = withContext(Dispatchers.IO) {
                        updateProductWithFallback(
                            api = api,
                            productId = productId,
                            name = cleanName,
                            description = encodedDescription,
                            locationId = productDefaultLocationId,
                            productGroupId = resolvedProductGroupId,
                            existingProductGroupId = existingProduct?.productGroupId,
                            minStockAmount = clampedThreshold,
                            changedUnitId = explicitNewUnitId,
                            brand = cleanBrand,
                        )
                    }
                    ensureWriteSuccess(updateOutcome, "Failed to update the product")

                    if (clampedQty != currentQty) {
                        val qtyDelta = clampedQty - currentQty
                        val stockAdjustLocationId = stockLocationId
                        if (hasMultipleLocations) {
                            if (qtyDelta > 0) {
                                val addOutcome = withContext(Dispatchers.IO) {
                                    addStockWithFallback(
                                        api = api,
                                        productId = productId,
                                        amount = qtyDelta.toDouble(),
                                        locationId = stockAdjustLocationId,
                                        product = existingProduct,
                                    )
                                }
                                ensureWriteSuccess(addOutcome, "Failed to purchase stock")
                            } else {
                                val consumeOutcome = withContext(Dispatchers.IO) {
                                    consumeStockWithLocationFallback(
                                        api = api,
                                        productId = productId,
                                        amount = (-qtyDelta).toDouble(),
                                        locationId = stockAdjustLocationId,
                                    )
                                }
                                ensureWriteSuccess(consumeOutcome, "Failed to consume stock")
                            }
                        } else {
                            val invOutcome = withContext(Dispatchers.IO) {
                                setInventoryWithFallback(
                                    api = api,
                                    productId = productId,
                                    currentAmount = currentQty,
                                    newAmount = clampedQty,
                                    locationId = stockAdjustLocationId,
                                    product = existingProduct,
                                )
                            }
                            ensureWriteSuccess(invOutcome, "Failed to update the stock count")
                        }
                    }
                    eventDelta = clampedQty - currentQty
                }

                val refreshed = fetchAndStoreSnapshotLocked(api, settings)
                val resolvedGroupObj = resolvedProductGroupId?.let { gid ->
                    refreshed.productGroups.firstOrNull { it.id == gid }
                }
                val item = refreshed.items.firstOrNull {
                    grocyProductIdFromItemId(it.id) == productId &&
                        it.locationId == resolvedLocationId.toString()
                }
                    ?: refreshed.items.firstOrNull { it.id == id }
                    ?: refreshed.items.firstOrNull { grocyProductIdFromItemId(it.id) == productId }
                    ?: InventoryItem(
                        id = productId.toString(),
                        barcode = cleanBarcode,
                        name = cleanName,
                        category = category,
                        quantity = clampedQty,
                        unit = cleanUnit,
                        lowStockThreshold = clampedThreshold,
                        locationId = resolvedLocationId.toString(),
                        locationName = refreshed.locations.firstOrNull { it.id == resolvedLocationId }?.name,
                        productGroupId = resolvedGroupObj?.id?.toString(),
                        productGroupName = resolvedGroupObj?.name,
                        notes = cleanNotes,
                    )

                recordLocalScanEvent(
                    itemId = item.id,
                    itemName = item.name,
                    barcode = item.barcode,
                    delta = eventDelta,
                    resultingQuantity = item.quantity,
                    locationName = item.effectiveLocationName,
                )
                item
            }

            if (savedItem.isLowStock && settings.notificationsEnabled) {
                lowStockNotifier.notifyItemLowStock(savedItem)
            }
            Result.success(savedItem)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Grocy saveItem error: ${e.message}")
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    suspend fun adjustQuantity(item: InventoryItem, delta: Int): Result<InventoryItem> {
        return try {
            val productId = grocyProductIdFromItemId(item.id)
                ?: throw IllegalArgumentException("Invalid product ID.")
            if (delta == 0 || (item.quantity == 0 && delta < 0)) {
                return Result.success(item)
            }

            val settings = settingsStore.getCurrentSettings()
            val targetLocationId = item.locationId?.toIntOrNull()?.takeIf { it > 0 }
            // Offline: kept, shown at once and sent once the server's back
            if (!Connectivity.isOnline) return Result.success(queueAdjust(item, productId, delta, targetLocationId, settings))
            val api = createConfiguredClient(settings)

            val updated = syncMutex.withLock {
                val product = lastSnapshot?.productsById?.get(productId)
                if (delta > 0) {
                    val outcome = withContext(Dispatchers.IO) {
                        addStockWithFallback(
                            api = api,
                            productId = productId,
                            amount = delta.toDouble(),
                            locationId = targetLocationId,
                            product = product,
                        )
                    }
                    ensureWriteSuccess(outcome, "Failed to purchase stock")
                } else {
                    val amountToConsume = (-delta).coerceAtMost(item.quantity).coerceAtLeast(1)
                    val outcome = withContext(Dispatchers.IO) {
                        consumeStockWithLocationFallback(
                            api = api,
                            productId = productId,
                            amount = amountToConsume.toDouble(),
                            locationId = targetLocationId,
                        )
                    }
                    ensureWriteSuccess(outcome, "Failed to consume stock")
                }

                val refreshed = fetchAndStoreSnapshotLocked(api, settings)
                refreshed.items.firstOrNull { it.id == item.id }
                    ?: refreshed.items.firstOrNull {
                        grocyProductIdFromItemId(it.id) == productId && it.locationId == item.locationId
                    }
                    ?: item.copy(
                        quantity = (item.quantity + delta).coerceAtLeast(0),
                        productQuantity = item.productQuantity.takeIf { it >= 0 }?.let { (it + delta).coerceAtLeast(0) } ?: -1,
                    )
            }

            recordLocalScanEvent(
                itemId = updated.id,
                itemName = updated.name,
                barcode = updated.barcode,
                delta = delta,
                resultingQuantity = updated.quantity,
                locationName = updated.effectiveLocationName,
            )

            if (delta < 0 && updated.isLowStock && settings.notificationsEnabled) {
                lowStockNotifier.notifyItemLowStock(updated)
            }
            Result.success(updated)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Grocy adjustQuantity error: ${e.message}")
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /** [adjustQuantity] while offline: the change is queued and shown, and the item as it now looks comes back. */
    private suspend fun queueAdjust(item: InventoryItem, productId: Int, delta: Int, locationId: Int?, settings: BasilSettings): InventoryItem {
        val product = lastSnapshot?.productsById?.get(productId)
        val now = System.currentTimeMillis()
        val change = if (delta > 0) {
            PendingChange.StockAdd(
                id = UUID.randomUUID().toString(),
                serverUrl = settings.grocyServerUrl,
                at = now,
                label = "Buying $delta ${item.name}",
                productId = productId,
                amount = delta.toDouble(),
                locationId = locationId,
                bestBeforeDate = computePreferredBestBeforeDate(product),
                purchasedDate = currentIsoDate(0),
            )
        } else {
            val amount = (-delta).coerceAtMost(item.quantity).coerceAtLeast(1)
            PendingChange.StockConsume(
                id = UUID.randomUUID().toString(),
                serverUrl = settings.grocyServerUrl,
                at = now,
                label = "Using $amount ${item.name}",
                productId = productId,
                amount = amount.toDouble(),
                locationId = locationId,
            )
        }
        queueChange(change)
        val updated = lastSnapshot?.items?.firstOrNull { it.id == item.id }
            ?: item.copy(
                quantity = (item.quantity + delta).coerceAtLeast(0),
                productQuantity = item.productQuantity.takeIf { it >= 0 }?.let { (it + delta).coerceAtLeast(0) } ?: -1,
            )
        recordLocalScanEvent(
            itemId = updated.id,
            itemName = updated.name,
            barcode = updated.barcode,
            delta = delta,
            resultingQuantity = updated.quantity,
            locationName = updated.effectiveLocationName,
        )
        return updated
    }

    /** Keeps [change] for the server, shows it on Stock and Shop at once, and has it sent once there's a connection. */
    private suspend fun queueChange(change: PendingChange) {
        withContext(Dispatchers.IO) { changes.add(change) }
        showLocalChanges()
        onTicksWaiting()
    }

    /**
     * Stock and Shop again from the server's last answer with what's queued laid over it. Not
     * under [syncMutex]: a sync waiting on a server that doesn't answer mustn't hold up a tap.
     */
    private suspend fun showLocalChanges() {
        val settings = settingsStore.getCurrentSettings()
        val raw = lastRaw ?: withContext(Dispatchers.IO) { cache.readInventory(settings.grocyServerUrl) }?.also { lastRaw = it }
        if (raw != null) publish(withContext(Dispatchers.Default) { buildSnapshot(raw, settings) })
    }

    /** How many changes made offline are waiting for the server, ticks included. */
    val pendingCount: kotlinx.coroutines.flow.Flow<Int> =
        kotlinx.coroutines.flow.combine(ticks.size, changes.size) { t, c -> t + c }

    /** What the server refused when changes made offline were sent, since last asked. */
    suspend fun takeRefusedChanges(): List<String> = withContext(Dispatchers.IO) { changes.takeRefused() }

    /**
     * Takes back the queued change [changeId] (a scan undone before it was ever sent). True if
     * it was still waiting; false if it went already, and the server has to undo it.
     */
    suspend fun cancelQueuedChange(changeId: String): Boolean {
        val removed = withContext(Dispatchers.IO) { changes.removeId(changeId) }
        if (removed) showLocalChanges()
        return removed
    }

    /**
     * A scan made offline: [amount] of [productId] bought (into [locationId]) or used ([consume];
     * [spoiled] when thrown out, [open] when opened instead), queued for the server and shown
     * on Stock at once. Its due date counts from today, as the product's default says. The
     * queued change's id comes back, so the scan can be undone before it's sent.
     */
    suspend fun queueScan(
        productId: Int,
        productName: String,
        amount: Double,
        consume: Boolean,
        open: Boolean = false,
        spoiled: Boolean = false,
        locationId: Int? = null,
        bestBeforeDate: String? = null,
    ): String {
        val settings = settingsStore.getCurrentSettings()
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val count = OfflineChanges.amountText(amount)
        val change = when {
            open -> PendingChange.StockOpen(id, settings.grocyServerUrl, now, "Opening $count $productName", productId, amount)
            consume -> PendingChange.StockConsume(
                id, settings.grocyServerUrl, now,
                (if (spoiled) "Throwing out $count " else "Using $count ") + productName,
                productId, amount, locationId, spoiled,
            )
            else -> PendingChange.StockAdd(
                id, settings.grocyServerUrl, now, "Buying $count $productName", productId, amount, locationId,
                bestBeforeDate = bestBeforeDate ?: computePreferredBestBeforeDate(productDto(productId, settings)),
                purchasedDate = currentIsoDate(0),
            )
        }
        queueChange(change)
        return id
    }

    /**
     * What Basil saved last of the product with [barcode], for a scan made offline: the product,
     * how many one scan counts for, and how many are in stock with the queued changes in.
     * Null if Basil never saw that barcode.
     */
    /** [gs1]: [barcode] is a GS1 code's GTIN, which may be saved in another of its forms. */
    suspend fun offlineProduct(barcode: String, gs1: Boolean = false): OfflineProduct? {
        val settings = settingsStore.getCurrentSettings()
        val raw = lastRaw ?: withContext(Dispatchers.IO) { cache.readInventory(settings.grocyServerUrl) } ?: return null
        val code = barcode.trim()
        val row = raw.barcodes.firstOrNull { it.barcode.trim() == code }
            // A GS1 code's GTIN (Gs1Code) may be saved in another form: a UPC-A as its 13-digit EAN form, say
            ?: if (gs1) com.basil.grocyscanner.domain.model.Gs1Code.barcodeForms(code).drop(1)
                .firstNotNullOfOrNull { f -> raw.barcodes.firstOrNull { it.barcode.trim() == f } } else null
        val product = raw.products.firstOrNull { it.id == row?.productId }
            // Grocy's own codes for a product: "grcy:p:<id>", with more after on an entry's label
            ?: code.takeIf { it.startsWith("grcy:p:") }?.split(':')?.getOrNull(2)?.toIntOrNull()?.let { id -> raw.products.firstOrNull { it.id == id } }
            ?: return null
        return OfflineProduct(product, barcodeAmount = row?.amount?.takeIf { it > 0.0 } ?: 1.0, stockAmount = offlineStockOf(product.id, settings))
    }

    /** How many of [productId] Basil thinks are in stock, offline, with the queued changes in. */
    suspend fun offlineStockOf(productId: Int, settings: BasilSettings? = null): Double {
        val s = settings ?: settingsStore.getCurrentSettings()
        val raw = lastRaw ?: withContext(Dispatchers.IO) { cache.readInventory(s.grocyServerUrl) } ?: return 0.0
        val shown = OfflineChanges.overlayInventory(raw, withContext(Dispatchers.IO) { changes.all() })
        return shown.stock.firstOrNull { it.productId == productId }?.amount ?: 0.0
    }

    private fun productDto(productId: Int, settings: BasilSettings): GrocyProductDto? =
        lastSnapshot?.productsById?.get(productId) ?: lastRaw?.products?.firstOrNull { it.id == productId }

    suspend fun deleteItem(itemId: String): Result<Unit> {
        return try {
            val productId = grocyProductIdFromItemId(itemId)
                ?: throw IllegalArgumentException("Invalid product ID.")
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)

            syncMutex.withLock {
                val resp = withContext(Dispatchers.IO) {
                    api.deleteProduct(productId)
                }
                ensureSuccess(resp, "Failed to delete the product")
                fetchAndStoreSnapshotLocked(api, settings)
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Grocy deleteItem error: ${e.message}")
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /**
     * Ticks [item] off, or back on, at once and remembers it on disk; then tells the server,
     * now if Basil is online or once it's back. Never fails: offline, the tick just waits.
     */
    suspend fun toggleShoppingListItemDone(item: ShoppingListItem): Result<Unit> {
        val settings = settingsStore.getCurrentSettings()
        if (!settings.isGrocyConfigured) {
            return Result.failure(IllegalStateException("The server URL and API key are not set up."))
        }
        // Put on the list offline and not sent yet: the queued add carries the tick
        if (item.id < 0) {
            withContext(Dispatchers.IO) { changes.tickAdded(item.id, !item.isDone) }
            showLocalChanges()
            return Result.success(Unit)
        }
        val tick = PendingTick(
            serverUrl = settings.grocyServerUrl,
            itemId = item.id,
            done = !item.isDone,
            // What's on screen is the server's value unless a tick is already waiting, and then
            // the queue keeps the server's value from that first one
            baseDone = item.isDone,
            at = System.currentTimeMillis(),
        )
        withContext(Dispatchers.IO) { ticks.add(tick) }
        lastSnapshot?.let { snapshot ->
            publish(
                snapshot.copy(
                    shoppingListItems = snapshot.shoppingListItems.map {
                        if (it.id == item.id) it.copy(isDone = tick.done) else it
                    },
                ),
            )
        }
        if (Connectivity.isOnline) {
            syncPending()
        } else {
            onTicksWaiting()
        }
        return Result.success(Unit)
    }

    /** True if the server answers at all; each answer (or none) also updates [Connectivity]. */
    suspend fun ping(): Boolean {
        val settings = settingsStore.getCurrentSettings()
        if (!settings.isGrocyConfigured) return false
        return try {
            withContext(Dispatchers.IO) { createConfiguredClient(settings).getSystemInfo() }
            true
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Connectivity.isOnline
        }
    }

    /** Whether ticks or other changes made offline are waiting to be sent to the server. */
    suspend fun hasPending(): Boolean {
        val url = settingsStore.getCurrentSettings().grocyServerUrl
        return withContext(Dispatchers.IO) { ticks.hasPending(url) || changes.forServer(url).isNotEmpty() }
    }

    /**
     * Sends what was done while offline, in the order it was done, then reads the server again.
     * Shopping list ticks go first: a tick on an item deleted on the server meanwhile is dropped,
     * as is one the server already shows. Then every other change, as it would have been sent
     * then. One the server refuses (not enough in stock any more, say) is dropped and noted for
     * Basil to say ([takeRefusedChanges]). The count sent comes back; a failure means the server
     * still can't be reached, and what's left stays queued (and on screen) for next time.
     */
    suspend fun syncPending(): Result<Int> {
        val refused = mutableListOf<String>()
        return try {
            val settings = settingsStore.getCurrentSettings()
            if (!settings.isGrocyConfigured) return Result.success(0)
            withContext(Dispatchers.IO) {
                ticks.keepOnly(settings.grocyServerUrl)
                changes.keepOnly(settings.grocyServerUrl)
            }
            if (!hasPending()) return Result.success(0)
            val api = createConfiguredClient(settings)
            var sent = 0
            syncMutex.withLock {
                // Read under the lock: a sync that ran just before may have sent some already
                val pendingTicks = withContext(Dispatchers.IO) { ticks.forServer(settings.grocyServerUrl) }
                if (pendingTicks.isNotEmpty()) withContext(Dispatchers.IO) {
                    val rows = api.getShoppingList().associateBy { it.id }
                    for (tick in pendingTicks) {
                        when (ShoppingTicks.decide(tick, rows)) {
                            TickDecision.GONE, TickDecision.ALREADY_THERE -> ticks.remove(tick)
                            TickDecision.SEND -> {
                                val resp = api.updateShoppingListItem(
                                    tick.itemId,
                                    GrocyShoppingListUpdateRequest(done = if (tick.done) 1 else 0),
                                )
                                when {
                                    resp.isSuccessful -> { ticks.remove(tick); sent++ }
                                    // Deleted between the read and the write
                                    resp.code == 404 -> ticks.remove(tick)
                                    // The server is there but won't take it (no permission, say): retrying won't help
                                    resp.code in 400..499 -> {
                                        Log.w(TAG, "Server refused a queued tick (HTTP ${resp.code}); dropped")
                                        ticks.remove(tick)
                                    }
                                    else -> throw GrocyHttpException(resp.code, resp.text)
                                }
                            }
                        }
                    }
                }
                val pendingChanges = withContext(Dispatchers.IO) { changes.forServer(settings.grocyServerUrl) }
                withContext(Dispatchers.IO) {
                    for (change in pendingChanges) {
                        val (answer, why) = sendChange(api, change)
                        when (answer) {
                            OfflineChanges.Answer.SENT -> { changes.remove(change); sent++ }
                            OfflineChanges.Answer.REFUSED -> {
                                Log.w(TAG, "Server refused a queued change: $why")
                                changes.remove(change)
                                refused += "${change.label}: ${why ?: "the server refused it"}"
                            }
                            // The rest wait, in order, for the server to be there again
                            OfflineChanges.Answer.RETRY -> throw IOException(why ?: GrocyClientFactory.UNREACHABLE)
                        }
                    }
                }
                fetchAndStoreSnapshotLocked(api, settings)
            }
            Result.success(sent)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Changes made offline not sent yet: ${e.message}")
            onTicksWaiting()
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        } finally {
            withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { changes.noteRefused(refused) }
        }
    }

    /** Sends one queued [change]; how the server took it, and why not when it didn't. Throws when there's no answer. */
    private suspend fun sendChange(api: GrocyApi, change: PendingChange): Pair<OfflineChanges.Answer, String?> {
        fun answer(reply: GrocyReply, goneIsDone: Boolean = false): Pair<OfflineChanges.Answer, String?> {
            if (goneIsDone && reply.code == 404) return OfflineChanges.Answer.SENT to null
            val outcome = readWriteOutcome(reply)
            // A login page from a proxy in front of the server: it isn't the server's answer
            if (reply.isSuccessful && !outcome.isSuccessful) return OfflineChanges.Answer.RETRY to outcome.errorMessage
            return OfflineChanges.answerFor(reply.code) to (outcome.errorMessage ?: "HTTP ${reply.code}")
        }
        return when (change) {
            is PendingChange.StockAdd -> {
                fun request(location: Int?) = GrocyStockAddRequest(
                    amount = change.amount,
                    bestBeforeDate = change.bestBeforeDate,
                    price = change.price,
                    transactionType = "purchase",
                    locationId = location,
                    purchasedDate = change.purchasedDate,
                )
                var reply = api.addStock(change.productId, request(change.locationId))
                // A location that's gone since: the product's own default
                if (reply.code == 400 && change.locationId != null) reply = api.addStock(change.productId, request(null))
                answer(reply)
            }
            is PendingChange.StockConsume -> {
                fun request(location: Int?) = GrocyStockConsumeRequest(
                    amount = change.amount,
                    spoiled = change.spoiled,
                    locationId = location,
                    stockEntryId = change.stockEntryId,
                )
                var reply = api.consumeStock(change.productId, request(change.locationId))
                // Not enough left there any more: from wherever it is, as the server would pick
                if (reply.code == 400 && change.locationId != null && change.stockEntryId == null) {
                    reply = api.consumeStock(change.productId, request(null))
                }
                answer(reply)
            }
            is PendingChange.StockOpen ->
                answer(api.openStock(change.productId, com.basil.grocyscanner.data.remote.GrocyStockOpenRequest(change.amount, change.stockEntryId)))
            is PendingChange.ShoppingAdd -> {
                if (change.productId != null && !change.done) {
                    val reply = api.addProductToShoppingList(
                        GrocyShoppingListAddProductRequest(productId = change.productId, listId = change.listId, productAmount = change.amount, note = change.note),
                    )
                    // A server without add-product: a row of its own, as online
                    if (reply.code != 400) return answer(reply)
                }
                val body = GrocyJson.encodeToJsonElement(
                    GrocyShoppingListCreateRequest.serializer(),
                    GrocyShoppingListCreateRequest(
                        productId = change.productId,
                        note = change.note,
                        amount = change.amount,
                        shoppingListId = change.listId,
                        done = if (change.done) 1 else 0,
                        productGroupId = change.groupId,
                        shoppingLocationId = change.storeId,
                    ),
                ) as JsonObject
                answer(api.createObject("shopping_list", body))
            }
            is PendingChange.ShoppingEdit -> {
                // Another device may have changed it since: theirs stays
                val now = api.getShoppingList().firstOrNull { it.id == change.itemId }
                OfflineChanges.shoppingEditConflict(change, now)?.let { return OfflineChanges.Answer.REFUSED to it }
                answer(api.updateShoppingListItem(change.itemId, GrocyShoppingListUpdateRequest(amount = change.amount, note = change.note)))
            }
            is PendingChange.ShoppingRemove -> answer(api.deleteShoppingListItem(change.itemId), goneIsDone = true)
            is PendingChange.ShoppingClearDone -> {
                for (itemId in change.itemIds) {
                    val result = answer(api.deleteShoppingListItem(itemId), goneIsDone = true)
                    if (result.first != OfflineChanges.Answer.SENT) return result
                }
                OfflineChanges.Answer.SENT to null
            }
            is PendingChange.MealEdit -> {
                val now = api.objectRows("meal_plan", listOf("id=${change.entryId}")).firstOrNull { (it["id"] as? JsonPrimitive)?.content?.toIntOrNull() == change.entryId }
                val (send, kept) = OfflineChanges.mealEditFields(change, now)
                    ?: return OfflineChanges.Answer.REFUSED to "it was deleted from the plan on another device"
                val result = if (send.isEmpty()) OfflineChanges.Answer.SENT to null else answer(api.updateMealPlanEntry(change.entryId, send))
                // Only some went: the rest were changed on another device, and stay as it left them
                if (result.first == OfflineChanges.Answer.SENT && kept.isNotEmpty()) {
                    OfflineChanges.Answer.REFUSED to "its ${kept.joinToString(" and ") { it.replace('_', ' ') }} changed on another device meanwhile, so that was kept"
                } else {
                    result
                }
            }
            is PendingChange.MealDelete -> answer(api.deleteMealPlanEntry(change.entryId), goneIsDone = true)
            is PendingChange.ChoreDone -> {
                // Done on another device meanwhile: counted once, not twice
                val now = api.getChores().firstOrNull { it.choreId == change.choreId }
                    ?: return OfflineChanges.Answer.REFUSED to "the chore was deleted on another device"
                OfflineChanges.choreConflict(change, now.lastTrackedTime)?.let { return OfflineChanges.Answer.REFUSED to it }
                answer(
                    api.executeChore(
                        change.choreId,
                        com.basil.grocyscanner.data.remote.GrocyChoreExecuteRequest(trackedTime = change.trackedTime, skipped = change.skipped),
                    ),
                )
            }
        }
    }

    /** Replaces shopping list [listId]'s Notes in Grocy with [text]. */
    suspend fun updateShoppingListNotes(listId: Int, text: String): Result<Unit> {
        return try {
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            val html = ShoppingListNote.plainTextToHtml(text.take(5000))
            syncMutex.withLock {
                val resp = withContext(Dispatchers.IO) {
                    api.updateShoppingListNotes(listId, GrocyShoppingListNotesRequest(description = html))
                }
                ensureSuccess(resp, "Failed to save the shopping list notes")
                fetchAndStoreSnapshotLocked(api, settings)
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    suspend fun updateShoppingListItem(
        item: ShoppingListItem,
        amount: Double,
        note: String,
    ): Result<Unit> {
        return try {
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            val cleanAmount = amount.coerceIn(0.1, 10000.0)
            val cleanNote = note.trim().take(200)
            // Offline, or an item only on the list offline so far: queued
            if (!Connectivity.isOnline || item.id < 0) {
                // What the server had, so another device's change meanwhile isn't overwritten
                val server = lastRaw?.shoppingListEntries?.firstOrNull { it.id == item.id }
                queueChange(
                    PendingChange.ShoppingEdit(
                        UUID.randomUUID().toString(), settings.grocyServerUrl, System.currentTimeMillis(),
                        "Changing ${item.displayTitle} on the shopping list", item.id, cleanAmount, cleanNote,
                        baseAmount = server?.let { it.amount ?: 0.0 },
                        baseNote = server?.let { it.note.orEmpty() },
                    ),
                )
                return Result.success(Unit)
            }
            syncMutex.withLock {
                val resp = withContext(Dispatchers.IO) {
                    api.updateShoppingListItem(
                        item.id,
                        GrocyShoppingListUpdateRequest(
                            amount = cleanAmount,
                            note = cleanNote,
                        ),
                    )
                }
                ensureSuccess(resp, "Failed to update the shopping list item")
                fetchAndStoreSnapshotLocked(api, settings)
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    suspend fun addProductToShoppingList(
        productId: Int,
        amount: Double = 1.0,
        note: String? = null,
        listId: Int = 1,
    ): Result<Unit> {
        return try {
            val settings = settingsStore.getCurrentSettings()
            if (!Connectivity.isOnline) {
                queueShoppingProduct(settings, productId, amount, note, listId)
                return Result.success(Unit)
            }
            val api = createConfiguredClient(settings)
            syncMutex.withLock {
                addProductToShoppingListLocked(api, productId, amount, note, listId)
                fetchAndStoreSnapshotLocked(api, settings)
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /**
     * Puts each product on the shopping list with its amount, then reads Grocy once.
     * Returns how many were added; stops at the first one Grocy refuses.
     */
    suspend fun addProductsToShoppingList(products: List<Pair<Int, Double>>, listId: Int = 1): Result<Int> {
        if (products.isEmpty()) return Result.success(0)
        return try {
            val settings = settingsStore.getCurrentSettings()
            if (!Connectivity.isOnline) {
                products.forEach { (productId, amount) -> queueShoppingProduct(settings, productId, amount, null, listId) }
                return Result.success(products.size)
            }
            val api = createConfiguredClient(settings)
            syncMutex.withLock {
                try {
                    products.forEach { (productId, amount) ->
                        addProductToShoppingListLocked(api, productId, amount, note = null, listId = listId)
                    }
                } finally {
                    // Whatever made it onto the list shows up, even after a failure part way
                    fetchAndStoreSnapshotLocked(api, settings)
                }
            }
            Result.success(products.size)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    private suspend fun queueShoppingProduct(settings: BasilSettings, productId: Int, amount: Double, note: String?, listId: Int) {
        val name = productDto(productId, settings)?.name ?: "a product"
        queueChange(
            PendingChange.ShoppingAdd(
                id = UUID.randomUUID().toString(),
                serverUrl = settings.grocyServerUrl,
                at = System.currentTimeMillis(),
                label = "Adding $name to the shopping list",
                tempId = withContext(Dispatchers.IO) { changes.nextTempId() },
                productId = productId,
                note = note?.trim()?.takeIf { it.isNotEmpty() }?.take(200),
                amount = amount.coerceIn(0.1, 10000.0),
                listId = listId,
            ),
        )
    }

    private suspend fun addProductToShoppingListLocked(
        api: GrocyApi,
        productId: Int,
        amount: Double,
        note: String?,
        listId: Int,
    ) {
        val cleanAmount = amount.coerceIn(0.1, 10000.0)
        val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }?.take(200)
        val outcome = withContext(Dispatchers.IO) {
            readWriteOutcome(
                api.addProductToShoppingList(
                    GrocyShoppingListAddProductRequest(
                        productId = productId,
                        listId = listId,
                        productAmount = cleanAmount,
                        note = cleanNote,
                    ),
                ),
            )
        }
        if (!outcome.isSuccessful && outcome.code == 400) {
            withContext(Dispatchers.IO) {
                api.createShoppingListItem(
                    GrocyShoppingListCreateRequest(
                        productId = productId,
                        note = cleanNote,
                        amount = cleanAmount,
                        shoppingListId = listId,
                    ),
                )
            }
        } else {
            ensureWriteSuccess(outcome, "Failed to add the item to the shopping list")
        }
    }

    suspend fun addNoteToShoppingList(
        note: String,
        amount: Double = 1.0,
        listId: Int = 1,
        groupId: Int? = null,
        storeId: Int? = null,
    ): Result<Unit> {
        return try {
            val cleanNote = note.trim().take(200)
            require(cleanNote.isNotEmpty()) { "Enter an item name or note." }
            val settings = settingsStore.getCurrentSettings()
            val cleanAmount = amount.coerceIn(0.1, 10000.0)
            if (!Connectivity.isOnline) {
                queueChange(
                    PendingChange.ShoppingAdd(
                        id = UUID.randomUUID().toString(),
                        serverUrl = settings.grocyServerUrl,
                        at = System.currentTimeMillis(),
                        label = "Adding \"$cleanNote\" to the shopping list",
                        tempId = withContext(Dispatchers.IO) { changes.nextTempId() },
                        note = cleanNote,
                        amount = cleanAmount,
                        listId = listId,
                        groupId = groupId,
                        storeId = storeId,
                    ),
                )
                return Result.success(Unit)
            }
            val api = createConfiguredClient(settings)
            syncMutex.withLock {
                withContext(Dispatchers.IO) {
                    api.createShoppingListItem(
                        GrocyShoppingListCreateRequest(
                            productId = null,
                            note = cleanNote,
                            amount = cleanAmount,
                            shoppingListId = listId,
                            productGroupId = groupId,
                            shoppingLocationId = storeId,
                        ),
                    )
                }
                fetchAndStoreSnapshotLocked(api, settings)
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    suspend fun removeShoppingListItem(shoppingListItemId: Int): Result<Unit> {
        return try {
            val settings = settingsStore.getCurrentSettings()
            if (!Connectivity.isOnline || shoppingListItemId < 0) {
                val name = lastSnapshot?.shoppingListItems?.firstOrNull { it.id == shoppingListItemId }?.displayTitle ?: "an item"
                queueChange(
                    PendingChange.ShoppingRemove(
                        UUID.randomUUID().toString(), settings.grocyServerUrl, System.currentTimeMillis(),
                        "Removing $name from the shopping list", shoppingListItemId,
                    ),
                )
                return Result.success(Unit)
            }
            val api = createConfiguredClient(settings)
            syncMutex.withLock {
                val resp = withContext(Dispatchers.IO) {
                    api.deleteShoppingListItem(shoppingListItemId)
                }
                ensureSuccess(resp, "Failed to remove the item from the shopping list")
                fetchAndStoreSnapshotLocked(api, settings)
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    suspend fun clearDoneShoppingListItems(): Result<Unit> {
        return try {
            val settings = settingsStore.getCurrentSettings()
            if (!Connectivity.isOnline) {
                val done = lastSnapshot?.shoppingListItems.orEmpty().filter { it.isDone }.map { it.id }
                if (done.isNotEmpty()) {
                    queueChange(
                        PendingChange.ShoppingClearDone(
                            UUID.randomUUID().toString(), settings.grocyServerUrl, System.currentTimeMillis(),
                            "Clearing ticked items", done,
                        ),
                    )
                }
                return Result.success(Unit)
            }
            val api = createConfiguredClient(settings)
            syncMutex.withLock {
                val snapshot = lastSnapshot ?: fetchAndStoreSnapshotLocked(api, settings)
                val doneItems = snapshot.shoppingListItems.filter { it.isDone }
                val listIds = doneItems.map { it.shoppingListId }.distinct().ifEmpty { listOf(1) }
                var usedFallbackDelete = false
                for (listId in listIds) {
                    val outcome = withContext(Dispatchers.IO) {
                        readWriteOutcome(
                            api.clearShoppingList(GrocyShoppingListClearRequest(listId = listId, doneOnly = true)),
                        )
                    }
                    if (!outcome.isSuccessful) {
                        usedFallbackDelete = true
                        break
                    }
                }
                if (usedFallbackDelete) {
                    withContext(Dispatchers.IO) {
                        doneItems.forEach { doneItem ->
                            val delResp = api.deleteShoppingListItem(doneItem.id)
                            ensureSuccess(delResp, "Failed to clear the checked item")
                        }
                    }
                }
                fetchAndStoreSnapshotLocked(api, settings)
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /** The meal planner's week from [start]: recipes, products and notes, with recipe stock coverage. */
    /** [productId]'s due date rules as Basil last read them from Grocy; null if unknown. */
    /**
     * A leftover: a new product named [name], one of it in stock due in [days] days (its
     * stock entry noted "Leftover"), its label printed, and the Leftover flag set so it's
     * deleted once eaten. It goes in the fridge, if Grocy has a location by that name.
     */
    suspend fun createLeftover(name: String, days: Int): Result<LeftoverOutcome> {
        return try {
            val clean = name.trim().take(100)
            require(clean.isNotEmpty()) { "Give the leftover a name" }
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            val outcome = syncMutex.withLock {
                val snapshot = lastSnapshot ?: fetchAndStoreSnapshotLocked(api, settings)
                val today = LocalDate.now()
                val due = today.plusDays(days.toLong())
                val productName = Leftovers.uniqueName(clean, snapshot.productsById.values.map { it.name }, today, settings.duplicateNames)
                // A fridge (the first added), else where any new product goes
                val locationId = snapshot.locations.sortedBy { it.id }.firstOrNull { NewProductLocation.isFridge(it.name) }?.id
                    ?: resolveGrocyLocationId(snapshot, null, null)
                val unitId = resolveQuantityUnitId("serving", null, snapshot.quantityUnits)
                val preferGrocy4 = snapshot.productsById.isEmpty() ||
                    snapshot.productsById.values.any { it.quIdConsume != null || it.quIdPrice != null }

                withContext(Dispatchers.IO) {
                    val productId = createProductWithFallback(
                        api = api,
                        name = productName,
                        description = null,
                        locationId = locationId,
                        productGroupId = null,
                        quantityUnitId = unitId,
                        minStockAmount = 0,
                        preferGrocy4Units = preferGrocy4,
                    )
                    // Leftovers expire rather than keep best before; an older Grocy may refuse, which is fine
                    runCatching {
                        api.updateProductRaw(
                            productId,
                            jsonFields(
                                mapOf("due_type" to ProductDueRules.DUE_TYPE_EXPIRES, "default_best_before_days" to days),
                                keepNulls = false,
                            ),
                        ).isSuccessful
                    }
                    suspend fun add(note: String?) =
                        readWriteOutcome(
                            api.addStock(
                                productId,
                                GrocyStockAddRequest(
                                    amount = 1.0,
                                    bestBeforeDate = due.toString(),
                                    transactionType = "purchase",
                                    locationId = locationId,
                                    note = note,
                                ),
                            ),
                        )
                    // The note lets a label say "Leftover"; a Grocy without notes takes it without
                    val added = add(Leftovers.STOCK_NOTE).takeIf { it.isSuccessful } ?: add(null)
                    if (!added.isSuccessful) {
                        // No leftover without its stock: take the empty product back out
                        runCatching { api.deleteProduct(productId).isSuccessful }
                        ensureWriteSuccess(added, "Couldn't add the leftover")
                    }
                    // The flag goes on last, so a product is never flagged before it has stock
                    val made = runCatching { api.getProduct(productId) }.getOrNull()
                    if (made?.hasFlagColumns != true) ensureLeftoverField(api)
                    val flagged = readWriteOutcome(
                        runCatching { api.setProductFlag(productId, ProductFlag.LEFTOVER, true, made) }
                            .getOrElse { GrocyReply(0, it.message.orEmpty(), null) },
                    )
                    if (!flagged.isSuccessful) Log.w(TAG, "Leftover flag not saved on product $productId")
                    val entryId = runCatching { api.getProductStockEntries(productId).firstOrNull()?.id }.getOrNull()
                    val printed = entryId?.let { id ->
                        runCatching { readWriteOutcome(api.printStockEntryLabel(id)).isSuccessful }.getOrDefault(false)
                    } ?: false
                    LeftoverOutcome(name = productName, due = due, labelPrinted = printed, productId = productId)
                }.also { fetchAndStoreSnapshotLocked(api, settings) }
            }
            Result.success(outcome)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /** A picture from the server's files (a meal's), for giving to a leftover. */
    suspend fun downloadServerPicture(url: String): Result<ByteArray> = try {
        val api = createConfiguredClient(settingsStore.getCurrentSettings())
        Result.success(withContext(Dispatchers.IO) { api.downloadPicture(url) })
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    // The products userfield that marks leftovers, made if this Grocy hasn't got it yet
    private suspend fun ensureLeftoverField(api: GrocyApi) {
        val has = runCatching {
            api.getUserfieldDefinitions(listOf("entity=products")).any { it.name == GrocyMapper.USERFIELD_PRODUCT_LEFTOVER }
        }.getOrDefault(true)
        if (!has) {
            runCatching {
                api.createUserfieldRaw(
                    jsonFields(
                        mapOf(
                            "name" to GrocyMapper.USERFIELD_PRODUCT_LEFTOVER,
                            "caption" to "Leftover",
                            "type" to "checkbox",
                            "entity" to "products",
                        ),
                        keepNulls = false,
                    ),
                ).isSuccessful
            }
        }
    }

    /**
     * Deletes, without a word, the leftovers that have all been eaten: products with the
     * Leftover flag and no stock. Returns the bundle without them.
     */
    private suspend fun withoutFinishedLeftovers(api: GrocyApi, raw: InventoryCacheBundle): InventoryCacheBundle {
        val inStock = raw.stock.filter { (it.amount ?: 0.0) > 0.0 }.map { it.productId }.toSet()
        val finished = raw.products.filter { product ->
            product.isFlagged(ProductFlag.LEFTOVER) &&
                product.id !in inStock
        }
        if (finished.isEmpty()) return raw
        val deleted = withContext(Dispatchers.IO) {
            finished.filter { product ->
                runCatching { api.deleteProduct(product.id).isSuccessful }
                    .onFailure { Log.w(TAG, "Couldn't delete eaten leftover ${product.id}: ${it.message}") }
                    .getOrDefault(false)
            }.map { it.id }.toSet()
        }
        if (deleted.isEmpty()) return raw
        return raw.copy(
            products = raw.products.filter { it.id !in deleted },
            barcodes = raw.barcodes.filter { it.productId !in deleted },
        )
    }

    /** The product's own default location in Grocy, as [productId]'s product master has it. */
    fun productDefaultLocationId(productId: Int): Int? =
        lastSnapshot?.productsById?.get(productId)?.locationId?.takeIf { it > 0 }

    fun productDueRules(productId: Int): ProductDueRules? {
        val p = lastSnapshot?.productsById?.get(productId) ?: return null
        return ProductDueRules(
            days = p.defaultBestBeforeDays ?: 0,
            daysAfterOpen = p.defaultBestBeforeDaysAfterOpen ?: 0,
            daysAfterFreezing = p.defaultBestBeforeDaysAfterFreezing ?: 0,
            daysAfterThawing = p.defaultBestBeforeDaysAfterThawing ?: 0,
            expires = p.dueType == ProductDueRules.DUE_TYPE_EXPIRES,
            doNotFreeze = p.shouldNotBeFrozen == 1,
            consumeLocationId = p.defaultConsumeLocationId?.takeIf { it > 0 },
            moveOnOpen = p.moveOnOpen == 1,
        )
    }

    /** Every barcode on the server, the quantity units, and product names from the last sync. */
    suspend fun productBarcodes(): Result<com.basil.grocyscanner.domain.model.ProductBarcodeData> {
        return try {
            val api = createConfiguredClient(settingsStore.getCurrentSettings())
            val (barcodes, units) = withContext(Dispatchers.IO) {
                kotlinx.coroutines.coroutineScope {
                    val b = async { api.getProductBarcodes() }
                    val u = async { api.getQuantityUnits() }
                    b.await() to u.await()
                }
            }
            Result.success(
                com.basil.grocyscanner.domain.model.ProductBarcodeData(
                    barcodes = barcodes.map { row ->
                        com.basil.grocyscanner.domain.model.ProductBarcode(
                            id = row.id,
                            productId = row.productId,
                            barcode = row.barcode,
                            amount = row.amount,
                            unitId = row.quId?.takeIf { it > 0 },
                            note = row.note.orEmpty(),
                            autoPrint = row.autoPrintLabel,
                        )
                    },
                    units = units.map { com.basil.grocyscanner.domain.model.BarcodeUnit(it.id, it.name, it.namePlural) }
                        .sortedBy { it.name.lowercase() },
                    productNames = lastSnapshot?.productsById?.mapValues { it.value.name }.orEmpty(),
                ),
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /** Adds a barcode to [productId] ([id] null) or changes barcode [id]. */
    suspend fun saveProductBarcode(
        productId: Int,
        id: Int?,
        edit: com.basil.grocyscanner.domain.model.BarcodeEdit,
    ): Result<Unit> {
        return try {
            val api = createConfiguredClient(settingsStore.getCurrentSettings())
            withContext(Dispatchers.IO) {
                val body = jsonFields(
                    mapOf(
                        "product_id" to productId,
                        "barcode" to edit.barcode.trim(),
                        "amount" to edit.amount?.takeIf { it > 0 },
                        "qu_id" to edit.unitId,
                        "note" to edit.note.trim(),
                    ),
                    keepNulls = true,
                )
                val savedId = if (id != null) {
                    ensureSuccess(api.updateProductBarcode(id, body), "Couldn't save the barcode")
                    id
                } else {
                    val reply = api.createProductBarcodeRaw(body)
                    ensureSuccess(reply, "Couldn't add the barcode")
                    reply.decode<GrocyCreatedObjectResponse>().createdObjectId
                }
                if (savedId != null) {
                    val before = id?.let { api.getProductBarcode(it).autoPrintLabel } ?: false
                    if (before != edit.autoPrint) {
                        ensureSuccess(api.setBarcodeAutoPrint(savedId, edit.autoPrint), "Couldn't change Auto print label")
                    }
                }
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /**
     * What deleting [productId] takes with it besides its stock, for Delete's warning. A table this
     * key can't read counts as nothing; null when the server can't be reached at all.
     */
    suspend fun deleteImpact(productId: Int): DeleteImpact? = try {
        val api = createConfiguredClient(settingsStore.getCurrentSettings())
        withContext(Dispatchers.IO) {
            coroutineScope {
                suspend fun rows(entity: String, vararg filters: String) =
                    try { api.objectRows(entity, filters.toList()) } catch (ce: CancellationException) { throw ce } catch (e: Exception) { emptyList() }
                fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
                val pos = async { rows("recipes_pos", "product_id=$productId") }
                val recipes = async { rows("recipes", "type=normal") }
                val purchases = async { rows("stock_log", "product_id=$productId", "transaction_type=purchase", "undone=0") }
                val plan = async { rows("meal_plan", "product_id=$productId", "type=product") }
                val shop = async { rows("shopping_list", "product_id=$productId") }
                val used = pos.await().mapNotNull { it.text("recipe_id") }.toSet()
                DeleteImpact(
                    recipes = recipes.await().filter { it.text("id") in used }.mapNotNull { it.text("name") }.sortedBy { it.lowercase() },
                    purchases = purchases.await().size,
                    mealPlan = plan.await().size,
                    shopping = shop.await().size,
                )
            }
        }
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        null
    }

    suspend fun deleteProductBarcode(id: Int): Result<Unit> {
        return try {
            val api = createConfiguredClient(settingsStore.getCurrentSettings())
            withContext(Dispatchers.IO) { ensureSuccess(api.deleteProductBarcode(id), "Couldn't delete the barcode") }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /** Saves [rules] on [productId] in Grocy, then re-reads Grocy so Basil has them. */
    suspend fun saveProductDueRules(productId: Int, rules: ProductDueRules): Result<Unit> =
        saveProductFields(productId, rules.toGrocyFields(), "Couldn't save the due date rules")

    /** The product's More settings as the server has them: only the fields its product has. */
    suspend fun productMoreSettings(productId: Int): Result<com.basil.grocyscanner.domain.model.ProductMoreSettings> = try {
        val api = createConfiguredClient(settingsStore.getCurrentSettings())
        val raw = withContext(Dispatchers.IO) { api.getProductObject(productId) }
        Result.success(com.basil.grocyscanner.domain.model.ProductMoreSettings.fromProduct(raw))
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(IllegalStateException(formatErrorMessage(e), e))
    }

    /** Every product from the last sync, for Parent product. */
    fun productChoices(): List<com.basil.grocyscanner.domain.model.ProductChoice> =
        lastSnapshot?.productsById?.values.orEmpty().map {
            com.basil.grocyscanner.domain.model.ProductChoice(it.id, it.name, it.parentProductId?.takeIf { p -> p > 0 })
        }

    /** Writes [fields] on product [productId] in Grocy, then re-reads Grocy so Basil has them. */
    suspend fun saveProductFields(
        productId: Int,
        fields: Map<String, Any?>,
        failure: String = "Couldn't save the product's settings",
    ): Result<Unit> {
        return try {
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            val outcome = withContext(Dispatchers.IO) {
                readWriteOutcome(
                    api.updateProductRaw(
                        id = productId,
                        body = jsonFields(fields, keepNulls = true),
                    ),
                )
            }
            ensureWriteSuccess(outcome, failure)
            syncMutex.withLock { fetchAndStoreSnapshotLocked(api, settings) }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /** Writes some of a meal plan entry's fields, e.g. done, day or section_id. */
    suspend fun updateMealPlanEntry(entryId: Int, fields: Map<String, Any?>, title: String = "a meal"): Result<Unit> {
        if (!Connectivity.isOnline) {
            val settings = settingsStore.getCurrentSettings()
            queueChange(
                PendingChange.MealEdit(
                    UUID.randomUUID().toString(), settings.grocyServerUrl, System.currentTimeMillis(),
                    "Changing $title on the plan", entryId, OfflineChanges.fieldsOf(fields),
                    base = mealBase(settings, entryId, fields.keys),
                ),
            )
            return Result.success(Unit)
        }
        return mealPlanWrite("Couldn't update the meal") { api ->
            api.updateMealPlanEntry(entryId, jsonFields(fields, keepNulls = true))
        }
    }

    /** What the server had in [names] of meal [entryId] when Basil last saved it; empty if it never did. */
    private suspend fun mealBase(settings: BasilSettings, entryId: Int, names: Set<String>): JsonObject = withContext(Dispatchers.IO) {
        val saved = cache.findMealPlanEntry(settings.grocyServerUrl, entryId) ?: return@withContext JsonObject(emptyMap())
        val all = GrocyJson.encodeToJsonElement(GrocyMealPlanEntryDto.serializer(), saved) as JsonObject
        // A field the saved meal has no value in had none: null, so a value set elsewhere since shows as a change
        JsonObject(names.associateWith { all[it] ?: kotlinx.serialization.json.JsonNull })
    }

    suspend fun deleteMealPlanEntry(entryId: Int, title: String = "a meal"): Result<Unit> {
        if (!Connectivity.isOnline) {
            val settings = settingsStore.getCurrentSettings()
            queueChange(
                PendingChange.MealDelete(
                    UUID.randomUUID().toString(), settings.grocyServerUrl, System.currentTimeMillis(),
                    "Deleting $title from the plan", entryId,
                ),
            )
            return Result.success(Unit)
        }
        return mealPlanWrite("Couldn't delete the meal") { api -> api.deleteMealPlanEntry(entryId) }
    }

    /** Who's having school meal [entryId]: [kids], user ids of its school's (Basil Server). */
    suspend fun setSchoolMealKids(entryId: Int, kids: List<Int>): Result<Unit> = mealPlanWrite("Couldn't save who's having it") { api ->
        api.setSchoolMealKids(entryId, com.basil.grocyscanner.data.remote.SchoolKidsRequest(kids))
    }

    /** Puts a school meal hidden on [day] back in [sectionId] (Basil Server). */
    suspend fun showSchoolMeal(day: LocalDate, sectionId: Int): Result<Unit> = mealPlanWrite("Couldn't show the school meal") { api ->
        api.showSchoolMeal(com.basil.grocyscanner.data.remote.ShowSchoolMealRequest(day.toString(), sectionId))
    }

    /**
     * Adds ([id] null), changes or deletes ([fields] null) one of Grocy's own lists: a
     * location, product group or meal plan section. Locations and groups are read again
     * after, since the Stock list shows them.
     */
    private val GROUP_STRATEGY = com.basil.grocyscanner.data.remote.GrocyProductGroupDto.EXPIRATION_STRATEGY

    suspend fun writeGrocyObject(entity: GrocyEntity, id: Int?, fields: Map<String, Any?>?): Result<Unit> {
        val fallback = when {
            fields == null -> "Couldn't delete it"
            id == null -> "Couldn't add it"
            else -> "Couldn't save it"
        }
        return try {
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            // A product group's due date rule is a column on Basil Server, but Basil's userfield on grocy
            val strategy = fields?.get(GROUP_STRATEGY)?.takeIf { entity == GrocyEntity.PRODUCT_GROUPS }
            val asUserfield = strategy != null &&
                !withContext(Dispatchers.IO) { runCatching { api.getSystemInfo().productFields }.getOrDefault(false) }
            val sent = if (asUserfield) fields?.minus(GROUP_STRATEGY) else fields
            val reply = withContext(Dispatchers.IO) {
                when {
                    sent == null -> api.deleteObject(entity.path, requireNotNull(id))
                    id == null -> api.createObject(entity.path, jsonFields(sent, keepNulls = false))
                    else -> api.updateObject(entity.path, id, jsonFields(sent, keepNulls = true))
                }
            }
            ensureWriteSuccess(readWriteOutcome(reply), fallback)
            if (asUserfield) {
                val savedId = id ?: runCatching { reply.decode<GrocyCreatedObjectResponse>().createdObjectId }.getOrNull()
                if (savedId != null) {
                    withContext(Dispatchers.IO) { api.setUserfields(entity.path.substringAfterLast('/'), savedId, mapOf(GROUP_STRATEGY to strategy)) }
                        .let { ensureWriteSuccess(readWriteOutcome(it), "Saved, but not its due date rule") }
                }
            }
            if (entity != GrocyEntity.MEAL_PLAN_SECTIONS) {
                syncMutex.withLock { fetchAndStoreSnapshotLocked(api, settings) }
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /** Puts a recipe on the plan at [day] (and [sectionId]), for [servings]. */
    suspend fun addMealPlanRecipe(day: LocalDate, sectionId: Int?, recipeId: Int, servings: Double): Result<Unit> =
        mealPlanWrite("Failed to add to the meal plan") { api ->
            api.createMealPlanRecipe(
                GrocyMealPlanRecipeRequest(day = day.toString(), recipeId = recipeId, recipeServings = servings, sectionId = sectionId),
            )
        }

    /**
     * Puts a product on the plan, linked to it so the plan shows its picture and whether it's
     * in stock. [amount] is in the product's stock unit, which is read from Grocy.
     */
    suspend fun addMealPlanProduct(day: LocalDate, sectionId: Int?, productId: Int, amount: Double): Result<Unit> =
        mealPlanWrite("Failed to add to the meal plan") { api ->
            val unit = try {
                api.getProduct(productId).quIdStock
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                null
            }
            api.createMealPlanProduct(MealPlanMapper.productRequest(day, sectionId, productId, amount, unit))
        }

    /** Puts a plain note on the plan, e.g. "Eat out", or a leftover: its name, linked to its [productId]. */
    suspend fun addMealPlanNote(day: LocalDate, sectionId: Int?, note: String, productId: Int? = null): Result<Unit> =
        mealPlanWrite("Failed to add to the meal plan") { api ->
            api.createMealPlanEntry(GrocyMealPlanNoteRequest(day = day.toString(), note = note.trim(), sectionId = sectionId, productId = productId))
        }

    private suspend fun mealPlanWrite(fallback: String, call: suspend (GrocyApi) -> GrocyReply): Result<Unit> {
        return try {
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            val outcome = withContext(Dispatchers.IO) { readWriteOutcome(call(api)) }
            ensureWriteSuccess(outcome, fallback)
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /** The week starting [start] as Basil last fetched it, from disk; null if it never did. */
    suspend fun cachedMealPlanWeek(start: LocalDate): MealPlanWeek? {
        val settings = settingsStore.getCurrentSettings()
        return withContext(Dispatchers.IO) {
            cache.readMealPlanCovering(settings.grocyServerUrl, start.toString())
                ?.let { runCatching { toMealPlanWeek(OfflineChanges.overlayMealPlan(it, changes.all())) }.getOrNull() }
        }
    }

    private fun toMealPlanWeek(raw: MealPlanCacheBundle): MealPlanWeek = MealPlanMapper.toWeek(
        start = LocalDate.parse(raw.start),
        entries = raw.entries,
        sections = raw.sections,
        recipes = raw.recipes,
        fulfillment = raw.fulfillment,
        products = raw.products,
        quantityUnits = raw.units,
        serverUrl = raw.serverUrl,
        hiddenSchool = raw.hiddenSchool,
    )

    suspend fun fetchMealPlanWeek(start: LocalDate): Result<MealPlanWeek> {
        return try {
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            val week = withContext(Dispatchers.IO) {
                coroutineScope {
                    val entries = async { api.getMealPlan(MealPlanMapper.weekFilters(start)) }
                    val sections = async { api.getMealPlanSections() }
                    val recipes = async { api.getRecipes() }
                    // Coverage is a nicety: a Grocy that can't work it out still shows the plan
                    val fulfillment = async {
                        try {
                            api.getRecipesFulfillment()
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            Log.w(TAG, "Recipe fulfillment unavailable: ${e.message}")
                            emptyList()
                        }
                    }
                    val products = async { api.getProducts() }
                    val units = async { api.getQuantityUnits() }
                    val rows = entries.await()
                    // Basil Server marks each row basil_school; grocy has no school meals to hide
                    val hiddenSchool = if (rows.isNotEmpty() && rows.all { it.basilSchool == null }) emptyList() else try {
                        api.getHiddenSchoolMeals(start.toString(), start.plusDays(6).toString()).meals
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        emptyList()
                    }
                    MealPlanCacheBundle(
                        serverUrl = settings.grocyServerUrl,
                        start = start.toString(),
                        entries = rows,
                        sections = sections.await(),
                        recipes = recipes.await(),
                        fulfillment = fulfillment.await(),
                        products = products.await(),
                        units = units.await(),
                        hiddenSchool = hiddenSchool,
                    )
                }
            }
            cacheScope.launch { cache.writeMealPlan(week) }
            // Changes made offline that haven't gone yet still show
            Result.success(toMealPlanWeek(OfflineChanges.overlayMealPlan(week, withContext(Dispatchers.IO) { changes.all() })))
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Meal plan fetch failed: ${e.message}")
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /** Adds [note] to the meal planner on [day]. */
    /**
     * Plans a meal idea on [day], in [sectionId] (null: no section), as a note titled
     * [title]. Its [instructions] and [picture] (a JPEG) go in the meal plan's Instructions
     * and Picture, and [aiGenerated] ticks AI Generated: Basil Server's columns, else the
     * userfields Basil creates on grocy when it connects. On a Grocy without them the
     * instructions go in the note instead and the picture is dropped.
     */
    suspend fun addMealPlanIdea(
        day: LocalDate,
        sectionId: Int?,
        title: String,
        instructions: String,
        picture: ByteArray?,
        aiGenerated: Boolean = false,
    ): Result<MealPlanIdeaOutcome> {
        return try {
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            val outcome = withContext(Dispatchers.IO) {
                if (settings.mealFields) {
                    // Basil Server: all of it in the entry's own columns, in one request
                    val pictureName = picture?.let { uploadUserfileNamed(api, it, "jpg") }
                    val created = readWriteOutcome(
                        api.createMealPlanEntry(
                            GrocyMealPlanNoteRequest(
                                day = day.toString(),
                                note = title,
                                sectionId = sectionId,
                                instructions = instructions.takeIf { it.isNotBlank() },
                                aiGenerated = if (aiGenerated) 1 else null,
                                pictureFileName = pictureName,
                            ),
                        ),
                    )
                    ensureWriteSuccess(created, "Failed to add to the meal plan")
                    return@withContext MealPlanIdeaOutcome(instructionsSaved = true, pictureSaved = pictureName != null)
                }
                val fields = runCatching {
                    api.getUserfieldDefinitions(listOf("entity=meal_plan")).map { it.name }.toSet()
                }.getOrElse { emptySet() }
                val hasInstructions = GrocyMapper.USERFIELD_MEAL_INSTRUCTIONS in fields
                val hasPicture = GrocyMapper.USERFIELD_MEAL_PICTURE in fields
                val hasAiFlag = GrocyMapper.USERFIELD_MEAL_AI_GENERATED in fields

                val note = if (hasInstructions || instructions.isBlank()) title else "$title\n\n$instructions"
                val created = readWriteOutcome(
                    api.createMealPlanEntry(GrocyMealPlanNoteRequest(day = day.toString(), note = note, sectionId = sectionId)),
                    captureBody = true,
                )
                ensureWriteSuccess(created, "Failed to add to the meal plan")
                val entryId = created.responseBodyText
                    ?.let { runCatching { GrocyJson.decodeFromString<GrocyCreatedObjectResponse>(it).createdObjectId }.getOrNull() }
                    ?.takeIf { it > 0 }
                    ?: return@withContext MealPlanIdeaOutcome(instructionsSaved = !hasInstructions, pictureSaved = false)

                val values = mutableMapOf<String, Any?>()
                if (hasInstructions && instructions.isNotBlank()) {
                    values[GrocyMapper.USERFIELD_MEAL_INSTRUCTIONS] = instructions
                }
                if (hasAiFlag && aiGenerated) {
                    // Grocy's checkbox userfields hold "1" for ticked
                    values[GrocyMapper.USERFIELD_MEAL_AI_GENERATED] = "1"
                }
                if (hasPicture && picture != null) {
                    uploadUserfile(api, picture, "jpg", "$title.jpg")?.let { values[GrocyMapper.USERFIELD_MEAL_PICTURE] = it }
                }
                if (values.isNotEmpty()) {
                    val saved = readWriteOutcome(api.setUserfields("meal_plan", entryId, values))
                    if (!saved.isSuccessful) {
                        Log.w(TAG, "Meal plan userfields not saved: ${saved.errorMessage}")
                        return@withContext MealPlanIdeaOutcome(instructionsSaved = !hasInstructions, pictureSaved = false)
                    }
                }
                MealPlanIdeaOutcome(
                    instructionsSaved = true,
                    pictureSaved = GrocyMapper.USERFIELD_MEAL_PICTURE in values,
                )
            }
            Result.success(outcome)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /**
     * A meal idea as a real recipe, by Basil Server: its ingredients matched to products (a new
     * product for one to buy that none matches; a pantry staple none matches is left out), its
     * steps, and [picture] as the recipe's picture.
     */
    suspend fun createRecipeFromIdea(idea: MealSuggestion, servings: Int, picture: ByteArray?, createProducts: Boolean = true): Result<RecipeIdeaOutcome> {
        return try {
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            val outcome = withContext(Dispatchers.IO) {
                val made = api.createRecipeFromIdea(
                    BasilRecipeFromIdeaDto(
                        name = idea.title,
                        servings = servings.toDouble(),
                        steps = idea.steps,
                        ingredients = idea.ingredients.map {
                            BasilIdeaIngredientDto(name = it.name, amount = it.amount, unit = it.unit, stockItem = it.stockItem, from = it.from, note = it.note)
                        },
                        // An import (recipe_text_ingredients) makes no products: what none matches is kept as text
                        createProducts = if (createProducts) null else false,
                    ),
                )
                val recipeId = made.createdObjectId.takeIf { it > 0 } ?: throw IllegalStateException("Basil Server made no recipe")
                // The picture is a nicety: the recipe stays without one if it doesn't upload
                val pictureSaved = picture != null && runCatching {
                    val name = "basil-" + java.util.UUID.randomUUID().toString().replace("-", "").take(12) + ".jpg"
                    val b64 = java.util.Base64.getEncoder().encodeToString(name.toByteArray(Charsets.UTF_8))
                    readWriteOutcome(api.uploadFile("recipepictures", b64, picture)).isSuccessful &&
                        readWriteOutcome(
                            api.updateObject("recipes", recipeId, kotlinx.serialization.json.JsonObject(mapOf("picture_file_name" to kotlinx.serialization.json.JsonPrimitive(name)))),
                        ).isSuccessful
                }.getOrElse { e ->
                    if (e is CancellationException) throw e
                    Log.w(TAG, "Recipe picture not saved: ${e.message}")
                    false
                }
                RecipeIdeaOutcome(
                    recipeId = recipeId,
                    newProducts = made.ingredients.filter { it.created }.mapNotNull { it.productName ?: it.name.takeIf { n -> n.isNotBlank() } },
                    pictureSaved = pictureSaved,
                    leftOut = made.ingredients.filter { it.skipped }.map { it.name }.filter { it.isNotBlank() },
                    notLinked = made.ingredients.filter { it.text }.map { it.name }.filter { it.isNotBlank() },
                )
            }
            Result.success(outcome)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /**
     * Puts [bytes] in Grocy's userfiles and returns the value an image or file userfield
     * holds for it: the base64 stored name, an underscore, the base64 original name, as
     * Grocy's own form saves it. The stored name is picked so its base64 has no "/" or
     * "+", which would break the file's URL. Null if the upload fails.
     */
    private suspend fun uploadUserfile(api: GrocyApi, bytes: ByteArray, extension: String, originalName: String): String? {
        val storedName = uploadUserfileNamed(api, bytes, extension) ?: return null
        val cleanOriginal = originalName.replace(Regex("[^A-Za-z0-9 ._-]"), "").trim().ifEmpty { storedName }
        return b64Utf8(storedName) + "_" + b64Utf8(cleanOriginal)
    }

    /** Uploads [bytes] to the userfiles group under a new name, which it returns; null if it failed. */
    private suspend fun uploadUserfileNamed(api: GrocyApi, bytes: ByteArray, extension: String): String? {
        var storedName: String
        do {
            storedName = "basil-" + java.util.UUID.randomUUID().toString().replace("-", "").take(12) + "." + extension
        } while (b64Utf8(storedName).any { it == '/' || it == '+' })
        val upload = readWriteOutcome(api.uploadFile("userfiles", b64Utf8(storedName), bytes))
        if (!upload.isSuccessful) {
            Log.w(TAG, "Picture upload failed: ${upload.errorMessage}")
            return null
        }
        return storedName
    }

    private fun b64Utf8(text: String): String = java.util.Base64.getEncoder().encodeToString(text.toByteArray(Charsets.UTF_8))

    /**
     * The stock audit's removals: each row's stock at its location is consumed in Grocy,
     * the exact amount Grocy holds there rather than Basil's rounded count. A row with no
     * location, the product's only one, has the product's stock set to zero instead.
     * Carries on past a failure and reports which didn't go.
     */
    suspend fun removeStockForAudit(items: List<InventoryItem>): Result<StockAuditOutcome> {
        if (items.isEmpty()) return Result.success(StockAuditOutcome(removed = 0, failed = emptyList()))
        return try {
            val settings = settingsStore.getCurrentSettings()
            val api = createConfiguredClient(settings)
            val outcome = syncMutex.withLock {
                val entriesByLocation = mutableMapOf<Int, List<GrocyLocationStockEntryDto>>()
                var removed = 0
                val failed = mutableListOf<String>()
                try {
                    for (item in items) {
                        val productId = grocyProductIdFromItemId(item.id)
                        if (productId == null) {
                            failed += item.name
                            continue
                        }
                        val locationId = item.locationId?.toIntOrNull()?.takeIf { it > 0 }
                        val ok = try {
                            withContext(Dispatchers.IO) {
                                val atLocation = locationId?.let { loc ->
                                    entriesByLocation.getOrPut(loc) { api.getLocationStockEntries(loc) }
                                        .filter { it.productId == productId }
                                        .sumOf { it.amount ?: 0.0 }
                                } ?: 0.0
                                when {
                                    atLocation > 0.0 -> readWriteOutcome(
                                        api.consumeStock(
                                            productId,
                                            GrocyStockConsumeRequest(amount = atLocation, locationId = locationId),
                                        ),
                                    ).isSuccessful
                                    // Grocy knows no stock by location for it: only safe when this row is all of it
                                    item.productQuantity < 0 || item.productQuantity == item.quantity -> readWriteOutcome(
                                        api.setInventory(productId, GrocyStockInventoryRequest(newAmount = 0.0)),
                                    ).isSuccessful
                                    else -> false
                                }
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            Log.w(TAG, "Audit removal failed for ${item.name}: ${e.message}")
                            false
                        }
                        if (ok) removed++ else failed += item.name
                    }
                } finally {
                    fetchAndStoreSnapshotLocked(api, settings)
                }
                StockAuditOutcome(removed = removed, failed = failed)
            }
            Result.success(outcome)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    suspend fun sendLowStockDigestNow(): Result<Int> {
        return try {
            val snapshot = syncMutex.withLock {
                fetchAndStoreSnapshotLocked()
            }
            val lowItems = snapshot.items.filter { it.isLowStock }.distinctBy { it.productKey }
            if (lowItems.isNotEmpty()) {
                lowStockNotifier.notifyLowStockSummary(lowItems)
            }
            Result.success(lowItems.size)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    suspend fun sendExpiringSoonDigestNow(): Result<Int> {
        return try {
            val settings = settingsStore.getCurrentSettings()
            val snapshot = syncMutex.withLock {
                fetchAndStoreSnapshotLocked(existingSettings = settings)
            }
            val expiring = snapshot.items.filter {
                com.basil.grocyscanner.domain.model.ExpirationHelper.isExpiringSoon(it, settings.expiringSoonDays)
            }
            if (expiring.isNotEmpty()) {
                lowStockNotifier.notifyExpiringSoonSummary(expiring, settings.expiringSoonDays)
            }
            Result.success(expiring.size)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    private suspend fun fetchAndStoreSnapshotLocked(
        existingClient: GrocyApi? = null,
        existingSettings: BasilSettings? = null,
    ): GrocySnapshot {
        val settings = existingSettings ?: settingsStore.getCurrentSettings()
        val api = existingClient ?: createConfiguredClient(settings)

        val raw = withContext(Dispatchers.IO) {
            coroutineScope {
                val stockDeferred = async { api.getCurrentStockIfAllowed() }
                val productsDeferred = async { api.getProducts() }
                val locationsDeferred = async { api.getLocations() }
                val groupsDeferred = async { api.getProductGroups() }
                val unitsDeferred = async { api.getQuantityUnits() }
                val barcodesDeferred = async { api.getProductBarcodes() }
                val shoppingListDeferred = async {
                    runCatching { api.getShoppingList() }.getOrElse { emptyList() }
                }
                val shoppingListsDeferred = async {
                    runCatching { api.getShoppingLists() }.getOrElse { emptyList() }
                }
                // For Shop's store filter: without them, every item is under No store
                val storesDeferred = async {
                    runCatching { api.getShoppingLocations() }.getOrElse { emptyList() }
                }
                // Grocy's own "due soon": what Stock, Shop and meal ideas count as due soon
                val dueSoonDeferred = async {
                    runCatching { api.getUserSetting(DUE_SOON_SETTING)?.trim()?.toDoubleOrNull()?.toInt() }.getOrNull()
                }
                // The user's Default location for new products; unreadable is unset
                val newProductLocationDeferred = async {
                    runCatching { NewProductLocation.parsePreset(api.getUserSetting(NewProductLocation.SETTING)) }.getOrNull()
                }

                val allowedStock = stockDeferred.await()
                val stock = allowedStock ?: emptyList()
                // Without Stock, nothing counts as low: every product would read as empty otherwise
                val products = productsDeferred.await()
                    .let { all -> if (allowedStock == null) all.map { it.copy(minStockAmount = 0.0) } else all }
                val locations = locationsDeferred.await()
                val groups = groupsDeferred.await()
                val units = unitsDeferred.await()
                val barcodes = barcodesDeferred.await()
                val shoppingListEntries = shoppingListDeferred.await()
                val shoppingLists = shoppingListsDeferred.await()
                val stores = storesDeferred.await()
                dueSoonDeferred.await()?.takeIf { it > 0 && it != settings.expiringSoonDays }?.let {
                    settingsStore.setExpiringSoonDays(it)
                }
                newProductLocationDeferred.await().let { preset ->
                    if (preset != settingsStore.getCurrentSettings().newProductLocationId) settingsStore.setNewProductLocationId(preset)
                }

                val locationStockEntries = locations
                    .filter { it.id > 0 }
                    .map { loc ->
                        async {
                            runCatching {
                                api.getLocationStockEntries(loc.id).map { entry ->
                                    if ((entry.locationId ?: 0) <= 0) {
                                        entry.copy(locationId = loc.id)
                                    } else {
                                        entry
                                    }
                                }
                            }.getOrElse { emptyList() }
                        }
                    }
                    .awaitAll()
                    .flatten()

                InventoryCacheBundle(
                    serverUrl = settings.grocyServerUrl,
                    stock = stock,
                    products = products,
                    locations = locations,
                    groups = groups,
                    units = units,
                    barcodes = barcodes,
                    shoppingListEntries = shoppingListEntries,
                    shoppingLists = shoppingLists,
                    locationStockEntries = locationStockEntries,
                    stores = stores,
                )
            }
        }
            .let { withoutFinishedLeftovers(api, it) }
        lastRaw = raw
        cacheScope.launch { cache.writeInventory(raw) }
        val snapshot = withContext(Dispatchers.Default) { buildSnapshot(raw, settings) }
        publish(snapshot)
        return snapshot
    }

    /** Stock and Shop's view of Grocy's replies. */
    private fun buildSnapshot(server: InventoryCacheBundle, settings: BasilSettings): GrocySnapshot {
        // Changes made offline that the server hasn't had yet show as the user left them
        val raw = OfflineChanges.overlayInventory(server, changes.all())
        val items = GrocyMapper.toDomainItems(
            products = raw.products,
            stockEntries = raw.stock,
            locations = raw.locations,
            productGroups = raw.groups,
            quantityUnits = raw.units,
            productBarcodes = raw.barcodes,
            settings = settings,
            locationStockEntries = raw.locationStockEntries,
        )
        return GrocySnapshot(
            items = items,
            locations = raw.locations,
            locationOptions = GrocyMapper.toLocationOptions(raw.locations),
            categoryOptions = GrocyMapper.toCategoryOptions(raw.groups),
            shoppingListItems = GrocyMapper.toShoppingListItems(
                // Ticks the server hasn't had yet stay as the user left them
                entries = ShoppingTicks.overlay(raw.shoppingListEntries, ticks.all(), settings.grocyServerUrl),
                shoppingLists = raw.shoppingLists,
                products = raw.products,
                stockEntries = raw.stock,
                locations = raw.locations,
                quantityUnits = raw.units,
                settings = settings,
                productGroups = raw.groups,
                stores = raw.stores,
            ),
            productsById = raw.products.associateBy { it.id },
            barcodesByProductId = raw.barcodes.groupBy { it.productId },
            productGroups = raw.groups,
            quantityUnits = raw.units,
            shoppingListNotes = GrocyMapper.toShoppingListNotes(raw.shoppingLists),
            stores = GrocyMapper.toShopStores(raw.stores),
        )
    }

    private fun publish(snapshot: GrocySnapshot) {
        lastSnapshot = snapshot
        locationsFlow.value = snapshot.locationOptions
        categoriesFlow.value = snapshot.categoryOptions
        shoppingListFlow.value = snapshot.shoppingListItems
        shoppingNotesFlow.value = snapshot.shoppingListNotes
        storesFlow.value = snapshot.stores
        itemsFlow.value = snapshot.items
    }

    private fun grocyProductIdFromItemId(itemId: String): Int? =
        itemId.substringBefore('@').toIntOrNull()

    private fun currentIsoDate(offsetDays: Int = 0): String {
        val cal = Calendar.getInstance()
        if (offsetDays != 0) {
            cal.add(Calendar.DAY_OF_YEAR, offsetDays)
        }
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    private fun computePreferredBestBeforeDate(product: GrocyProductDto?): String? {
        val days = product?.defaultBestBeforeDays ?: return null
        return when {
            days == -1 -> "2999-12-31"
            days > 0 -> currentIsoDate(offsetDays = days)
            else -> null
        }
    }

    private data class GrocyWriteOutcome(
        val isSuccessful: Boolean,
        val code: Int,
        val contentType: String?,
        val responseBodyText: String? = null,
        val errorMessage: String? = null,
    )

    private fun readWriteOutcome(
        response: GrocyReply,
        captureBody: Boolean = false,
    ): GrocyWriteOutcome {
        val contentType = response.contentType
        return if (response.isSuccessful) {
            val bodyText = if (captureBody) response.text else null
            if (contentType?.contains("text/html", ignoreCase = true) == true) {
                GrocyWriteOutcome(
                    isSuccessful = false,
                    code = response.code,
                    contentType = contentType,
                    errorMessage = "Server returned an HTML page instead of JSON. Check your server URL or reverse proxy login.",
                )
            } else {
                GrocyWriteOutcome(
                    isSuccessful = true,
                    code = response.code,
                    contentType = contentType,
                    responseBodyText = bodyText,
                )
            }
        } else {
            val rawErr = response.text
            GrocyWriteOutcome(
                isSuccessful = false,
                code = response.code,
                contentType = contentType,
                errorMessage = GrocyClientFactory.extractErrorMessage(rawErr),
            )
        }
    }

    private fun mergeFallbackFailure(
        primary: GrocyWriteOutcome?,
        latest: GrocyWriteOutcome,
    ): GrocyWriteOutcome {
        if (primary == null) return latest
        return if (!primary.errorMessage.isNullOrBlank()) primary else latest
    }

    private suspend fun createProductWithFallback(
        api: GrocyApi,
        name: String,
        description: String?,
        locationId: Int,
        productGroupId: Int?,
        quantityUnitId: Int,
        minStockAmount: Int,
        preferGrocy4Units: Boolean,
        brand: String? = null,
    ): Int {
        fun buildFields(includeGrocy4Units: Boolean): Map<String, Any?> {
            val map = linkedMapOf<String, Any?>(
                "name" to name,
                "location_id" to locationId,
                "qu_id_purchase" to quantityUnitId,
                "qu_id_stock" to quantityUnitId,
                "min_stock_amount" to minStockAmount,
            )
            if (!description.isNullOrBlank()) {
                map["description"] = description
            }
            if (!brand.isNullOrBlank()) {
                map["brand"] = brand
            }
            if (productGroupId != null && productGroupId > 0) {
                map["product_group_id"] = productGroupId
            }
            if (includeGrocy4Units) {
                map["qu_id_consume"] = quantityUnitId
                map["qu_id_price"] = quantityUnitId
            }
            return map
        }

        val candidates = if (preferGrocy4Units) {
            listOf(buildFields(includeGrocy4Units = true), buildFields(includeGrocy4Units = false))
        } else {
            listOf(buildFields(includeGrocy4Units = false), buildFields(includeGrocy4Units = true))
        }

        var primaryFailure: GrocyWriteOutcome? = null
        var lastOutcome: GrocyWriteOutcome? = null
        for (fields in candidates) {
            val outcome = readWriteOutcome(
                response = api.createProductRaw(
                    jsonFields(fields, keepNulls = false),
                ),
                captureBody = true,
            )
            if (outcome.isSuccessful) {
                val parsed = outcome.responseBodyText?.let { raw ->
                    runCatching { GrocyJson.decodeFromString<GrocyCreatedObjectResponse>(raw) }.getOrNull()
                }
                return parsed?.createdObjectId
                    ?: throw IllegalStateException("The server did not return a product ID.")
            }
            if (primaryFailure == null) primaryFailure = outcome
            lastOutcome = outcome
            if (outcome.code != 400) break
        }
        ensureWriteSuccess(mergeFallbackFailure(primaryFailure, lastOutcome!!), "Failed to create the product")
        throw IllegalStateException("Failed to create the product.")
    }

    private suspend fun updateProductWithFallback(
        api: GrocyApi,
        productId: Int,
        name: String,
        description: String?,
        locationId: Int,
        productGroupId: Int?,
        existingProductGroupId: Int?,
        minStockAmount: Int,
        changedUnitId: Int?,
        // null leaves the brand alone; blank clears it (Basil Server only)
        brand: String? = null,
    ): GrocyWriteOutcome {
        fun buildPayload(
            includeGroup: Boolean,
            clearGroupAsEmptyString: Boolean,
            includeChangedUnit: Boolean,
        ): Map<String, Any?> {
            val fields = linkedMapOf<String, Any?>(
                "name" to name,
                "description" to (description ?: ""),
                "location_id" to locationId,
                "min_stock_amount" to minStockAmount,
            )
            if (brand != null) {
                fields["brand"] = brand
            }
            if (includeGroup) {
                fields["product_group_id"] = when {
                    productGroupId != null && productGroupId > 0 -> productGroupId
                    clearGroupAsEmptyString -> ""
                    else -> null
                }
            }
            if (includeChangedUnit && changedUnitId != null && changedUnitId > 0) {
                fields["qu_id_stock"] = changedUnitId
                fields["qu_id_purchase"] = changedUnitId
            }
            return fields
        }

        val groupUnchangedAndNull = productGroupId == null && existingProductGroupId == null
        val candidates = buildList {
            // 1. Primary update (includes explicit null for clearing product_group_id, and changed unit if any)
            add(
                buildPayload(
                    includeGroup = !groupUnchangedAndNull,
                    clearGroupAsEmptyString = false,
                    includeChangedUnit = changedUnitId != null,
                ),
            )
            // 2. If clearing product_group_id with null fails with 400 on some Grocy versions, retry with ""
            if (productGroupId == null && existingProductGroupId != null) {
                add(
                    buildPayload(
                        includeGroup = true,
                        clearGroupAsEmptyString = true,
                        includeChangedUnit = changedUnitId != null,
                    ),
                )
            }
            // 3. If changing qu_id_stock was rejected (e.g., product already has stock entries), retry without QU change
            if (changedUnitId != null) {
                add(
                    buildPayload(
                        includeGroup = !groupUnchangedAndNull,
                        clearGroupAsEmptyString = false,
                        includeChangedUnit = false,
                    ),
                )
            }
        }

        var primaryFailure: GrocyWriteOutcome? = null
        var lastOutcome: GrocyWriteOutcome? = null
        for (fields in candidates) {
            val outcome = readWriteOutcome(
                api.updateProductRaw(
                    id = productId,
                    body = jsonFields(fields, keepNulls = true),
                ),
            )
            if (outcome.isSuccessful || outcome.code != 400) {
                return outcome
            }
            if (primaryFailure == null) primaryFailure = outcome
            lastOutcome = outcome
        }
        return mergeFallbackFailure(primaryFailure, lastOutcome!!)
    }

    private suspend fun setInventoryWithFallback(
        api: GrocyApi,
        productId: Int,
        currentAmount: Int,
        newAmount: Int,
        locationId: Int?,
        product: GrocyProductDto?,
    ): GrocyWriteOutcome {
        val cleanLocId = locationId?.takeIf { it > 0 }
        val today = currentIsoDate(0)
        val primaryDate = computePreferredBestBeforeDate(product) ?: today

        val candidates = listOf(
            GrocyStockInventoryRequest(
                newAmount = newAmount.toDouble(),
                bestBeforeDate = primaryDate,
                locationId = cleanLocId,
            ),
            GrocyStockInventoryRequest(
                newAmount = newAmount.toDouble(),
                bestBeforeDate = "2999-12-31",
                locationId = cleanLocId,
            ),
            GrocyStockInventoryRequest(
                newAmount = newAmount.toDouble(),
                bestBeforeDate = primaryDate,
                locationId = null,
            ),
            GrocyStockInventoryRequest(
                newAmount = newAmount.toDouble(),
                bestBeforeDate = "2999-12-31",
                locationId = null,
            ),
        ).distinct()

        var primaryFailure: GrocyWriteOutcome? = null
        var lastOutcome: GrocyWriteOutcome? = null
        for (req in candidates) {
            val outcome = readWriteOutcome(api.setInventory(productId, req))
            if (outcome.isSuccessful || outcome.code != 400) {
                return outcome
            }
            if (primaryFailure == null) primaryFailure = outcome
            lastOutcome = outcome
        }

        // Fallback to delta add/consume if Grocy rejected /inventory with HTTP 400
        val delta = newAmount - currentAmount
        if (delta > 0) {
            val addOutcome = addStockWithFallback(
                api = api,
                productId = productId,
                amount = delta.toDouble(),
                locationId = cleanLocId,
                product = product,
            )
            if (addOutcome.isSuccessful) return addOutcome
        } else if (delta < 0) {
            val consumeOutcome = consumeStockWithLocationFallback(
                api = api,
                productId = productId,
                amount = (-delta).toDouble(),
                locationId = cleanLocId,
            )
            if (consumeOutcome.isSuccessful) return consumeOutcome
        }
        return mergeFallbackFailure(primaryFailure, lastOutcome!!)
    }

    private suspend fun transferStockWithFallback(
        api: GrocyApi,
        productId: Int,
        fromLocationId: Int,
        toLocationId: Int,
        fallbackAmount: Double,
    ): GrocyWriteOutcome {
        if (fromLocationId <= 0 || toLocationId <= 0 || fromLocationId == toLocationId) {
            return GrocyWriteOutcome(isSuccessful = true, code = 200, contentType = null)
        }

        val liveEntries = runCatching { api.getLocationStockEntries(fromLocationId) }
            .getOrNull()
            ?.filter { it.productId == productId && (it.amount ?: 0.0) > 0.0 }

        val amountToTransfer = when {
            liveEntries != null -> liveEntries.sumOf { it.amount ?: 0.0 }
            else -> fallbackAmount
        }
        if (amountToTransfer <= 0.0) {
            return GrocyWriteOutcome(isSuccessful = true, code = 200, contentType = null)
        }

        val aggregateOutcome = readWriteOutcome(
            api.transferStock(
                productId = productId,
                body = GrocyStockTransferRequest(
                    amount = amountToTransfer,
                    locationIdFrom = fromLocationId,
                    locationIdTo = toLocationId,
                ),
            ),
        )
        if (aggregateOutcome.isSuccessful || aggregateOutcome.code != 400) {
            return aggregateOutcome
        }

        val entriesWithStockId = liveEntries.orEmpty()
            .filter { !it.stockId.isNullOrBlank() && (it.amount ?: 0.0) > 0.0 }
        if (entriesWithStockId.isNotEmpty()) {
            var lastEntryOutcome: GrocyWriteOutcome? = null
            var allSucceeded = true
            for (entry in entriesWithStockId) {
                val entryOutcome = readWriteOutcome(
                    api.transferStock(
                        productId = productId,
                        body = GrocyStockTransferRequest(
                            amount = entry.amount ?: 0.0,
                            locationIdFrom = fromLocationId,
                            locationIdTo = toLocationId,
                            stockEntryId = entry.stockId,
                        ),
                    ),
                )
                lastEntryOutcome = entryOutcome
                if (!entryOutcome.isSuccessful) {
                    allSucceeded = false
                    break
                }
            }
            if (allSucceeded && lastEntryOutcome != null) {
                return lastEntryOutcome
            }
            if (lastEntryOutcome != null) {
                return mergeFallbackFailure(aggregateOutcome, lastEntryOutcome)
            }
        }

        return aggregateOutcome
    }

    private suspend fun addStockWithFallback(
        api: GrocyApi,
        productId: Int,
        amount: Double,
        locationId: Int?,
        product: GrocyProductDto?,
    ): GrocyWriteOutcome {
        val cleanLocId = locationId?.takeIf { it > 0 }
        val today = currentIsoDate(0)
        val preferredBestBefore = computePreferredBestBeforeDate(product)
        val primaryDate = preferredBestBefore ?: today

        val candidates = listOf(
            GrocyStockAddRequest(
                amount = amount,
                bestBeforeDate = primaryDate,
                transactionType = "purchase",
                locationId = cleanLocId,
            ),
            GrocyStockAddRequest(
                amount = amount,
                bestBeforeDate = "2999-12-31",
                transactionType = "purchase",
                locationId = cleanLocId,
            ),
            GrocyStockAddRequest(
                amount = amount,
                bestBeforeDate = primaryDate,
                transactionType = "purchase",
                locationId = null,
            ),
            GrocyStockAddRequest(
                amount = amount,
                bestBeforeDate = "2999-12-31",
                transactionType = "purchase",
                locationId = null,
            ),
            GrocyStockAddRequest(
                amount = amount,
                bestBeforeDate = primaryDate,
                transactionType = null,
                locationId = cleanLocId,
            ),
            GrocyStockAddRequest(
                amount = amount,
                bestBeforeDate = null,
                transactionType = null,
                locationId = cleanLocId,
            ),
            GrocyStockAddRequest(
                amount = amount,
                bestBeforeDate = null,
                transactionType = null,
                locationId = null,
            ),
        ).distinct()

        var primaryFailure: GrocyWriteOutcome? = null
        var lastOutcome: GrocyWriteOutcome? = null
        for (request in candidates) {
            val outcome = readWriteOutcome(api.addStock(productId, request))
            if (outcome.isSuccessful || outcome.code != 400) {
                return outcome
            }
            if (primaryFailure == null) primaryFailure = outcome
            lastOutcome = outcome
        }
        return mergeFallbackFailure(primaryFailure, lastOutcome!!)
    }

    private suspend fun consumeStockWithLocationFallback(
        api: GrocyApi,
        productId: Int,
        amount: Double,
        locationId: Int?,
    ): GrocyWriteOutcome {
        val cleanLocId = locationId?.takeIf { it > 0 }
        val candidates = listOf(
            GrocyStockConsumeRequest(
                amount = amount,
                transactionType = "consume",
                spoiled = false,
                locationId = cleanLocId,
            ),
            GrocyStockConsumeRequest(
                amount = amount,
                transactionType = "consume",
                spoiled = false,
                locationId = null,
            ),
            GrocyStockConsumeRequest(
                amount = amount,
                transactionType = "consume",
                spoiled = false,
                locationId = null,
                allowSubproductSubstitution = true,
            ),
            GrocyStockConsumeRequest(
                amount = amount,
                transactionType = null,
                spoiled = false,
                locationId = null,
            ),
        ).distinct()

        var primaryFailure: GrocyWriteOutcome? = null
        var lastOutcome: GrocyWriteOutcome? = null
        for (request in candidates) {
            val outcome = readWriteOutcome(api.consumeStock(productId, request))
            if (outcome.isSuccessful || outcome.code != 400) {
                return outcome
            }
            if (primaryFailure == null) primaryFailure = outcome
            lastOutcome = outcome
        }
        return mergeFallbackFailure(primaryFailure, lastOutcome!!)
    }

    private fun findExplicitlyChangedUnitId(
        unitLabel: String,
        existingProduct: GrocyProductDto?,
        quantityUnits: List<com.basil.grocyscanner.data.remote.GrocyQuantityUnitDto>,
    ): Int? {
        val clean = unitLabel.trim()
        if (clean.isEmpty()) return null
        val existingUnit = existingProduct?.quIdStock?.let { id ->
            quantityUnits.firstOrNull { it.id == id }
        }
        if (existingUnit != null &&
            (existingUnit.name.equals(clean, ignoreCase = true) ||
                existingUnit.namePlural?.equals(clean, ignoreCase = true) == true)
        ) {
            return null
        }
        val matched = quantityUnits.firstOrNull {
            it.name.equals(clean, ignoreCase = true) ||
                it.namePlural?.equals(clean, ignoreCase = true) == true
        }
        return matched?.id?.takeIf { it != existingProduct?.quIdStock }
    }

    /**
     * The location asked for, else [fallbackLocationId] (an existing product's), else where a new
     * product goes when nothing chooses one ([NewProductLocation]: the user's Default location for
     * new products, a fridge for [produce], one named Default, else the first added).
     */
    private suspend fun resolveGrocyLocationId(
        snapshot: GrocySnapshot,
        requestedLocationId: Int?,
        fallbackLocationId: Int?,
        produce: Boolean = false,
    ): Int {
        if (requestedLocationId != null && snapshot.locations.any { it.id == requestedLocationId }) {
            return requestedLocationId
        }
        if (fallbackLocationId != null && snapshot.locations.any { it.id == fallbackLocationId }) {
            return fallbackLocationId
        }
        return newProductLocationId(snapshot, produce)
            ?: throw IllegalStateException("Add a location in Settings first, then try again.")
    }

    // The preset as the last snapshot read it (fetchAndStoreSnapshotLocked keeps it in settings)
    private suspend fun newProductLocationId(snapshot: GrocySnapshot, produce: Boolean): Int? =
        NewProductLocation.pick(
            snapshot.locations.map { it.id to it.name },
            settingsStore.getCurrentSettings().newProductLocationId,
            produce,
        )

    private fun resolveGrocyProductGroupId(
        snapshot: GrocySnapshot,
        requestedProductGroupId: String?,
        existingProductGroupId: Int?,
        isNewProduct: Boolean,
        category: ItemCategory,
        itemName: String,
    ): Int? {
        if (requestedProductGroupId == UNGROUPED_CATEGORY_ID) {
            return null
        }
        val parsedId = requestedProductGroupId?.toIntOrNull()?.takeIf { it > 0 }
        if (parsedId != null) {
            return parsedId
        }
        if (!isNewProduct && requestedProductGroupId == null) {
            return existingProductGroupId
        }
        return GrocyMapper.suggestProductGroup(
            groups = snapshot.productGroups,
            category = category,
            itemName = itemName,
        )?.id
    }

    private fun resolveQuantityUnitId(
        unitLabel: String,
        existingUnitId: Int?,
        quantityUnits: List<com.basil.grocyscanner.data.remote.GrocyQuantityUnitDto>,
    ): Int {
        val clean = unitLabel.trim().lowercase()
        val matched = if (clean.isNotEmpty()) {
            quantityUnits.firstOrNull {
                it.name.equals(clean, ignoreCase = true) ||
                    it.namePlural?.equals(clean, ignoreCase = true) == true
            }
        } else {
            null
        }
        return matched?.id
            ?: existingUnitId?.takeIf { id -> quantityUnits.any { it.id == id } }
            ?: quantityUnits.firstOrNull()?.id
            ?: 1
    }

    /**
     * Saves "due soon" in Grocy, where it's shared with Grocy's own pages and Basil's other apps,
     * then on this device. Nothing changes here if Grocy refuses it.
     */
    suspend fun setDueSoonDays(days: Int): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val api = createConfiguredClient(settingsStore.getCurrentSettings())
            api.setUserSetting(DUE_SOON_SETTING, days.toString()).orThrow()
            settingsStore.setExpiringSoonDays(days)
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Saving due soon failed: ${e.message}")
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    /**
     * Saves the Default location for new products ([locationId]; null for Automatic) on the
     * server, where Basil's other apps and Grocy's own pages read it, then on this device.
     * Nothing changes here if the server refuses it.
     */
    suspend fun setNewProductLocation(locationId: Int?): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val api = createConfiguredClient(settingsStore.getCurrentSettings())
            val value = locationId?.takeIf { it > 0 }
            api.setUserSetting(NewProductLocation.SETTING, (value ?: -1).toString()).orThrow()
            settingsStore.setNewProductLocationId(value)
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Saving the default location for new products failed: ${e.message}")
            Result.failure(IllegalStateException(formatErrorMessage(e), e))
        }
    }

    private fun createConfiguredClient(settings: BasilSettings): GrocyApi {
        if (!settings.isGrocyConfigured) {
            throw IllegalStateException("The server URL and API key are not set up.")
        }
        return GrocyClientFactory.create(settings.grocyServerUrl, settings.grocyApiKey)
    }

    private fun recordLocalScanEvent(
        itemId: String,
        itemName: String,
        barcode: String?,
        delta: Int,
        resultingQuantity: Int,
        locationName: String,
    ) {
        val event = ScanEvent(
            id = UUID.randomUUID().toString(),
            itemId = itemId,
            itemName = itemName,
            barcode = barcode,
            delta = delta,
            resultingQuantity = resultingQuantity,
            timestamp = System.currentTimeMillis(),
            locationName = locationName,
        )
        scanEventsFlow.value = (listOf(event) + scanEventsFlow.value).take(40)
    }

    private fun ensureWriteSuccess(outcome: GrocyWriteOutcome, fallback: String) {
        if (!outcome.isSuccessful) {
            throw IllegalStateException(formatHttpCodeMessage(outcome.code, fallback, outcome.errorMessage))
        }
    }

    private fun ensureSuccess(response: GrocyReply, fallback: String) {
        ensureWriteSuccess(readWriteOutcome(response), fallback)
    }

    private fun formatErrorMessage(error: Throwable): String {
        if (GrocyClientFactory.unreachable(error)) return GrocyClientFactory.UNREACHABLE
        return when (error) {
            is GrocyHttpException -> {
                val serverError = GrocyClientFactory.extractErrorMessage(error.body)
                formatHttpCodeMessage(error.code, "The server request failed", serverError)
            }
            is IOException -> "Could not reach the server (${error.localizedMessage ?: "network error"})."
            else -> error.localizedMessage ?: "Sync failed."
        }
    }

    private fun formatHttpCodeMessage(code: Int, fallback: String, serverError: String? = null): String {
        return when (code) {
            401, 403 -> "The server rejected the API key (HTTP $code). Check the API key."
            404 -> "API endpoint not found (HTTP 404). Verify the server base URL."
            405 -> "The server rejected the HTTP method (HTTP 405). Check your server URL or reverse proxy redirect rules."
            else -> if (!serverError.isNullOrBlank()) {
                "$fallback (HTTP $code): $serverError"
            } else {
                "$fallback (HTTP $code)."
            }
        }
    }

    companion object {
        private const val TAG = "GrocyDataSource"
        private const val PRODUCE_GROUP = "Fresh Produce"
        private const val DUE_SOON_SETTING = "stock_due_soon_days"
    }
}

/** Grocy's lists Settings can edit, by the name its API knows them by. */
enum class GrocyEntity(val path: String) {
    LOCATIONS("locations"),
    PRODUCT_GROUPS("product_groups"),
    MEAL_PLAN_SECTIONS("meal_plan_sections"),
    QUANTITY_UNITS("quantity_units"),
    QUANTITY_UNIT_CONVERSIONS("quantity_unit_conversions"),
    SHOPPING_LISTS("shopping_lists"),
    // Grocy's name for a store
    STORES("shopping_locations"),
}
