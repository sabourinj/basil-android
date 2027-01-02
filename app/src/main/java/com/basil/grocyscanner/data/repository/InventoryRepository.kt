package com.basil.grocyscanner.data.repository

import com.basil.grocyscanner.domain.model.ShoppingListNote
import com.basil.grocyscanner.data.local.UnknownBarcodeLookup
import com.basil.grocyscanner.data.local.BasilSettings
import com.basil.grocyscanner.data.local.DatabaseBackendMode
import com.basil.grocyscanner.data.local.SettingsDataStore
import com.basil.grocyscanner.data.remote.BarcodeLookupRepository
import com.basil.grocyscanner.data.remote.GrocyConnectionTestResult
import com.basil.grocyscanner.domain.model.InventoryCategoryOption
import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.InventoryLocationOption
import com.basil.grocyscanner.domain.model.ItemCategory
import com.basil.grocyscanner.domain.model.NewItemDraft
import com.basil.grocyscanner.domain.model.ScanEvent
import com.basil.grocyscanner.domain.model.ScanMode
import com.basil.grocyscanner.domain.model.ScanOutcome
import com.basil.grocyscanner.domain.model.ShoppingListItem
import com.basil.grocyscanner.notifications.LowStockNotifier
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

@OptIn(ExperimentalCoroutinesApi::class)
// Basil talks to Grocy only. The userId parameters are kept so the
// view model's calls stay as they were; Grocy ignores them.
class InventoryRepository(
    private val lookupRepository: BarcodeLookupRepository,
    private val settingsStore: SettingsDataStore,
    lowStockNotifier: LowStockNotifier,
    cacheDir: java.io.File? = null,
    // Where shopping list ticks made offline wait for the server; null keeps them in memory
    pendingTicksFile: java.io.File? = null,
    // Where every other change made offline waits for the server; null keeps them in memory
    pendingChangesFile: java.io.File? = null,
    onTicksWaiting: () -> Unit = {},
) : UnknownProductLookup, OfflineScans {

    private val pendingTicks = ShoppingTickQueue(pendingTicksFile)
    private val pendingChanges = PendingChangeQueue(pendingChangesFile)

    private val grocyDataSource = GrocyInventoryDataSource(
        lookupRepository = lookupRepository,
        settingsStore = settingsStore,
        lowStockNotifier = lowStockNotifier,
        cache = GrocyCache(cacheDir),
        ticks = pendingTicks,
        changes = pendingChanges,
        onTicksWaiting = onTicksWaiting,
    )

    /** How many changes made offline (shopping list ticks included) are waiting for the server. */
    val pendingChangeCount: Flow<Int> get() = grocyDataSource.pendingCount

    val settingsFlow: Flow<BasilSettings> = settingsStore.settingsFlow

    /** Grocy's recipes and chores, for the pages under More. */
    val household = GrocyHouseholdSource(settingsStore, GrocyCache(cacheDir), pendingChanges, onTicksWaiting)

    /** Grocy's units, conversions, shopping lists and stores, and Basil Server's account and API keys, for Settings. */
    val serverLists = ServerListsSource(settingsStore)

    fun observeItems(userId: String): Flow<List<InventoryItem>> {
        return settingsStore.settingsFlow
            .map { it.grocyServerUrl }
            .distinctUntilChanged()
            .flatMapLatest {
                grocyDataSource.observeItems()
            }
    }

    fun observeLocations(): Flow<List<InventoryLocationOption>> {
        return settingsStore.settingsFlow
            .map { it.grocyServerUrl }
            .distinctUntilChanged()
            .flatMapLatest {
                grocyDataSource.observeLocations()
            }
    }

    fun observeCategories(): Flow<List<InventoryCategoryOption>> {
        return settingsStore.settingsFlow
            .map { it.grocyServerUrl }
            .distinctUntilChanged()
            .flatMapLatest {
                grocyDataSource.observeCategories()
            }
    }

    fun observeShoppingList(): Flow<List<ShoppingListItem>> {
        return settingsStore.settingsFlow
            .map { it.grocyServerUrl }
            .distinctUntilChanged()
            .flatMapLatest {
                grocyDataSource.observeShoppingList()
            }
    }

    fun observeStores(): Flow<List<com.basil.grocyscanner.domain.model.ShopStore>> {
        return settingsStore.settingsFlow
            .map { it.grocyServerUrl }
            .distinctUntilChanged()
            .flatMapLatest {
                grocyDataSource.observeStores()
            }
    }

    fun observeShoppingListNotes(): Flow<List<ShoppingListNote>> {
        return settingsStore.settingsFlow
            .map { it.grocyServerUrl }
            .distinctUntilChanged()
            .flatMapLatest {
                grocyDataSource.observeShoppingListNotes()
            }
    }

    fun observeRecentScanEvents(userId: String): Flow<List<ScanEvent>> {
        return settingsStore.settingsFlow
            .map { it.grocyServerUrl }
            .distinctUntilChanged()
            .flatMapLatest {
                grocyDataSource.observeRecentScanEvents()
            }
    }

    suspend fun refreshFromBackend(): Result<Unit> {
        val settings = settingsStore.getCurrentSettings()
        return grocyDataSource.refresh()
    }

    suspend fun testGrocyConnection(serverUrl: String, apiKey: String): Result<GrocyConnectionTestResult> {
        return grocyDataSource.testConnection(serverUrl, apiKey)
    }

    suspend fun saveGrocyConfigAndSwitch(
        normalizedUrl: String,
        apiKey: String,
    ): Result<Unit> {
        settingsStore.saveGrocyConfig(
            serverUrl = normalizedUrl,
            apiKey = apiKey,
            switchToGrocy = true,
        )
        household.reset()
        return grocyDataSource.refresh()
    }

    suspend fun switchToGrocyIfConfigured(): Result<Unit> {
        val settings = settingsStore.getCurrentSettings()
        if (!settings.isGrocyConfigured) {
            return Result.failure(IllegalStateException("Set up your server URL and API key first."))
        }
        settingsStore.setBackendMode(DatabaseBackendMode.GROCY)
        return grocyDataSource.refresh()
    }

    suspend fun clearGrocyConfig() {
        settingsStore.clearGrocyConfig()
        household.reset()
    }

    suspend fun handleBarcodeScanned(
        userId: String,
        barcode: String,
        mode: ScanMode,
    ): Result<ScanOutcome> {
        return grocyDataSource.handleBarcodeScanned(barcode, mode)
    }

    suspend fun lookupForDraft(barcode: String): NewItemDraft {
        return grocyDataSource.lookupForDraft(barcode.trim().take(64))
    }

    suspend fun saveItem(
        userId: String,
        id: String = "",
        barcode: String?,
        name: String,
        category: ItemCategory,
        quantity: Int,
        unit: String,
        lowStockThreshold: Int,
        imageUrl: String?,
        notes: String,
        autoCategorizedReason: String,
        locationId: String? = null,
        productGroupId: String? = null,
        brand: String? = null,
    ): Result<InventoryItem> {
        return grocyDataSource.saveItem(
                id = id,
                barcode = barcode,
                name = name,
                category = category,
                quantity = quantity,
                unit = unit,
                lowStockThreshold = lowStockThreshold,
                notes = notes,
                locationId = locationId,
                productGroupId = productGroupId,
                brand = brand,
            )
    }

    suspend fun adjustQuantity(
        userId: String,
        item: InventoryItem,
        delta: Int,
    ): Result<InventoryItem> {
        return grocyDataSource.adjustQuantity(item, delta)
    }

    suspend fun deleteItem(userId: String, itemId: String): Result<Unit> {
        return grocyDataSource.deleteItem(itemId)
    }

    suspend fun sendLowStockDigestNow(userId: String): Result<Int> {
        return grocyDataSource.sendLowStockDigestNow()
    }

    suspend fun sendExpiringSoonDigestNow(userId: String): Result<Int> {
        return grocyDataSource.sendExpiringSoonDigestNow()
    }

    suspend fun toggleShoppingListItemDone(item: ShoppingListItem): Result<Unit> {
        return grocyDataSource.toggleShoppingListItemDone(item)
    }

    suspend fun updateShoppingListNotes(listId: Int, text: String): Result<Unit> =
        grocyDataSource.updateShoppingListNotes(listId, text)

    suspend fun updateShoppingListItem(
        item: ShoppingListItem,
        amount: Double,
        note: String,
    ): Result<Unit> {
        return grocyDataSource.updateShoppingListItem(item, amount, note)
    }

    suspend fun addProductToShoppingList(
        productId: Int,
        amount: Double = 1.0,
        note: String? = null,
        listId: Int = 1,
    ): Result<Unit> {
        return grocyDataSource.addProductToShoppingList(productId, amount, note, listId)
    }

    suspend fun addNoteToShoppingList(
        note: String,
        amount: Double = 1.0,
        listId: Int = 1,
        groupId: Int? = null,
        storeId: Int? = null,
    ): Result<Unit> {
        return grocyDataSource.addNoteToShoppingList(note, amount, listId, groupId, storeId)
    }

    suspend fun removeShoppingListItem(shoppingListItemId: Int): Result<Unit> {
        return grocyDataSource.removeShoppingListItem(shoppingListItemId)
    }

    /** Sends what was done offline; the count sent, or a failure if still offline. */
    suspend fun syncPendingChanges(): Result<Int> = grocyDataSource.syncPending()

    suspend fun hasPendingChanges(): Boolean = grocyDataSource.hasPending()

    /** What the server refused when changes made offline were sent, since last asked. */
    suspend fun takeRefusedChanges(): List<String> = grocyDataSource.takeRefusedChanges()

    /** A scan made offline, queued for the server; its change's id, to undo it before it's sent. */
    override suspend fun queueScan(
        productId: Int,
        productName: String,
        amount: Double,
        consume: Boolean,
        open: Boolean,
        spoiled: Boolean,
        locationId: Int?,
        bestBeforeDate: String?,
    ): String = grocyDataSource.queueScan(productId, productName, amount, consume, open, spoiled, locationId, bestBeforeDate)

    /** Takes back a queued scan; false if it was sent already. */
    override suspend fun cancelQueuedChange(changeId: String): Boolean = grocyDataSource.cancelQueuedChange(changeId)

    /** The product with [barcode] as Basil last saved it, for a scan made offline. */
    override suspend fun offlineProduct(barcode: String, gs1: Boolean): OfflineProduct? = grocyDataSource.offlineProduct(barcode, gs1)

    /** Asks the server something small, so a failed request earlier can be found to have passed. */
    suspend fun pingServer(): Boolean = grocyDataSource.ping()

    suspend fun clearDoneShoppingListItems(): Result<Unit> {
        return grocyDataSource.clearDoneShoppingListItems()
    }

    suspend fun fetchMealPlanWeek(start: java.time.LocalDate) = grocyDataSource.fetchMealPlanWeek(start)

    suspend fun cachedMealPlanWeek(start: java.time.LocalDate) = grocyDataSource.cachedMealPlanWeek(start)

    suspend fun updateMealPlanEntry(entryId: Int, fields: Map<String, Any?>, title: String = "a meal") =
        grocyDataSource.updateMealPlanEntry(entryId, fields, title)

    suspend fun deleteMealPlanEntry(entryId: Int, title: String = "a meal") = grocyDataSource.deleteMealPlanEntry(entryId, title)

    suspend fun showSchoolMeal(day: java.time.LocalDate, sectionId: Int) = grocyDataSource.showSchoolMeal(day, sectionId)
    suspend fun setSchoolMealKids(entryId: Int, kids: List<Int>) = grocyDataSource.setSchoolMealKids(entryId, kids)

    suspend fun addMealPlanRecipe(day: java.time.LocalDate, sectionId: Int?, recipeId: Int, servings: Double) =
        grocyDataSource.addMealPlanRecipe(day, sectionId, recipeId, servings)

    suspend fun addMealPlanProduct(day: java.time.LocalDate, sectionId: Int?, productId: Int, amount: Double) =
        grocyDataSource.addMealPlanProduct(day, sectionId, productId, amount)

    suspend fun addMealPlanNote(day: java.time.LocalDate, sectionId: Int?, note: String, productId: Int? = null) =
        grocyDataSource.addMealPlanNote(day, sectionId, note, productId)

    suspend fun writeGrocyObject(entity: GrocyEntity, id: Int?, fields: Map<String, Any?>?) =
        grocyDataSource.writeGrocyObject(entity, id, fields)

    fun productDueRules(productId: Int) = grocyDataSource.productDueRules(productId)

    fun productDefaultLocationId(productId: Int) = grocyDataSource.productDefaultLocationId(productId)

    suspend fun createLeftover(name: String, days: Int) = grocyDataSource.createLeftover(name, days)

    suspend fun downloadServerPicture(url: String) = grocyDataSource.downloadServerPicture(url)

    suspend fun productBarcodes() = grocyDataSource.productBarcodes()

    suspend fun saveProductBarcode(productId: Int, id: Int?, edit: com.basil.grocyscanner.domain.model.BarcodeEdit) =
        grocyDataSource.saveProductBarcode(productId, id, edit)

    suspend fun deleteProductBarcode(id: Int) = grocyDataSource.deleteProductBarcode(id)

    suspend fun deleteImpact(productId: Int) = grocyDataSource.deleteImpact(productId)

    suspend fun saveProductDueRules(productId: Int, rules: com.basil.grocyscanner.domain.model.ProductDueRules) =
        grocyDataSource.saveProductDueRules(productId, rules)

    suspend fun productMoreSettings(productId: Int) = grocyDataSource.productMoreSettings(productId)

    fun productChoices() = grocyDataSource.productChoices()

    suspend fun saveProductFields(productId: Int, fields: Map<String, Any?>) = grocyDataSource.saveProductFields(productId, fields)

    suspend fun addMealPlanIdea(
        day: java.time.LocalDate,
        sectionId: Int?,
        title: String,
        instructions: String,
        picture: ByteArray?,
        aiGenerated: Boolean = false,
    ) = grocyDataSource.addMealPlanIdea(day, sectionId, title, instructions, picture, aiGenerated)

    suspend fun createRecipeFromIdea(idea: com.basil.grocyscanner.domain.model.MealSuggestion, servings: Int, picture: ByteArray?, createProducts: Boolean = true) =
        grocyDataSource.createRecipeFromIdea(idea, servings, picture, createProducts)

    suspend fun addProductsToShoppingList(products: List<Pair<Int, Double>>, listId: Int = 1): Result<Int> =
        grocyDataSource.addProductsToShoppingList(products, listId)

    suspend fun removeStockForAudit(items: List<InventoryItem>) = grocyDataSource.removeStockForAudit(items)

    suspend fun updateNotificationsEnabled(enabled: Boolean) {
        settingsStore.setNotificationsEnabled(enabled)
    }

    suspend fun updateChoreAlerts(alerts: com.basil.grocyscanner.data.local.ChoreAlerts) {
        settingsStore.setChoreAlerts(alerts)
    }

    suspend fun updateExpiringAlertsEnabled(enabled: Boolean) {
        settingsStore.setExpiringAlertsEnabled(enabled)
    }

    suspend fun updateExpiringSoonDays(days: Int): Result<Unit> = grocyDataSource.setDueSoonDays(days)

    /** The Default location for new products; null for Automatic. */
    suspend fun updateNewProductLocation(locationId: Int?): Result<Unit> = grocyDataSource.setNewProductLocation(locationId)

    suspend fun updatePlanDays(days: Int) {
        settingsStore.setPlanDays(days)
    }

    suspend fun updateUnknownBarcodeLookup(lookup: UnknownBarcodeLookup) {
        settingsStore.setUnknownBarcodeLookup(lookup)
    }

    suspend fun updateStockSort(sort: com.basil.grocyscanner.domain.model.StockSort) {
        settingsStore.setStockSort(sort)
    }

    suspend fun updateStockView(view: com.basil.grocyscanner.domain.model.EntityView) {
        settingsStore.setStockView(view)
    }

    suspend fun updateEntityView(entityId: Int, view: com.basil.grocyscanner.domain.model.EntityView) {
        settingsStore.setEntityView(entityId, view)
    }

    /** Shop's store filter; this device keeps it. */
    suspend fun updateShopStores(picked: Set<String>) {
        settingsStore.setShopStores(picked)
    }

    suspend fun updateEntityFilters(entityId: Int, filters: Map<String, com.basil.grocyscanner.domain.model.EntityFilter>) {
        settingsStore.setEntityFilters(entityId, filters)
    }

    // The Scan screen's side of the setting: which lookup to use, and Basil's own
    override suspend fun unknownBarcodeLookup(): UnknownBarcodeLookup =
        settingsStore.getCurrentSettings().unknownBarcodeLookup

    override suspend fun createProductFromBasilLookup(barcode: String): BasilLookupProduct? =
        grocyDataSource.createProductFromBasilLookup(barcode)

    override suspend fun createProduceProduct(plu: String, name: String): Result<Int> =
        grocyDataSource.createProduceProduct(plu, name)

    override suspend fun createManualProduct(draft: com.basil.grocyscanner.domain.model.ManualProductDraft): Result<Int> =
        grocyDataSource.createManualProduct(draft)

    override suspend fun manualProductRules(): com.basil.grocyscanner.domain.model.ManualProductRules =
        grocyDataSource.manualProductRules()

    /** New product, with no barcode: made, added to stock and labelled as [stock] and [print] say. */
    suspend fun createNewProduct(
        draft: com.basil.grocyscanner.domain.model.ManualProductDraft,
        stock: com.basil.grocyscanner.domain.model.NewProductStock?,
        print: Boolean,
    ): Result<com.basil.grocyscanner.domain.model.NewProductOutcome> = grocyDataSource.createNewProduct(draft, stock, print)

    suspend fun newProductOptions(): Result<com.basil.grocyscanner.domain.model.NewProductOptions> =
        grocyDataSource.newProductOptions()
}
