package com.basil.grocyscanner.ui.scan

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import androidx.compose.ui.focus.onFocusChanged
import com.basil.grocyscanner.ui.components.clearFocusOnKeyboardClose
import com.basil.grocyscanner.ui.components.clearFocusOnTap
import androidx.compose.foundation.border
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.filled.Delete
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import com.basil.grocyscanner.ui.components.isOfflineMessage
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoveDown
import androidx.compose.material.icons.filled.NoPhotography
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.RemoveShoppingCart
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.ShoppingCartCheckout
import androidx.compose.material.icons.filled.LocalDining
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.WarningAmber
import com.basil.grocyscanner.ui.components.StockIcons
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import com.basil.grocyscanner.R
import com.basil.grocyscanner.data.ProductDetails
import com.basil.grocyscanner.ui.ChildQuantityPrompt
import com.basil.grocyscanner.ui.DoNotBuyWarningDialog
import com.basil.grocyscanner.ui.ExpirationDatePrompt
import com.basil.grocyscanner.ui.InventoryResultView
import com.basil.grocyscanner.ui.ParentStockBadge
import com.basil.grocyscanner.ui.ProductImage
import com.basil.grocyscanner.ui.QuantityPrompt
import com.basil.grocyscanner.ui.ScanSounds
import com.basil.grocyscanner.ui.ScreenLayout
import com.basil.grocyscanner.ui.rememberCameraPermission
import com.basil.grocyscanner.ui.theme.BasilDanger
import com.basil.grocyscanner.ui.theme.BasilAccent
import com.basil.grocyscanner.viewmodel.AppMode
import com.basil.grocyscanner.viewmodel.NextScan
import com.basil.grocyscanner.viewmodel.ScannerViewModel
import com.basil.grocyscanner.viewmodel.ScannerViewModel.AppState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import com.basil.grocyscanner.ui.components.ActionPill
import com.basil.grocyscanner.ui.components.LeafFlutter
import com.basil.grocyscanner.ui.theme.BasilInk
import com.basil.grocyscanner.ui.theme.BasilOnDanger
import com.basil.grocyscanner.ui.theme.LocalBasilPalette
import com.basil.grocyscanner.ui.theme.DarkBasilPalette
import com.basil.grocyscanner.ui.theme.BasilPalette
import androidx.compose.runtime.ReadOnlyComposable

private val ConsumeAmber: Color @Composable @ReadOnlyComposable get() = LocalBasilPalette.current.consume
private val InventoryBlue: Color @Composable @ReadOnlyComposable get() = LocalBasilPalette.current.inventory
private val TransferLavender: Color @Composable @ReadOnlyComposable get() = LocalBasilPalette.current.transfer

/**
 * The colour of each mode: the reticle, the selected mode and its result. Over the
 * camera's picture, which is dark whatever the theme, pass [DarkBasilPalette].
 */
@Composable
@ReadOnlyComposable
private fun AppMode.accent(palette: BasilPalette = LocalBasilPalette.current): Color = when (this) {
    AppMode.PURCHASE -> palette.accent
    AppMode.CONSUME -> palette.consume
    AppMode.INVENTORY -> palette.inventory
    AppMode.BATCH_MOVE -> palette.transfer
}

/** With no scan for this long the camera rests, to save battery; a tap wakes it. */
private const val CAMERA_IDLE_MS = 120_000L

/**
 * The Scan tab: the mode, a live camera (or a ready card for hardware scanners), and
 * results that slide up from the bottom while the camera keeps running for the next item.
 */
@Composable
fun ScanScreen(
    viewModel: ScannerViewModel,
    resetDurationSeconds: Int,
    // Takes camera and typed scans; null when this device uses a hardware scanner
    onCameraScan: ((String) -> Unit)?,
    onManualScan: (String) -> Unit,
    soundEnabled: Boolean,
    vibrationEnabled: Boolean,
    // Volume-button presses that turn the camera on or off; null when not in use
    cameraTriggers: Flow<Unit>?,
    // A dedicated scanner: no typing a barcode, and a third mode, Stock, that opens the
    // scanned product's stock sheet
    scanOnly: Boolean = false,
    // Start the camera on arrival (a volume press elsewhere); [onCameraStarted] clears it
    startCamera: Boolean = false,
    onCameraStarted: () -> Unit = {},
    // A button for produce without a barcode, picked from the PLU list
    produceEnabled: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    val currentMode by viewModel.currentMode.collectAsState()
    val nextScan by viewModel.nextScan.collectAsState()
    val deviceLocationId by viewModel.deviceLocationId.collectAsState()
    val locations by viewModel.locations.collectAsState()
    val deviceLocationName = deviceLocationId?.let { id -> locations.find { it.id == id }?.name }

    // A product with no picture (new, or bought without one): offer to take one, once the
    // scan's own questions (the date, a Do Not Buy warning) are out of the way
    val photoPrompt by viewModel.photoPrompt.collectAsState()
    photoPrompt?.takeIf {
        state !is AppState.Loading && state !is AppState.NeedsDate && state !is AppState.DoNotBuyWarning
    }?.let { prompt ->
        ProductPhotoPrompt(
            prompt = prompt,
            onPhotoTaken = viewModel::onProductPhotoTaken,
            onDismiss = viewModel::dismissPhotoPrompt,
        )
    }
    val context = LocalContext.current
    val soundOn by rememberUpdatedState(soundEnabled)
    val vibrationOn by rememberUpdatedState(vibrationEnabled)
    val systemHaptic = LocalHapticFeedback.current
    fun tick() {
        if (vibrationOn) systemHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    // ---- Sounds and vibration, as on Basil's scanner ----
    val systemVibrator = remember {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
            ?.defaultVibrator
            ?.takeIf { it.hasVibrator() }
    }
    fun vibrate(effect: VibrationEffect) {
        if (vibrationOn) systemVibrator?.vibrate(effect)
    }
    val errorPulse = longArrayOf(0, 250, 200, 250, 200, 250, 200, 250, 200, 250)
    val scanSounds = remember { ScanSounds(context.applicationContext) }
    DisposableEffect(scanSounds) { onDispose { scanSounds.release() } }
    LaunchedEffect(viewModel) {
        viewModel.sounds.collect { if (soundOn) scanSounds.play(it) }
    }
    // A scan that worked sets the header's leaf fluttering
    LaunchedEffect(state) {
        if (state is AppState.Success || state is AppState.InventoryResult) LeafFlutter.flutter()
    }
    LaunchedEffect(state) {
        when (val s = state) {
            is AppState.Success -> if (s.isPrinting || s.isOpened || s.isAddingToList) {
                vibrate(VibrationEffect.createWaveform(longArrayOf(0, 200, 100, 200), -1))
            } else {
                vibrate(VibrationEffect.createOneShot(200, VibrationEffect.DEFAULT_AMPLITUDE))
            }
            is AppState.NeedsDate -> if (s.scanErrorTrigger > 0) {
                vibrate(VibrationEffect.createWaveform(errorPulse, -1))
            } else {
                vibrate(VibrationEffect.createWaveform(longArrayOf(0, 150, 100, 150), -1))
            }
            else -> {}
        }
    }
    // ---- The camera: live unless off, refused, or a hardware scanner device ----
    val hasCameraScanning = onCameraScan != null
    var permissionGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val requestPermission = rememberCameraPermission(onGranted = { permissionGranted = true })
    // Off until asked for: a tap, or a volume button with that setting on
    var cameraOn by rememberSaveable { mutableStateOf(false) }
    var lastActivity by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state) { lastActivity = System.currentTimeMillis() }
    LaunchedEffect(cameraOn, lastActivity) {
        if (!cameraOn) return@LaunchedEffect
        delay(CAMERA_IDLE_MS)
        cameraOn = false
    }
    LaunchedEffect(cameraTriggers) {
        cameraTriggers?.collect {
            cameraOn = !cameraOn
            lastActivity = System.currentTimeMillis()
        }
    }
    // A volume press on another screen brought Basil here: start the camera
    LaunchedEffect(startCamera) {
        if (startCamera) {
            cameraOn = true
            lastActivity = System.currentTimeMillis()
            onCameraStarted()
        }
    }
    var showQuantityPrompt by remember { mutableStateOf(false) }
    LaunchedEffect(state) { if (state !is AppState.Success) showQuantityPrompt = false }
    var showProduce by rememberSaveable { mutableStateOf(false) }
    // Busy or asking something: the camera watches but doesn't scan
    val paused = showProduce ||
        state is AppState.Loading ||
        state is AppState.CreatingProduct ||
        state is AppState.NeedsDate ||
        state is AppState.DoNotBuyWarning ||
        state is AppState.ChildQuantityPrompt ||
        showQuantityPrompt
    val accent = currentMode.accent()

    // ---- Back: a result or mode closes before the tab bar's back ----
    val hasResult = state is AppState.Success || state is AppState.LinkingChild || state is AppState.Error ||
        state is AppState.ProductNotFound
    BackHandler(enabled = hasResult) { viewModel.resetState() }
    BackHandler(enabled = currentMode == AppMode.BATCH_MOVE && !hasResult) {
        tick()
        viewModel.setMode(AppMode.PURCHASE)
    }

    // 12dp under the header and 12dp under the entry, as on Stock's search, so the two boxes
    // sit in the same place with the same room under them. Then 20dp between the camera, the
    // modes and the tab bar: the 12dp spacing plus 8dp over the modes, and 20dp under them.
    val focusManager = LocalFocusManager.current
    // The bottom rows each mode shows; the rest keep their space, hidden (see below)
    val locationShown = deviceLocationName != null &&
        (currentMode == AppMode.PURCHASE || currentMode == AppMode.CONSUME)
    val consumeShown = currentMode == AppMode.CONSUME
    var locationRowPx by remember { mutableIntStateOf(0) }
    var consumeRowPx by remember { mutableIntStateOf(0) }
    val hiddenRowsHeight = with(LocalDensity.current) {
        val row = 12.dp.roundToPx()
        if (currentMode == AppMode.BATCH_MOVE) 0.dp else (
            (if (deviceLocationName != null && !locationShown) locationRowPx + row else 0) +
                (if (!consumeShown) consumeRowPx + row else 0)
            ).toDp()
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            // A tap anywhere else lets go of the barcode field
            .clearFocusOnTap()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Top: typing a barcode, for one that won't scan (a dedicated scanner has no need)
        if (!scanOnly) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.weight(1f)) {
                    ManualEntryRow(accent = accent, enabled = !paused, onSubmit = onManualScan)
                }
                if (produceEnabled) {
                    ProduceButton(enabled = !paused, onClick = { focusManager.clearFocus(); showProduce = true })
                }
            }
        } else if (produceEnabled) {
            OutlinedButton(
                onClick = { showProduce = true },
                enabled = !paused,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                ProduceIcon(size = 24.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.width(10.dp))
                Text("Produce without a barcode", style = MaterialTheme.typography.titleSmall)
            }
        }
        if (showProduce) {
            ProduceSheet(
                mode = currentMode,
                accent = accent,
                onPick = { plu, name, emoji, amount -> viewModel.scanProduce(plu, name, emoji, amount) },
                onDismiss = { showProduce = false },
                // Using up produce: only what there is
                grocyLoader = viewModel::produceInGrocy,
                onModeChange = { mode ->
                    if (mode != currentMode) tick()
                    viewModel.setMode(mode)
                },
                withStockMode = scanOnly,
            )
        }

        // Middle: the camera, with results sliding up over its lower part. Drawn over the
        // bottom rows, since the camera card and the result card both reach down over the ones
        // this mode hides
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .zIndex(1f),
        ) {
            val areaHeight = maxHeight
            val sheetMaxHeight = (areaHeight + hiddenRowsHeight) * 0.78f
            val result = state.takeIf { hasResult }
            // The camera's bottom edge rises with the result card, in step with its slide,
            // so the card sits under the camera rather than over it
            val density = LocalDensity.current
            var sheetHeight by remember { mutableStateOf(0.dp) }
            val cameraInset by animateDpAsState(
                targetValue = if (result != null && sheetHeight > 0.dp) sheetHeight + 10.dp else 0.dp,
                animationSpec = tween(RESULT_SLIDE_MILLIS, easing = FastOutSlowInEasing),
                label = "cameraInset",
            )
            // The camera card and the result card reach down over the bottom rows this mode
            // hides, so the result card sits just above the rows that show, where it did
            // before every mode kept every row's space (sabourinj/Basil#28)
            val overhang by animateDpAsState(
                targetValue = hiddenRowsHeight,
                animationSpec = tween(RESULT_SLIDE_MILLIS, easing = FastOutSlowInEasing),
                label = "overhang",
            )
            Column(
                modifier = Modifier.fillMaxSize().padding(bottom = cameraInset),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ViewfinderCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .extendDown(overhang),
                    overhang = overhang,
                    hasCameraScanning = hasCameraScanning,
                    permissionGranted = permissionGranted,
                    onRequestPermission = requestPermission,
                    cameraOn = cameraOn,
                    onWakeCamera = {
                        focusManager.clearFocus()
                        cameraOn = true
                        lastActivity = System.currentTimeMillis()
                    },
                    // A tap on the running camera puts it away, as a volume press does
                    onSleepCamera = { cameraOn = false },
                    paused = paused,
                    cameraAccent = currentMode.accent(DarkBasilPalette),
                    accent = accent,
                    loading = state as? AppState.Loading,
                    linkingProduct = (state as? AppState.LinkingChild)?.product?.name,
                    onScan = { code ->
                        lastActivity = System.currentTimeMillis()
                        onCameraScan?.invoke(code)
                    },
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = result != null,
                enter = slideInVertically(tween(RESULT_SLIDE_MILLIS, easing = FastOutSlowInEasing)) { it } + fadeIn(),
                exit = slideOutVertically(tween(RESULT_SLIDE_MILLIS, easing = FastOutSlowInEasing)) { it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = overhang)
                    .onSizeChanged { size ->
                        // Kept while the card slides away, so the camera follows it down
                        if (size.height > 0) sheetHeight = with(density) { size.height.toDp() }
                    },
            ) {
                // Keeps showing the last result while it slides away
                var shown by remember { mutableStateOf(result) }
                if (result != null) shown = result
                ResultSheet(
                    state = shown,
                    currentMode = currentMode,
                    resetDurationSeconds = resetDurationSeconds,
                    countdownPaused = showQuantityPrompt,
                    viewModel = viewModel,
                    onChangeQuantity = { showQuantityPrompt = true },
                    maxHeight = sheetMaxHeight,
                )
            }

        }

        // Bottom, under the thumb: what a scan will do
        Column(
            modifier = Modifier.padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        when {
            currentMode == AppMode.BATCH_MOVE -> TransferBanner(
                locationName = (state as? AppState.BatchMoveActive)?.locationName,
                onEnd = {
                    tick()
                    viewModel.setMode(AppMode.PURCHASE)
                },
            )
            else -> {
                // Every mode lays out the same rows, so this section keeps one height and the
                // "Ready to Scan" above stays put as the mode changes (sabourinj/Basil#28). The
                // rows a mode doesn't use go hidden at the top, and the camera card reaches
                // down over their space rather than leaving a gap
                val location: @Composable () -> Unit = {
                    if (deviceLocationName != null) {
                        LocationLine(
                            text = if (currentMode == AppMode.CONSUME) "Consumes from $deviceLocationName first" else "Purchases go to $deviceLocationName",
                            modifier = Modifier
                                .onSizeChanged { locationRowPx = it.height }
                                .shownIf(locationShown),
                        )
                    }
                }
                val consume: @Composable () -> Unit = {
                    ConsumeChoice(
                        nextScan,
                        active = consumeShown,
                        modifier = Modifier.onSizeChanged { consumeRowPx = it.height },
                    ) { choice ->
                        tick()
                        viewModel.tapNextScan(choice)
                    }
                }
                if (!locationShown) location()
                if (!consumeShown) consume()
                if (locationShown) location()
                if (consumeShown) consume()
                ModeSelector(currentMode, withStock = scanOnly) { mode ->
                    if (mode != currentMode) tick()
                    viewModel.setMode(mode)
                }
            }
        }
        }
    }

    // ---- Prompts slide up as sheets over everything ----
    when (val s = state) {
        is AppState.CreatingProduct -> if (s.asking) CreateProductChoiceDialog(
            barcode = s.barcode,
            onPhoto = viewModel::identifyNewProduct,
            onManual = viewModel::createManually,
            onDismiss = { viewModel.resetState() },
        ) else CreateProductSheet(
            state = s,
            aiFillsIn = viewModel.aiFillsNewProducts,
            onCreate = viewModel::createManualProduct,
            onRetry = viewModel::retryNewProductOptions,
            onDismiss = { viewModel.resetState() },
        )
        is AppState.NeedsDate -> ExpirationDatePrompt(
            product = s.product,
            estimatedPrice = s.estimatedPrice,
            scanErrorTrigger = s.scanErrorTrigger,
            defaultDays = s.shelfLifeDays,
            // The date camera needs the camera this screen's live view holds
            onReadingDate = { cameraOn = false },
            onSubmit = { date -> viewModel.confirmAction(s.product.id, s.amount, date, s.estimatedPrice, s.autoPrint) },
            onCancel = { viewModel.resetState() },
        )
        is AppState.DoNotBuyWarning -> DoNotBuyWarningDialog(
            productName = s.product.name,
            onConfirm = {
                viewModel.proceedAfterDoNotBuyWarning(
                    product = s.product,
                    estimatedPrice = s.estimatedPrice,
                    amount = s.amount,
                    autoPrint = s.autoPrint,
                    scannedBarcode = s.scannedBarcode,
                )
            },
            onCancel = { viewModel.resetState() },
        )
        is AppState.ChildQuantityPrompt -> ChildQuantityPrompt(
            product = s.product,
            onConfirm = { qty -> viewModel.confirmChildLink(s.product.id, s.parentBarcode, s.childBarcode, qty) },
            onCancel = { viewModel.resetState() },
        )
        is AppState.Success -> {
            val stockId = s.stockId
            if (showQuantityPrompt && s.product != null && s.consumedEntryId != null) {
                ConsumedWeightPrompt(
                    productName = s.product.name,
                    initial = s.addedAmount,
                    unitShort = s.unitShort.orEmpty(),
                    onConfirm = { total ->
                        showQuantityPrompt = false
                        viewModel.setConsumedAmount(total)
                    },
                    onCancel = { showQuantityPrompt = false },
                )
            } else if (showQuantityPrompt && s.product != null && stockId != null) {
                QuantityPrompt(
                    title = "Quantity Purchased",
                    question = "How many of this item did you buy?",
                    product = s.product,
                    initialQuantity = s.addedAmount,
                    presets = listOf(2.0, 3.0, 4.0, 6.0),
                    confirmLabel = "Save",
                    onConfirm = { total ->
                        showQuantityPrompt = false
                        viewModel.setPurchaseQuantity(stockId, total)
                    },
                    onCancel = { showQuantityPrompt = false },
                )
            }
        }
        else -> {}
    }
}

/**
 * Consume's one-off choices, in chips above the modes as on Basil Web: "Next scan only:", then Open and
 * Discard. Neither is on until tapped; a second tap turns it off, and the view model clears it after a scan.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ConsumeChoice(
    next: NextScan?,
    active: Boolean = true,
    modifier: Modifier = Modifier,
    onTap: (NextScan) -> Unit,
) {
    val consume = AppMode.CONSUME.accent()
    val colors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = consume.copy(alpha = 0.16f),
        selectedLabelColor = consume,
        selectedLeadingIconColor = consume,
    )
    FlowRow(
        modifier = modifier.fillMaxWidth().shownIf(active),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Text(
            "Next scan only:",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterVertically),
        )
        listOf(
            Triple(NextScan.OPEN, "Open", Icons.Filled.Unarchive),
            Triple(NextScan.DISCARD, "Discard", Icons.Filled.Delete),
        ).forEach { (choice, label, icon) ->
            FilterChip(
                selected = next == choice,
                onClick = { onTap(choice) },
                enabled = active,
                label = { Text(label, fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                colors = colors,
                modifier = Modifier.testTag("next_scan_${choice.name.lowercase()}"),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ModeSelector(current: AppMode, withStock: Boolean, onSelect: (AppMode) -> Unit) {
    // The buttons pad themselves to a 48dp touch target around 40dp of button; trimming
    // that 4dp keeps the target but lets the gaps above and below be the ones drawn
    // Stock rides on the scanner's Inventory mode; MainActivity sends its scans to the
    // product's stock sheet instead of the scanner
    val modes = listOfNotNull(
        Triple(AppMode.PURCHASE, "Purchase", Icons.Filled.ShoppingCart),
        Triple(AppMode.CONSUME, "Consume", Icons.Filled.LocalDining),
        Triple(AppMode.INVENTORY, "Stock", StockIcons.Filled).takeIf { withStock },
    )
    // As in Basil Web: a sunken track with tall, rounded buttons; the chosen one is raised, its icon
    // in the mode's colour. On a narrow screen, like a 320dp handheld scanner, a smaller icon and
    // label keep "Purchase" and "Consume" whole
    BoxWithConstraints(Modifier.fillMaxWidth()) {
    val compact = maxWidth < 360.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        modes.forEach { (mode, label, icon) ->
            val selected = mode == current
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
                    .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(mode) })
                    .testTag("mode_${mode.name.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (selected) mode.accent() else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(if (compact) 18.dp else 20.dp),
                )
                Spacer(Modifier.width(if (compact) 5.dp else 8.dp))
                Text(
                    label,
                    maxLines = 1,
                    style = if (compact) MaterialTheme.typography.labelLarge else LocalTextStyle.current,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    }
}

/**
 * Keeps a row's space when it doesn't apply, but draws nothing there and hides it from
 * TalkBack. Its controls must also be disabled, since they still take taps
 */
private fun Modifier.shownIf(shown: Boolean): Modifier =
    if (shown) this else this.alpha(0f).clearAndSetSemantics {}

/**
 * Draws the element [extra] taller than its slot, running on down past it, while the layout
 * around it still sees the slot's height
 */
private fun Modifier.extendDown(extra: Dp): Modifier = layout { measurable, constraints ->
    val px = extra.roundToPx()
    val placeable = measurable.measure(
        constraints.copy(
            minHeight = constraints.minHeight + px,
            maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight + px else constraints.maxHeight,
        ),
    )
    layout(placeable.width, (placeable.height - px).coerceAtLeast(0)) { placeable.place(0, 0) }
}

@Composable
private fun LocationLine(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Filled.Place, contentDescription = null, tint = BasilAccent, modifier = Modifier.size(16.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TransferBanner(locationName: String?, onEnd: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = TransferLavender.copy(alpha = 0.18f),
        border = BorderStroke(1.dp, TransferLavender.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Filled.MoveDown, contentDescription = null, tint = TransferLavender)
            Column(modifier = Modifier.weight(1f)) {
                Text("Moving scanned items to", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    locationName ?: "another location",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Button(
                onClick = onEnd,
                colors = ButtonDefaults.buttonColors(containerColor = BasilDanger, contentColor = BasilOnDanger),
            ) { Text("End", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun ViewfinderCard(
    modifier: Modifier,
    // How far the card runs on below its slot; what it shows stays centred on the slot
    overhang: Dp,
    hasCameraScanning: Boolean,
    permissionGranted: Boolean,
    onRequestPermission: () -> Unit,
    cameraOn: Boolean,
    onWakeCamera: () -> Unit,
    onSleepCamera: () -> Unit,
    paused: Boolean,
    accent: Color,
    // The mode's colour over the camera's picture, which is dark whatever the theme
    cameraAccent: Color,
    loading: AppState.Loading?,
    linkingProduct: String?,
    onScan: (String) -> Unit,
) {
    // The frosted plum of the barcode field above, which the camera's picture fades in
    // over once it starts; a scanner-only device shows its messages straight on the page,
    // and steps aside while a status takes the middle
    val shape = RoundedCornerShape(24.dp)
    val cameraLive = hasCameraScanning && permissionGranted && cameraOn
    Box(
        modifier = modifier
            .clip(shape)
            .then(
                if (hasCameraScanning) {
                    Modifier
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline, shape)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        when {
            !hasCameraScanning -> if (loading == null) CardMessage(
                icon = Icons.Filled.QrCodeScanner,
                title = "Ready to Scan",
                body = null,
                accent = accent,
                modifier = Modifier.padding(bottom = overhang),
            )
            // Each message steps aside while a status takes the middle
            !permissionGranted -> if (loading == null) CardMessage(
                icon = Icons.Filled.NoPhotography,
                title = "Camera access needed",
                body = "Basil scans barcodes with the camera. Nothing is recorded or sent anywhere.",
                accent = accent,
                actionLabel = "Allow camera",
                onAction = onRequestPermission,
                modifier = Modifier.padding(bottom = overhang),
            )
            !cameraOn -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(onClick = onWakeCamera)
                    .padding(bottom = overhang),
                contentAlignment = Alignment.Center,
            ) {
                if (loading == null) CardMessage(
                    icon = Icons.Filled.PhotoCamera,
                    title = "Tap to Scan",
                    body = null,
                    accent = accent,
                )
            }
            else -> LiveScanCamera(
                paused = paused,
                accentColor = cameraAccent,
                onScan = onScan,
                modifier = Modifier
                    .fillMaxSize()
                    // The torch button inside takes its own taps
                    .clickable(onClickLabel = "Turn the camera off", onClick = onSleepCamera),
            )
        }

        linkingProduct?.let {
            CardBanner(
                icon = Icons.Filled.Link,
                text = "Linking to $it: scan the single item's barcode",
                // A dark banner, over the camera or not
                color = DarkBasilPalette.inventory,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }

        // A scan being looked up blanks the camera, so the status is all there is to read.
        // The camera keeps running underneath, paused: it comes straight back for the next
        // scan, and still sees the code just read, so that one doesn't count twice.
        if (loading != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (cameraLive) Modifier.background(MaterialTheme.colorScheme.surface) else Modifier)
                    .padding(bottom = overhang),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(88.dp), strokeWidth = 2.dp, color = BasilInk.copy(alpha = 0.6f))
                        val logo = when {
                            loading.showGemini -> R.drawable.gemini_logo
                            loading.showOff -> R.drawable.openfoodfacts_logo
                            loading.showBasil -> R.drawable.basil_logo
                            else -> null
                        }
                        logo?.let { Image(painter = painterResource(it), contentDescription = null, modifier = Modifier.size(40.dp)) }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        loading.message,
                        style = MaterialTheme.typography.titleMedium,
                        color = BasilInk,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CardMessage(
    icon: ImageVector,
    title: String,
    body: String?,
    accent: Color,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(56.dp))
        Spacer(modifier = Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = BasilInk, fontWeight = FontWeight.Bold)
        if (body != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = BasilInk.copy(alpha = 0.7f), textAlign = TextAlign.Center)
        }
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
private fun CardBanner(icon: ImageVector, text: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.Black.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.7f)),
        modifier = modifier.padding(12.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, color = Color.White)
        }
    }
}

@Composable
private fun ManualEntryRow(accent: Color, enabled: Boolean, onSubmit: (String) -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    fun submit(keepFocus: Boolean = false) {
        val trimmed = code.trim()
        if (!enabled || trimmed.isEmpty()) return
        onSubmit(trimmed)
        code = ""
        if (!keepFocus) focus.clearFocus()
    }
    OutlinedTextField(
        value = code,
        onValueChange = { code = it },
        // Typing it in, the digits people leave off are the small ones outside the bars
        placeholder = { Text(if (focused) "Every digit, even the small end ones" else "Type a barcode", maxLines = 1) },
        leadingIcon = { Icon(Icons.Filled.Keyboard, contentDescription = null) },
        trailingIcon = {
            when {
                code.isNotBlank() -> IconButton(onClick = { submit() }, enabled = enabled) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Look up barcode",
                        tint = accent,
                    )
                }
                focused -> BarcodeDigitsExample(accent = accent)
            }
        },
        singleLine = true,
        // Read-only, not disabled, while a result shows: a disabled field drops focus,
        // which (after a key press) lands on the Transfer button for the next Enter
        readOnly = !enabled,
        // Drawn like Stock's search box: same shape and fill
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        ),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { submit() }),
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .clearFocusOnKeyboardClose()
            .onPreviewKeyEvent { event ->
                // A physical Enter (a keyboard, or a scanner typing into the field) is taken
                // here, whole: submitted on release, with the field keeping focus for the next
                // code. Left to the field, it cleared focus mid-press; out of touch mode
                // Android then gave focus to the first button, Transfer, and the release
                // clicked it.
                if (event.key != Key.Enter && event.key != Key.NumPadEnter) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyUp) submit(keepFocus = true)
                true
            },
    )
}

/**
 * A little barcode with its digits under it, the small first and last ones (outside the
 * bars, and the easiest to miss) in [accent]: shown in the barcode field while typing.
 */
@Composable
private fun BarcodeDigitsExample(accent: Color) {
    val ink = BasilInk.copy(alpha = 0.85f)
    Row(
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier
            .padding(end = 12.dp)
            .semantics { contentDescription = "Example: include the small digits at each end" },
    ) {
        Text("0", color = accent, fontSize = 10.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold)
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 2.dp)) {
            Canvas(modifier = Modifier.size(width = 46.dp, height = 16.dp)) {
                // Bar widths in thin units, alternating bar and gap
                val pattern = intArrayOf(1, 1, 1, 2, 2, 1, 1, 1, 3, 1, 1, 2, 1, 1, 2, 1, 1, 3, 1, 1, 2, 2, 1, 1, 1, 1, 1)
                val unit = size.width / pattern.sum()
                var x = 0f
                pattern.forEachIndexed { i, w ->
                    if (i % 2 == 0) drawRect(ink, topLeft = Offset(x, 0f), size = Size(w * unit, size.height))
                    x += w * unit
                }
            }
            Text("12345 67890", color = ink, fontSize = 7.sp, lineHeight = 8.sp, maxLines = 1)
        }
        Text("5", color = accent, fontSize = 10.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold)
    }
}

// ---------------------------------------------------------------- Result sheet

@Composable
private fun ResultSheet(
    state: AppState?,
    currentMode: AppMode,
    resetDurationSeconds: Int,
    countdownPaused: Boolean,
    viewModel: ScannerViewModel,
    onChangeQuantity: () -> Unit,
    maxHeight: androidx.compose.ui.unit.Dp,
) {
    val accent = when {
        // Offline is a state to wait out, not a failure: it gets the quiet look
        state is AppState.Error && isOfflineMessage(state.error) -> MaterialTheme.colorScheme.onSurfaceVariant
        state is AppState.Error -> BasilDanger
        state is AppState.ProductNotFound -> BasilDanger
        else -> currentMode.accent()
    }
    Surface(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 24.dp, bottomEnd = 24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        shadowElevation = 12.dp,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight),
    ) {
        Column {
            // Counts down to the scanner being ready again, as a ring around the close button.
            // Linking waits for its second scan, so it doesn't, and nor does Forever.
            val autoReset = (state is AppState.Success || state is AppState.Error || state is AppState.ProductNotFound) &&
                resetDurationSeconds != RESULT_FOREVER
            val countdown = if (autoReset) {
                rememberCountdown(
                    durationMillis = resetDurationSeconds * 1000L,
                    restartKey = state,
                    paused = countdownPaused,
                    onDone = { viewModel.resetState() },
                )
            } else {
                null
            }
            Spacer(modifier = Modifier.height(4.dp))
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    // An error is one line beside a 48dp close button: as much below it as above
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = if (state is AppState.Error) 12.dp else 16.dp),
            ) {
                when (state) {
                    is AppState.Success -> SuccessSheetContent(state, currentMode, viewModel, onChangeQuantity, countdown)
                    is AppState.LinkingChild -> {
                        SheetCloseRow(title = "Link a single item", onClose = { viewModel.resetState() })
                        Text(
                            "Scan the barcode of one ${state.product.name} to link it to this pack.",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                    }
                    is AppState.Error -> {
                        // Centred on the close button, so a one-line message isn't left at the top
                        // of the button's 48dp with a blank line's worth of space below it
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(
                                if (isOfflineMessage(state.error)) Icons.Outlined.CloudOff else Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(28.dp),
                            )
                            Text(
                                state.error,
                                style = MaterialTheme.typography.titleMedium,
                                color = BasilInk,
                                modifier = Modifier.weight(1f),
                            )
                            CountdownCloseButton(countdown, accent) { viewModel.resetState() }
                        }
                    }
                    is AppState.ProductNotFound -> ProductNotFoundContent(
                        state = state,
                        accent = accent,
                        countdown = countdown,
                        onCreate = viewModel::startCreateProduct,
                        onClose = { viewModel.resetState() },
                    )
                    else -> {}
                }
            }
        }
    }
}

@Composable
private fun SheetCloseRow(title: String, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Close") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.SuccessSheetContent(
    state: AppState.Success,
    currentMode: AppMode,
    viewModel: ScannerViewModel,
    onChangeQuantity: () -> Unit,
    countdown: (() -> Float)?,
) {
    val product: ProductDetails? = state.product
    val accent = currentMode.accent()
    // The picture as tall as the text beside it, within limits. It only grows for a
    // result, so a line wrapping as the picture widens can't set it bouncing
    val density = LocalDensity.current
    var textHeight by remember(product?.id, state.stockId) { mutableStateOf(0.dp) }
    val imageSize = textHeight.coerceIn(88.dp, 140.dp)
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (product != null) {
            Box(modifier = Modifier.clip(RoundedCornerShape(14.dp))) {
                val pendingPictures by viewModel.pendingPictures.collectAsState()
                ProductImage(product, size = imageSize, placeholder = true, pendingPicture = pendingPictures[product.id])
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .onSizeChanged { size ->
                    val height = with(density) { size.height.toDp() }
                    if (height > textHeight) textHeight = height
                },
        ) {
            // The product's name heads the card, two lines at most; what happened shows in
            // the stock line, or in the message under the name ("Undone", "Moved!")
            Text(
                product?.name ?: state.message,
                style = MaterialTheme.typography.titleLarge,
                color = accent,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (product != null && state.message.isNotBlank()) {
                Text(state.message, style = MaterialTheme.typography.bodyMedium, color = accent)
            }
            if (state.stockMessage.isNotEmpty()) {
                Text(state.stockMessage, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            state.locationNote?.let {
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Filled.Place, contentDescription = "Location", tint = BasilAccent, modifier = Modifier.size(16.dp))
                    Text(it, style = MaterialTheme.typography.labelLarge)
                }
            }
            // The due date read from a GS1 code, booked without asking: a tap changes it
            val codeDue = state.lastExpireDate?.takeIf { state.dueFromCode && !state.isUndone && state.stockId != null }
            if (codeDue != null && product != null) {
                var changingDue by remember(state.stockId) { mutableStateOf(false) }
                val dueText = runCatching {
                    java.time.LocalDate.parse(codeDue).format(java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy", java.util.Locale.getDefault()))
                }.getOrDefault(codeDue)
                TextButton(
                    onClick = { changingDue = true },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                    modifier = Modifier.testTag("scanned_due"),
                ) {
                    Text("Due $dueText · from the code", style = MaterialTheme.typography.labelLarge)
                }
                if (changingDue) {
                    ExpirationDatePrompt(
                        product = product,
                        estimatedPrice = null,
                        startDate = codeDue,
                        onSubmit = { date -> changingDue = false; viewModel.changeScannedDue(date) },
                        onCancel = { changingDue = false },
                    )
                }
            }
            // Related stock (others under the same parent), under the new stock level
            state.parentStock?.let {
                Spacer(modifier = Modifier.height(8.dp))
                ParentStockBadge(it)
            }
        }
        CountdownCloseButton(countdown, accent) { viewModel.resetState() }
    }
    if (state.freezeWarning) {
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = ConsumeAmber, modifier = Modifier.size(18.dp))
            Text("This product is marked \"should not be frozen\"", style = MaterialTheme.typography.bodyMedium, color = ConsumeAmber)
        }
    }
    if (product == null) return

    // The mode's follow-up actions: the same one-word pills as the stock quick card
    val actions = buildList {
        if (state.queuedChangeId != null) {
            // Saved offline: nothing else can reach the server yet, but it can be taken back before it's sent
            if (!state.isUndone) add(SheetAction("Undo", Icons.AutoMirrored.Filled.Undo, false) { viewModel.undoQueuedScan() })
        } else if (currentMode == AppMode.PURCHASE && state.currentStock > 0.0) {
            if (state.stockId != null) {
                val qty = state.addedAmount
                val count = if (qty % 1.0 == 0.0) qty.toInt().toString() else qty.toString()
                add(SheetAction("Qty", null, false, description = "Quantity: $count, change", badge = "×$count", onClick = onChangeQuantity))
            }
            add(SheetAction("Print", Icons.Filled.Print, state.isPrinting) {
                viewModel.performQuickAction(product.id, "print", state.stockId, state.addedAmount)
            })
            add(SheetAction("Open", Icons.Filled.Unarchive, state.isOpened) {
                viewModel.performQuickAction(product.id, "open", state.stockId)
            })
            state.lastScannedBarcode?.let { code ->
                add(SheetAction("Link", Icons.Filled.AddLink, false, description = "Link a single item") { viewModel.startLinkingChild(product, code) })
            }
        } else if (currentMode == AppMode.CONSUME && state.wasOpened && !state.isUndone) {
            // An open: Undo is all there is to do
            if (state.transactionId != null) {
                add(SheetAction("Undo", Icons.AutoMirrored.Filled.Undo, false) { viewModel.undoConsume() })
            }
        } else if (currentMode == AppMode.CONSUME && !state.isUndone && !state.isLeftover) {
            // A weighed product's whole entry, used up from its label: the amount can change
            if (state.consumedEntryId != null && state.transactionId != null) {
                val used = com.basil.grocyscanner.domain.model.Weights.format(state.addedAmount)
                val unit = state.unitShort.orEmpty()
                add(SheetAction("Qty", null, false, description = "Used: $used $unit, change", badge = "×$used", onClick = onChangeQuantity))
            }
            if (state.transactionId != null) {
                add(SheetAction("Undo", Icons.AutoMirrored.Filled.Undo, false) { viewModel.undoConsume() })
            }
            add(SheetAction("Shop", Icons.Filled.AddShoppingCart, state.isAddingToList, description = "Add to shopping list") {
                viewModel.performQuickAction(product.id, "shopping_list")
            })
            add(SheetAction("Block", Icons.Filled.Block, state.isDoNotBuySet, description = "Mark do not buy") {
                viewModel.performQuickAction(product.id, "do_not_buy")
            })
        }
    }
    if (actions.isNotEmpty()) {
        Spacer(modifier = Modifier.height(12.dp))
        // One row across the card, the pills sharing its width
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            actions.forEach { action ->
                ActionPill(
                    label = action.label,
                    icon = action.icon,
                    onClick = { if (!action.busy) action.onClick() },
                    busy = action.busy,
                    description = action.description,
                    badge = action.badge,
                    modifier = Modifier.weight(1f).height(48.dp),
                )
            }
        }
    }
}

/**
 * A purchase scan's barcode no product has, which the lookup didn't find: says so, as an error
 * does, with Create product under it to make the product by hand.
 */
@Composable
private fun ProductNotFoundContent(
    state: AppState.ProductNotFound,
    accent: Color,
    countdown: (() -> Float)?,
    onCreate: () -> Unit,
    onClose: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = accent, modifier = Modifier.size(28.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("Barcode not recognized", style = MaterialTheme.typography.titleMedium, color = BasilInk)
            Text(
                listOfNotNull(state.barcode, state.detail).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        CountdownCloseButton(countdown, accent, onClose)
    }
    Spacer(modifier = Modifier.height(12.dp))
    Button(
        onClick = onCreate,
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = 8.dp)
            .height(48.dp)
            .testTag("create_product"),
    ) {
        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Create product")
    }
}

/** How much of a weighed stock entry was used, typed as a weight with decimals (19.2 oz). */
@Composable
private fun ConsumedWeightPrompt(
    productName: String,
    initial: Double,
    unitShort: String,
    onConfirm: (Double) -> Unit,
    onCancel: () -> Unit,
) {
    var text by remember { mutableStateOf(com.basil.grocyscanner.domain.model.Weights.format(initial)) }
    val value = com.basil.grocyscanner.domain.model.NewProduct.parseAmount(text)
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("How much was used?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(productName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                androidx.compose.material3.OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(8) },
                    label = { Text(if (unitShort.isNotBlank()) "Weight ($unitShort)" else "Amount") },
                    singleLine = true,
                    isError = value == null,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("consumed_weight"),
                )
            }
        },
        confirmButton = { TextButton(onClick = { value?.let(onConfirm) }, enabled = value != null) { Text("Save") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    )
}

/** "Scan result stays on screen" set to Forever: no countdown; X or the next scan clears it. */
const val RESULT_FOREVER = 0

/** How long the result card takes to slide in or out; the camera resizes alongside it. */
private const val RESULT_SLIDE_MILLIS = 300

private class SheetAction(
    val label: String,
    val icon: ImageVector?,
    val busy: Boolean,
    // Read out instead of the one-word label where that's too terse
    val description: String = label,
    // Bold text before the label in place of an icon: the quantity's "×2"
    val badge: String? = null,
    val onClick: () -> Unit,
)

@Composable
private fun rememberCountdown(
    durationMillis: Long,
    restartKey: Any?,
    paused: Boolean,
    onDone: () -> Unit,
): () -> Float {
    val progress = remember(restartKey) { Animatable(1f) }
    val currentOnDone by rememberUpdatedState(onDone)
    LaunchedEffect(restartKey, paused) {
        if (paused) {
            progress.stop()
            return@LaunchedEffect
        }
        val remaining = (progress.value * durationMillis).toLong()
        progress.animateTo(0f, tween(durationMillis = remaining.toInt().coerceAtLeast(1), easing = LinearEasing))
        currentOnDone()
    }
    return { progress.value }
}

/**
 * The result card's close button. With a [countdown] (1 down to 0), a ring around the
 * X empties as the card's time runs out, clockwise from the top.
 */
@Composable
private fun CountdownCloseButton(countdown: (() -> Float)?, color: Color, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = if (countdown == null) Modifier else Modifier.drawBehind {
            val stroke = 2.5.dp.toPx()
            val diameter = 36.dp.toPx()
            val topLeft = Offset((size.width - diameter) / 2, (size.height - diameter) / 2)
            val arcSize = Size(diameter, diameter)
            drawArc(
                color = color.copy(alpha = 0.18f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke),
            )
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * countdown(),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        },
    ) {
        Icon(Icons.Filled.Close, contentDescription = "Dismiss")
    }
}
