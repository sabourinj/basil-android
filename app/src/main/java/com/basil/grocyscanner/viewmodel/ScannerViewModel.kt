package com.basil.grocyscanner.viewmodel

import com.basil.grocyscanner.data.GeminiAccess
import com.basil.grocyscanner.data.Connectivity
import com.basil.grocyscanner.ui.components.offlineMessage
import com.basil.grocyscanner.data.repository.UnknownProductLookup
import com.basil.grocyscanner.data.local.UnknownBarcodeLookup
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.basil.grocyscanner.data.*
import com.basil.grocyscanner.data.remote.GrocyCreateBarcodeRequest
import com.basil.grocyscanner.data.remote.ProductFlag
import com.basil.grocyscanner.data.remote.GrocyStockAddRequest
import com.basil.grocyscanner.data.remote.GrocyStockConsumeRequest
import com.basil.grocyscanner.data.remote.GrocyStockOpenRequest
import com.basil.grocyscanner.data.remote.GrocyStockTransferRequest
import com.basil.grocyscanner.work.EnrichmentRequest
import com.basil.grocyscanner.work.EnrichmentScheduler
import com.basil.grocyscanner.work.EnrichmentWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.basil.grocyscanner.data.remote.GrocyHttpException
import com.basil.grocyscanner.domain.model.FoundItem
import com.basil.grocyscanner.domain.model.Gs1Code
import com.basil.grocyscanner.domain.model.ItemLabels
import com.basil.grocyscanner.domain.model.ManualProduct
import com.basil.grocyscanner.domain.model.ManualProductDraft
import com.basil.grocyscanner.domain.model.NewProductChoice
import com.basil.grocyscanner.domain.model.NewProductOptions
import com.basil.grocyscanner.domain.model.ProduceCatalog
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeFormatter

enum class AppMode { PURCHASE, CONSUME, INVENTORY, BATCH_MOVE }

/** Consume's one-off choices, for the next scan only: open one instead, or discard it (consumed as spoiled). */
enum class NextScan {
    OPEN, DISCARD;

    companion object {
        /** Tapping the chosen one again turns it off. */
        fun toggle(current: NextScan?, tapped: NextScan): NextScan? = if (current == tapped) null else tapped
    }
}

// Audible outcomes. Plain success is deliberately absent: the screen and the
// haptic already confirm it, and an extra chirp on every good scan trains you
// to tune the sounds out (the same call basil-capture makes).
enum class ScanSound { ERROR, SERVER_ERROR, PRINTED, UNDONE }

/**
 * A product scanned with no picture: one the scan just created whose source had none, or
 * one being bought that never got one. Basil offers to take one.
 */
data class PhotoPrompt(val productId: Int, val productName: String, val isNew: Boolean = true)

class ScannerViewModel(
    private val api: GrocyScanApi,
    private val geminiApiKey: GeminiAccess?,
    private val enrichment: EnrichmentScheduler? = null,
    private val geminiModelName: String = GeminiConfig.DEFAULT_MODEL,
    // Settings' "Look up unknown barcodes"; without it, Grocy's lookup as before
    private val unknownProducts: UnknownProductLookup? = null,
    // Buying and using up while offline, from what Basil saved last; without it, scanning needs the server
    private val offlineScans: com.basil.grocyscanner.data.repository.OfflineScans? = null,
) : ViewModel() {
    private val categoriesRequiringDate = listOf(3, 5, 8)

    /**
     * A code no product has may be on a custom entity item's label (Basil Server's item_labels):
     * the app sets this when the server has them and the More tab can show the item.
     */
    @Volatile
    var findsItems: Boolean = false

    /**
     * This user may add products: Edit on Stock on Basil Server, anyone on grocy. The app sets
     * it; with it, a barcode no lookup knows offers Create product.
     */
    @Volatile
    var createsProducts: Boolean = true

    /**
     * The server settles the shopping list when something's bought, and puts it back when that's undone
     * (Basil Server's purchase_settles_list). The app sets it; with it, [listChanged] fires after either.
     */
    @Volatile
    var settlesList: Boolean = false

    // A purchase or an undo changed the shopping list on the server: the app reads it again
    private val _listChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val listChanged: SharedFlow<Unit> = _listChanged

    private fun listMayHaveChanged() {
        if (settlesList) _listChanged.tryEmit(Unit)
    }

    // Items a scan found, for the app to open in their entity under More
    private val _foundItems = MutableSharedFlow<FoundItem>(extraBufferCapacity = 1)
    val foundItems: SharedFlow<FoundItem> = _foundItems

    /**
     * [barcode] as an item's label code, once no product has it; null when it isn't one, or the
     * server can't say. Products are tried first, so a product's scan never waits on this.
     */
    private suspend fun findItem(barcode: String): FoundItem? {
        if (!findsItems || !ItemLabels.mayBeItemCode(barcode)) return null
        return try {
            api.itemByCode(barcode)
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w("BasilDebug", "Couldn't look $barcode up among the items: ${e.message}")
            null
        }
    }

    private val _photoPrompt = MutableStateFlow<PhotoPrompt?>(null)
    val photoPrompt: StateFlow<PhotoPrompt?> = _photoPrompt.asStateFlow()

    // Pictures on their way to Grocy, by product: the barcode source's link or the photo
    // just taken. The scan result shows one until Grocy has the picture itself
    private val _pendingPictures = MutableStateFlow<Map<Int, String>>(emptyMap())
    val pendingPictures: StateFlow<Map<Int, String>> = _pendingPictures.asStateFlow()

    // The picture Basil's lookup found for the product it just created, until it's queued
    private var lookupImageUrl: String? = null
    private var cachedGroups = listOf<GrocyProductGroup>()
    private var isProcessingAction = false

    private var batchMoveLocationId: Int? = null
    private var batchMoveLocationName: String? = null

    private val _locations = MutableStateFlow<List<GrocyLocation>>(emptyList())
    val locations: StateFlow<List<GrocyLocation>> = _locations

    sealed class AppState {
        object Idle : AppState()
        data class Loading(
            val message: String = "Talking to the server...",
            val showGemini: Boolean = false,
            val showOff: Boolean = false,
            val showBasil: Boolean = false
        ) : AppState()
        data class NeedsDate(
            val product: ProductDetails,
            val estimatedPrice: Double? = null,
            val amount: Double = 1.0,
            val autoPrint: Boolean = false,
            val scanErrorTrigger: Long = 0L,
            // Days the prompt starts from: the freezer's shelf life when going into one
            val shelfLifeDays: Int = product.default_best_before_days
        ) : AppState()
        data class Success(
            val message: String,
            val stockMessage: String = "",
            val product: ProductDetails? = null,
            val currentStock: Double = 0.0,
            val stockId: String? = null,
            val addedAmount: Double = 1.0,
            val isPrinting: Boolean = false,
            val isOpened: Boolean = false,
            val isAddingToList: Boolean = false,
            val isDoNotBuySet: Boolean = false,
            val lastScannedBarcode: String? = null,
            val lastPrice: Double? = null,
            val lastExpireDate: String? = null,
            // lastExpireDate came from the scanned GS1 code: shown, with a tap to change it
            val dueFromCode: Boolean = false,
            val parentStock: ParentStock? = null,
            // Grocy transaction of a consume, offered for Undo while this screen is up.
            val transactionId: String? = null,
            val isUndone: Boolean = false,
            // With a Device location set: where the stock went, or came from
            // ("Added to Garage Freezer", "From Kitchen Pantry")
            val locationNote: String? = null,
            // Went into a freezer though the product is marked "should not be frozen"
            val freezeWarning: Boolean = false,
            // A leftover was consumed: the result shows no actions
            val isLeftover: Boolean = false,
            // Scanned in Consume's Open: one was opened, not used up (Undo is all it offers)
            val wasOpened: Boolean = false,
            // Consumed from one stock entry, by its label: a weighed product's whole entry, which the
            // result's amount can change ([unitShort] is its weight unit, "oz")
            val consumedEntryId: String? = null,
            val unitShort: String? = null,
            // Done offline: the queued change, which Undo takes back before it's ever sent
            val queuedChangeId: String? = null,
        ) : AppState()
        data class Error(val error: String) : AppState()
        /**
         * A purchase scan's barcode that no product has and the lookup didn't find ([detail] says
         * why, when it failed): the result offers Create product.
         */
        data class ProductNotFound(val barcode: String, val detail: String? = null) : AppState()
        /**
         * The Create product sheet for [barcode]: [options] once the server's groups, locations
         * and units are in, and [draft] to start from. [saving] while the server makes it;
         * [error] is what went wrong, with the sheet still open. With Gemini, [asking] first: Identify
         * with Gemini or Enter manually. Identifying, [photoPath] is the photo taken, which becomes
         * the product's picture, and [identifying] holds the sheet until Gemini has read it.
         */
        data class CreatingProduct(
            val barcode: String,
            val options: NewProductOptions? = null,
            val draft: ManualProductDraft? = null,
            val saving: Boolean = false,
            val error: String? = null,
            val asking: Boolean = false,
            val photoPath: String? = null,
            val identifying: Boolean = false,
        ) : AppState()
        data class InventoryResult(
            val product: ProductDetails,
            val entries: List<StockEntry>,
            val isOpened: Boolean = false,
            val isPrinting: Boolean = false,
            val isAddingToList: Boolean = false,
            val canOpen: Boolean = false,
            val canPrint: Boolean = false,
            val parentStock: ParentStock? = null,
            // The ungrouped stock rows, for choosing which one to print a label for
            val labelEntries: List<StockEntry> = emptyList()
        ) : AppState()
        data class LinkingChild(val product: ProductDetails, val parentBarcode: String) : AppState()
        data class ChildQuantityPrompt(val product: ProductDetails, val parentBarcode: String, val childBarcode: String) : AppState()
        data class BatchMoveActive(val locationName: String) : AppState()
        data class DoNotBuyWarning(
            val product: ProductDetails,
            val estimatedPrice: Double?,
            val amount: Double,
            val autoPrint: Boolean,
            val scannedBarcode: String?
        ) : AppState()
    }

    private val _state = MutableStateFlow<AppState>(AppState.Idle)
    val state: StateFlow<AppState> = _state

    // One-shot sound cues for the screen to play. Events, not state: a sound
    // must play once per occurrence and never replay on recomposition.
    private val _sounds = MutableSharedFlow<ScanSound>(extraBufferCapacity = 4)
    val sounds: SharedFlow<ScanSound> = _sounds

    private fun playSound(sound: ScanSound) {
        _sounds.tryEmit(sound)
    }

    // Same split as basil-capture's GrocyError.server_side: "Grocy is
    // unreachable" (network failure, 5xx) is not the item's fault, so it gets
    // its own sound, distinct from "Grocy refused this item".
    private fun errorSoundFor(cause: Throwable?): ScanSound = when {
        cause is IOException -> ScanSound.SERVER_ERROR
        cause is GrocyHttpException && cause.code >= 500 -> ScanSound.SERVER_ERROR
        else -> ScanSound.ERROR
    }

    /** Offline: shows that [what] needs a connection, and the caller stops rather than wait for a timeout. */
    private fun offline(what: String): Boolean {
        if (Connectivity.isOnline) return false
        showError(offlineMessage(what), IOException("offline"))
        return true
    }

    private fun showError(message: String, cause: Throwable? = null) {
        _state.value = AppState.Error(message)
        playSound(errorSoundFor(cause))
    }

    private val _currentMode = MutableStateFlow(AppMode.PURCHASE)
    val currentMode: StateFlow<AppMode> = _currentMode

    // Consume's one-off choices, in chips above the modes: Open books an open instead of a consume,
    // Discard a consume as spoiled. Either lasts one scan, then it's plain Consume, as on Basil Web
    private val _nextScan = MutableStateFlow<NextScan?>(null)
    val nextScan: StateFlow<NextScan?> = _nextScan

    fun tapNextScan(tapped: NextScan) {
        _nextScan.value = NextScan.toggle(_nextScan.value, tapped)
    }

    private var lastScanTime = 0L
    private var lastScannedBarcode = ""
    // The due date a scanned GS1 code carried (Gs1Code), booked with the purchase without asking
    private var scannedDue: String? = null
    // The purchase being booked has its GS1 code's date: the result shows it, to change if it's wrong
    private var bookingDueFromCode = false
    private var scannedGtin: String? = null

    companion object {
        const val INVALID_SCAN_MESSAGE = "Not a product code"

        // Grocy's "never due"
        private const val NO_DUE_DATE = "2999-12-31"

        // Scans matching any of these are rejected rather than sent to Grocy.
        // Catches URL QR codes, e.g. the "SmartLabel" codes next to UPCs.
        // Kept in step with basil-capture's DEFAULT_REJECT_PATTERNS.
        private val REJECT_PATTERNS = listOf(
            Regex("^[a-z][a-z0-9+.-]*://", RegexOption.IGNORE_CASE),
            Regex("^www\\.", RegexOption.IGNORE_CASE)
        )

        fun isRejectedScan(barcode: String) = REJECT_PATTERNS.any { it.containsMatchIn(barcode) }
    }


    init {
        viewModelScope.launch {
            try {
                _locations.value = api.getLocations()
                cachedGroups = api.getProductGroups()
            } catch (e: Exception) {
                Log.e("BasilDebug", "Failed to cache locations/groups: ${e.message}")
            }
        }
    }

    fun getCachedLocations() = _locations.value

    /** Reads Grocy's locations again, after Settings added, renamed or deleted one. */
    fun reloadLocations() {
        viewModelScope.launch {
            // A moment for Grocy's write to land before asking again
            kotlinx.coroutines.delay(1_500)
            runCatching { api.getLocations() }
                .onSuccess { _locations.value = it }
                .onFailure { Log.w("BasilDebug", "Couldn't reload locations: ${it.message}") }
        }
    }

    // Device location setting: purchases from this device go there, and consumes come
    // from there when it has enough; null is "Item defaults" (Grocy decides, as before).
    private val _deviceLocationId = MutableStateFlow<Int?>(null)
    val deviceLocationId: StateFlow<Int?> = _deviceLocationId

    fun setDeviceLocationId(id: Int?) {
        _deviceLocationId.value = id
    }

    /**
     * The purchase location, if set and still in Grocy. Fetches the locations if they
     * aren't loaded yet, so the first scan after launch doesn't miss it. A location
     * deleted from Grocy means item defaults.
     */
    private suspend fun deviceLocationName(id: Int): String? {
        if (_locations.value.isEmpty()) runCatching { _locations.value = api.getLocations() }
        return _locations.value.find { it.id == id }?.name
    }

    private suspend fun deviceLocation(): GrocyLocation? {
        val id = _deviceLocationId.value ?: return null
        if (_locations.value.isEmpty()) {
            try {
                _locations.value = api.getLocations()
            } catch (e: Exception) {
                Log.e("BasilDebug", "Couldn't load locations for the purchase location: ${e.message}")
            }
        }
        return _locations.value.find { it.id == id }
    }

    fun setMode(mode: AppMode) {
        _currentMode.value = mode
        _nextScan.value = null
        if (mode != AppMode.BATCH_MOVE) {
            batchMoveLocationId = null
            batchMoveLocationName = null
            resetState()
        }
    }

    fun startBatchMove(locationId: Int, locationName: String) {
        if (offline("Moving stock")) return
        batchMoveLocationId = locationId
        batchMoveLocationName = locationName
        _currentMode.value = AppMode.BATCH_MOVE
        _state.value = AppState.BatchMoveActive(locationName)
    }

    private suspend fun isDoNotBuy(productId: Int): Boolean = try {
        api.isProductFlagged(productId, ProductFlag.DO_NOT_BUY)
    } catch (e: Exception) {
        Log.e("BasilDebug", "Failed to check Do Not Buy: ${e.message}")
        false
    }

    /** Whether a scan now can be kept for the server: buying or using up, from what Basil saved. */
    private fun scansOffline(): Boolean =
        offlineScans != null && (_currentMode.value == AppMode.PURCHASE || _currentMode.value == AppMode.CONSUME)

    fun onBarcodeScanned(scanned: String) {
        // A GS1 QR (Digital Link) or Data Matrix code is looked up by the GTIN inside, on grocy and offline too.
        // Any other web address is still refused below.
        val gs1 = Gs1Code.parse(scanned)
        val barcode = gs1?.gtin ?: scanned
        if (!scansOffline() && offline(if (_currentMode.value == AppMode.BATCH_MOVE) "Moving stock" else "Scanning")) return
        if (_state.value is AppState.Loading) {
            Log.d("BasilDebug", "Scan ignored: App is busy.")
            return
        }

        val currentState = _state.value
        if (currentState is AppState.NeedsDate) {
            _state.value = currentState.copy(scanErrorTrigger = System.currentTimeMillis())
            playSound(ScanSound.ERROR)
            return
        }
        // Making a product by hand: a scan now would lose what's typed
        if (currentState is AppState.CreatingProduct) {
            playSound(ScanSound.ERROR)
            return
        }
        if (currentState is AppState.LinkingChild) {
            if (isRejectedScan(barcode)) {
                Log.d("BasilDebug", "Scan rejected: $barcode")
                showError(INVALID_SCAN_MESSAGE)
                return
            }
            _state.value = AppState.ChildQuantityPrompt(currentState.product, currentState.parentBarcode, barcode)
            return
        }

        val currentTime = System.currentTimeMillis()
        if (barcode == lastScannedBarcode && (currentTime - lastScanTime) < 1500) {
            Log.d("BasilDebug", "Scan ignored: Duplicate debounced.")
            return
        }

        lastScannedBarcode = barcode
        lastScanTime = currentTime

        if (isRejectedScan(barcode)) {
            // e.g. a URL QR code. Never sent to Grocy, but still shown as an
            // error so the scan doesn't look like it went unnoticed.
            Log.d("BasilDebug", "Scan rejected: $barcode")
            showError(INVALID_SCAN_MESSAGE)
            return
        }

        scannedDue = gs1?.due
        scannedGtin = gs1?.gtin
        viewModelScope.launch {
            if (!Connectivity.isOnline) {
                try { scanOffline(barcode) } finally { _nextScan.value = null }
            } else if (_currentMode.value == AppMode.BATCH_MOVE) {
                processBatchMove(barcode)
            } else {
                // Open or Discard was for this one scan
                try { identifyAndProcessBarcode(barcode) } finally { _nextScan.value = null }
            }
        }
    }

    /**
     * The produce codes (9 in front for organic) Grocy already has, with how much is in
     * stock (0 for none): listed first when buying, and all there is to pick from in
     * Consume. Null when Grocy couldn't be asked.
     */
    suspend fun produceInGrocy(): Map<String, Double>? = try {
        api.barcodeAmounts().filterKeys { code ->
            code.all(Char::isDigit) && (code.length == 4 || ProduceCatalog.organicCode(code) != null)
        }
    } catch (ce: kotlinx.coroutines.CancellationException) {
        throw ce
    } catch (e: Exception) {
        Log.w("BasilDebug", "Couldn't read produce in Grocy: ${e.message}")
        null
    }

    /**
     * Produce picked from the PLU list, [amount] of it, done as if its sticker was scanned:
     * [plu] is the barcode. The first time, while buying, the product is made in Grocy
     * ([productName], in Fresh Produce); before that there's nothing to use or count.
     */
    fun scanProduce(plu: String, productName: String, emoji: String, amount: Double) {
        if (!scansOffline() && offline("Scanning")) return
        if (_state.value is AppState.Loading) return
        viewModelScope.launch {
            if (!Connectivity.isOnline) {
                try { scanOffline(plu, amount, productName) } finally { _nextScan.value = null }
                return@launch
            }
            // Open or Discard was for this one scan
            try { scanProduceNow(plu, productName, emoji, amount) } finally { _nextScan.value = null }
        }
    }

    private suspend fun scanProduceNow(plu: String, productName: String, emoji: String, amount: Double) {
        run {
            if (_currentMode.value == AppMode.BATCH_MOVE) {
                processBatchMove(plu)
                return
            }
            _state.value = AppState.Loading("Finding $productName...", showBasil = true)
            var isNew = false
            val known = try {
                api.getProductByBarcode(plu)
            } catch (e: GrocyHttpException) {
                // 400 is Grocy's "no product has that barcode"
                if (e.code != 400) {
                    showError("HTTP ${e.code}: Unable to identify product.", e)
                    return
                }
                null
            } catch (e: Exception) {
                showError("Connection Error: Check your network.", e)
                return
            }
            val response = known ?: run {
                if (_currentMode.value != AppMode.PURCHASE) {
                    showError("$productName isn't on the server yet.\nBuy it first, in Purchase.")
                    return
                }
                val lookup = unknownProducts ?: run {
                    showError("Couldn't add $productName.")
                    return
                }
                _state.value = AppState.Loading("Adding $productName...", showBasil = true)
                lookup.createProduceProduct(plu, productName).onFailure { e ->
                    showError(e.message ?: "Couldn't add $productName.", e)
                    return
                }
                isNew = true
                try {
                    api.getProductByBarcode(plu)
                } catch (e: Exception) {
                    showError("Couldn't find $productName after adding it.", e)
                    return
                }
            }
            var product = response.product
            if (isNew && product.picture_file_name.isNullOrBlank()) {
                // Its emoji for a picture, shown on the result until Grocy has it
                withContext(Dispatchers.IO) { enrichment?.enqueueEmojiPicture(product.id, emoji) }?.let { file ->
                    _pendingPictures.value = _pendingPictures.value + (product.id to file.toURI().toString())
                }
            }
            if (isNew && geminiApiKey != null) {
                // Shelf life and where it's kept; the group stays Fresh Produce
                _state.value = AppState.Loading("Analyzing product...", showGemini = true)
                estimateNewProductDetails(product, keepGroup = true)
                product = try { api.getProductById(product.id).product } catch (e: Exception) { product }
            }
            processFoundProduct(product, response.last_price ?: product.default_price, amount, response.barcode?.id, plu)
        }
    }

    /**
     * A scan while the server can't be reached: the product from what Basil saved last, the
     * purchase or use kept for the server (sent once it's back) and Stock showing it at once.
     * [amount] is how many (a produce pick's); otherwise what the barcode counts for. A barcode
     * Basil never saw needs the server to look up, so it says so.
     */
    private suspend fun scanOffline(barcode: String, amount: Double? = null, name: String? = null) {
        val scans = offlineScans ?: return
        val found = scans.offlineProduct(barcode, gs1 = barcode == scannedGtin) ?: run {
            showError(
                "${com.basil.grocyscanner.ui.components.OFFLINE_MESSAGE_PREFIX}${name ?: "This barcode"} isn't saved on this phone yet. Scan it again once you're back online.",
                IOException("offline"),
            )
            return
        }
        val product = found.product.toScanModel()
        val count = amount ?: found.barcodeAmount
        val countText = if (count % 1.0 == 0.0) count.toInt().toString() else count.toString()
        val next = _nextScan.value
        if (_currentMode.value == AppMode.CONSUME) {
            if (found.stockAmount <= 0.0) {
                showError("None of ${product.name} in stock, as this phone last saw it.")
                return
            }
            val used = minOf(count, found.stockAmount)
            val open = next == NextScan.OPEN
            val spoiled = next == NextScan.DISCARD
            val id = scans.queueScan(product.id, product.name, used, consume = !open, open = open, spoiled = spoiled)
            val left = if (open) found.stockAmount else found.stockAmount - used
            val leftText = if (left % 1.0 == 0.0) left.toInt().toString() else left.toString()
            _state.value = AppState.Success(
                message = when {
                    open -> "Opened · saved offline"
                    spoiled -> "Thrown out · saved offline"
                    else -> "Used · saved offline"
                },
                stockMessage = "$leftText left · sent when you're back online",
                product = product,
                currentStock = left,
                addedAmount = used,
                lastScannedBarcode = barcode,
                wasOpened = open,
                queuedChangeId = id,
            )
        } else {
            val locationId = _deviceLocationId.value
            // A GS1 code's own date goes with it
            val due = scannedDue.also { scannedDue = null }
            val id = scans.queueScan(product.id, product.name, count, consume = false, locationId = locationId, bestBeforeDate = due)
            val now = found.stockAmount + count
            val nowText = if (now % 1.0 == 0.0) now.toInt().toString() else now.toString()
            _state.value = AppState.Success(
                message = "Added $countText · saved offline",
                stockMessage = "$nowText in stock · sent when you're back online",
                lastExpireDate = due,
                product = product,
                currentStock = now,
                addedAmount = count,
                lastScannedBarcode = barcode,
                locationNote = locationId?.let { id -> _locations.value.firstOrNull { it.id == id }?.name }?.let { "Added to $it" },
                queuedChangeId = id,
            )
        }
    }

    /** Takes back a scan made offline, before it's sent; once it has gone, the server has to undo it. */
    fun undoQueuedScan() {
        val success = _state.value as? AppState.Success ?: return
        val id = success.queuedChangeId ?: return
        val scans = offlineScans ?: return
        viewModelScope.launch {
            if (scans.cancelQueuedChange(id)) {
                val before = if (success.wasOpened) success.currentStock
                    else if (_currentMode.value == AppMode.CONSUME) success.currentStock + success.addedAmount
                    else success.currentStock - success.addedAmount
                val text = if (before % 1.0 == 0.0) before.toInt().toString() else before.toString()
                _state.value = success.copy(message = "Undone", stockMessage = "$text in stock", currentStock = before, isUndone = true)
                playSound(ScanSound.UNDONE)
            } else {
                showError("Already sent to the server: undo it from the product's History")
            }
        }
    }

    private suspend fun processBatchMove(barcode: String) {
        val locationId = batchMoveLocationId ?: return
        val locationName = batchMoveLocationName ?: ""
        var currentProduct: ProductDetails? = null
        
        _state.value = AppState.Loading("Moving to $locationName...", showBasil = true)
        try {
            val response = api.getProductByBarcode(barcode)
            val product = response.product
            currentProduct = product

            // Determine how much the barcode is "worth" (e.g. 12 for a multipack)
            val bDetails = fetchBarcodeDetails(barcode)
            val barcodeQuantity = response.barcode?.amount ?: bDetails?.amount ?: 1.0

            // Find the actual current location of the stock that ISN'T the destination
            val stockEntries = api.getStockEntries(product.id)
            
            // Calculate total available to move (anything NOT at the destination)
            val availableOutsideDestination = stockEntries.filter { it.location_id != locationId }
            val totalAvailableToMove = availableOutsideDestination.sumOf { it.amount }

            if (totalAvailableToMove <= 0) {
                showError("No stock found outside of $locationName.")
                return
            }

            // Determine how much to move: the barcode amount, or whatever we have available
            val moveAmount = minOf(barcodeQuantity, totalAvailableToMove)

            // Pick the first source location that has stock
            val sourceEntry = availableOutsideDestination.firstOrNull { it.amount > 0 }
            val sourceLocationId = sourceEntry?.location_id ?: product.location_id

            if (sourceLocationId == null) {
                showError("Unable to determine source location.")
                return
            }

            // Relocate the stock
            api.transferStock(
                product.id,
                GrocyStockTransferRequest(
                    amount = moveAmount,
                    locationIdFrom = sourceLocationId,
                    locationIdTo = locationId
                )
            )

            val sourceLocName = _locations.value.find { it.id == sourceLocationId }?.name ?: "Unknown"
            val amountStr = if (moveAmount % 1.0 == 0.0) moveAmount.toInt().toString() else moveAmount.toString()

            _state.value = AppState.Success(
                message = "Moved!",
                stockMessage = "$amountStr units of ${product.name} moved from $sourceLocName to $locationName",
                product = product,
                lastScannedBarcode = barcode,
                addedAmount = moveAmount
            )
        } catch (e: GrocyHttpException) {
            val errorBody = e.body
            Log.e("BasilDebug", "Transfer HTTP Error ${e.code}: $errorBody")

            if (e.code == 400) {
                showError("Product not found.")
            } else if (e.code == 405) {
                val detail = if (currentProduct?.is_parent == 1) " (Generic product)" else ""
                showError("Move not allowed$detail. Check settings.")
            } else {
                showError("Move failed: HTTP ${e.code}", e)
            }
        } catch (e: Exception) {
            Log.e("BasilDebug", "Transfer failed", e)
            showError("Connection Error: Check your network.", e)
        }
    }

    /**
     * The product with this barcode. A GS1 code's GTIN may be stored in another form (a UPC-A as its 13-digit
     * EAN form, say), so those are tried too; any other scan is looked up only as it is.
     */
    private suspend fun productByBarcode(barcode: String): ProductResponse {
        try {
            return api.getProductByBarcode(barcode)
        } catch (e: GrocyHttpException) {
            if (barcode != scannedGtin || (e.code != 400 && e.code != 404)) throw e
            for (form in Gs1Code.barcodeForms(barcode).drop(1)) {
                try { return api.getProductByBarcode(form) } catch (_: GrocyHttpException) { }
            }
            throw e
        }
    }

    private suspend fun identifyAndProcessBarcode(barcode: String, isRetry: Boolean = false) {
        _state.value = AppState.Loading("Identifying product...", showBasil = true)
        if (!isRetry) delay(150)

        var isNewlyAdded = false
        var currentProduct: ProductDetails? = null
        var knownPrice: Double? = null
        var scanAmount = 1.0
        var barcodeId: Int? = null

        try {
            val response = productByBarcode(barcode)
            currentProduct = response.product
            knownPrice = response.last_price ?: response.product.default_price

            // Grocy usually includes the barcode row; only look it up separately if not
            val bDetails = if (response.barcode?.id == null || response.barcode.amount == null) fetchBarcodeDetails(barcode) else null
            scanAmount = response.barcode?.amount ?: bDetails?.amount ?: 1.0
            barcodeId = response.barcode?.id ?: bDetails?.id
        } catch (e: GrocyHttpException) {
            // No product has it: it may be an item's label (a library book's, say), opened under More
            if (e.code == 400 || e.code == 404) {
                findItem(barcode)?.let { found ->
                    _state.value = AppState.Idle
                    _foundItems.tryEmit(found)
                    return
                }
            }
            if (_currentMode.value == AppMode.INVENTORY || _currentMode.value == AppMode.CONSUME) {
                showError("Product not found.")
                return
            }

            val lookup = unknownProducts?.unknownBarcodeLookup() ?: UnknownBarcodeLookup.GROCY
            if (lookup == UnknownBarcodeLookup.OFF) {
                notFound(barcode, "No product has this barcode.\n(Looking up unknown barcodes is off on the server.)", "Looking up unknown barcodes is off.")
                return
            }
            _state.value = AppState.Loading("Looking up the barcode...", showOff = true)
            var externalLookupError: String? = null
            try {
                lookUpUnknownBarcode(barcode, lookup)
            } catch (ex: Exception) {
                val detail = (ex as? GrocyHttpException)?.body?.take(500)
                Log.w("BasilDebug", "External lookup failed: ${ex.message} $detail")
                if (ex is java.io.IOException) {
                    externalLookupError = "Network error during external lookup."
                } else if (ex is GrocyHttpException) {
                    externalLookupError = "Barcode lookup failed (HTTP ${ex.code})."
                }
            }

            try {
                val newResponse = api.getProductByBarcode(barcode)
                currentProduct = newResponse.product
                knownPrice = newResponse.last_price ?: newResponse.product.default_price
                val bDetails = fetchBarcodeDetails(barcode)
                scanAmount = newResponse.barcode?.amount ?: bDetails?.amount ?: 1.0
                barcodeId = newResponse.barcode?.id ?: bDetails?.id
                isNewlyAdded = true
            } catch (e: GrocyHttpException) {
                if (e.code == 400) {
                    val detail = if (externalLookupError != null) "\n($externalLookupError)" else ""
                    notFound(barcode, "Barcode not recognized.$detail", externalLookupError)
                } else {
                    showError("HTTP ${e.code}: Unable to identify product.", e)
                }
                return
            } catch (e: Exception) {
                showError("Connection error: ${e.message}", e)
                return
            }
        } catch (e: Exception) {
            showError("Connection Error: Check your network.", e)
            return
        }

        currentProduct?.let { product ->
            if (isNewlyAdded) {
                pictureForNewProduct(product)
            } else if (_currentMode.value == AppMode.PURCHASE) {
                pictureForPurchase(product)
            }
            if (isNewlyAdded && geminiApiKey != null) {
                _state.value = AppState.Loading("Analyzing product...", showGemini = true)
                estimateNewProductDetails(product)

                // Re-read it so the group (and so the date rule) and shelf life apply
                val updated = try {
                    api.getProductById(product.id).product
                } catch (e: Exception) {
                    product
                }
                processFoundProduct(updated, knownPrice, scanAmount, barcodeId, barcode)
            } else {
                processFoundProduct(product, knownPrice, scanAmount, barcodeId, barcode)
            }
        }
    }

    /**
     * [barcode] isn't a product and the lookup didn't find it: Create product when this user may
     * make one, otherwise the error as before ([message]). [detail] says why the lookup failed.
     */
    private fun notFound(barcode: String, message: String, detail: String?) {
        if (!ManualProduct.offered(_currentMode.value == AppMode.PURCHASE, createsProducts, unknownProducts != null)) {
            showError(message)
            return
        }
        _state.value = AppState.ProductNotFound(barcode, detail)
        playSound(ScanSound.ERROR)
    }

    /** Gemini fills in a new product's shelf life, and its group when none is picked. */
    val aiFillsNewProducts: Boolean get() = geminiApiKey != null

    /**
     * Create product, from a not-found result: opens the sheet and reads what it picks from. With
     * Gemini, it asks first whether Gemini identifies it from a photo ([identifyNewProduct]) or it's
     * entered by hand ([createManually]), reading the options meanwhile.
     */
    fun startCreateProduct() {
        val notFound = _state.value as? AppState.ProductNotFound ?: return
        val opening = AppState.CreatingProduct(notFound.barcode, asking = geminiApiKey != null)
        _state.value = opening
        viewModelScope.launch { loadNewProductOptions(opening) }
    }

    /** Create product's Enter manually: the sheet, as without Gemini. */
    fun createManually() {
        val creating = _state.value as? AppState.CreatingProduct ?: return
        if (creating.asking) _state.value = creating.copy(asking = false)
    }

    /**
     * Create product's Identify with Gemini, once the photo at [photoPath] is taken: the sheet opens
     * with it as the product's picture, and Gemini reads the product's name, brand, group, location
     * and unit from it (ProductIdentify has the prompt). When Gemini can't tell, the sheet says so and
     * is filled in by hand.
     */
    fun identifyNewProduct(photoPath: String) {
        val creating = _state.value as? AppState.CreatingProduct ?: return
        if (!creating.asking) return
        val access = geminiApiKey ?: return createManually()
        _state.value = creating.copy(asking = false, photoPath = photoPath, identifying = true)
        viewModelScope.launch {
            // The groups, locations and units Gemini picks from, still being read
            val loaded = _state.first { it !is AppState.CreatingProduct || it.barcode != creating.barcode || it.options != null || it.error != null }
                as? AppState.CreatingProduct ?: return@launch
            if (loaded.barcode != creating.barcode) return@launch
            val options = loaded.options
            if (options == null) {
                _state.value = loaded.copy(identifying = false)
                return@launch
            }
            val start = loaded.draft ?: ManualProduct.startingDraft(creating.barcode, options, _deviceLocationId.value)
            val read = try {
                Result.success(identifyFromPhoto(access, photoPath, options, start))
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w("BasilDebug", "Identify with Gemini failed: ${e.message}")
                Result.failure(e)
            }
            val now = _state.value as? AppState.CreatingProduct ?: return@launch
            if (now.barcode != creating.barcode || !now.identifying) return@launch
            _state.value = read.fold(
                onSuccess = { now.copy(draft = it, identifying = false, error = null) },
                onFailure = { e ->
                    val why = (e as? IllegalArgumentException)?.message
                        ?: "Gemini couldn't identify it" + (e.message?.let { ": $it" } ?: "") + "."
                    now.copy(draft = start, identifying = false, error = "$why Fill it in yourself.")
                },
            )
        }
    }

    private suspend fun identifyFromPhoto(
        access: GeminiAccess,
        photoPath: String,
        options: NewProductOptions,
        start: ManualProductDraft,
    ): ManualProductDraft {
        val jpeg = withContext(Dispatchers.IO) {
            com.basil.grocyscanner.work.ProductPictureWorker.shrink(
                java.io.File(photoPath).readBytes(),
                com.basil.grocyscanner.domain.model.ProductIdentify.MAX_PHOTO_EDGE,
            )
        } ?: throw IOException("The photo couldn't be read")
        val reply = GeminiClient.shared.generateText(
            access,
            geminiModelName,
            com.basil.grocyscanner.domain.model.ProductIdentify.buildPrompt(
                groups = options.groups.map { it.name },
                locations = options.locations.map { it.name },
                units = options.units.map { it.name },
            ),
            schema = com.basil.grocyscanner.domain.model.ProductIdentify.SCHEMA,
            attachments = listOf(GeminiAttachment.Inline("image/jpeg", jpeg)),
        )
        return com.basil.grocyscanner.domain.model.ProductIdentify.parse(reply, options, start)
    }

    /** Tries reading the sheet's groups, locations and units again, after it failed. */
    fun retryNewProductOptions() {
        val creating = _state.value as? AppState.CreatingProduct ?: return
        if (creating.options != null) return
        viewModelScope.launch { loadNewProductOptions(creating.copy(error = null)) }
    }

    private suspend fun loadNewProductOptions(creating: AppState.CreatingProduct) {
        _state.value = creating
        val options = try {
            coroutineScope {
                val groups = async { cachedGroups.ifEmpty { api.getProductGroups().also { cachedGroups = it } } }
                val locations = async { _locations.value.ifEmpty { api.getLocations().also { _locations.value = it } } }
                val units = async { api.getQuantityUnits() }
                val rules = async { unknownProducts?.manualProductRules() ?: com.basil.grocyscanner.domain.model.ManualProductRules() }
                NewProductOptions(
                    rules = rules.await(),
                    groups = ManualProduct.sorted(groups.await().map { NewProductChoice(it.id, it.name) }),
                    locations = ManualProduct.sorted(locations.await().map { NewProductChoice(it.id, it.name) }),
                    units = ManualProduct.sorted(units.await()),
                )
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w("BasilDebug", "Couldn't read groups, locations and units: ${e.message}")
            val now = _state.value as? AppState.CreatingProduct ?: return
            if (now.barcode == creating.barcode) _state.value = now.copy(error = "Couldn't read the server's locations and units.")
            return
        }
        val now = _state.value as? AppState.CreatingProduct ?: return
        if (now.barcode != creating.barcode) return
        _state.value = now.copy(
            options = options,
            draft = ManualProduct.startingDraft(creating.barcode, options, _deviceLocationId.value),
            error = null,
        )
    }

    /**
     * The Create product sheet's Create: makes [draft] on the server, with its barcode, then
     * carries on with the purchase as for a product the lookup made: a photo asked for, Gemini's
     * shelf life (and group, when none was picked), then the stock added.
     */
    fun createManualProduct(draft: ManualProductDraft, photoPath: String? = null) {
        val creating = _state.value as? AppState.CreatingProduct ?: return
        if (creating.saving) return
        val maker = unknownProducts ?: return
        ManualProduct.nameError(draft.name)?.let { problem ->
            _state.value = creating.copy(error = problem)
            return
        }
        if (!Connectivity.isOnline) {
            _state.value = creating.copy(error = offlineMessage("Adding products"))
            return
        }
        val clean = ManualProduct.clean(draft.copy(barcode = creating.barcode))
        viewModelScope.launch {
            _state.value = creating.copy(saving = true, error = null)
            maker.createManualProduct(clean).onFailure { e ->
                _state.value = creating.copy(draft = clean, saving = false, error = e.message ?: "Couldn't create the product.")
                playSound(errorSoundFor(e.cause ?: e))
                return@launch
            }
            _state.value = AppState.Loading("Adding ${clean.name}...", showBasil = true)
            val response = try {
                api.getProductByBarcode(clean.barcode)
            } catch (e: Exception) {
                showError("Couldn't find ${clean.name} after creating it.", e)
                return@launch
            }
            var product = response.product
            // The photo taken in the sheet goes up; with none, the photo prompt asks for one
            lookupImageUrl = null
            val queue = enrichment
            if (photoPath != null && queue != null) {
                photoAskedFor.add(product.id)
                queue.enqueueProductPicture(product.id, photoPath = photoPath)
                _pendingPictures.value = _pendingPictures.value + (product.id to java.io.File(photoPath).toURI().toString())
            } else {
                pictureForNewProduct(product)
            }
            if (geminiApiKey != null) {
                _state.value = AppState.Loading("Analyzing product...", showGemini = true)
                estimateNewProductDetails(
                    product,
                    keepGroup = ManualProduct.geminiKeepsGroup(clean),
                    keepLocation = ManualProduct.geminiKeepsLocation(clean),
                )
                product = try { api.getProductById(product.id).product } catch (e: Exception) { product }
            }
            processFoundProduct(
                product,
                response.last_price ?: product.default_price,
                response.barcode?.amount ?: 1.0,
                response.barcode?.id,
                clean.barcode,
            )
        }
    }

    /**
     * Has whoever Settings picked look up [barcode], which Grocy doesn't know: Grocy's
     * barcode lookup plugin or Basil's own sources, either of which creates the product
     * in Grocy when it finds it. Returns the lookup used; OFF does nothing.
     */
    private suspend fun lookUpUnknownBarcode(
        barcode: String,
        lookup: UnknownBarcodeLookup? = null,
    ): UnknownBarcodeLookup {
        val which = lookup ?: unknownProducts?.unknownBarcodeLookup() ?: UnknownBarcodeLookup.GROCY
        lookupImageUrl = null
        when (which) {
            UnknownBarcodeLookup.OFF -> Unit
            UnknownBarcodeLookup.GROCY -> try {
                api.externalBarcodeLookup(barcode, true)
            } catch (ex: Exception) {
                // Only the purchase scan reports why; it passes the lookup in and catches
                if (lookup != null) throw ex
                Log.w("BasilDebug", "External lookup failed: ${ex.message}")
            }
            UnknownBarcodeLookup.BASIL -> {
                val created = unknownProducts?.createProductFromBasilLookup(barcode)
                lookupImageUrl = created?.imageUrl
                Log.d("BasilDebug", "Basil lookup for $barcode created a product: ${created != null}")
            }
        }
        return which
    }

    /**
     * A scan just created [product]. Grocy's own lookup already stored any picture its
     * source had; Basil's lookup hands back a link, which the background queue fetches.
     * With no picture from anywhere, the Scan screen offers to take one.
     */
    private fun pictureForNewProduct(product: ProductDetails) {
        val sourcePicture = lookupImageUrl.also { lookupImageUrl = null }
        if (!product.picture_file_name.isNullOrBlank()) return
        if (sourcePicture != null && enrichment != null) {
            enrichment.enqueueProductPicture(product.id, imageUrl = sourcePicture)
            _pendingPictures.value = _pendingPictures.value + (product.id to sourcePicture)
            return
        }
        askForPhoto(product, isNew = true)
    }

    /**
     * Buying [product], already in Grocy, which still has no picture: the Scan screen offers
     * to take one, as it does for a new product.
     */
    private fun pictureForPurchase(product: ProductDetails) {
        if (!product.picture_file_name.isNullOrBlank()) return
        askForPhoto(product, isNew = false)
    }

    // Once a session per product: a photo just taken may not have reached Grocy yet,
    // and one turned down shouldn't be asked for on every scan
    private val photoAskedFor = mutableSetOf<Int>()

    private fun askForPhoto(product: ProductDetails, isNew: Boolean) {
        if (enrichment == null || !photoAskedFor.add(product.id)) return
        _photoPrompt.value = PhotoPrompt(product.id, product.name, isNew)
    }

    /** The photo for [prompt] is saved at [photoPath]: the background queue sends it to Grocy. */
    fun onProductPhotoTaken(prompt: PhotoPrompt, photoPath: String) {
        if (offline("Adding photos")) return
        _photoPrompt.value = null
        val queue = enrichment ?: return
        queue.enqueueProductPicture(prompt.productId, photoPath = photoPath)
        _pendingPictures.value = _pendingPictures.value + (prompt.productId to java.io.File(photoPath).toURI().toString())
    }

    fun dismissPhotoPrompt() {
        _photoPrompt.value = null
    }

    private suspend fun fetchBarcodeDetails(barcode: String): BarcodeDetails? {
        return try {
            val details = api.getBarcodeDetails("barcode=$barcode")
            details.firstOrNull()
        } catch (e: Exception) {
            Log.e("BasilDebug", "Failed to fetch barcode details: ${e.message}")
            null
        }
    }

    // Returns null when the product has no parent or its siblings have no stock
    private suspend fun fetchParentStock(product: ProductDetails?, ownAmount: Double): ParentStock? {
        val parentId = product?.parent_product_id ?: return null
        return try {
            val parent = api.getProductById(parentId)
            val familyTotal = parent.stock_amount_aggregated ?: parent.stock_amount ?: 0.0
            val others = familyTotal - ownAmount
            if (others > 0.0) ParentStock(parent.product.name, others) else null
        } catch (e: Exception) {
            Log.e("BasilDebug", "Failed to fetch parent stock: ${e.message}")
            null
        }
    }

    // A product just created from this scan has no group yet, and the group
    // decides whether the user must enter a date. So its group, location and
    // shelf life are worked out now, while the user waits. Price and parent
    // still go to the background job.
    private suspend fun estimateNewProductDetails(product: ProductDetails, keepGroup: Boolean = false, keepLocation: Boolean = false) {
        val key = geminiApiKey ?: return
        try {
            val locations = _locations.value.ifEmpty { api.getLocations() }
            val groups = cachedGroups.ifEmpty { api.getProductGroups().also { cachedGroups = it } }
            val prompt = EnrichmentWorker.buildPrompt(
                productName = product.name,
                parent = false,
                placement = true,
                shelfLife = true,
                price = false,
                locationNames = locations.map { it.name },
                groupNames = groups.map { it.name },
                existingParents = emptyList()
            )
            val json = EnrichmentWorker.askGemini(key, geminiModelName, prompt)
            val locationId = locations.find { it.name.equals(json.optString("location"), ignoreCase = true) }?.id
                ?.takeUnless { keepLocation }
            val groupId = groups.find { it.name.equals(json.optString("group"), ignoreCase = true) }?.id
                ?.takeUnless { keepGroup }
            api.updateProduct(product.id, EnrichmentWorker.productDetailsUpdate(json, locationId, groupId))
        } catch (e: Exception) {
            Log.e("BasilDebug", "AI Enrichment Failed: ${e.message}")
        }
    }

    // Shelf life only, for an auto-printed label that needs a date right now
    private suspend fun estimateShelfLifeDays(product: ProductDetails): Int? {
        val key = geminiApiKey ?: return null
        return try {
            val prompt = EnrichmentWorker.buildPrompt(
                productName = product.name, parent = false, placement = false, shelfLife = true, price = false,
                locationNames = emptyList(), groupNames = emptyList(), existingParents = emptyList()
            )
            EnrichmentWorker.askGemini(key, geminiModelName, prompt).optInt("default_best_before_days", 0).takeIf { it > 0 }
        } catch (e: Exception) {
            Log.e("BasilDebug", "Shelf life estimate failed: ${e.message}")
            null
        }
    }

    private suspend fun isAutoPrint(barcodeId: Int?): Boolean {
        if (barcodeId == null) return false
        return try {
            api.isBarcodeAutoPrint(barcodeId)
        } catch (_: Exception) {
            false
        }
    }

    // Hands what a Purchase-mode scan skipped to the same background job
    // shopping mode uses: the price, a date the purchase was booked without,
    // and the parent product.
    private fun queuePurchaseEnrichment(product: ProductDetails, price: Double?, expireDate: String?, stockId: String?, inFreezer: Boolean = false) {
        val scheduler = enrichment ?: return
        if (geminiApiKey == null) return
        val strategy = expirationStrategy(product)
        val needsPrice = price == null || price <= 0.0
        val needsBestBefore = expireDate == null && strategy.isNotEmpty() && strategy != "not_required"
        val needsParent = product.parent_product_id == null && (product.no_own_stock ?: 0) == 0
        if (needsPrice || needsBestBefore || needsParent) {
            scheduler.enqueue(EnrichmentRequest(product.id, isNewProduct = false, needsPrice, needsBestBefore, stockId, inFreezer))
        }
    }

    private fun expirationStrategy(product: ProductDetails): String =
        cachedGroups.find { it.id == product.product_group_id }?.userfields?.expiration_strategy ?: "ai_estimate"

    /**
     * A product's stock, batch by batch, with its label and open actions: what an
     * Inventory scan shows, and the Inventory tab's product sheet.
     */
    private suspend fun loadInventoryResult(product: ProductDetails, quiet: Boolean = false) {
        try {
            if (!quiet) _state.value = AppState.Loading("Checking inventory...", showBasil = true)
            val rawEntries = api.getStockEntries(product.id)
            val canOpen = rawEntries.any { it.open == 0 }
            val canPrint = rawEntries.isNotEmpty()
            val groupedEntries = rawEntries
                .groupBy { if (it.best_before_date.isNullOrBlank()) "2999-12-31" else it.best_before_date }
                .map { mapEntry ->
                    StockEntry(
                        id = mapEntry.value.first().id,
                        amount = mapEntry.value.sumOf { it.amount },
                        best_before_date = mapEntry.key,
                        open = if (mapEntry.value.all { it.open == 1 }) 1 else 0,
                        location_id = mapEntry.value.first().location_id
                    )
                }
                .sortedBy { it.best_before_date }
            val parentStock = fetchParentStock(product, rawEntries.sumOf { it.amount })
            _state.value = AppState.InventoryResult(
                product, groupedEntries, canOpen = canOpen, canPrint = canPrint, parentStock = parentStock,
                labelEntries = rawEntries.sortedWith(labelEntryOrder)
            )
        } catch (e: Exception) {
            showError("Failed to fetch stock entries.", e)
        }
    }

    /** Reloads the open product sheet's batches in place, after its stock changed. */
    fun refreshProductStock(productId: Int) {
        val shown = _state.value as? AppState.InventoryResult ?: return
        if (shown.product.id != productId) return
        viewModelScope.launch {
            try {
                loadInventoryResult(api.getProductById(productId).product, quiet = true)
            } catch (e: Exception) {
                Log.w("ScannerViewModel", "Couldn't refresh product $productId", e)
            }
        }
    }

    /**
     * Gives the stock entries [entryIds] of [productId] a due date ([due]; null for none) and,
     * when given, a new [locationId], then reloads the open product sheet. [onDone] runs once
     * Grocy has them, to refresh lists.
     */
    /** Changes the due date a GS1 code gave the purchase on screen, when it was read wrong. */
    fun changeScannedDue(due: String) {
        val success = _state.value as? AppState.Success ?: return
        val product = success.product ?: return
        val stockId = success.stockId ?: return
        if (offline("Changing stock")) return
        viewModelScope.launch {
            try {
                val entry = api.getStockEntries(product.id).firstOrNull { it.stock_id == stockId } ?: run {
                    showError("That stock entry is gone, so its date can't change.")
                    return@launch
                }
                val update = mutableMapOf<String, Any>("amount" to entry.amount, "open" to (entry.open == 1), "best_before_date" to due)
                entry.purchased_date?.let { update["purchased_date"] = it.take(10) }
                entry.price?.let { update["price"] = it }
                entry.location_id?.let { update["location_id"] = it }
                entry.shopping_location_id?.let { update["shopping_location_id"] = it }
                entry.note?.let { update["note"] = it }
                api.updateStockEntry(entry.id, update)
                (_state.value as? AppState.Success)?.takeIf { it.stockId == stockId }?.let { _state.value = it.copy(lastExpireDate = due) }
            } catch (e: GrocyHttpException) {
                showError("HTTP ${e.code}: Couldn't change the stock entry", e)
            } catch (e: Exception) {
                showError("Connection Error: Couldn't change the stock entry", e)
            }
        }
    }

    fun setDueDate(productId: Int, entryIds: List<Int>, due: LocalDate?, locationId: Int? = null, onDone: () -> Unit = {}) {
        if (offline("Changing stock")) return
        if (entryIds.isEmpty()) return
        viewModelScope.launch {
            try {
                val dueText = due?.format(DateTimeFormatter.ISO_LOCAL_DATE) ?: NO_DUE_DATE
                api.getStockEntries(productId).filter { it.id in entryIds }.forEach { entry ->
                    // Grocy's entry edit wants the entry's other fields restated, as StockEntryFixWorker does
                    val update = mutableMapOf<String, Any>(
                        "amount" to entry.amount,
                        "open" to (entry.open == 1),
                        "best_before_date" to dueText,
                    )
                    entry.purchased_date?.let { update["purchased_date"] = it.take(10) }
                    entry.price?.let { update["price"] = it }
                    (locationId ?: entry.location_id)?.let { update["location_id"] = it }
                    entry.shopping_location_id?.let { update["shopping_location_id"] = it }
                    entry.note?.let { update["note"] = it }
                    api.updateStockEntry(entry.id, update)
                }
                loadInventoryResult(api.getProductById(productId).product, quiet = true)
                onDone()
            } catch (e: GrocyHttpException) {
                showError("HTTP ${e.code}: Couldn't change the stock entry", e)
            } catch (e: Exception) {
                showError("Connection Error: Couldn't change the stock entry", e)
            }
        }
    }

    // ------------------------------------------------------------------ History

    /**
     * A product's stock History (sabourinj/Basil#20): its bookings newest first, one line a transaction, with
     * Undo while one stands. [unit] is the product's stock unit, its name and plural; [undoing] the line on its way.
     */
    data class StockHistoryState(
        val productId: Int,
        val productName: String,
        val loading: Boolean = true,
        val lines: List<com.basil.grocyscanner.domain.model.StockHistoryLine> = emptyList(),
        val users: Map<Int, String> = emptyMap(),
        val unit: Pair<String, String?>? = null,
        val undoing: Int? = null,
        val error: String? = null,
    )

    private val _history = MutableStateFlow<StockHistoryState?>(null)
    val history: StateFlow<StockHistoryState?> = _history.asStateFlow()

    fun openStockHistory(product: ProductDetails) {
        if (offline("Showing stock history")) return
        _history.value = StockHistoryState(product.id, product.name)
        viewModelScope.launch {
            try {
                val (bookings, users, units) = coroutineScope {
                    val bookings = async { api.stockBookings(product.id) }
                    val users = async { api.userNames() }
                    val units = async { runCatching { api.unitNames() }.getOrDefault(emptyMap()) }
                    Triple(bookings.await(), users.await(), units.await())
                }
                _history.update {
                    it?.takeIf { h -> h.productId == product.id }?.copy(
                        loading = false,
                        lines = com.basil.grocyscanner.domain.model.StockHistory.lines(bookings),
                        users = users,
                        unit = product.qu_id_stock?.let(units::get),
                    )
                }
            } catch (e: Exception) {
                Log.w("ScannerViewModel", "Couldn't load the stock history of ${product.id}", e)
                _history.update { it?.copy(loading = false, error = "Couldn't load the history from the server.") }
            }
        }
    }

    fun closeStockHistory() {
        _history.value = null
    }

    /** Takes back [line]'s transaction, then reloads the history and the open sheet. [onDone] refreshes the lists. */
    fun undoStockLine(line: com.basil.grocyscanner.domain.model.StockHistoryLine, onDone: () -> Unit = {}) {
        val shown = _history.value ?: return
        if (shown.undoing != null || offline("Changing stock")) return
        _history.update { it?.copy(undoing = line.id, error = null) }
        viewModelScope.launch {
            try {
                api.undoStock(line.transactionId, line.id)
                playSound(ScanSound.UNDONE)
                val lines = com.basil.grocyscanner.domain.model.StockHistory.lines(api.stockBookings(shown.productId))
                _history.update { it?.copy(lines = lines, undoing = null) }
                refreshProductStock(shown.productId)
                onDone()
            } catch (e: GrocyHttpException) {
                val text = if (e.code == 400 && e.body.contains("undone", ignoreCase = true)) "Already undone"
                    else com.basil.grocyscanner.data.remote.GrocyClientFactory.extractErrorMessage(e.body) ?: "HTTP ${e.code}: Undo failed"
                _history.update { it?.copy(undoing = null, error = text) }
                playSound(errorSoundFor(e))
            } catch (e: Exception) {
                _history.update { it?.copy(undoing = null, error = "Connection Error: Undo failed") }
                playSound(errorSoundFor(e))
            }
        }
    }

    /** The Inventory tab's product sheet, for a product picked from the list. */
    fun showProductStock(productId: Int) {
        if (offline("Looking up products")) return
        viewModelScope.launch {
            _state.value = AppState.Loading("Checking inventory...", showBasil = true)
            try {
                loadInventoryResult(api.getProductById(productId).product)
            } catch (e: Exception) {
                showError("Couldn't load this product from the server.", e)
            }
        }
    }

    /** The Inventory tab's scan-to-search: the product with this barcode, any of its barcodes. */
    fun showProductStockByBarcode(scanned: String) {
        val barcode = Gs1Code.barcodeOf(scanned)
        if (offline("Looking up products")) return
        viewModelScope.launch {
            _state.value = AppState.Loading("Looking up $barcode...", showBasil = true)
            try {
                loadInventoryResult(api.getProductByBarcode(barcode).product)
            } catch (e: Exception) {
                val notFound = (e as? GrocyHttpException)?.code in listOf(400, 404)
                showError(if (notFound) "No product has barcode $barcode." else "Couldn't look up $barcode on the server.", e)
            }
        }
    }

    private suspend fun processFoundProduct(product: ProductDetails, knownPrice: Double? = null, amount: Double = 1.0, barcodeId: Int? = null, scannedBarcode: String? = null) {
        when (_currentMode.value) {
            AppMode.INVENTORY -> loadInventoryResult(product)
            AppMode.CONSUME -> consumeScanned(product, amount, scannedBarcode)
            AppMode.PURCHASE -> {
                // Both lookups at once rather than one after the other
                val (doNotBuy, autoPrint) = coroutineScope {
                    val dnb = async { isDoNotBuy(product.id) }
                    val ap = async { isAutoPrint(barcodeId) }
                    dnb.await() to ap.await()
                }
                if (doNotBuy) {
                    _state.value = AppState.DoNotBuyWarning(
                        product = product,
                        estimatedPrice = knownPrice,
                        amount = amount,
                        autoPrint = autoPrint,
                        scannedBarcode = scannedBarcode
                    )
                    return
                }
                continuePurchaseProcessing(product, knownPrice, amount, autoPrint, scannedBarcode)
            }
            AppMode.BATCH_MOVE -> {
                // Handled directly in onBarcodeScanned/processBatchMove
            }
        }
    }

    fun proceedAfterDoNotBuyWarning(product: ProductDetails, estimatedPrice: Double?, amount: Double, autoPrint: Boolean, scannedBarcode: String?) {
        viewModelScope.launch {
            continuePurchaseProcessing(product, estimatedPrice, amount, autoPrint, scannedBarcode)
        }
    }

    // Only what has to be settled at scan time happens here: whether the user
    // must enter a date, and the date a label printed right now needs. The
    // price is never waited on; the background job fills it in afterwards.
    private suspend fun continuePurchaseProcessing(product: ProductDetails, knownPrice: Double? = null, amount: Double = 1.0, autoPrint: Boolean = false, scannedBarcode: String? = null) {
        val price = knownPrice?.takeIf { it > 0.0 }
        // Going into a freezer (Device location setting) uses the frozen shelf life
        val shelfLife = DeviceLocation.forPurchase(product, deviceLocation()).shelfLifeDays

        // A GS1 code's own date (expiry, else best before, else sell by) is booked as it is, with no prompt (nor
        // #45's read-or-type choice): the result shows it, and tapping it changes it
        scannedDue?.let { due ->
            scannedDue = null
            bookingDueFromCode = true
            confirmAction(product.id, amount, due, price, autoPrint, scannedBarcode)
            return
        }
        when (expirationStrategy(product)) {
            "user_entry" -> {
                _state.value = AppState.NeedsDate(product, price, amount, autoPrint, shelfLifeDays = shelfLife)
            }
            "ai_estimate" -> {
                var days: Int? = shelfLife.takeIf { it > 0 }
                if (days == null && autoPrint && geminiApiKey != null) {
                    // The label goes out now, so its date can't wait for the background job.
                    _state.value = AppState.Loading("Estimating shelf life...", showGemini = true)
                    days = estimateShelfLifeDays(product)
                }
                // No shelf life yet: book without a date and let the background job set it
                val date = days?.let { LocalDate.now().plusDays(it.toLong()).format(DateTimeFormatter.ISO_LOCAL_DATE) }
                confirmAction(product.id, amount, date, price, autoPrint, scannedBarcode)
            }
            "not_required", "" -> {
                confirmAction(product.id, amount, null, price, autoPrint, scannedBarcode)
            }
        }
    }

    fun confirmAction(
        productId: Int,
        amount: Double,
        expireDate: String?,
        price: Double?,
        autoPrint: Boolean = false,
        scannedBarcode: String? = null,
        // Consume from this one stock entry (a weighed product's label), its weight unit for the result
        stockEntryId: String? = null,
        unitShort: String? = null,
    ) {
        val dueFromCode = bookingDueFromCode.also { bookingDueFromCode = false }
        if (offline("Changing stock")) return
        if (isProcessingAction) return
        isProcessingAction = true

        // Read now: the scan that brought this here resets it when it ends
        val once = if (_currentMode.value == AppMode.CONSUME) _nextScan.value else null
        val opening = once == NextScan.OPEN
        val discarding = once == NextScan.DISCARD
        viewModelScope.launch {
            _state.value = AppState.Loading(
                when {
                    _currentMode.value == AppMode.PURCHASE -> "Adding stock..."
                    opening -> "Opening..."
                    discarding -> "Discarding..."
                    else -> "Consuming stock..."
                },
                showBasil = true,
            )
            var lastStockUuid: String? = null
            var consumeTransactionId: String? = null
            var consumedFrom: String? = null
            // Purchases go to the device's purchase location when one is set
            val target = if (_currentMode.value == AppMode.PURCHASE) deviceLocation() else null

            try {
                if (_currentMode.value == AppMode.PURCHASE) {
                    val result = api.addStock(productId, GrocyStockAddRequest(amount, bestBeforeDate = expireDate, price = price, locationId = target?.id))
                    lastStockUuid = result.firstOrNull()?.stockId
                    listMayHaveChanged()
                } else if (opening) {
                    val result = api.openStock(productId, GrocyStockOpenRequest(amount))
                    consumeTransactionId = result.firstNotNullOfOrNull { it.transactionId }
                } else {
                    // Device location set: take it from there when there's enough there,
                    // otherwise let Grocy choose as usual (for the whole amount)
                    // One entry named by its label comes from where that entry is
                    val deviceId = _deviceLocationId.value.takeIf { stockEntryId == null }
                    val fromId = deviceId?.let { id ->
                        try {
                            DeviceLocation.forConsume(api.getStockEntries(productId), id, amount)
                        } catch (e: Exception) {
                            Log.e("BasilDebug", "Couldn't check stock at the device location: ${e.message}")
                            null
                        }
                    }
                    val result = api.consumeStock(productId, GrocyStockConsumeRequest(amount, spoiled = discarding, locationId = fromId, stockEntryId = stockEntryId))
                    // No id means no Undo button, rather than a button that can't work.
                    consumeTransactionId = result.firstNotNullOfOrNull { it.transactionId }
                    if (deviceId != null) {
                        // Say where it actually came from, especially when it wasn't here
                        val usedId = fromId ?: result.firstNotNullOfOrNull { it.locationId }
                        consumedFrom = usedId?.let { id -> deviceLocationName(id) }
                    }
                }

                val updatedData = api.getProductById(productId)
                val remaining = updatedData.stock_amount ?: 0.0
                val stockStr = if (remaining % 1.0 == 0.0) remaining.toInt().toString() else remaining.toString()
                val parentStock = fetchParentStock(updatedData.product, remaining)
                // A leftover's result offers nothing more to do; the last of one takes
                // its product with it, quietly (and so no Undo)
                val leftover = _currentMode.value == AppMode.CONSUME && !opening && isLeftover(productId)
                if (leftover && remaining <= 0.0 && deleteLeftover(productId)) {
                    consumeTransactionId = null
                }

                val placement = DeviceLocation.forPurchase(updatedData.product, target)
                if (_currentMode.value == AppMode.PURCHASE) {
                    queuePurchaseEnrichment(updatedData.product, price, expireDate, lastStockUuid, placement.inFreezer)
                }

                _state.value = AppState.Success(
                    // The card shows the product's name instead; an open says so under it
                    message = when {
                        opening -> "Opened"
                        discarding -> "Discarded"
                        else -> ""
                    },
                    stockMessage = "${if (_currentMode.value == AppMode.PURCHASE) "New stock level" else "Remaining stock"}: $stockStr",
                    product = updatedData.product,
                    currentStock = remaining,
                    stockId = lastStockUuid,
                    addedAmount = if (_currentMode.value == AppMode.PURCHASE || stockEntryId != null) amount else 1.0,
                    lastScannedBarcode = scannedBarcode,
                    lastPrice = price,
                    lastExpireDate = expireDate,
                    dueFromCode = dueFromCode,
                    parentStock = parentStock,
                    transactionId = consumeTransactionId,
                    locationNote = target?.let { "Added to ${it.name}" } ?: consumedFrom?.let { "From $it" },
                    freezeWarning = placement.freezeWarning,
                    isLeftover = leftover,
                    wasOpened = opening,
                    consumedEntryId = stockEntryId.takeIf { !opening },
                    unitShort = unitShort,
                )

                if (autoPrint && _currentMode.value == AppMode.PURCHASE) {
                    performQuickAction(productId, "print", lastStockUuid, amount, announce = true)
                }

            } catch (e: GrocyHttpException) {
                if (_currentMode.value == AppMode.CONSUME && e.code == 400) {
                    showError(if (opening) "No unopened stock to open!" else "No stock found to consume!")
                } else {
                    showError("HTTP ${e.code}: Action failed", e)
                }
            } catch (e: Exception) {
                showError("Connection Error: Action failed", e)
            } finally {
                isProcessingAction = false
            }

        }
    }

    /**
     * Purchase mode: after scanning one, set how many identical items were
     * bought. Changes the amount on the stock entry just added rather than
     * adding entries, so the background price/date fix and label printing
     * still find a single entry.
     */
    fun setPurchaseQuantity(stockId: String, total: Double) {
        if (offline("Changing stock")) return
        val success = _state.value as? AppState.Success ?: return
        // A scan since the prompt opened moved on to something else
        if (success.stockId != stockId || total <= 0.0 || total == success.addedAmount) return
        val product = success.product ?: return
        if (isProcessingAction) return
        isProcessingAction = true

        viewModelScope.launch {
            _state.value = AppState.Loading("Updating quantity...", showBasil = true)
            try {
                val entry = api.getStockEntries(product.id).find { it.stock_id == stockId }
                if (entry == null) {
                    // Consumed or undone elsewhere in the meantime
                    showError("That stock entry is gone, so its quantity can't change.")
                    return@launch
                }
                val newAmount = entry.amount + (total - success.addedAmount)
                if (newAmount <= 0.0) {
                    showError("Some of this purchase is already used, so it can't go that low.")
                    return@launch
                }
                // Grocy's entry edit wants the entry's other fields restated, as StockEntryFixWorker does
                val update = mutableMapOf<String, Any>(
                    "amount" to newAmount,
                    "open" to (entry.open == 1)
                )
                entry.purchased_date?.let { update["purchased_date"] = it.take(10) }
                entry.best_before_date?.let { update["best_before_date"] = it }
                entry.price?.let { update["price"] = it }
                entry.location_id?.let { update["location_id"] = it }
                entry.shopping_location_id?.let { update["shopping_location_id"] = it }
                entry.note?.let { update["note"] = it }
                api.updateStockEntry(entry.id, update)

                val updatedData = api.getProductById(product.id)
                val remaining = updatedData.stock_amount ?: 0.0
                val stockStr = if (remaining % 1.0 == 0.0) remaining.toInt().toString() else remaining.toString()
                _state.value = success.copy(
                    stockMessage = "New stock level: $stockStr",
                    product = updatedData.product,
                    currentStock = remaining,
                    addedAmount = total,
                    parentStock = fetchParentStock(updatedData.product, remaining),
                    isPrinting = false
                )
            } catch (e: GrocyHttpException) {
                showError("HTTP ${e.code}: Quantity change failed", e)
            } catch (e: Exception) {
                showError("Connection Error: Quantity change failed", e)
            } finally {
                isProcessingAction = false
            }
        }
    }

    // The server's units, read once, to tell a weighed product (ounces, pounds...) from one counted in pieces
    private var unitsCache: List<NewProductChoice>? = null

    /** The weight unit [product] is stocked in; null when it's counted in pieces, or the server can't say. */
    private suspend fun stockWeight(product: ProductDetails): com.basil.grocyscanner.domain.model.WeightUnit? {
        val unitId = product.qu_id_stock ?: return null
        val units = unitsCache ?: runCatching { api.getQuantityUnits() }.getOrNull()?.also { unitsCache = it } ?: return null
        val unit = units.firstOrNull { it.id == unitId } ?: return null
        return com.basil.grocyscanner.domain.model.Weights.unitOf(unit.name, unit.plural)
    }

    /**
     * A Consume scan of [product]: its own stock entry label ([scannedBarcode] names one entry) uses
     * up that entry's whole remaining amount when the product is weighed (a 19.2 oz tenderloin), which
     * the result can change; otherwise [amount], as before. Open still opens one.
     */
    private suspend fun consumeScanned(product: ProductDetails, amount: Double, scannedBarcode: String?) {
        val entryStockId = com.basil.grocyscanner.domain.model.Weights.stockEntryId(scannedBarcode)
        if (entryStockId == null || _nextScan.value == NextScan.OPEN) {
            confirmAction(product.id, amount, null, null)
            return
        }
        val weight = stockWeight(product)
        if (weight == null) {
            confirmAction(product.id, amount, null, null)
            return
        }
        val entry = runCatching { api.getStockEntries(product.id) }.getOrNull()?.firstOrNull { it.stock_id == entryStockId }
        if (entry == null) {
            // Used up or gone: Grocy says what's wrong, as for any consume
            confirmAction(product.id, amount, null, null)
            return
        }
        val whole = com.basil.grocyscanner.domain.model.Weights.consumeAmount(weighed = true, entryLabel = true, entryAmount = entry.amount)
        confirmAction(product.id, whole, null, null, stockEntryId = entryStockId, unitShort = weight.short)
    }

    /**
     * Changes how much of the stock entry a weighed label scan used up, to [total]: the consume is
     * undone and booked again from the same entry, so its Undo still undoes all of it.
     */
    fun setConsumedAmount(total: Double) {
        if (offline("Changing stock")) return
        val success = _state.value as? AppState.Success ?: return
        val entryId = success.consumedEntryId ?: return
        val transactionId = success.transactionId ?: return
        val product = success.product ?: return
        if (total <= 0.0 || total == success.addedAmount || isProcessingAction) return
        isProcessingAction = true
        viewModelScope.launch {
            _state.value = AppState.Loading("Updating amount...", showBasil = true)
            try {
                api.undoTransaction(transactionId)
                val result = api.consumeStock(product.id, GrocyStockConsumeRequest(total, spoiled = success.message == "Discarded", stockEntryId = entryId))
                val updated = api.getProductById(product.id)
                val remaining = updated.stock_amount ?: 0.0
                val stockStr = if (remaining % 1.0 == 0.0) remaining.toInt().toString() else remaining.toString()
                _state.value = success.copy(
                    stockMessage = "Remaining stock: $stockStr",
                    product = updated.product,
                    currentStock = remaining,
                    addedAmount = total,
                    transactionId = result.firstNotNullOfOrNull { it.transactionId },
                    parentStock = fetchParentStock(updated.product, remaining),
                )
            } catch (e: GrocyHttpException) {
                showError(if (e.code == 400) "There isn't that much left in it, so none was used." else "HTTP ${e.code}: Amount change failed", e)
            } catch (e: Exception) {
                showError("Connection Error: Amount change failed", e)
            } finally {
                isProcessingAction = false
            }
        }
    }

    fun undoConsume() {
        if (offline("Changing stock")) return
        val success = _state.value as? AppState.Success ?: return
        val transactionId = success.transactionId ?: return
        val product = success.product ?: return
        if (isProcessingAction) return
        isProcessingAction = true

        viewModelScope.launch {
            _state.value = AppState.Loading("Undoing...", showBasil = true)
            try {
                api.undoTransaction(transactionId)

                val updatedData = api.getProductById(product.id)
                val remaining = updatedData.stock_amount ?: 0.0
                val stockStr = if (remaining % 1.0 == 0.0) remaining.toInt().toString() else remaining.toString()

                _state.value = AppState.Success(
                    message = "Undone",
                    stockMessage = "Remaining stock: $stockStr",
                    product = updatedData.product,
                    currentStock = remaining,
                    parentStock = fetchParentStock(updatedData.product, remaining),
                    isUndone = true
                )
                playSound(ScanSound.UNDONE)
            } catch (e: GrocyHttpException) {
                val body = e.body
                showError(
                    if (e.code == 400 && body.contains("undone", ignoreCase = true)) "Already undone"
                    else "HTTP ${e.code}: Undo failed",
                    e
                )
            } catch (e: Exception) {
                showError("Connection Error: Undo failed", e)
            } finally {
                isProcessingAction = false
            }
        }
    }

    // Grocy prints a stock entry label by the row's numeric id, but a booking
    // only hands back the entry's stock_id UUID, so look the row up. Grocy
    // sends the row with the label, which is where the purchased and opened
    // dates come from.
    //
    // Opened entries come first: once something's opened, the label worth
    // printing is the one with its opened and discard dates. Opening part of
    // an entry splits it into rows sharing one stock_id, so that applies
    // there too. With no stock_id, it's the opened entry, else the sealed one
    // that goes off soonest.
    private suspend fun resolveLabelEntry(productId: Int, stockId: String?): StockEntry? {
        val entries = api.getStockEntries(productId).sortedWith(labelEntryOrder)
        if (stockId != null) {
            entries.firstOrNull { it.stock_id == stockId }?.let { return it }
        }
        return entries.firstOrNull()
    }

    // Opened first, then by due date
    private val labelEntryOrder = compareBy<StockEntry>(
        { if (it.open == 1) 0 else 1 },
        { it.best_before_date?.takeIf { d -> d.isNotBlank() } ?: "2999-12-31" }
    )

    // Inventory mode's print: one label for the stock entry the user picked,
    // or the product label (no dates) when entryId is null.
    fun printInventoryLabel(productId: Int, entryId: Int?) {
        if (offline("Printing labels")) return
        viewModelScope.launch {
            (_state.value as? AppState.InventoryResult)?.let { _state.value = it.copy(isPrinting = true) }
            try {
                if (entryId != null) api.printStockLabel(entryId) else api.printLabel(productId)
            } catch (e: Exception) {
                showError("Connection Error: Print failed", e)
            }
        }
    }

    // Inventory mode's open: one of the stock entry the user picked (by its
    // stock_id), or whichever Grocy picks when stockId is null.
    fun openInventoryEntry(productId: Int, stockId: String?) {
        if (offline("Changing stock")) return
        viewModelScope.launch {
            try {
                api.openStock(productId, GrocyStockOpenRequest(stockEntryId = stockId))
                (_state.value as? AppState.InventoryResult)?.let { refreshInventoryAfterOpen(it, productId) }
            } catch (e: Exception) {
                showError("Connection Error: Open failed", e)
            }
        }
    }

    private suspend fun refreshInventoryAfterOpen(currentState: AppState.InventoryResult, productId: Int) {
        val rawEntries = api.getStockEntries(productId)
        val canOpen = rawEntries.any { it.open == 0 }
        val groupedEntries = rawEntries
            .groupBy { if (it.best_before_date.isNullOrBlank()) "2999-12-31" else it.best_before_date }
            .map { mapEntry ->
                StockEntry(
                    id = mapEntry.value.first().id,
                    amount = mapEntry.value.sumOf { it.amount },
                    best_before_date = mapEntry.key,
                    open = if (mapEntry.value.all { it.open == 1 }) 1 else 0,
                    location_id = mapEntry.value.first().location_id
                )
            }
            .sortedBy { it.best_before_date }
        _state.value = currentState.copy(
            entries = groupedEntries, isOpened = true, canOpen = canOpen,
            labelEntries = rawEntries.sortedWith(labelEntryOrder)
        )
    }

    // announce: play the "printed" sound as printing starts. Used for the
    // purchase auto-print, which happens without the user tapping anything.
    /** Whether [productId] is a leftover (Basil flags them); false when the server can't say. */
    private suspend fun isLeftover(productId: Int): Boolean = try {
        api.isProductFlagged(productId, ProductFlag.LEFTOVER)
    } catch (e: Exception) {
        Log.w("BasilDebug", "Couldn't check whether $productId is a leftover: ${e.message}")
        false
    }

    /** Deletes a finished leftover's product; true when it did. */
    private suspend fun deleteLeftover(productId: Int): Boolean = try {
        api.deleteProduct(productId).isSuccessful.also {
            Log.d("BasilDebug", "Leftover $productId finished; deleted: $it")
        }
    } catch (e: Exception) {
        Log.w("BasilDebug", "Couldn't delete a finished leftover: ${e.message}")
        false
    }

    fun performQuickAction(productId: Int, action: String, stockId: String? = null, amount: Double = 1.0, announce: Boolean = false) {
        if (offline("This")) return
        viewModelScope.launch {
            try {
                when(action) {
                    "shopping_list" -> {
                        val currentState = _state.value
                        if (currentState is AppState.Success) {
                            _state.value = currentState.copy(isAddingToList = true)
                        } else if (currentState is AppState.InventoryResult) {
                            _state.value = currentState.copy(isAddingToList = true)
                        }
                        api.addToShoppingList(productId)
                    }
                    "open" -> {
                        api.openStock(productId, GrocyStockOpenRequest())
                        val currentState = _state.value
                        if (currentState is AppState.Success) {
                            _state.value = currentState.copy(isOpened = true)
                        } else if (currentState is AppState.InventoryResult) {
                            refreshInventoryAfterOpen(currentState, productId)
                        }
                    }
                    "print" -> {
                        val successState = _state.value as? AppState.Success
                        if (successState != null) {
                            _state.value = successState.copy(isPrinting = true)
                        } else {
                            val inventoryState = _state.value as? AppState.InventoryResult
                            if (inventoryState != null) {
                                _state.value = inventoryState.copy(isPrinting = true)
                            }
                        }
                        // With the pulsing print button, not after the label
                        // requests return. A failed print still follows with
                        // the error sound.
                        if (announce) playSound(ScanSound.PRINTED)

                        // A stock entry label carries the dates; a product label doesn't.
                        val entry = try {
                            resolveLabelEntry(productId, stockId)
                        } catch (e: Exception) {
                            Log.w("BasilDebug", "Couldn't look up the stock entry to print: ${e.message}")
                            null
                        }
                        val entryId = entry?.id
                        // One per unit bought, but an opened item gets just its own label
                        val printCount = when {
                            entry?.open == 1 -> 1
                            amount > 0 -> Math.ceil(amount).toInt()
                            else -> 1
                        }

                        repeat(printCount) {
                            try {
                                if (entryId != null) {
                                    api.printStockLabel(entryId)
                                } else {
                                    api.printLabel(productId)
                                }
                            } catch (e: Exception) {
                                Log.w("BasilDebug", "Specific label print failed, falling back to product label: ${e.message}")
                                api.printLabel(productId)
                            }
                            delay(100) // Small delay between repeat prints
                        }
                    }
                    "do_not_buy" -> {
                        // A column on Basil Server; a checkbox userfield on grocy (made in MainActivity)
                        api.setProductFlag(productId, ProductFlag.DO_NOT_BUY, true)
                        val successState = _state.value as? AppState.Success
                        if (successState != null) {
                            _state.value = successState.copy(isDoNotBuySet = true)
                        }
                    }
                }
            } catch (e: Exception) {
                showError("Connection Error: Quick action failed", e)
            }
        }
    }

    fun startLinkingChild(product: ProductDetails, parentBarcode: String) {
        _state.value = AppState.LinkingChild(product, parentBarcode)
    }

    fun confirmChildLink(productId: Int, parentBarcode: String, childBarcode: String, quantity: Double) {
        if (offline("Linking barcodes")) return
        val currentSuccess = _state.value as? AppState.Success
        val previousAddedAmount = currentSuccess?.addedAmount ?: 1.0
        val previousPrice = currentSuccess?.lastPrice
        val previousExpire = currentSuccess?.lastExpireDate

        viewModelScope.launch {
            _state.value = AppState.Loading("Linking barcodes...")
            try {
                // 1. Link child barcode
                val childDetails = fetchBarcodeDetails(childBarcode)
                if (childDetails == null) {
                    api.addBarcode(GrocyCreateBarcodeRequest(productId = productId, barcode = childBarcode, amount = 1.0))
                } else if (childDetails.product_id != productId) {
                    api.updateBarcode(childDetails.id!!, mapOf("product_id" to productId, "amount" to 1.0, "barcode" to childBarcode))
                }
                
                // 2. Update parent barcode
                val parentDetails = fetchBarcodeDetails(parentBarcode)
                if (parentDetails != null && parentDetails.id != null) {
                    api.updateBarcode(parentDetails.id, mapOf("amount" to quantity, "barcode" to parentBarcode, "product_id" to productId))
                }

                // 3. Stock Correction: Add the remaining items (Total - What we already added)
                val extraToAdd = quantity - previousAddedAmount
                if (extraToAdd > 0) {
                    api.addStock(productId, GrocyStockAddRequest(extraToAdd, bestBeforeDate = previousExpire, price = previousPrice, locationId = deviceLocation()?.id))
                    listMayHaveChanged()
                }

                // 4. Final Success State
                val updatedData = api.getProductById(productId)
                val remaining = updatedData.stock_amount ?: 0.0
                val stockStr = if (remaining % 1.0 == 0.0) remaining.toInt().toString() else remaining.toString()

                _state.value = AppState.Success(
                    message = "Linking Successful!",
                    stockMessage = "Updated stock: $stockStr",
                    product = updatedData.product,
                    currentStock = remaining,
                    addedAmount = quantity,
                    lastScannedBarcode = parentBarcode
                )

            } catch (e: Exception) {
                Log.e("BasilDebug", "Linking failed", e)
                showError("Connection Error: Linking failed", e)
            }
        }
    }

    fun resetState() {
        val currentLocName = batchMoveLocationName
        if (_currentMode.value == AppMode.BATCH_MOVE && currentLocName != null) {
            _state.value = AppState.BatchMoveActive(currentLocName)
        } else {
            _state.value = AppState.Idle
        }
    }
}
