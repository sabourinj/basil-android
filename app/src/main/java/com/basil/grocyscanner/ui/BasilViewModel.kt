package com.basil.grocyscanner.ui

import com.basil.grocyscanner.data.GeminiAccess
import com.basil.grocyscanner.domain.model.ProductDueRules
import com.basil.grocyscanner.domain.model.ShoppingListNote
import com.basil.grocyscanner.data.local.UnknownBarcodeLookup
import com.basil.grocyscanner.notifications.MealIdeasNotifier
import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.basil.grocyscanner.data.local.BasilSettings
import com.basil.grocyscanner.data.local.DatabaseBackendMode
import com.basil.grocyscanner.data.remote.GrocyConnectionTestResult
import com.basil.grocyscanner.data.repository.InventoryRepository
import com.basil.grocyscanner.domain.model.ExpirationHelper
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
import com.basil.grocyscanner.domain.model.LEFTOVERS_CATEGORY_ID
import com.basil.grocyscanner.domain.model.LEFTOVERS_LABEL
import com.basil.grocyscanner.domain.model.UNGROUPED_CATEGORY_ID
import com.basil.grocyscanner.notifications.LowStockCheckWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.basil.grocyscanner.domain.model.MealPlanWeek
import com.basil.grocyscanner.domain.model.MealPlanEntry
import com.basil.grocyscanner.domain.model.StockAudit
import com.basil.grocyscanner.domain.model.MealRequest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import com.basil.grocyscanner.work.MealIdeasWorker
import com.basil.grocyscanner.domain.model.MealSuggestion
import com.basil.grocyscanner.domain.model.MealSuggestions
import com.basil.grocyscanner.data.GeminiConfig
import com.basil.grocyscanner.data.GeminiImages
import com.basil.grocyscanner.data.SecurePrefs
import com.basil.grocyscanner.work.EnrichmentWorker
import com.basil.grocyscanner.domain.model.StockAuditOutcome
import java.time.LocalDate
import com.basil.grocyscanner.data.repository.GrocyEntity
import java.util.Locale
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import com.basil.grocyscanner.data.ConnectionState
import com.basil.grocyscanner.data.Connectivity
import com.basil.grocyscanner.ui.components.offlineExplanation
import com.basil.grocyscanner.ui.components.offlineMessage
import com.basil.grocyscanner.ui.components.OFFLINE_MESSAGE_PREFIX
import kotlinx.coroutines.async

data class ScanFeedbackBanner(
    val title: String,
    val subtitle: String,
    val isRemoval: Boolean,
    val isLowStockWarning: Boolean,
)

data class PendingDoNotBuyPurchase(
    val item: InventoryItem,
    val delta: Int,
    val fromScanner: Boolean = false,
)

data class BasilUiState(
    val allItems: List<InventoryItem> = emptyList(),
    val filteredItems: List<InventoryItem> = emptyList(),
    val lowStockItems: List<InventoryItem> = emptyList(),
    val expiringSoonItems: List<InventoryItem> = emptyList(),
    val shoppingListItems: List<ShoppingListItem> = emptyList(),
    val locations: List<InventoryLocationOption> = emptyList(),
    val categories: List<InventoryCategoryOption> = emptyList(),
    val recentScanEvents: List<ScanEvent> = emptyList(),
    val settings: BasilSettings = BasilSettings(),
    val isLoadingInventory: Boolean = true,
    val isRefreshingBackend: Boolean = false,
    val syncError: String? = null,
    val selectedLocationId: String? = null,
    val selectedLocationFilter: InventoryLocationOption? = null,
    val selectedCategoryId: String? = null,
    val searchQuery: String = "",
    val showLowStockOnly: Boolean = false,
    val showDueSoonOnly: Boolean = false,
    // Products due soon or overdue, and low, that the search, location and group leave (the chips' counts)
    val dueSoonCount: Int = 0,
    val lowStockCount: Int = 0,
    val showOutOfStock: Boolean = false,
    val outOfStockCount: Int = 0,
    val visibleScopeCount: Int = 0,
    // The "All" group card: products (and low ones) at the picked location, any group
    val groupScopeCount: Int = 0,
    val groupScopeLowCount: Int = 0,
    // The Stock tab's location cards: the counts narrow to what the search matches
    val stockLocations: List<InventoryLocationOption> = emptyList(),
    val searchScopeCount: Int = 0,
    val searchLowCount: Int = 0,
    val scanMode: ScanMode = ScanMode.ADD,
    val isLookingUpBarcode: Boolean = false,
    val activeDraft: NewItemDraft? = null,
    val draftManualCategoryOverride: Boolean = false,
    val editingItem: InventoryItem? = null,
    val isSavingItem: Boolean = false,
    val sheetErrorMessage: String? = null,
    val unknownRemoveBarcode: String? = null,
    val pendingDoNotBuyPurchase: PendingDoNotBuyPurchase? = null,
    val scanFeedbackBanner: ScanFeedbackBanner? = null,
    val snackbarMessage: String? = null,
)

private sealed interface StreamState<out T> {
    data object Loading : StreamState<Nothing>
    data class Ready<T>(val data: T) : StreamState<T>
    data class Error(val message: String) : StreamState<Nothing>
}

private data class FilterState(
    val selectedLocationId: String? = null,
    val selectedCategoryId: String? = null,
    val query: String = "",
    val lowStockOnly: Boolean = false,
    // Only what's due within the expiring-soon window, or overdue (web's Due soon chip)
    val dueSoonOnly: Boolean = false,
    val showOutOfStock: Boolean = false,
    val scanMode: ScanMode = ScanMode.ADD,
)

private data class SheetAndFeedbackState(
    val isLookingUp: Boolean = false,
    val isRefreshingBackend: Boolean = false,
    val activeDraft: NewItemDraft? = null,
    val manualCategoryOverride: Boolean = false,
    val manualLocationOverride: Boolean = false,
    val editingItem: InventoryItem? = null,
    val isSavingItem: Boolean = false,
    val sheetErrorMessage: String? = null,
    val unknownRemoveBarcode: String? = null,
    val pendingDoNotBuyPurchase: PendingDoNotBuyPurchase? = null,
    val scanFeedbackBanner: ScanFeedbackBanner? = null,
    val snackbarMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
/** The Plan tab: which week is showing and what Grocy has planned for it. */
/** Gemini's meal ideas: shown while any of these is set; [added] holds the titles already planned. */
data class MealIdeasUiState(
    val isLoading: Boolean = false,
    val suggestions: List<MealSuggestion> = emptyList(),
    val error: String? = null,
    val adding: String? = null,
    // What the meal being added is waiting on, e.g. "Drawing the dish…"
    val addingStep: String? = null,
    val added: Set<String> = emptySet(),
    // Swiped away while Gemini was still working: the work goes on, the sheet waits
    val hidden: Boolean = false,
    // Asking which meal and for whom, before Gemini is
    val asking: Boolean = false,
    // What the ideas are for; "New ideas" asks again for the same
    val request: MealRequest? = null,
    // The open meal on the plan they were asked from, where they go by default
    val slot: com.basil.grocyscanner.domain.model.MealSlot? = null,
    // Each idea's dish, drawn with the ideas, by title; ideas without one have none here
    val pictures: Map<String, java.io.File> = emptyMap(),
    // What the wait is on now, e.g. drawing the dishes; null: still asking Gemini
    val loadingStep: String? = null,
    // Ideas already made into recipes on Basil Server, by title: planning one again plans the same recipe
    val recipes: Map<String, Int> = emptyMap(),
) {
    val isOpen: Boolean get() = !hidden && (asking || isLoading || suggestions.isNotEmpty() || error != null)
}

/** The stock audit: no session until one starts; an outcome once the review is applied. */
data class StockAuditUiState(
    val session: StockAudit? = null,
    // The Stock screen's location and product group when the audit began, e.g.
    // "Fridge · Dairy"; null when it covers everything
    val scope: String? = null,
    val isApplying: Boolean = false,
    val outcome: StockAuditOutcome? = null,
)

data class MealPlanUiState(
    // The first of the 7 days on screen: today, unless swiped away from it
    val start: LocalDate,
    val week: MealPlanWeek? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
)


/** The lists Settings reads again after one of them changes. */
private val SERVER_LIST_ENTITIES = setOf(
    GrocyEntity.QUANTITY_UNITS, GrocyEntity.QUANTITY_UNIT_CONVERSIONS, GrocyEntity.SHOPPING_LISTS, GrocyEntity.STORES,
)

class BasilViewModel(
    private val repository: InventoryRepository,
    private val currentUserId: String,
    private val appContext: Context,
) : ViewModel() {

    private val filterState = MutableStateFlow(FilterState())
    private val sheetState = MutableStateFlow(SheetAndFeedbackState())

    /**
     * Taps on a stock row's − and + still waiting for the server, by row ([InventoryItem.id]): each books on
     * its own, and the row shows their sum as a "+2 pending" chip until the answers are in.
     */
    private val _pendingSteps = MutableStateFlow<Map<String, Int>>(emptyMap())
    val pendingSteps: StateFlow<Map<String, Int>> = _pendingSteps

    private fun holdPending(itemId: String, delta: Int) = _pendingSteps.update { held ->
        val n = (held[itemId] ?: 0) + delta
        if (n == 0) held - itemId else held + (itemId to n)
    }

    /** Recipes and Chores, the pages under More. */
    val more = com.basil.grocyscanner.ui.more.MoreController(
        scope = viewModelScope,
        source = repository.household,
        message = { text -> sheetState.update { it.copy(snackbarMessage = text) } },
        onStockChanged = { refreshBackend(silent = true) },
    )
    private val reloadTrigger = MutableStateFlow(0)

    private val itemsStream = reloadTrigger.flatMapLatest {
        repository.observeItems(currentUserId)
            .map<List<InventoryItem>, StreamState<List<InventoryItem>>> { StreamState.Ready(it) }
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Error observing inventory items", error)
                emit(StreamState.Error(error.message ?: "Failed to sync inventory"))
            }
    }

    private val locationsStream = reloadTrigger.flatMapLatest {
        repository.observeLocations()
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Error observing locations", error)
                emit(emptyList())
            }
    }

    private val categoriesStream = reloadTrigger.flatMapLatest {
        repository.observeCategories()
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Error observing categories", error)
                emit(emptyList())
            }
    }

    /** The stores products name as their default, for Shop's store filter. */
    val shopStores: StateFlow<List<com.basil.grocyscanner.domain.model.ShopStore>> = repository.observeStores()
        .catch { error ->
            if (error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    /** The shopping lists' Notes from Grocy, shown on Shop. */
    val shoppingListNotes: StateFlow<List<ShoppingListNote>> = repository.observeShoppingListNotes()
        .catch { error ->
            if (error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    private val shoppingListStream = reloadTrigger.flatMapLatest {
        repository.observeShoppingList()
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Error observing shopping list", error)
                emit(emptyList())
            }
    }

    private val eventsStream = repository.observeRecentScanEvents(currentUserId)
        .map<List<ScanEvent>, List<ScanEvent>> { it }
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error observing scan events", error)
            emit(emptyList())
        }

    private val inventoryMetaFlow = combine(
        itemsStream,
        locationsStream,
        categoriesStream,
    ) { itemsState, locations, categories ->
        Triple(itemsState, locations, categories)
    }

    private val secondaryDataFlow = combine(
        shoppingListStream,
        eventsStream,
        repository.settingsFlow,
    ) { shoppingList, events, settings ->
        Triple(shoppingList, events, settings)
    }

    private val coreDataFlow = combine(
        inventoryMetaFlow,
        secondaryDataFlow,
    ) { (itemsState, locations, categories), (shoppingList, events, settings) ->
        CoreDataBundle(
            itemsState = itemsState,
            locations = locations,
            categories = categories,
            shoppingList = shoppingList,
            recentEvents = events,
            settings = settings,
        )
    }

    val uiState: StateFlow<BasilUiState> = combine(
        coreDataFlow,
        filterState,
        sheetState,
    ) { core, filters, sheets ->
        val allItems = (core.itemsState as? StreamState.Ready)?.data.orEmpty()
        // One entry per product: Grocy's min stock is the product's, wherever its stock sits
        val lowStockItems = allItems
            .filter { it.isLowStock }
            .groupBy { it.productKey }
            .values
            .map { rows -> rows.firstOrNull { !it.id.contains('@') } ?: rows.first() }
            .sortedWith(compareBy<InventoryItem> { it.productQuantity.takeIf { q -> q >= 0 } ?: it.quantity }.thenByDescending { it.updatedAt })
        val expiringSoonItems = allItems
            .filter { ExpirationHelper.isExpiringSoon(it, core.settings.expiringSoonDays) }
            .sortedWith(
                compareBy<InventoryItem> {
                    ExpirationHelper.daysUntilExpiration(it.bestBeforeDate) ?: Int.MAX_VALUE
                }.thenBy { it.name.lowercase() },
            )
        val isLoading = core.itemsState is StreamState.Loading
        val syncError = (core.itemsState as? StreamState.Error)?.message
        val isGrocy = core.settings.backendMode == DatabaseBackendMode.GROCY

        val visibleScopeItems = if (filters.showOutOfStock) allItems else allItems.filter { it.quantity > 0 }
        val itemLocationKey: (InventoryItem) -> String = { item -> item.locationId.orEmpty() }

        val queryTrimmed = filters.query.trim().lowercase()
        val matchesQuery: (InventoryItem) -> Boolean = { item ->
            queryTrimmed.isBlank() ||
                item.name.lowercase().contains(queryTrimmed) ||
                item.effectiveCategoryName.lowercase().contains(queryTrimmed) ||
                item.effectiveLocationName.lowercase().contains(queryTrimmed) ||
                item.barcode?.lowercase()?.contains(queryTrimmed) == true ||
                item.notes.lowercase().contains(queryTrimmed)
        }
        // The product group picked on Stock: the location cards count only what's in it
        val pickedCategoryId = filters.selectedCategoryId?.takeIf { id ->
            id == UNGROUPED_CATEGORY_ID || id == LEFTOVERS_CATEGORY_ID || core.categories.isEmpty() || core.categories.any { it.id == id }
        }
        val inPickedCategory: (InventoryItem) -> Boolean = { item ->
            when {
                pickedCategoryId == null -> true
                !isGrocy -> item.category.name == pickedCategoryId
                else -> item.stockGroupId == pickedCategoryId
            }
        }
        val searchScopeItems = visibleScopeItems.filter { matchesQuery(it) && inPickedCategory(it) }
        val searchLowItems = allItems.filter { it.isLowStock && matchesQuery(it) && inPickedCategory(it) }

        val enrichedLocations = core.locations.map { loc ->
            loc.copy(
                itemCount = visibleScopeItems.count { itemLocationKey(it) == loc.id },
                lowCount = allItems.filter { it.isLowStock && itemLocationKey(it) == loc.id }.distinctBy { it.productKey }.size,
            )
        }

        val stockLocations = enrichedLocations.map { loc ->
            loc.copy(
                itemCount = searchScopeItems.count { itemLocationKey(it) == loc.id },
                lowCount = searchLowItems.filter { itemLocationKey(it) == loc.id }.distinctBy { it.productKey }.size,
            )
        }.filter { loc ->
            // With a group picked, only the places that hold some of it (and the one picked)
            pickedCategoryId == null || loc.itemCount > 0 || loc.lowCount > 0 || loc.id == filters.selectedLocationId
        }

        val activeLocationId = filters.selectedLocationId?.takeIf { id ->
            enrichedLocations.isEmpty() || enrichedLocations.any { it.id == id }
        }
        val selectedLocationOption = activeLocationId?.let { id ->
            enrichedLocations.firstOrNull { it.id == id }
        }
        // What the location and the search leave, for the group cards: as on web, they recount (and
        // a group with nothing left drops out) as you search
        val inActiveLocation: (InventoryItem) -> Boolean = { activeLocationId == null || itemLocationKey(it) == activeLocationId }
        val locationScopedVisibleItems = visibleScopeItems.filter { inActiveLocation(it) && matchesQuery(it) }

        // Low products at the picked location, for the group cards' "low" counts
        val locationScopedLowItems = allItems.filter { it.isLowStock && inActiveLocation(it) && matchesQuery(it) }

        // What the search, location and group leave, for the Due Soon and Low Stock chips' counts (as on web)
        val toggleScopeItems = allItems.filter { matchesQuery(it) && inActiveLocation(it) && inPickedCategory(it) }
        fun productCount(items: List<InventoryItem>) = items.distinctBy { it.productKey }.size
        val enrichedCategories = if (isGrocy) {
            // A leftover counts under Leftovers (first, since it needs eating soon), not its product group
            fun counted(cat: InventoryCategoryOption) = cat.copy(
                itemCount = productCount(locationScopedVisibleItems.filter { it.stockGroupId == cat.id }),
                lowCount = productCount(locationScopedLowItems.filter { it.stockGroupId == cat.id }),
            )
            val leftovers = counted(InventoryCategoryOption(id = LEFTOVERS_CATEGORY_ID, name = LEFTOVERS_LABEL))
            val ungrouped = counted(InventoryCategoryOption(id = UNGROUPED_CATEGORY_ID, name = "Ungrouped"))
            listOfNotNull(leftovers.takeIf { it.itemCount > 0 }) +
                core.categories.map(::counted) +
                listOfNotNull(ungrouped.takeIf { it.itemCount > 0 })
        } else {
            core.categories
                .map { cat ->
                    cat.copy(
                        itemCount = productCount(locationScopedVisibleItems.filter { it.category.name == cat.id }),
                        lowCount = productCount(locationScopedLowItems.filter { it.category.name == cat.id }),
                    )
                }
        }

        val activeCategoryId = filters.selectedCategoryId?.takeIf { id ->
            enrichedCategories.isEmpty() || enrichedCategories.any { it.id == id }
        }

        val filtered = allItems.filter { item ->
            val matchesLocation = activeLocationId == null || itemLocationKey(item) == activeLocationId
            val matchesCategory = activeCategoryId == null || if (isGrocy) {
                item.stockGroupId == activeCategoryId
            } else {
                item.category.name == activeCategoryId
            }
            val matchesLow = !filters.lowStockOnly || item.isLowStock
            val matchesDue = !filters.dueSoonOnly || ExpirationHelper.isExpiringSoon(item, core.settings.expiringSoonDays)
            val matchesInStock = filters.showOutOfStock || filters.lowStockOnly || item.quantity > 0
            matchesLocation && matchesCategory && matchesLow && matchesDue && matchesInStock && matchesQuery(item)
        }

        BasilUiState(
            allItems = allItems,
            filteredItems = filtered,
            lowStockItems = lowStockItems,
            expiringSoonItems = expiringSoonItems,
            shoppingListItems = core.shoppingList,
            locations = enrichedLocations,
            categories = enrichedCategories,
            recentScanEvents = core.recentEvents,
            settings = core.settings,
            isLoadingInventory = isLoading,
            isRefreshingBackend = sheets.isRefreshingBackend,
            syncError = syncError,
            selectedLocationId = activeLocationId,
            selectedLocationFilter = selectedLocationOption,
            selectedCategoryId = activeCategoryId,
            searchQuery = filters.query,
            showLowStockOnly = filters.lowStockOnly,
            showDueSoonOnly = filters.dueSoonOnly,
            dueSoonCount = productCount(toggleScopeItems.filter { ExpirationHelper.isExpiringSoon(it, core.settings.expiringSoonDays) }),
            lowStockCount = productCount(toggleScopeItems.filter { it.isLowStock }),
            showOutOfStock = filters.showOutOfStock,
            outOfStockCount = allItems.count { it.quantity <= 0 },
            // Products, not location rows: a product in two places is one
            visibleScopeCount = visibleScopeItems.distinctBy { it.productKey }.size,
            groupScopeCount = productCount(locationScopedVisibleItems),
            groupScopeLowCount = productCount(locationScopedLowItems),
            stockLocations = stockLocations,
            searchScopeCount = searchScopeItems.distinctBy { it.productKey }.size,
            searchLowCount = searchLowItems.distinctBy { it.productKey }.size,
            scanMode = filters.scanMode,
            isLookingUpBarcode = sheets.isLookingUp,
            activeDraft = sheets.activeDraft,
            draftManualCategoryOverride = sheets.manualCategoryOverride,
            editingItem = sheets.editingItem,
            isSavingItem = sheets.isSavingItem,
            sheetErrorMessage = sheets.sheetErrorMessage,
            unknownRemoveBarcode = sheets.unknownRemoveBarcode,
            pendingDoNotBuyPurchase = sheets.pendingDoNotBuyPurchase,
            scanFeedbackBanner = sheets.scanFeedbackBanner,
            snackbarMessage = sheets.snackbarMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = BasilUiState(),
    )

    fun setLocationFilter(locationId: String?) {
        filterState.update { it.copy(selectedLocationId = locationId) }
    }

    fun setCategoryFilter(categoryId: String?) {
        filterState.update { it.copy(selectedCategoryId = categoryId) }
    }

    fun setSearchQuery(query: String) {
        filterState.update { it.copy(query = query) }
    }

    fun toggleLowStockOnly() {
        filterState.update { it.copy(lowStockOnly = !it.lowStockOnly) }
    }

    fun toggleDueSoonOnly() {
        filterState.update { it.copy(dueSoonOnly = !it.dueSoonOnly) }
    }

    /** Stock with nothing hidden: no location, group, low-stock or search filter, out of stock shown. */
    fun showAllItems() {
        filterState.update { it.copy(selectedLocationId = null, selectedCategoryId = null, query = "", lowStockOnly = false, dueSoonOnly = false, showOutOfStock = true) }
    }

    fun toggleShowOutOfStock() {
        filterState.update { it.copy(showOutOfStock = !it.showOutOfStock) }
    }

    fun setScanMode(mode: ScanMode) {
        filterState.update { it.copy(scanMode = mode) }
    }

    fun onBarcodeDetected(rawBarcode: String) {
        if (needsServer("Scanning")) return
        val clean = rawBarcode.trim()
        if (clean.isBlank()) return
        val currentSheets = sheetState.value
        if (
            currentSheets.isLookingUp ||
            currentSheets.activeDraft != null ||
            currentSheets.unknownRemoveBarcode != null ||
            currentSheets.pendingDoNotBuyPurchase != null
        ) {
            return
        }

        val currentMode = filterState.value.scanMode
        viewModelScope.launch {
            sheetState.update { it.copy(isLookingUp = true, unknownRemoveBarcode = null) }
            val result = repository.handleBarcodeScanned(currentUserId, clean, currentMode)
            result.onSuccess { outcome ->
                when (outcome) {
                    is ScanOutcome.Incremented -> {
                        val item = outcome.item
                        sheetState.update {
                            it.copy(
                                isLookingUp = false,
                                scanFeedbackBanner = ScanFeedbackBanner(
                                    title = "Purchased +1 · ${item.name}",
                                    subtitle = "${item.effectiveLocationName} • Now ${item.quantity} ${item.unit}",
                                    isRemoval = false,
                                    isLowStockWarning = false,
                                ),
                            )
                        }
                    }

                    is ScanOutcome.Decremented -> {
                        val item = outcome.item
                        sheetState.update {
                            it.copy(
                                isLookingUp = false,
                                scanFeedbackBanner = ScanFeedbackBanner(
                                    title = "Consumed -1 · ${item.name}",
                                    subtitle = if (item.isLowStock) {
                                        "Low stock! Only ${item.quantity} ${item.unit} left (min ${item.lowStockThreshold})"
                                    } else {
                                        "${item.effectiveLocationName} • ${item.quantity} ${item.unit} remaining"
                                    },
                                    isRemoval = true,
                                    isLowStockWarning = item.isLowStock,
                                ),
                            )
                        }
                    }

                    is ScanOutcome.UnknownForRemove -> {
                        sheetState.update {
                            it.copy(
                                isLookingUp = false,
                                unknownRemoveBarcode = outcome.barcode,
                            )
                        }
                    }

                    is ScanOutcome.DoNotBuyWarning -> {
                        sheetState.update {
                            it.copy(
                                isLookingUp = false,
                                pendingDoNotBuyPurchase = PendingDoNotBuyPurchase(
                                    item = outcome.item,
                                    delta = 1,
                                    fromScanner = true,
                                ),
                            )
                        }
                    }

                    is ScanOutcome.NewItemDraftReady -> {
                        sheetState.update {
                            it.copy(
                                isLookingUp = false,
                                activeDraft = outcome.draft,
                                sheetErrorMessage = null,
                                manualCategoryOverride = false,
                                manualLocationOverride = false,
                            )
                        }
                    }
                }
            }.onFailure { error ->
                sheetState.update {
                    it.copy(
                        isLookingUp = false,
                        snackbarMessage = "Scan error: ${error.localizedMessage ?: "Unable to sync"}",
                    )
                }
            }
        }
    }

    fun lookupAndAddUnknownBarcode(barcode: String) {
        if (needsServer("Adding products")) return
        viewModelScope.launch {
            sheetState.update { it.copy(isLookingUp = true, unknownRemoveBarcode = null) }
            try {
                val rawDraft = repository.lookupForDraft(barcode)
                val stateSnapshot = uiState.value
                val locations = stateSnapshot.locations
                val isGrocy = stateSnapshot.settings.backendMode == DatabaseBackendMode.GROCY
                val suggestedLoc = if (isGrocy) {
                    locations.firstOrNull()
                } else {
                    null
                }
                val suggestedGroup = if (isGrocy) {
                    suggestCategoryOption(stateSnapshot.categories, rawDraft.category, rawDraft.name)
                } else {
                    null
                }
                val draft = rawDraft.copy(
                    locationId = suggestedLoc?.id ?: rawDraft.locationId,
                    locationName = suggestedLoc?.name ?: rawDraft.locationName,
                    productGroupId = suggestedGroup?.id,
                    productGroupName = suggestedGroup?.name,
                )
                sheetState.update {
                    it.copy(
                        isLookingUp = false,
                        activeDraft = draft,
                        manualCategoryOverride = false,
                        manualLocationOverride = false,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                sheetState.update {
                    it.copy(
                        isLookingUp = false,
                        snackbarMessage = "Could not look up barcode: ${e.message}",
                    )
                }
            }
        }
    }

    fun openBlankNewItemSheet(defaultLocationId: String? = uiState.value.selectedLocationId) {
        if (needsServer("Adding products")) return
        val state = uiState.value
        val selectedLoc = defaultLocationId?.let { id ->
            state.locations.firstOrNull { it.id == id }
        } ?: state.locations.firstOrNull()
        val defaultCategory = ItemCategory.PANTRY
        val preselectedGroup = if (state.settings.backendMode == DatabaseBackendMode.GROCY) {
            state.selectedCategoryId
                ?.takeIf { it != UNGROUPED_CATEGORY_ID }
                ?.let { id -> state.categories.firstOrNull { it.id == id } }
        } else {
            null
        }
        sheetState.update {
            it.copy(
                activeDraft = NewItemDraft(
                    barcode = null,
                    name = "",
                    category = defaultCategory,
                    quantity = 1,
                    unit = defaultCategory.defaultUnit,
                    lowStockThreshold = defaultCategory.defaultLowThreshold,
                    imageUrl = null,
                    notes = "",
                    categorizationReason = "Will auto-categorize as you type",
                    source = LookupSource.ManualEntry,
                    locationId = selectedLoc?.id,
                    locationName = selectedLoc?.name,
                    productGroupId = preselectedGroup?.id,
                    productGroupName = preselectedGroup?.name,
                ),
                manualCategoryOverride = preselectedGroup != null,
                manualLocationOverride = defaultLocationId != null && selectedLoc != null,
                sheetErrorMessage = null,
            )
        }
    }

    fun updateDraftBrand(brand: String) {
        sheetState.update { state ->
            state.copy(activeDraft = state.activeDraft?.copy(brand = brand))
        }
    }

    fun updateDraftText(name: String, notes: String) {
        val current = sheetState.value.activeDraft ?: return
        val manualOverride = sheetState.value.manualCategoryOverride
        val state = uiState.value
        val settings = state.settings
        val isGrocy = settings.backendMode == DatabaseBackendMode.GROCY

        val updated = if (!manualOverride) {
            val cat = ItemCategorizer.categorize(
                name = name,
                notes = notes,
            )
            val suggestedGroup = if (isGrocy) {
                suggestCategoryOption(state.categories, cat.category, name)
            } else {
                null
            }
            current.copy(
                name = name,
                notes = notes,
                category = cat.category,
                unit = cat.suggestedUnit,
                lowStockThreshold = cat.suggestedThreshold,
                categorizationReason = if (suggestedGroup != null) {
                    "Matched product group: ${suggestedGroup.name}"
                } else {
                    cat.reason
                },
                productGroupId = suggestedGroup?.id ?: current.productGroupId,
                productGroupName = suggestedGroup?.name ?: current.productGroupName,
            )
        } else {
            current.copy(name = name, notes = notes)
        }
        sheetState.update { it.copy(activeDraft = updated) }
    }

    fun updateDraftLocation(location: InventoryLocationOption) {
        val current = sheetState.value.activeDraft ?: return
        sheetState.update {
            it.copy(
                activeDraft = current.copy(
                    locationId = location.id,
                    locationName = location.name,
                ),
                manualLocationOverride = true,
            )
        }
    }

    fun updateDraftCategory(category: ItemCategory) {
        val current = sheetState.value.activeDraft ?: return
        sheetState.update {
            it.copy(
                activeDraft = current.copy(
                    category = category,
                    unit = category.defaultUnit,
                    categorizationReason = "Manually selected: ${category.displayName}",
                ),
                manualCategoryOverride = true,
            )
        }
    }

    fun updateDraftProductGroup(group: InventoryCategoryOption?) {
        val current = sheetState.value.activeDraft ?: return
        sheetState.update {
            it.copy(
                activeDraft = current.copy(
                    productGroupId = group?.id ?: UNGROUPED_CATEGORY_ID,
                    productGroupName = group?.name,
                    categorizationReason = if (group != null) {
                        "Product group: ${group.name}"
                    } else {
                        "Product group: Ungrouped"
                    },
                ),
                manualCategoryOverride = true,
            )
        }
    }

    fun updateDraftNumbers(quantity: Int, unit: String, threshold: Int, barcode: String?) {
        val current = sheetState.value.activeDraft ?: return
        sheetState.update {
            it.copy(
                activeDraft = current.copy(
                    quantity = quantity.coerceAtLeast(0),
                    unit = unit,
                    lowStockThreshold = threshold.coerceAtLeast(0),
                    barcode = barcode?.takeIf { b -> b.isNotBlank() },
                ),
            )
        }
    }

    fun saveActiveDraft() {
        if (needsServer("Adding products")) return
        val currentState = sheetState.value
        val draft = currentState.activeDraft ?: return
        if (currentState.isSavingItem || draft.name.isBlank()) return
        viewModelScope.launch {
            sheetState.update { it.copy(isSavingItem = true, sheetErrorMessage = null) }
            val result = repository.saveItem(
                userId = currentUserId,
                barcode = draft.barcode,
                name = draft.name,
                category = draft.category,
                quantity = draft.quantity,
                unit = draft.unit,
                lowStockThreshold = draft.lowStockThreshold,
                imageUrl = draft.imageUrl,
                notes = draft.notes,
                autoCategorizedReason = draft.categorizationReason,
                locationId = draft.locationId,
                productGroupId = draft.productGroupId,
                brand = draft.brand.trim().ifBlank { null },
            )
            result.onSuccess { saved ->
                sheetState.update {
                    it.copy(
                        isSavingItem = false,
                        sheetErrorMessage = null,
                        activeDraft = null,
                        manualCategoryOverride = false,
                        manualLocationOverride = false,
                        scanFeedbackBanner = ScanFeedbackBanner(
                            title = "Saved · ${saved.name}",
                            subtitle = "${saved.effectiveCategoryName} • ${saved.quantity} ${saved.unit}",
                            isRemoval = false,
                            isLowStockWarning = saved.isLowStock,
                        ),
                        snackbarMessage = "Added ${saved.name} to ${saved.effectiveLocationName}",
                    )
                }
            }.onFailure { error ->
                val message = error.localizedMessage ?: "Unable to save item."
                sheetState.update {
                    it.copy(
                        isSavingItem = false,
                        sheetErrorMessage = message,
                    )
                }
            }
        }
    }

    fun dismissDraft() {
        if (sheetState.value.isSavingItem) return
        sheetState.update {
            it.copy(
                activeDraft = null,
                sheetErrorMessage = null,
                manualCategoryOverride = false,
                manualLocationOverride = false,
            )
        }
    }

    fun dismissUnknownRemove() {
        sheetState.update { it.copy(unknownRemoveBarcode = null) }
    }

    fun dismissScanBanner() {
        sheetState.update { it.copy(scanFeedbackBanner = null) }
    }

    fun openEditItem(item: InventoryItem) {
        sheetState.update {
            it.copy(
                editingItem = item,
                isSavingItem = false,
                sheetErrorMessage = null,
            )
        }
    }

    fun dismissEditItem() {
        if (sheetState.value.isSavingItem) return
        sheetState.update { it.copy(editingItem = null, sheetErrorMessage = null) }
    }

    /** The product's due date rules, for the Edit product sheet; null if Basil doesn't have them. */
    /** [item] with the product's default location in place of its stock row's, for Edit product. */
    fun withProductDefaultLocation(item: InventoryItem): InventoryItem {
        val defaultId = item.productKey.toIntOrNull()?.let(repository::productDefaultLocationId) ?: return item
        val name = uiState.value.locations.firstOrNull { it.id == defaultId.toString() }?.name ?: item.locationName
        return item.copy(locationId = defaultId.toString(), locationName = name)
    }

    // Edit product's Barcodes section reads and writes these itself
    suspend fun productBarcodes() = repository.productBarcodes()

    suspend fun saveProductBarcode(productId: Int, id: Int?, edit: com.basil.grocyscanner.domain.model.BarcodeEdit) =
        repository.saveProductBarcode(productId, id, edit)

    suspend fun deleteProductBarcode(id: Int) = repository.deleteProductBarcode(id)

    fun productDueRules(item: InventoryItem): ProductDueRules? =
        item.productKey.toIntOrNull()?.let(repository::productDueRules)

    /**
     * Edit product's More settings for [productId]: the fields its product has on the server, the units,
     * conversions, stores and products they pick from, and whether price tracking and labels are on.
     */
    suspend fun productMoreSettings(productId: Int): Result<com.basil.grocyscanner.domain.model.MoreSettingsData> {
        val settings = repository.productMoreSettings(productId).getOrElse { return Result.failure(it) }
        val lists = repository.serverLists.load(basilServer = false).getOrElse { return Result.failure(it) }
        val features = more.features.value
        return Result.success(
            com.basil.grocyscanner.domain.model.MoreSettingsData(
                settings = settings,
                units = lists.sortedUnits,
                conversions = lists.conversions,
                stores = lists.stores.sortedBy { it.name.lowercase() },
                products = repository.productChoices(),
                priceTracking = features.priceTracking,
                labelPrinter = features.labelPrinter,
            ),
        )
    }

    /** Adds ([id] null) or changes a unit conversion of a product's own, from its More settings; saved at once. */
    suspend fun saveProductConversion(id: Int?, fields: Map<String, Any?>): Result<Unit> =
        repository.writeGrocyObject(GrocyEntity.QUANTITY_UNIT_CONVERSIONS, id, fields)

    suspend fun deleteProductConversion(id: Int): Result<Unit> =
        repository.writeGrocyObject(GrocyEntity.QUANTITY_UNIT_CONVERSIONS, id, null)

    /**
     * Saves the edited product, its due date [rules] when they changed, and the More settings that
     * changed ([more], only those). More settings go last: saving the product itself names its unit,
     * which would put back a Kept in changed before it.
     */
    fun saveEditedItem(item: InventoryItem, rules: ProductDueRules? = null, more: Map<String, Any?> = emptyMap()) {
        if (needsServer("Editing products")) return
        if (sheetState.value.isSavingItem) return
        viewModelScope.launch {
            sheetState.update { it.copy(isSavingItem = true, sheetErrorMessage = null) }
            val productId = item.productKey.toIntOrNull()
            if (rules != null && productId != null && rules != repository.productDueRules(productId)) {
                val saved = repository.saveProductDueRules(productId, rules)
                saved.exceptionOrNull()?.let { error ->
                    sheetState.update {
                        it.copy(isSavingItem = false, sheetErrorMessage = error.message ?: "Couldn't save the due date rules")
                    }
                    return@launch
                }
            }
            val result = repository.saveItem(
                userId = currentUserId,
                id = item.id,
                barcode = item.barcode,
                name = item.name,
                category = item.category,
                quantity = item.quantity,
                unit = item.unit,
                lowStockThreshold = item.lowStockThreshold,
                imageUrl = item.imageUrl,
                notes = item.notes,
                autoCategorizedReason = item.autoCategorizedReason,
                locationId = item.locationId,
                productGroupId = item.productGroupId ?: UNGROUPED_CATEGORY_ID,
                brand = item.brand,
            ).mapCatching {
                if (more.isNotEmpty() && productId != null) repository.saveProductFields(productId, more).getOrThrow()
                it
            }
            result.onSuccess {
                sheetState.update {
                    it.copy(
                        isSavingItem = false,
                        sheetErrorMessage = null,
                        editingItem = null,
                        snackbarMessage = "Updated ${item.name}",
                    )
                }
            }.onFailure { error ->
                val message = error.localizedMessage ?: "Unable to save changes."
                sheetState.update {
                    it.copy(
                        isSavingItem = false,
                        sheetErrorMessage = message,
                    )
                }
            }
        }
    }

    /** What deleting [item]'s product takes with it, for the warning; null when it can't be read. */
    suspend fun deleteImpact(item: InventoryItem) = item.productKey.toIntOrNull()?.let { repository.deleteImpact(it) }

    fun deleteItem(item: InventoryItem) {
        if (needsServer("Deleting products")) return
        if (sheetState.value.isSavingItem) return
        viewModelScope.launch {
            sheetState.update { it.copy(isSavingItem = true, sheetErrorMessage = null) }
            val result = repository.deleteItem(currentUserId, item.id)
            result.onSuccess {
                sheetState.update {
                    it.copy(
                        isSavingItem = false,
                        sheetErrorMessage = null,
                        editingItem = null,
                        snackbarMessage = "Removed ${item.name} from inventory",
                    )
                }
            }.onFailure { error ->
                val message = error.localizedMessage ?: "Unable to delete item."
                sheetState.update {
                    it.copy(
                        isSavingItem = false,
                        sheetErrorMessage = message,
                    )
                }
            }
        }
    }

    fun adjustItemQuantity(itemId: String, delta: Int) {
        val targetItem = uiState.value.allItems.firstOrNull { it.id == itemId } ?: return
        if (delta > 0 && targetItem.doNotBuy) {
            sheetState.update {
                it.copy(
                    pendingDoNotBuyPurchase = PendingDoNotBuyPurchase(
                        item = targetItem,
                        delta = delta,
                        fromScanner = false,
                    ),
                )
            }
            return
        }
        executeAdjustItemQuantity(targetItem = targetItem, delta = delta, showScanBanner = false)
    }

    fun confirmDoNotBuyPurchase() {
        val pending = sheetState.value.pendingDoNotBuyPurchase ?: return
        sheetState.update { it.copy(pendingDoNotBuyPurchase = null) }
        val latestItem = uiState.value.allItems.firstOrNull { it.id == pending.item.id } ?: pending.item
        executeAdjustItemQuantity(
            targetItem = latestItem,
            delta = pending.delta,
            showScanBanner = pending.fromScanner,
        )
    }

    fun dismissDoNotBuyPurchase() {
        sheetState.update { it.copy(pendingDoNotBuyPurchase = null) }
    }

    private fun executeAdjustItemQuantity(
        targetItem: InventoryItem,
        delta: Int,
        showScanBanner: Boolean,
    ) {
        holdPending(targetItem.id, delta)
        viewModelScope.launch {
            // Answered (with the new amount in hand) or failed: the tap leaves the chip either way
            val result = try {
                repository.adjustQuantity(currentUserId, targetItem, delta)
            } finally {
                holdPending(targetItem.id, -delta)
            }
            result.onSuccess { updated ->
                if (showScanBanner && delta > 0) {
                    sheetState.update {
                        it.copy(
                            scanFeedbackBanner = ScanFeedbackBanner(
                                title = "Purchased +$delta · ${updated.name}",
                                subtitle = "${updated.effectiveLocationName} • Now ${updated.quantity} ${updated.unit}",
                                isRemoval = false,
                                isLowStockWarning = false,
                            ),
                        )
                    }
                } else if (delta < 0 && updated.isLowStock) {
                    sheetState.update {
                        it.copy(
                            snackbarMessage = "Low stock alert: ${updated.name} (${updated.quantity} ${updated.unit} left)",
                        )
                    }
                }
            }.onFailure { error ->
                sheetState.update {
                    it.copy(snackbarMessage = "Failed to update quantity: ${error.localizedMessage ?: "Error"}")
                }
            }
        }
    }

    fun toggleShoppingListItemDone(item: ShoppingListItem) {
        viewModelScope.launch {
            repository.toggleShoppingListItemDone(item)
                .onFailure { error ->
                    sheetState.update {
                        it.copy(snackbarMessage = "Shopping list error: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    fun updateShoppingListItem(item: ShoppingListItem, amount: Double, note: String) {
        viewModelScope.launch {
            repository.updateShoppingListItem(item, amount, note)
                .onFailure { error ->
                    sheetState.update {
                        it.copy(snackbarMessage = "Failed to update shopping list item: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    fun saveShoppingListNotes(listId: Int, text: String) {
        if (needsServer("Saving notes")) return
        viewModelScope.launch {
            repository.updateShoppingListNotes(listId, text)
                .onSuccess { sheetState.update { it.copy(snackbarMessage = "Notes saved") } }
                .onFailure { error ->
                    sheetState.update {
                        it.copy(snackbarMessage = "Couldn't save the notes: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    // With more than one shopping list, the one Shop shows: what's added from anywhere goes on it
    private val _shopListId = MutableStateFlow(1)
    val shopListId: StateFlow<Int> = _shopListId.asStateFlow()
    fun setShopList(id: Int) { _shopListId.value = id }

    fun addLowStockItemToShoppingList(item: InventoryItem) =
        addItemToShoppingList(item, item.restockAmount.toDouble())

    /** An expiring product goes on the list to be replaced: one of it, as nothing says how many. */
    fun addExpiringItemToShoppingList(item: InventoryItem) = addItemToShoppingList(item, 1.0)

    private fun addItemToShoppingList(item: InventoryItem, needed: Double) {
        val productId = item.id.substringBefore('@').toIntOrNull() ?: return
        viewModelScope.launch {
            repository.addProductToShoppingList(productId = productId, amount = needed, listId = shopListId.value)
                .onSuccess {
                    sheetState.update {
                        it.copy(snackbarMessage = "Added ${item.name} to the shopping list")
                    }
                }
                .onFailure { error ->
                    sheetState.update {
                        it.copy(snackbarMessage = "Failed to add to shopping list: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    fun addProductToShoppingList(productId: Int, amount: Double, note: String?) {
        viewModelScope.launch {
            repository.addProductToShoppingList(productId = productId, amount = amount, note = note, listId = shopListId.value)
                .onSuccess {
                    sheetState.update { it.copy(snackbarMessage = "Added to the shopping list") }
                }
                .onFailure { error ->
                    sheetState.update {
                        it.copy(snackbarMessage = "Failed to add to shopping list: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    /**
     * Produce picked for the shopping list goes on as its product, so it comes off the
     * list once it's bought. Not in Grocy yet, it's made now, with its emoji for a picture.
     */
    fun addProduceToShoppingList(plu: String, name: String, emoji: String, amount: Double) {
        val items = uiState.value.allItems
        val known = items
            .firstOrNull { it.barcode?.trim() == plu }
            ?.id?.substringBefore('@')?.toIntOrNull()
        // A product new to the server has to be made there first
        if (known == null && needsServer("Adding new produce")) return
        viewModelScope.launch {
            val productId = known ?: repository.createProduceProduct(plu, name).getOrElse { error ->
                sheetState.update { it.copy(snackbarMessage = "Couldn't add $name: ${error.localizedMessage ?: "Error"}") }
                return@launch
            }.also { id ->
                // A product of the same name may already be there with its own picture: the emoji only fills a missing one,
                // as Scan's produce purchase does
                val hasPicture = items.any { it.id.substringBefore('@').toIntOrNull() == id && !it.imageUrl.isNullOrBlank() }
                if (!hasPicture) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { pictureQueue.enqueueEmojiPicture(id, emoji) }
                }
            }
            repository.addProductToShoppingList(productId = productId, amount = amount, listId = shopListId.value)
                .onSuccess {
                    sheetState.update { it.copy(snackbarMessage = "Added $name to the shopping list") }
                }
                .onFailure { error ->
                    sheetState.update {
                        it.copy(snackbarMessage = "Failed to add to shopping list: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    fun addNoteToShoppingList(note: String, amount: Double, groupId: Int? = null, storeId: Int? = null) {
        viewModelScope.launch {
            repository.addNoteToShoppingList(note = note, amount = amount, listId = shopListId.value, groupId = groupId, storeId = storeId)
                .onSuccess {
                    sheetState.update { it.copy(snackbarMessage = "Added \"$note\" to the shopping list") }
                }
                .onFailure { error ->
                    sheetState.update {
                        it.copy(snackbarMessage = "Failed to add item: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    fun removeShoppingListItem(item: ShoppingListItem) {
        viewModelScope.launch {
            repository.removeShoppingListItem(item.id)
                .onSuccess {
                    sheetState.update { it.copy(snackbarMessage = "Removed ${item.displayTitle} from shopping list") }
                }
                .onFailure { error ->
                    sheetState.update {
                        it.copy(snackbarMessage = "Failed to remove item: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    fun clearDoneShoppingListItems() {
        viewModelScope.launch {
            repository.clearDoneShoppingListItems()
                .onSuccess {
                    sheetState.update { it.copy(snackbarMessage = "Cleared checked shopping list items") }
                }
                .onFailure { error ->
                    sheetState.update {
                        it.copy(snackbarMessage = "Failed to clear checked items: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    /**
     * Puts every low-stock product that isn't on the shopping list yet onto it, each with
     * enough to get back above its minimum. Basil does this itself rather than through
     * Grocy's "add missing products", which skips products sitting exactly at their
     * minimum; Basil counts those as low, so the button would seem to do nothing.
     * Products marked Do Not Buy are left off.
     */
    fun addMissingLowStockToShoppingList() {
        val state = uiState.value
        val onList = state.shoppingListItems.filter { !it.isDone }.mapNotNull { it.productId }.toSet()
        val missing = state.lowStockItems
            .filter { !it.doNotBuy }
            .mapNotNull { item -> item.productKey.toIntOrNull()?.let { it to item.restockAmount.toDouble() } }
            .filter { (productId, _) -> productId !in onList }
            .distinctBy { it.first }
        if (missing.isEmpty()) {
            sheetState.update { it.copy(snackbarMessage = "Every low-stock product is already on the list") }
            return
        }
        viewModelScope.launch {
            repository.addProductsToShoppingList(missing, shopListId.value)
                .onSuccess { count ->
                    sheetState.update {
                        it.copy(snackbarMessage = if (count == 1) "Added 1 product to the shopping list" else "Added $count products to the shopping list")
                    }
                }
                .onFailure { error ->
                    sheetState.update {
                        it.copy(snackbarMessage = "Failed to add missing products: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    fun openShoppingListProductDetails(item: ShoppingListItem) {
        val pid = item.productId ?: return
        val matched = uiState.value.allItems.firstOrNull {
            it.id.substringBefore('@').toIntOrNull() == pid
        } ?: return
        openEditItem(matched)
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateNotificationsEnabled(enabled)
            scheduleAlerts(uiState.value.settings.copy(notificationsEnabled = enabled))
        }
    }

    fun setExpiringAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateExpiringAlertsEnabled(enabled)
            scheduleAlerts(uiState.value.settings.copy(expiringAlertsEnabled = enabled))
        }
    }

    /** Overdue chores: only this user's, everyone's, or none. */
    fun setChoreAlerts(alerts: com.basil.grocyscanner.data.local.ChoreAlerts) {
        viewModelScope.launch {
            repository.updateChoreAlerts(alerts)
            scheduleAlerts(uiState.value.settings.copy(choreAlerts = alerts))
        }
    }

    // The background check runs while any alert is on
    private fun scheduleAlerts(settings: com.basil.grocyscanner.data.local.BasilSettings) {
        if (settings.notificationsEnabled || settings.expiringAlertsEnabled) LowStockCheckWorker.schedule(appContext)
        else LowStockCheckWorker.cancel(appContext)
        if (settings.choreAlerts != com.basil.grocyscanner.data.local.ChoreAlerts.OFF) {
            com.basil.grocyscanner.notifications.ChoreCheckWorker.schedule(appContext)
        } else {
            com.basil.grocyscanner.notifications.ChoreCheckWorker.cancel(appContext)
        }
    }

    /** Grocy's "due soon", shared with Grocy and Basil's other apps; unchanged if Grocy refuses it. */
    fun setExpiringSoonDays(days: Int) {
        if (needsServer("Changing this setting")) return
        viewModelScope.launch {
            repository.updateExpiringSoonDays(days).onFailure {
                sheetState.update { it.copy(snackbarMessage = "Couldn't save it on the server") }
            }
        }
    }

    fun setUnknownBarcodeLookup(lookup: UnknownBarcodeLookup) {
        viewModelScope.launch { repository.updateUnknownBarcodeLookup(lookup) }
    }

    fun setStockSort(sort: com.basil.grocyscanner.domain.model.StockSort) {
        viewModelScope.launch { repository.updateStockSort(sort) }
    }

    /** Stock's view (List, Grid or Tiles); it follows the user on Basil Server 0.8.43 or later (ViewPrefs). */
    fun setStockView(view: com.basil.grocyscanner.domain.model.EntityView) {
        viewModelScope.launch { repository.updateStockView(view) }
    }

    /** A custom entity's view (List, Grid or Tiles); it follows the user on Basil Server (ViewPrefs). */
    fun setEntityView(entityId: Int, view: com.basil.grocyscanner.domain.model.EntityView) {
        viewModelScope.launch { repository.updateEntityView(entityId, view) }
    }

    /** Shop's store filter: store ids and "none"; this device keeps it. */
    fun setShopStores(picked: Set<String>) {
        viewModelScope.launch { repository.updateShopStores(picked) }
    }

    /** A custom entity's filters, by field name; this device keeps them. */
    fun setEntityFilters(entityId: Int, filters: Map<String, com.basil.grocyscanner.domain.model.EntityFilter>) {
        viewModelScope.launch { repository.updateEntityFilters(entityId, filters) }
    }

    // ---- Grocy's own lists, edited from Settings ----

    private val _serverLists = MutableStateFlow(com.basil.grocyscanner.domain.model.ServerLists())

    /** Units, conversions, shopping lists and stores, and the Basil Server account: read when Settings opens. */
    val serverLists: StateFlow<com.basil.grocyscanner.domain.model.ServerLists> = _serverLists.asStateFlow()

    fun loadServerLists() {
        viewModelScope.launch {
            repository.serverLists.load(more.features.value.basilServer).onSuccess { lists -> _serverLists.value = lists }
        }
    }

    /** Your API keys on Basil Server, with the one this device signs in with marked. */
    suspend fun yourApiKeys(deviceKeyEnding: String?): Result<List<com.basil.grocyscanner.domain.model.ApiKeyEntry>> =
        repository.serverLists.apiKeys().map { keys ->
            com.basil.grocyscanner.domain.model.ServerLists.yourKeys(keys, _serverLists.value.account?.userId, deviceKeyEnding)
        }

    suspend fun revokeApiKey(id: Int): Result<Unit> = repository.serverLists.revokeApiKey(id)

    /** Everyone an admin may act as on Basil Server: its users but themself. */
    suspend fun actAsChoices(): Result<List<com.basil.grocyscanner.data.remote.ActAs.Choice>> =
        repository.serverLists.actAsChoices(_serverLists.value.account?.userId)

    /** Acts as [choice], or stops (null); Basil then starts again as them, as Basil Web reloads. */
    fun changeActing(choice: com.basil.grocyscanner.data.remote.ActAs.Choice?) {
        val app = appContext.applicationContext as? com.basil.grocyscanner.BasilApplication ?: return
        // Starting: the admin is who's signed in now; stopping needs no name
        val by = _serverLists.value.account?.userName.orEmpty()
        viewModelScope.launch { app.changeActing(choice, by) }
    }

    /**
     * Adds ([id] null) or changes one of Grocy's locations, product groups or meal plan
     * sections; [name] is what the message calls it.
     */
    fun saveGrocyListItem(entity: GrocyEntity, id: Int?, fields: Map<String, Any?>, name: String) {
        if (needsServer("Editing")) return
        writeGrocyListItem(entity, id, fields, if (id == null) "Added $name" else "Saved $name")
    }

    fun deleteGrocyListItem(entity: GrocyEntity, id: Int, name: String) {
        if (needsServer("Deleting")) return
        writeGrocyListItem(entity, id, null, "Deleted $name")
    }

    /** Puts Grocy's meal plan sections in the order of [orderedIds]. */
    fun reorderMealSections(orderedIds: List<Int>) {
        if (needsServer("Reordering meals")) return
        // Shown in the new order straight away
        _mealPlan.update { state ->
            val week = state.week ?: return@update state
            val byId = week.sections.associateBy { it.id }
            state.copy(week = week.copy(sections = orderedIds.mapNotNull(byId::get) + week.sections.filter { it.id !in orderedIds }))
        }
        viewModelScope.launch {
            val failed = orderedIds.withIndex()
                .map { (index, id) -> repository.writeGrocyObject(GrocyEntity.MEAL_PLAN_SECTIONS, id, mapOf("sort_number" to (index + 1) * 10)) }
                .firstOrNull { it.isFailure }
            failed?.exceptionOrNull()?.let { error ->
                sheetState.update { it.copy(snackbarMessage = error.localizedMessage ?: "Couldn't reorder the meals") }
            }
            loadMealPlan()
        }
    }

    private fun writeGrocyListItem(entity: GrocyEntity, id: Int?, fields: Map<String, Any?>?, doneMessage: String) {
        viewModelScope.launch {
            repository.writeGrocyObject(entity, id, fields)
                .onSuccess { sheetState.update { it.copy(snackbarMessage = doneMessage) } }
                .onFailure { error ->
                    sheetState.update { it.copy(snackbarMessage = error.localizedMessage ?: "The server refused the change") }
                }
            if (entity == GrocyEntity.MEAL_PLAN_SECTIONS) loadMealPlan()
            if (entity in SERVER_LIST_ENTITIES) loadServerLists()
        }
    }

    // ---- Product photos ----

    private val pictureQueue by lazy { com.basil.grocyscanner.work.EnrichmentScheduler(appContext) }

    /** Online, no network, or the server not answering; the header shows an Offline pill for the last two. */
    val connection: StateFlow<ConnectionState> = Connectivity.state

    /** Changes made offline (scans, stock, the shopping list, the plan) that the server hasn't had yet. */
    val pendingChanges: StateFlow<Int> = repository.pendingChangeCount
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, 0)

    /**
     * Offline, says that [what] needs a connection and returns true, so the caller stops
     * before asking the server. Controls are meant to stop sooner; this is the backstop.
     */
    private fun needsServer(what: String): Boolean {
        if (Connectivity.isOnline) return false
        sheetState.update { it.copy(snackbarMessage = offlineMessage(what)) }
        return true
    }

    init {
        // Started on Main, not Main.immediate, so these run once the view model is built:
        // they reach state declared further down
        // Back online (a network came back, or the server answered again): send the ticks
        // made meanwhile and read the server again, quietly
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.Main) {
            var seen = Connectivity.reconnects.value
            Connectivity.reconnects.collect { count ->
                if (count == seen) return@collect
                seen = count
                syncAfterReconnect()
            }
        }
        // A network but no answer from the server: ask it again now and then, so Basil
        // notices it's back without waiting for the user to try something
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.Main) {
            Connectivity.state.collectLatest { state ->
                if (state != ConnectionState.SERVER_UNREACHABLE) return@collectLatest
                var wait = PROBE_FIRST_MILLIS
                while (true) {
                    kotlinx.coroutines.delay(wait)
                    if (appInFront) repository.pingServer()
                    wait = (wait * 2).coerceAtMost(PROBE_MAX_MILLIS)
                }
            }
        }
        // Changes left from a previous run go now, if the server's there; and what the server
        // refused while Basil was closed (sent in the background) is said
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.Main) {
            if (Connectivity.isOnline && repository.hasPendingChanges()) syncAfterReconnect() else sayRefusedChanges()
        }
    }

    private suspend fun syncAfterReconnect() {
        // A plan that couldn't load, or was showing what was saved, reads the server again
        val plan = _mealPlan.value
        if (plan.error != null || plan.week != null) loadMealPlan()
        if (repository.hasPendingChanges()) {
            repository.syncPendingChanges().onSuccess { sent ->
                if (sent > 0) {
                    sheetState.update {
                        it.copy(snackbarMessage = if (sent == 1) "Sent 1 change made offline" else "Sent $sent changes made offline")
                    }
                }
                // The plan and chores again, with what was just sent
                if (plan.week != null) loadMealPlan()
                if (more.chores.value.loaded) more.loadChores()
            }
            sayRefusedChanges()
        } else {
            refreshBackend(silent = true)
        }
    }

    /**
     * Says what the server wouldn't take of what was done offline (not enough left in stock, or
     * changed on another device meanwhile, whose change then stays), so nothing goes missing quietly.
     */
    private suspend fun sayRefusedChanges() {
        val refused = repository.takeRefusedChanges()
        if (refused.isEmpty()) return
        val message = if (refused.size == 1) {
            "Not sent · ${refused.first()}"
        } else {
            "${refused.size} changes made offline weren't sent · ${refused.first()}, and ${refused.size - 1} more"
        }
        sheetState.update { it.copy(snackbarMessage = message) }
    }

    // A product's picture, name, location and group land in Grocy a few seconds after the
    // scan that asked for them, usually after Stock already reloaded: re-read Grocy as each
    // of those jobs finishes, so the list doesn't wait for the next visit to show them
    init {
        val query = androidx.work.WorkQuery.fromTags(
            com.basil.grocyscanner.work.ProductPictureWorker::class.java.name,
            EnrichmentWorker::class.java.name,
        )
        viewModelScope.launch {
            // Jobs that had already finished when Basil opened don't count
            var finished: Set<java.util.UUID>? = null
            androidx.work.WorkManager.getInstance(appContext).getWorkInfosFlow(query).collect { jobs ->
                val now = jobs.filter { it.state == androidx.work.WorkInfo.State.SUCCEEDED }.mapTo(mutableSetOf()) { it.id }
                val before = finished
                finished = now
                if (before != null && (now - before).isNotEmpty()) refreshBackend(silent = true)
            }
        }
    }

    /** A photo taken in the Edit sheet goes up to Grocy in the background, as a scan's would. */
    fun addProductPhoto(productId: Int, photoPath: String) {
        if (needsServer("Adding photos")) return
        pictureQueue.enqueueProductPicture(productId, photoPath = photoPath)
    }

    // ---- Meal ideas from stock ----

    private val _mealIdeas = MutableStateFlow(MealIdeasUiState())
    val mealIdeas: StateFlow<MealIdeasUiState> = _mealIdeas.asStateFlow()
    private var mealIdeasJob: Job? = null

    // The last meal asked about, offered first next time
    private var lastMealRequest: MealRequest? = null
    private var mealIdeasSlot: com.basil.grocyscanner.domain.model.MealSlot? = null

    /**
     * The next time [meal] can go on the plan: the first open one of Grocy's sections by
     * that name (today's, if it isn't over), else the next day's even if it has
     * something. Null when the plan has no such section, so the ideas ask where.
     */
    private fun slotForMeal(meal: String): com.basil.grocyscanner.domain.model.MealSlot? {
        val week = _mealPlan.value.week ?: return null
        val section = week.sections.firstOrNull { it.name.trim().equals(meal.trim(), ignoreCase = true) } ?: return null
        val today = LocalDate.now()
        val now = java.time.LocalTime.now()
        week.openMeals(today, now).firstOrNull { it.section?.id == section.id }?.let { return it }
        val over = com.basil.grocyscanner.domain.model.mealIsOver(today, section.timeInfo, today, now, week.sections)
        val day = if (over) today.plusDays(1) else today
        return com.basil.grocyscanner.domain.model.MealSlot(day, section)
    }

    /** Opens meal ideas on their question, answered for [slot]'s meal when there is one. */
    fun askMealIdeas(slot: com.basil.grocyscanner.domain.model.MealSlot? = mealIdeasSlot) {
        if (needsServer("Meal ideas")) return
        val ideas = _mealIdeas.value
        if (ideas.isLoading) {
            // Already asked: bring the sheet back to wait for the answer
            _mealIdeas.update { it.copy(hidden = false) }
            return
        }
        mealIdeasJob?.cancel()
        mealIdeasSlot = slot
        val request = slot?.section?.let { MealRequest.forSection(it.name, lastMealRequest) } ?: lastMealRequest
        _mealIdeas.value = MealIdeasUiState(slot = mealIdeasSlot, asking = true, request = request)
    }

    /** Asks Gemini for [request]'s meals from what's in stock, expiring items first. */
    fun suggestMeals(request: MealRequest) {
        if (needsServer("Meal ideas")) return
        lastMealRequest = request
        // Asked for another meal than the one it opened on (lunch from dinner's card):
        // Add to plan defaults to that meal instead
        if (!request.meal.equals(mealIdeasSlot?.section?.name?.trim(), ignoreCase = true)) {
            mealIdeasSlot = slotForMeal(request.meal)
        }
        val prefs = SecurePrefs.get(appContext)
        val key = GeminiAccess.resolve(prefs)
        if (key == null) {
            _mealIdeas.value = MealIdeasUiState(slot = mealIdeasSlot, request = request, error = "Turn on Gemini AI in Settings to get meal ideas.")
            return
        }
        val state = uiState.value
        if (state.allItems.none { it.quantity > 0 }) {
            _mealIdeas.value = MealIdeasUiState(slot = mealIdeasSlot, request = request, error = "Nothing in stock to cook from yet.")
            return
        }
        val prompt = MealSuggestions.buildPrompt(state.allItems, state.settings.expiringSoonDays, request = request)
        mealIdeasJob?.cancel()
        _mealIdeas.value = MealIdeasUiState(slot = mealIdeasSlot, request = request, isLoading = true)
        // As work, so it keeps going when Basil leaves the screen; the worker says when it's done
        val workId = MealIdeasWorker.enqueue(appContext, prompt)
        awaitMealIdeas(workId, request)
    }

    // Shows the worker's answer once it has one; while Basil is closed, the notification does
    private fun awaitMealIdeas(workId: java.util.UUID, request: MealRequest?) {
        mealIdeasJob?.cancel()
        mealIdeasJob = viewModelScope.launch {
            val info = androidx.work.WorkManager.getInstance(appContext)
                .getWorkInfoByIdFlow(workId)
                .onEach { work ->
                    if (work?.progress?.getString(MealIdeasWorker.KEY_STAGE) == MealIdeasWorker.STAGE_PICTURES) {
                        _mealIdeas.update { if (it.isLoading) it.copy(loadingStep = "Drawing the dishes…") else it }
                    }
                }
                .first { it == null || it.state.isFinished }
            when (info?.state) {
                androidx.work.WorkInfo.State.SUCCEEDED -> {
                    val (suggestions, pictures) = withContext(Dispatchers.IO) { lastMealIdeas() }
                    _mealIdeas.value = if (suggestions.isEmpty()) {
                        MealIdeasUiState(slot = mealIdeasSlot, request = request, error = "Gemini didn't come up with anything. Try again.")
                    } else {
                        MealIdeasUiState(slot = mealIdeasSlot, request = request, suggestions = suggestions, pictures = pictures)
                    }
                    flagPlanNews()
                }
                androidx.work.WorkInfo.State.FAILED -> _mealIdeas.value = MealIdeasUiState(slot = mealIdeasSlot, 
                    request = request,
                    error = info.outputData.getString(MealIdeasWorker.KEY_ERROR) ?: "Couldn't get meal ideas. Try again.",
                ).also { flagPlanNews() }
                // Cancelled or gone: a newer ask took over, or the sheet was closed
                else -> Unit
            }
        }
    }

    /**
     * Back to the ideas from their notification: the sheet as it was, or, after Basil was
     * closed, the ask still going or the last answer.
     */
    fun reopenMealIdeas() {
        val ideas = _mealIdeas.value
        if (ideas.isLoading || ideas.suggestions.isNotEmpty() || ideas.error != null) {
            _mealIdeas.update { it.copy(hidden = false) }
            return
        }
        viewModelScope.launch {
            val running = withContext(Dispatchers.IO) { runCatching { MealIdeasWorker.runningId(appContext) }.getOrNull() }
            if (running != null) {
                _mealIdeas.value = MealIdeasUiState(slot = mealIdeasSlot, request = lastMealRequest, isLoading = true)
                awaitMealIdeas(running, lastMealRequest)
                return@launch
            }
            val (suggestions, pictures) = withContext(Dispatchers.IO) { lastMealIdeas() }
            if (suggestions.isNotEmpty()) {
                _mealIdeas.value = MealIdeasUiState(slot = mealIdeasSlot, request = lastMealRequest, suggestions = suggestions, pictures = pictures)
            }
        }
    }

    // A recipe import under way: what it's doing now ("Gemini is reading the recipe…"), null when none is
    private val _recipeImport = MutableStateFlow<String?>(null)
    val recipeImport: StateFlow<String?> = _recipeImport.asStateFlow()

    /** Whether Recipes' + can import a recipe: Basil Server saves it, and Gemini reads it. */
    fun canImportRecipes(): Boolean =
        more.features.value.recipeSteps && GeminiAccess.resolve(SecurePrefs.get(appContext)) != null

    /** Whether Add recipe should say to turn on Gemini to import: Basil Server could, but Gemini isn't set up. */
    fun recipeImportNeedsGemini(): Boolean {
        val prefs = SecurePrefs.get(appContext)
        return more.features.value.recipeSteps && prefs.getBoolean(GeminiAccess.PREF_ALLOWED, true) && GeminiAccess.resolve(prefs) == null
    }

    /**
     * A recipe from photos of it or files (a picture, a PDF, a text file), as on Basil Web: Gemini reads it
     * (RecipeImport has the prompt), Basil Server saves it with its ingredients matched to products, and
     * the new recipe opens.
     */
    fun importRecipe(uris: List<android.net.Uri>) {
        if (uris.isEmpty() || _recipeImport.value != null) return
        if (needsServer("Importing a recipe")) return
        _recipeImport.value = if (uris.size == 1) "Reading it…" else "Reading the ${uris.size} pages…"
        viewModelScope.launch {
            try {
                val prefs = SecurePrefs.get(appContext)
                val access = GeminiAccess.resolve(prefs) ?: throw IllegalStateException("Turn on Gemini AI in Settings to import a recipe.")
                val parts = withContext(Dispatchers.IO) { uris.map { recipeAttachment(it) } }
                if (parts.sumOf { it.second } > com.basil.grocyscanner.domain.model.RecipeImport.MAX_BYTES) {
                    throw IllegalStateException("That's too much to send at once. Try fewer pages, or a smaller file.")
                }
                _recipeImport.value = "Gemini is reading the recipe…"
                val products = uiState.value.allItems.map { it.name.trim() }.filter { it.isNotEmpty() }.distinct().sortedBy { it.lowercase() }
                val reply = com.basil.grocyscanner.data.GeminiClient.shared.generateText(
                    access,
                    GeminiConfig.model(prefs),
                    com.basil.grocyscanner.domain.model.RecipeImport.buildPrompt(products),
                    schema = com.basil.grocyscanner.domain.model.RecipeImport.SCHEMA,
                    attachments = parts.map { it.first },
                )
                val read = com.basil.grocyscanner.domain.model.RecipeImport.parse(reply)
                val name = com.basil.grocyscanner.domain.model.RecipeImport.freeName(read.name, more.recipes.value.recipes.map { it.name })
                _recipeImport.value = "Saving $name…"
                val made = repository.createRecipeFromIdea(MealSuggestion(title = name, steps = read.steps, ingredients = read.ingredients), read.servings, null)
                    .getOrThrow()
                // The new recipe in Recipes, open, and any new products in stock
                more.loadRecipes()
                if (made.newProducts.isNotEmpty()) refreshBackend(silent = true)
                more.openRecipe(made.recipeId)
                val newOnes = when (made.newProducts.size) {
                    0 -> ""
                    1 -> ". New product for what's missing: ${made.newProducts.single()}"
                    else -> ". New products for what's missing: ${made.newProducts.joinToString()}"
                }
                val left = if (made.leftOut.isEmpty()) "" else ". Left out as staples: ${made.leftOut.joinToString()}"
                sheetState.update { it.copy(snackbarMessage = "Imported $name$newOnes$left") }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                sheetState.update { it.copy(snackbarMessage = "Couldn't import the recipe: ${e.localizedMessage ?: "Error"}") }
            } finally {
                _recipeImport.value = null
                // A photo taken for it is done with
                withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) {
                    com.basil.grocyscanner.ui.more.recipePhotoDir(appContext).listFiles()?.forEach { it.delete() }
                }
            }
        }
    }

    // A file as Gemini takes it, with its size: a picture shrunk to a readable JPEG, upright; a PDF as it
    // is; a text file as text
    private fun recipeAttachment(uri: android.net.Uri): Pair<com.basil.grocyscanner.data.GeminiAttachment, Int> {
        val resolver = appContext.contentResolver
        val type = resolver.getType(uri).orEmpty()
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IllegalStateException("The file couldn't be read.")
        // The name the file has where it came from ("Banana bread.pdf"), for its type when the app didn't say
        val name = runCatching {
            resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment.orEmpty()
        return when {
            type.startsWith("image/") -> {
                val jpeg = com.basil.grocyscanner.work.ProductPictureWorker.shrink(bytes, com.basil.grocyscanner.domain.model.RecipeImport.MAX_PHOTO_EDGE)
                    ?: throw IllegalStateException("The picture couldn't be read.")
                com.basil.grocyscanner.data.GeminiAttachment.Inline("image/jpeg", jpeg) to jpeg.size
            }
            type == "application/pdf" || name.endsWith(".pdf", ignoreCase = true) ->
                com.basil.grocyscanner.data.GeminiAttachment.Inline("application/pdf", bytes) to bytes.size
            type.startsWith("text/") || Regex("""\.(txt|md|html?)$""", RegexOption.IGNORE_CASE).containsMatchIn(name) -> {
                val words = bytes.toString(Charsets.UTF_8)
                val plain = if (type.contains("html") || Regex("""\.html?$""", RegexOption.IGNORE_CASE).containsMatchIn(name)) {
                    androidx.core.text.HtmlCompat.fromHtml(words, androidx.core.text.HtmlCompat.FROM_HTML_MODE_COMPACT).toString()
                } else {
                    words
                }
                com.basil.grocyscanner.data.GeminiAttachment.Text("${name.substringAfterLast('/')}:\n${plain.take(200_000)}") to plain.length
            }
            else -> throw IllegalStateException("That isn't a picture, PDF or text file.")
        }
    }

    // The worker's last ideas and the dishes it drew for them, by title
    private fun lastMealIdeas(): Pair<List<MealSuggestion>, Map<String, java.io.File>> {
        val suggestions = MealIdeasWorker.lastReply(appContext)
            ?.let { runCatching { MealSuggestions.parse(it) }.getOrNull() }
            .orEmpty()
        val pictures = suggestions.zip(MealIdeasWorker.pictures(appContext, suggestions.size))
            .mapNotNull { (suggestion, file) -> file?.let { suggestion.title to it } }
            .toMap()
        return suggestions to pictures
    }

    /**
     * Plans [suggestion] on [day] in [sectionId] (null: no section): it goes in Grocy as a
     * note with its instructions and picture, the one drawn with the ideas or, failing
     * that, one Gemini draws now.
     */
    fun addMealIdeaToPlan(suggestion: MealSuggestion, day: LocalDate, sectionId: Int?, sectionName: String?) {
        if (needsServer("Changing the meal plan")) return
        if (_mealIdeas.value.adding != null) return
        val drawn = _mealIdeas.value.pictures[suggestion.title]
        _mealIdeas.update {
            it.copy(adding = suggestion.title, addingStep = if (drawn != null) "Adding to the plan…" else "Drawing the dish…")
        }
        viewModelScope.launch {
            val prefs = SecurePrefs.get(appContext)
            val key = GeminiAccess.resolve(prefs)
            val ready = drawn?.let { file -> withContext(Dispatchers.IO) { runCatching { file.readBytes() }.getOrNull() } }
            // A picture is a nicety: the meal is planned without one if Gemini can't draw it
            val picture = ready ?: key?.let {
                try {
                    GeminiImages.drawDish(it, suggestion.title, suggestion.summary)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    Log.w(TAG, "Dish picture failed: ${e.message}")
                    null
                }
            }
            _mealIdeas.update { it.copy(addingStep = "Adding to the plan…") }
            val servings = _mealIdeas.value.request?.servings ?: MealRequest.DEFAULT_SERVINGS
            // On Basil Server the idea becomes a real recipe, with its ingredients and steps, and
            // the plan gets the recipe; on Grocy it's a note with the instructions
            if (more.features.value.recipeSteps && suggestion.ingredients.isNotEmpty()) {
                planIdeaAsRecipe(suggestion, day, sectionId, sectionName, servings, picture)
                return@launch
            }
            repository.addMealPlanIdea(day, sectionId, suggestion.title, suggestion.asInstructions(servings), picture, aiGenerated = true)
                .onSuccess { outcome ->
                    _mealIdeas.update { it.copy(adding = null, addingStep = null, added = it.added + suggestion.title) }
                    val today = LocalDate.now()
                    val dayName = when (day) {
                        today -> "today"
                        today.plusDays(1) -> "tomorrow"
                        else -> day.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())
                    }
                    val where = listOfNotNull(dayName, sectionName?.lowercase()).joinToString(" ")
                    val note = if (!outcome.pictureSaved) " (no picture this time)" else ""
                    val message = "Planned ${suggestion.title} for $where$note"
                    sheetState.update { it.copy(snackbarMessage = message) }
                    if (!appInFront) mealNotifier.mealPlanned(message)
                    flagPlanNews()
                    loadMealPlan()
                }
                .onFailure { error ->
                    _mealIdeas.update { it.copy(adding = null, addingStep = null) }
                    sheetState.update {
                        it.copy(snackbarMessage = "Failed to add to the meal plan: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    private suspend fun planIdeaAsRecipe(
        suggestion: MealSuggestion,
        day: LocalDate,
        sectionId: Int?,
        sectionName: String?,
        servings: Int,
        picture: ByteArray?,
    ) {
        val made = _mealIdeas.value.recipes[suggestion.title]
        val outcome = if (made != null) {
            Result.success(com.basil.grocyscanner.domain.model.RecipeIdeaOutcome(made, emptyList(), pictureSaved = true))
        } else {
            _mealIdeas.update { it.copy(addingStep = "Saving the recipe…") }
            repository.createRecipeFromIdea(suggestion, servings, picture)
        }
        val recipe = outcome.getOrElse { error ->
            _mealIdeas.update { it.copy(adding = null, addingStep = null) }
            sheetState.update { it.copy(snackbarMessage = "Couldn't save ${suggestion.title} as a recipe: ${error.localizedMessage ?: "Error"}") }
            return
        }
        _mealIdeas.update { it.copy(recipes = it.recipes + (suggestion.title to recipe.recipeId), addingStep = "Adding to the plan…") }
        // The new recipe in Recipes, and any new products in stock
        more.loadRecipes()
        if (recipe.newProducts.isNotEmpty()) refreshBackend(silent = true)
        repository.addMealPlanRecipe(day, sectionId, recipe.recipeId, servings.toDouble())
            .onSuccess {
                _mealIdeas.update { it.copy(adding = null, addingStep = null, added = it.added + suggestion.title) }
                val where = listOfNotNull(dayName(day), sectionName?.lowercase()).joinToString(" ")
                val products = when (recipe.newProducts.size) {
                    0 -> ""
                    1 -> ". New product for what's missing: ${recipe.newProducts.single()}"
                    else -> ". New products for what's missing: ${recipe.newProducts.joinToString()}"
                }
                val message = "Planned ${suggestion.title} for $where, saved in Recipes$products"
                sheetState.update { it.copy(snackbarMessage = message) }
                if (!appInFront) mealNotifier.mealPlanned(message)
                flagPlanNews()
                loadMealPlan()
            }
            .onFailure { error ->
                _mealIdeas.update { it.copy(adding = null, addingStep = null) }
                sheetState.update {
                    it.copy(snackbarMessage = "Saved ${suggestion.title} in Recipes, but couldn't plan it: ${error.localizedMessage ?: "Error"}")
                }
            }
    }

    private fun dayName(day: LocalDate): String {
        val today = LocalDate.now()
        return when (day) {
            today -> "today"
            today.plusDays(1) -> "tomorrow"
            else -> day.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())
        }
    }

    fun dismissMealIdeas() {
        val ideas = _mealIdeas.value
        if (ideas.isLoading || ideas.adding != null) {
            // Still working: keep going out of sight, and say so when it's done
            _mealIdeas.update { it.copy(hidden = true) }
            return
        }
        mealIdeasJob?.cancel()
        MealIdeasWorker.cancel(appContext)
        _mealIdeas.value = MealIdeasUiState()
    }

    // News about meal ideas: a notification while Basil is closed; while it's open, the Plan
    // tab lights up until Plan is looked at (on Plan already, the sheet shows it)
    private var planOnScreen = false
    private var appInFront = false
    private val mealNotifier by lazy { MealIdeasNotifier(appContext) }
    private val _planNews = MutableStateFlow(false)
    val planNews: StateFlow<Boolean> = _planNews.asStateFlow()

    private fun flagPlanNews() {
        if (!planOnScreen) _planNews.value = true
    }

    fun setAppInFront(inFront: Boolean) {
        appInFront = inFront
        MealIdeasWorker.appInFront = inFront
        // Leaving with ideas that came in while Basil was open but were never looked at
        val ideas = _mealIdeas.value
        if (!inFront && _planNews.value && ideas.suggestions.isNotEmpty() && ideas.added.isEmpty()) {
            mealNotifier.ideasWaiting(ideas.request?.meal, ideas.suggestions.map { it.title })
        }
    }

    fun setPlanOnScreen(onScreen: Boolean) {
        planOnScreen = onScreen
        if (onScreen) {
            _planNews.value = false
            mealNotifier.clear()
            val today = LocalDate.now()
            if (_mealPlan.value.start == upcomingFrom && upcomingFrom != today) loadMealPlan(today)
        }
    }

    // ---- Stock audit ----

    private val _audit = MutableStateFlow(StockAuditUiState())
    val audit: StateFlow<StockAuditUiState> = _audit.asStateFlow()

    /**
     * Deals the audit from exactly what the Stock screen lists right now (its location,
     * product group, search and chips), shuffled. Rows that have run out are left out.
     */
    fun startAudit() {
        if (needsServer("A stock audit")) return
        val state = uiState.value
        val scope = listOfNotNull(
            state.selectedLocationFilter?.name,
            state.selectedCategoryId?.let { id -> state.categories.firstOrNull { it.id == id }?.name },
            state.searchQuery.trim().takeIf { it.isNotEmpty() }?.let { "\u201C$it\u201D" },
            "Due soon".takeIf { state.showDueSoonOnly },
            "Low stock".takeIf { state.showLowStockOnly },
        ).joinToString(" · ").ifEmpty { null }
        _audit.value = StockAuditUiState(session = StockAudit(deck = StockAudit.deal(state.filteredItems)), scope = scope)
    }

    fun auditSwipe(gone: Boolean) = _audit.update { state ->
        val session = state.session ?: return@update state
        val next = session.swipe(gone)
        // The last card leads straight to the review
        state.copy(session = if (next.isFinished && next.goneCount > 0) next.copy(reviewing = true) else next)
    }

    fun auditUndo() = _audit.update { state ->
        val session = state.session ?: return@update state
        state.copy(session = session.undo().copy(reviewing = false))
    }

    fun auditReview(reviewing: Boolean) = _audit.update { state ->
        state.copy(session = state.session?.copy(reviewing = reviewing))
    }

    fun auditToggle(itemId: String) = _audit.update { state ->
        state.copy(session = state.session?.toggleExcluded(itemId))
    }

    /** Removes what's left ticked in the review from Grocy. */
    fun applyAudit() {
        if (needsServer("A stock audit")) return
        val session = _audit.value.session ?: return
        if (_audit.value.isApplying) return
        val items = session.toRemove
        _audit.update { it.copy(isApplying = true) }
        viewModelScope.launch {
            repository.removeStockForAudit(items)
                .onSuccess { outcome -> _audit.update { it.copy(isApplying = false, outcome = outcome) } }
                .onFailure { error ->
                    _audit.update { it.copy(isApplying = false) }
                    sheetState.update {
                        it.copy(snackbarMessage = "Failed to update: ${error.localizedMessage ?: "Error"}")
                    }
                }
        }
    }

    fun endAudit() {
        _audit.value = StockAuditUiState()
    }

    private val _mealPlan = MutableStateFlow(MealPlanUiState(start = LocalDate.now()))
    val mealPlan: StateFlow<MealPlanUiState> = _mealPlan.asStateFlow()
    private var mealPlanJob: Job? = null

    /** Loads the 7 days from [start], the days already showing by default; [announce] says when it's done. */
    /**
     * Plan's pull-down: the meal plan and stock together, since the leftovers Plan offers come
     * from stock (and a stock sync clears away leftovers eaten elsewhere). One message after both.
     */
    fun refreshMealPlan() = loadMealPlan(announce = true, withStock = true)

    fun loadMealPlan(start: LocalDate = _mealPlan.value.start, announce: Boolean = false, withStock: Boolean = false) {
        mealPlanJob?.cancel()
        if (start == LocalDate.now()) upcomingFrom = start
        _mealPlan.update {
            // Keep the old week on screen while the same week reloads; clear it for a new one
            it.copy(
                start = start,
                week = it.week?.takeIf { week -> week.start == start },
                isLoading = true,
                error = null,
            )
        }
        mealPlanJob = viewModelScope.launch {
            val stock = if (withStock) async { repository.refreshFromBackend() } else null
            // The week as Basil last saw it, from disk, while Grocy is asked again
            if (_mealPlan.value.week == null) {
                repository.cachedMealPlanWeek(start)?.let { cached ->
                    _mealPlan.update { if (it.start == start && it.week == null) it.copy(week = cached) else it }
                }
            }
            repository.fetchMealPlanWeek(start)
                .onSuccess { week ->
                    _mealPlan.update { it.copy(week = week) }
                    // Done once stock is in too, so the leftovers shown are current
                    val stockError = stock?.await()?.exceptionOrNull()
                    _mealPlan.update { it.copy(isLoading = false) }
                    if (announce) {
                        val message = if (stockError == null) {
                            "Meal plan synced"
                        } else {
                            "Meal plan synced, but stock didn't: ${stockError.localizedMessage ?: "Error"}"
                        }
                        sheetState.update { it.copy(snackbarMessage = message) }
                    }
                }
                .onFailure { e ->
                    stock?.await()
                    _mealPlan.update {
                        val error = when {
                            // Offline with a saved week on screen: the header's Offline pill already says so
                            !Connectivity.isOnline && it.week != null -> null
                            !Connectivity.isOnline -> "${OFFLINE_MESSAGE_PREFIX}This week wasn't saved before the connection went"
                            else -> e.message ?: "Couldn't load the meal plan."
                        }
                        it.copy(isLoading = false, error = error)
                    }
                }
        }
    }

    // On by the days Plan shows (Days to show), so the next page starts where this one ends
    fun shiftMealPlanWeek(pages: Long) = loadMealPlan(_mealPlan.value.start.plusDays(pages * uiState.value.settings.planDays))

    /** Settings' Days to show: how many days Plan shows at a time, on this device. */
    fun setPlanDays(days: Int) {
        viewModelScope.launch { repository.updatePlanDays(days) }
    }

    /** Back to the 7 days from today. */
    fun showUpcomingMeals() = loadMealPlan(LocalDate.now())

    // The day the upcoming days were last loaded from: when Plan comes back on another
    // day while still showing them, they move on to start from the new today
    private var upcomingFrom: LocalDate = LocalDate.now()

    /** Marks [entry] done or not; the card changes at once and Grocy follows. */
    /**
     * Puts a leftover in Grocy and prints its label. [onDone] gets null once it's in,
     * or what went wrong so the prompt can say.
     */
    /** Adds a leftover, with [pictureUrl] (its meal's picture) as its picture, else the takeout box. */
    fun addLeftover(name: String, days: Int, pictureUrl: String?, onDone: (String?) -> Unit) {
        if (!Connectivity.isOnline) return onDone(offlineMessage("Adding leftovers"))
        viewModelScope.launch {
            repository.createLeftover(name, days)
                .onSuccess { made ->
                    made.productId?.let { id -> giveLeftoverPicture(id, pictureUrl) }
                    val due = made.due.format(java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d", java.util.Locale.getDefault()))
                    val label = if (made.labelPrinted) "label printing" else "the label didn't print"
                    sheetState.update { it.copy(snackbarMessage = "Added ${made.name}, due $due · $label") }
                    onDone(null)
                }
                .onFailure { error -> onDone(error.localizedMessage ?: "Couldn't add the leftover") }
        }
    }

    // ---- New product: no barcode, added to stock and labelled ----

    /**
     * The New product sheet while it's open: [options] once the server's groups, locations and
     * units are in, [draft] to start from, [saving] while it's made, and [error] when it wasn't.
     */
    data class NewProductSheet(
        val name: String = "",
        val options: com.basil.grocyscanner.domain.model.NewProductOptions? = null,
        val draft: com.basil.grocyscanner.domain.model.ManualProductDraft? = null,
        val saving: Boolean = false,
        val error: String? = null,
        // Waiting on the date prompt before anything is made
        val askDate: PendingNewProduct? = null,
    )

    /** A New product save held for its due date, which the group's rule says to ask for. */
    data class PendingNewProduct(
        val draft: com.basil.grocyscanner.domain.model.ManualProductDraft,
        val stock: com.basil.grocyscanner.domain.model.NewProductStock,
        val photoPath: String?,
        val print: Boolean,
    )

    private val _newProduct = MutableStateFlow<NewProductSheet?>(null)
    val newProduct: StateFlow<NewProductSheet?> = _newProduct.asStateFlow()

    /** Gemini fills in a new product's shelf life, and its group when none is picked. */
    fun aiFillsNewProducts(): Boolean = GeminiAccess.resolve(SecurePrefs.get(appContext)) != null

    /** Opens New product, its name filled in with [name] (Stock's search, when nothing matched). */
    fun openNewProduct(name: String = "") {
        if (needsServer("Adding products")) return
        _newProduct.value = NewProductSheet(name = name)
        loadNewProductOptions()
    }

    fun retryNewProductOptions() {
        val sheet = _newProduct.value ?: return
        if (sheet.options != null) return
        _newProduct.value = sheet.copy(error = null)
        loadNewProductOptions()
    }

    private fun loadNewProductOptions() {
        viewModelScope.launch {
            repository.newProductOptions()
                .onSuccess { options ->
                    _newProduct.update { sheet ->
                        sheet?.copy(
                            options = options,
                            // The Stock tab's location filter, when one is picked, is where it likely goes
                            draft = com.basil.grocyscanner.domain.model.NewProduct.startingDraft(
                                sheet.name, options, uiState.value.selectedLocationId?.toIntOrNull(),
                            ),
                            error = null,
                        )
                    }
                }
                .onFailure { e -> _newProduct.update { it?.copy(error = e.localizedMessage ?: "Couldn't read the server's locations and units.") } }
        }
    }

    fun closeNewProduct() {
        if (_newProduct.value?.saving == true) return
        _newProduct.value = null
    }

    /**
     * New product's save: makes [draft], adds [stock] when given, prints a label when [print]
     * (where label printing is set up), sends [photoPath] up and lets Gemini fill in the rest,
     * then says what happened, the label included.
     */
    fun saveNewProduct(
        draft: com.basil.grocyscanner.domain.model.ManualProductDraft,
        stock: com.basil.grocyscanner.domain.model.NewProductStock?,
        photoPath: String?,
        print: Boolean,
    ) {
        val sheet = _newProduct.value ?: return
        if (sheet.saving) return
        com.basil.grocyscanner.domain.model.ManualProduct.nameError(draft.name)?.let { problem ->
            _newProduct.value = sheet.copy(error = problem)
            return
        }
        if (!Connectivity.isOnline) {
            _newProduct.value = sheet.copy(error = offlineMessage("Adding products"))
            return
        }
        // Due after left blank: the group's rule, as a Purchase scan follows it
        val strategy = sheet.options?.groups?.firstOrNull { it.id == draft.groupId }?.strategy
        var ready = stock?.let {
            it.copy(rule = com.basil.grocyscanner.domain.model.NewProduct.dueRule(it.dueDays, strategy, aiFillsNewProducts()))
        }
        _newProduct.value = sheet.copy(saving = true, error = null, askDate = null)
        viewModelScope.launch {
            if (ready?.rule == com.basil.grocyscanner.domain.model.NewProduct.DueRule.GEMINI) {
                val estimate = estimateNewProductShelfLife(draft.name)
                // No estimate: ask, as without Gemini
                ready = ready?.copy(
                    estimate = estimate,
                    rule = if (estimate != null) com.basil.grocyscanner.domain.model.NewProduct.DueRule.GEMINI
                        else com.basil.grocyscanner.domain.model.NewProduct.DueRule.ASK,
                )
            }
            val held = ready
            if (held != null && held.rule == com.basil.grocyscanner.domain.model.NewProduct.DueRule.ASK && held.askedDate == null) {
                _newProduct.update { it?.copy(saving = false, askDate = PendingNewProduct(draft, held, photoPath, print)) }
                return@launch
            }
            createNewProductNow(draft, held, photoPath, print)
        }
    }

    /** The date picked in the prompt (yyyy-MM-dd): the held save goes ahead with it. */
    fun confirmNewProductDate(date: String) {
        val sheet = _newProduct.value ?: return
        val pending = sheet.askDate ?: return
        val picked = runCatching { LocalDate.parse(date) }.getOrNull() ?: return
        _newProduct.value = sheet.copy(saving = true, error = null, askDate = null)
        viewModelScope.launch {
            createNewProductNow(pending.draft, pending.stock.copy(askedDate = picked), pending.photoPath, pending.print)
        }
    }

    /** The prompt cancelled: nothing was made, and the sheet stays as it was. */
    fun cancelNewProductDate() {
        _newProduct.update { it?.copy(askDate = null, saving = false) }
    }

    // Gemini's shelf life before booking; null when it's off or gives none
    private suspend fun estimateNewProductShelfLife(name: String): com.basil.grocyscanner.domain.model.NewProductShelfLife? {
        val prefs = SecurePrefs.get(appContext)
        val access = GeminiAccess.resolve(prefs) ?: return null
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                com.basil.grocyscanner.data.NewProductGemini.shelfLife(access, com.basil.grocyscanner.data.GeminiConfig.model(prefs), name)
            }.onFailure { Log.w("BasilViewModel", "Gemini couldn't estimate the shelf life: ${it.message}") }.getOrNull()
        }
    }

    private suspend fun createNewProductNow(
        draft: com.basil.grocyscanner.domain.model.ManualProductDraft,
        stock: com.basil.grocyscanner.domain.model.NewProductStock?,
        photoPath: String?,
        print: Boolean,
    ) {
        repository.createNewProduct(draft, stock, print)
            .onSuccess { made ->
                photoPath?.let { pictureQueue.enqueueProductPicture(made.productId, photoPath = it) }
                fillNewProductWithGemini(made.productId, keepGroup = draft.groupId != null, keep = made.savedFields)
                val dayName = java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d", java.util.Locale.getDefault())
                val message = com.basil.grocyscanner.domain.model.NewProduct.message(made) { it.format(dayName) }
                sheetState.update { it.copy(snackbarMessage = message) }
                _newProduct.value = null
            }
            .onFailure { error ->
                _newProduct.update { it?.copy(saving = false, error = error.localizedMessage ?: "Couldn't add the product.") }
            }
    }

    // In the background, after the message: nothing waits on Gemini
    private fun fillNewProductWithGemini(productId: Int, keepGroup: Boolean, keep: Set<String>) {
        val prefs = SecurePrefs.get(appContext)
        val access = GeminiAccess.resolve(prefs) ?: return
        val url = prefs.getString("API_URL", null)?.takeIf { it.isNotBlank() } ?: return
        val token = prefs.getString("API_TOKEN", null)?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                com.basil.grocyscanner.data.NewProductGemini.fill(
                    com.basil.grocyscanner.data.GrocyScanApi(url, token), access,
                    com.basil.grocyscanner.data.GeminiConfig.model(prefs), productId, keepGroup, keep,
                )
            }.onFailure { Log.w("BasilViewModel", "Gemini couldn't fill in the new product: ${it.message}") }
        }
    }

    // The meal's picture when it downloads, else the takeout box; it goes up in the background
    private fun giveLeftoverPicture(productId: Int, pictureUrl: String?) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val bytes = pictureUrl?.let { repository.downloadServerPicture(it).getOrNull() }
            if (bytes == null || !pictureQueue.enqueuePictureBytes(productId, bytes)) pictureQueue.enqueueTakeoutPicture(productId)
        }
    }

    /** Puts a leftover on the plan at [slot], as a note with its name, linked to its product. */
    fun planLeftover(item: InventoryItem, slot: com.basil.grocyscanner.domain.model.MealSlot) {
        if (needsServer("Changing the meal plan")) return
        viewModelScope.launch {
            repository.addMealPlanNote(slot.date, slot.section?.id, item.name, item.productKey.toIntOrNull())
                .onSuccess {
                    val today = LocalDate.now()
                    val day = when (slot.date) {
                        today -> "today"
                        today.plusDays(1) -> "tomorrow"
                        else -> slot.date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())
                    }
                    val where = listOfNotNull(day, slot.section?.name?.lowercase()).joinToString(" ")
                    sheetState.update { it.copy(snackbarMessage = "Planned ${item.name} for $where") }
                }
                .onFailure { error ->
                    sheetState.update { it.copy(snackbarMessage = "Couldn't plan ${item.name}: ${error.localizedMessage ?: "Error"}") }
                }
            loadMealPlan()
        }
    }

    /** Puts a recipe, a product (linked to it) or a note on the plan at [day], in [section] when given. */
    fun addToMealPlan(addition: com.basil.grocyscanner.domain.model.MealPlanAddition, day: LocalDate, section: com.basil.grocyscanner.domain.model.MealPlanSection?) {
        viewModelScope.launch {
            val sectionId = section?.id
            val result = when (addition) {
                is com.basil.grocyscanner.domain.model.MealPlanAddition.Recipe ->
                    repository.addMealPlanRecipe(day, sectionId, addition.recipeId, addition.servings)
                is com.basil.grocyscanner.domain.model.MealPlanAddition.Product ->
                    repository.addMealPlanProduct(day, sectionId, addition.productId, addition.amount)
                is com.basil.grocyscanner.domain.model.MealPlanAddition.Note ->
                    repository.addMealPlanNote(day, sectionId, addition.text, addition.productId)
            }
            result
                .onSuccess {
                    val today = LocalDate.now()
                    val dayName = when (day) {
                        today -> "today"
                        today.plusDays(1) -> "tomorrow"
                        else -> day.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())
                    }
                    val where = listOfNotNull(dayName, section?.name?.lowercase()).joinToString(" ")
                    sheetState.update { it.copy(snackbarMessage = "Planned ${addition.title} for $where") }
                }
                .onFailure { error ->
                    sheetState.update { it.copy(snackbarMessage = "Couldn't plan ${addition.title}: ${error.localizedMessage ?: "Error"}") }
                }
            loadMealPlan()
        }
    }

    fun setMealDone(entry: MealPlanEntry, done: Boolean) {
        editMealPlanLocally { e -> if (e.id == entry.id) e.copy(done = done) else e }
        writeMeal(entry, suspend {
            repository.updateMealPlanEntry(entry.id, mapOf("done" to if (done) 1 else 0), entry.title)
                // Marked done, a recipe's requests are over (Basil Server clears them): Plan and Recipes stop offering it first
                .onSuccess { if (done && entry.recipeId != null) more.refreshRequests() }
        }, null)
    }

    /** A note's new [text], in place of the note it was. */
    fun editMealNote(entry: MealPlanEntry, text: String) {
        val note = text.trim()
        if (note.isEmpty() || note == entry.title) return
        editMealPlanLocally { e -> if (e.id == entry.id) e.copy(title = note) else e }
        writeMeal(entry, suspend { repository.updateMealPlanEntry(entry.id, mapOf("note" to note), entry.title) }, "Note saved")
    }

    fun deleteMeal(entry: MealPlanEntry) {
        editMealPlanLocally { e -> e.takeIf { it.id != entry.id } }
        writeMeal(entry, suspend { repository.deleteMealPlanEntry(entry.id, entry.title) }, "Deleted ${entry.title}")
    }

    /** Hides a school meal for its day: off the plan, and the server doesn't add it back until shown. */
    fun hideSchoolMeal(entry: MealPlanEntry) {
        if (needsServer("Changing the meal plan")) return
        val day = entry.day
        val sectionId = entry.sectionId
        editMealPlanLocally { e -> e.takeIf { it.id != entry.id } }
        if (day != null && sectionId != null) {
            _mealPlan.update { state ->
                val week = state.week ?: return@update state
                state.copy(week = week.copy(hiddenSchool = week.hiddenSchool + com.basil.grocyscanner.domain.model.HiddenSchoolMeal(day, sectionId, entry.title)))
            }
        }
        writeMeal(entry, suspend { repository.deleteMealPlanEntry(entry.id) }, "Hid ${entry.title}")
    }

    /** A school meal's kid [kidId] is having it, or isn't (e.g. brought lunch from home). */
    fun toggleSchoolKid(entry: MealPlanEntry, kidId: Int) {
        // Once the meal is done (struck through), who had it is settled
        if (entry.done) return
        if (needsServer("Changing the meal plan")) return
        val kids = entry.kids.map { if (it.id == kidId) it.copy(on = !it.on) else it }
        editMealPlanLocally { e -> if (e.id == entry.id) e.copy(kids = kids) else e }
        writeMeal(entry, suspend { repository.setSchoolMealKids(entry.id, kids.filter { it.on }.map { it.id }) }, null)
    }

    /** Puts [meal], hidden for its day, back on the plan. */
    fun showSchoolMeal(meal: com.basil.grocyscanner.domain.model.HiddenSchoolMeal) {
        if (needsServer("Changing the meal plan")) return
        viewModelScope.launch {
            repository.showSchoolMeal(meal.date, meal.sectionId)
                .onFailure { error -> sheetState.update { it.copy(snackbarMessage = "${meal.note}: ${error.localizedMessage ?: "Couldn't save"}") } }
            loadMealPlan()
        }
    }

    /** Moves [entry] to [day], in [sectionId] when one is given. */
    fun moveMeal(entry: MealPlanEntry, day: LocalDate, sectionId: Int?) {
        val fields = buildMap<String, Any?> {
            put("day", day.toString())
            if (sectionId != null) put("section_id", sectionId)
        }
        val dayName = day.format(java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d", java.util.Locale.getDefault()))
        moveMealLocally(entry, day, sectionId)
        writeMeal(entry, suspend { repository.updateMealPlanEntry(entry.id, fields, entry.title) }, "Moved ${entry.title} to $dayName")
    }

    // Shows a moved meal in its new place before Grocy answers (a drag lands at once)
    private fun moveMealLocally(entry: MealPlanEntry, day: LocalDate, sectionId: Int?) {
        _mealPlan.update { state ->
            val week = state.week ?: return@update state
            val from = week.days.firstOrNull { d -> d.sections.any { s -> s.entries.any { it.id == entry.id } } }
            val oldSectionId = from?.sections?.firstOrNull { s -> s.entries.any { it.id == entry.id } }?.id
            val newSectionId = sectionId ?: oldSectionId
            val moved = entry.copy(day = day, sectionId = newSectionId)
            val order = week.sections.withIndex().associate { it.value.id to it.index }
            val days = week.days.map { d ->
                var sections = d.sections
                    .map { s -> s.copy(entries = s.entries.filter { it.id != entry.id }) }
                    .filter { it.entries.isNotEmpty() }
                if (d.date == day) {
                    sections = if (sections.any { it.id == newSectionId }) {
                        sections.map { s -> if (s.id == newSectionId) s.copy(entries = s.entries + moved) else s }
                    } else {
                        val named = week.sections.firstOrNull { it.id == newSectionId }
                        (sections + com.basil.grocyscanner.domain.model.MealPlanSectionEntries(
                            name = named?.name,
                            id = newSectionId,
                            timeInfo = named?.timeInfo,
                            entries = listOf(moved),
                        )).sortedBy { s -> s.id?.let(order::get) ?: Int.MAX_VALUE }
                    }
                }
                d.copy(sections = sections)
            }
            state.copy(week = week.copy(days = days))
        }
    }

    private fun writeMeal(entry: MealPlanEntry, write: suspend () -> Result<Unit>, doneMessage: String?) {
        viewModelScope.launch {
            write()
                .onSuccess { doneMessage?.let { msg -> sheetState.update { it.copy(snackbarMessage = msg) } } }
                .onFailure { error ->
                    sheetState.update { it.copy(snackbarMessage = "${entry.title}: ${error.localizedMessage ?: "Couldn't save"}") }
                }
            // Grocy's word on it either way, which also undoes a change that failed
            loadMealPlan()
        }
    }

    // Changes the week on screen before Grocy answers; [edit] returns null to drop an entry
    private fun editMealPlanLocally(edit: (MealPlanEntry) -> MealPlanEntry?) {
        _mealPlan.update { state ->
            val week = state.week ?: return@update state
            val editDay: (com.basil.grocyscanner.domain.model.MealPlanDay) -> com.basil.grocyscanner.domain.model.MealPlanDay = { day ->
                day.copy(
                    sections = day.sections
                        .map { section -> section.copy(entries = section.entries.mapNotNull(edit)) }
                        .filter { it.entries.isNotEmpty() },
                )
            }
            state.copy(week = week.copy(days = week.days.map(editDay), dayBefore = week.dayBefore?.let(editDay)))
        }
    }

    /**
     * Re-reads Grocy. [silent] skips the "Synced" message, for refreshes Basil starts itself;
     * [what] names what was refreshed in it, e.g. "Stock".
     */
    fun refreshBackend(silent: Boolean = false, what: String? = null) {
        viewModelScope.launch {
            if (uiState.value.syncError != null) {
                reloadTrigger.update { it + 1 }
                return@launch
            }
            sheetState.update { it.copy(isRefreshingBackend = true) }
            // The user's views, in case they changed them on another device
            launch { com.basil.grocyscanner.data.ViewPrefs.resync?.invoke() }
            // ...and on a sync someone asked for (not the quiet one on changing tabs), what they may
            // do in each module, in case an admin changed it
            if (!silent) launch { more.refreshAccess() }
            // ...and the order of the tabs and menu, changed on another device or Basil Web. Not on the
            // quiet refresh, so the tabs don't move while someone is switching between them
            if (!silent) launch { com.basil.grocyscanner.data.NavOrder.resync?.invoke() }
            repository.refreshFromBackend()
                .onSuccess {
                    sheetState.update {
                        it.copy(
                            isRefreshingBackend = false,
                            snackbarMessage = if (silent) null else what?.let { "$it synced" } ?: "Synced",
                        )
                    }
                }
                .onFailure { error ->
                    sheetState.update {
                        it.copy(
                            isRefreshingBackend = false,
                            snackbarMessage = when {
                                // Already saying so in the header; a quiet refresh needs no message
                                !Connectivity.isOnline && silent -> null
                                !Connectivity.isOnline -> offlineExplanation(Connectivity.state.value)
                                else -> error.localizedMessage ?: "Failed to sync"
                            },
                        )
                    }
                }
        }
    }

    suspend fun testGrocyConnection(serverUrl: String, apiKey: String): Result<GrocyConnectionTestResult> {
        return repository.testGrocyConnection(serverUrl, apiKey)
    }

    suspend fun saveGrocyConfigAndSwitch(
        normalizedUrl: String,
        apiKey: String,
    ): Result<Unit> {
        val result = repository.saveGrocyConfigAndSwitch(
            normalizedUrl = normalizedUrl,
            apiKey = apiKey,
        )
        result.onSuccess {
            filterState.update { it.copy(selectedLocationId = null, selectedCategoryId = null) }
            reloadTrigger.update { count -> count + 1 }
            sheetState.update { it.copy(snackbarMessage = "Connected to the server") }
        }
        return result
    }

    fun switchToGrocyIfConfigured(onNeedConfig: () -> Unit) {
        viewModelScope.launch {
            val result = repository.switchToGrocyIfConfigured()
            result.onSuccess {
                filterState.update { it.copy(selectedLocationId = null, selectedCategoryId = null) }
                reloadTrigger.update { count -> count + 1 }
                sheetState.update { it.copy(snackbarMessage = "Switched to the server") }
            }.onFailure {
                onNeedConfig()
            }
        }
    }

    fun disconnectGrocy() {
        viewModelScope.launch {
            repository.clearGrocyConfig()
            filterState.update { it.copy(selectedLocationId = null, selectedCategoryId = null) }
            reloadTrigger.update { it + 1 }
            sheetState.update { it.copy(snackbarMessage = "Disconnected from the server") }
        }
    }

    fun consumeSnackbar() {
        sheetState.update { it.copy(snackbarMessage = null) }
    }

    private fun suggestCategoryOption(
        categories: List<InventoryCategoryOption>,
        category: ItemCategory,
        itemName: String,
    ): InventoryCategoryOption? {
        val realGroups = categories.filter { it.id != UNGROUPED_CATEGORY_ID && it.id != LEFTOVERS_CATEGORY_ID }
        if (realGroups.isEmpty()) return null
        realGroups.firstOrNull { it.name.equals(category.displayName, ignoreCase = true) }?.let { return it }
        val tokens = category.displayName.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 && it !in setOf("and", "other", "dry", "goods", "fresh") }
        for (token in tokens) {
            realGroups.firstOrNull { it.name.lowercase().contains(token) }?.let { return it }
        }
        val lowerName = itemName.lowercase()
        return realGroups.firstOrNull { group ->
            val gName = group.name.trim().lowercase()
            gName.length >= 3 && lowerName.contains(gName)
        }
    }

    private data class CoreDataBundle(
        val itemsState: StreamState<List<InventoryItem>>,
        val locations: List<InventoryLocationOption>,
        val categories: List<InventoryCategoryOption>,
        val shoppingList: List<ShoppingListItem>,
        val recentEvents: List<ScanEvent>,
        val settings: BasilSettings,
    )

    companion object {
        private const val TAG = "BasilVM"
        private const val STOP_TIMEOUT_MILLIS = 5000L
        // How soon, and at most how often, to ask a server that stopped answering again
        private const val PROBE_FIRST_MILLIS = 10_000L
        private const val PROBE_MAX_MILLIS = 60_000L

        fun factory(
            repository: InventoryRepository,
            currentUserId: String,
            appContext: Context,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return BasilViewModel(repository, currentUserId, appContext) as T
                }
            }
    }
}
