package com.basil.grocyscanner

import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.WindowManager
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.core.graphics.toColorInt
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.work.WorkManager
import com.basil.grocyscanner.notifications.LowStockNotifier
import com.basil.grocyscanner.ui.BasilShell
import com.basil.grocyscanner.ui.components.ScannerKeyHost
import com.basil.grocyscanner.ui.onboarding.GrocyConnectSheet
import com.basil.grocyscanner.ui.onboarding.SetupExtrasSheet
import com.basil.grocyscanner.ui.onboarding.WelcomeScreen
import com.basil.grocyscanner.ui.screens.DeviceSettings
import com.basil.grocyscanner.ui.BasilTab
import com.basil.grocyscanner.ui.BasilViewModel
import com.basil.grocyscanner.ui.theme.BasilTheme
import com.basil.grocyscanner.ui.theme.ThemeChoice
import com.basil.grocyscanner.ui.theme.isDark
import android.graphics.drawable.ColorDrawable
import com.basil.grocyscanner.data.GrocyScanApi
import com.basil.grocyscanner.data.remote.ActAs
import com.basil.grocyscanner.data.remote.GrocyClientFactory
import com.basil.grocyscanner.data.UserfieldCreateRequest
import com.basil.grocyscanner.ui.CameraScanning
import com.basil.grocyscanner.ui.inventory.ProductStockSheet
import com.basil.grocyscanner.ui.scan.ScanScreen
import com.basil.grocyscanner.notifications.MealIdeasNotifier
import com.basil.grocyscanner.viewmodel.AppMode
import com.basil.grocyscanner.viewmodel.ScannerViewModel
import com.basil.grocyscanner.work.EnrichmentScheduler
import com.basil.grocyscanner.data.GeminiAccess
import com.basil.grocyscanner.data.KeyName
import com.basil.grocyscanner.data.NavOrder
import com.basil.grocyscanner.data.StartScreen
import com.basil.grocyscanner.data.ViewPrefs
import com.basil.grocyscanner.data.GeminiConfig
import com.basil.grocyscanner.data.GeminiModels
import com.basil.grocyscanner.data.SecurePrefs
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import com.basil.grocyscanner.ui.theme.BasilBackground
import com.basil.grocyscanner.ui.theme.BasilInk

class MainActivity : ComponentActivity(), ScannerKeyHost {

    private var viewModel by mutableStateOf<ScannerViewModel?>(null)

    // Who Grocy says Basil's API key belongs to, for Settings; null until asked or if it can't say
    private var grocyKeyUser by mutableStateOf<String?>(null)
    // Basil Server holds a Gemini key this device may use: checked each time Basil connects
    private var serverGemini by mutableStateOf(false)
    // Basil Server rather than grocy: Gemini only through the server's key
    private var basilServer by mutableStateOf(false)
    // Set for this user by an admin on Basil Server (/api/basil/me): Scan only, which the device
    // can't turn off, and whether AI is allowed at all. Kept, so they hold offline too.
    private var userScanOnly by mutableStateOf(false)
    private var aiAllowed by mutableStateOf(true)

    // Set when a low-stock or expiring notification is tapped: open the Shop tab
    private var openRestockRequest by mutableStateOf(false)
    // A meal ideas notification was tapped: back to Plan, where the ideas sheet is
    private var openMealIdeasRequest by mutableStateOf(false)
    // An overdue chores notification was tapped: open Chores
    private var openChoresRequest by mutableStateOf(false)
    // A recipe import's notification was tapped: open Recipes
    private var openRecipesRequest by mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(LowStockNotifier.EXTRA_OPEN_RESTOCK, false)) openRestockRequest = true
        if (intent.getBooleanExtra(MealIdeasNotifier.EXTRA_OPEN_MEAL_IDEAS, false)) openMealIdeasRequest = true
        if (intent.getBooleanExtra(com.basil.grocyscanner.notifications.ChoreCheckWorker.EXTRA_OPEN_CHORES, false)) openChoresRequest = true
        if (intent.getBooleanExtra(com.basil.grocyscanner.notifications.RecipeImportNotifier.EXTRA_OPEN_RECIPES, false)) openRecipesRequest = true
    }

    // While scanning with the camera, either volume button starts it: on Scan it turns the
    // camera on or off, on Stock it opens the search camera, and elsewhere it goes to Scan
    // with the camera on. Set from Compose: in camera mode with the setting on.
    @Volatile private var volumeKeysScan = false
    private val cameraTriggers = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    private fun isVolumeKey(keyCode: Int) =
        keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (volumeKeysScan && isVolumeKey(keyCode)) {
            // One press, one toggle, even if the button is held
            if (event.repeatCount == 0) cameraTriggers.tryEmit(Unit)
            return true // consumed, so the volume doesn't change
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (volumeKeysScan && isVolumeKey(keyCode)) return true
        return super.onKeyUp(keyCode, event)
    }

    // USB and Bluetooth scanners that type like a keyboard. Set from Compose: listening
    // whenever Basil isn't using the camera, with scans going where broadcast scans go.
    @Volatile private var onWedgeScan: ((String) -> Unit)? = null
    private val keyboardWedge = KeyboardWedge(onScan = { code -> onWedgeScan?.invoke(code) })

    // The Screen timeout setting: Basil holds the screen on for this long after the last
    // touch, key or scan, then hands back to the device's own timeout
    private var screenTimeout = ScreenTimeout.DEVICE
    private val screenHandler = Handler(Looper.getMainLooper())
    private val releaseScreen = Runnable { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }

    private fun noteScreenActivity() {
        screenHandler.removeCallbacks(releaseScreen)
        val hold = screenTimeout.holdMillis
        if (hold == null) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (hold != Long.MAX_VALUE) screenHandler.postDelayed(releaseScreen, hold)
    }

    private fun applyScreenTimeout(timeout: ScreenTimeout) {
        screenTimeout = timeout
        noteScreenActivity()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        noteScreenActivity()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // A keyboard-style scanner's keys never reach onUserInteraction
        noteScreenActivity()
        if (onWedgeScan != null && wedgeKey(event)) return true
        return super.dispatchKeyEvent(event)
    }

    /**
     * Keys from an open sheet or dialog, which has its own window and so never passes
     * keys through [dispatchKeyEvent]. Without this, a USB scanner can't scan while one
     * is up, setup's Grocy and Gemini sheets included.
     */
    override fun onWindowKey(event: KeyEvent, inTextField: Boolean): Boolean {
        noteScreenActivity()
        // The volume buttons scan from behind a sheet too
        if (volumeKeysScan && isVolumeKey(event.keyCode)) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) cameraTriggers.tryEmit(Unit)
            return true
        }
        return onWedgeScan != null && wedgeKey(event, inTextField)
    }

    /** True when the keyboard wedge used this key, so nothing else should see it. */
    private fun wedgeKey(event: KeyEvent, inTextField: Boolean = textFieldFocused()): Boolean {
        val isDown = when (event.action) {
            KeyEvent.ACTION_DOWN -> true
            KeyEvent.ACTION_UP -> false
            else -> return false
        }
        val key = when (event.keyCode) {
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> KeyboardWedge.Key.End
            KeyEvent.KEYCODE_TAB -> KeyboardWedge.Key.Tab
            else -> {
                // Already shifted, so Grocycodes and QR payloads keep their case and symbols
                val unicode = event.unicodeChar
                if (unicode != 0 && unicode and KeyCharacterMap.COMBINING_ACCENT == 0 &&
                    !Character.isISOControl(unicode) && Character.isBmpCodePoint(unicode)
                ) KeyboardWedge.Key.Char(unicode.toChar()) else KeyboardWedge.Key.Other
            }
        }
        // A held key repeats; scanners never do that, so leave repeats alone
        // (except Tab and characters, which never get through outside a text field)
        if (isDown && event.repeatCount > 0) {
            return (key is KeyboardWedge.Key.Char || key == KeyboardWedge.Key.Tab) && !inTextField
        }
        return keyboardWedge.onKey(key, isDown, event.eventTime, inTextField)
    }

    /** Whether the focused view takes typing: a Compose text field or a classic EditText. */
    private fun textFieldFocused(): Boolean = currentFocus?.onCheckIsTextEditor() == true

    // Whether Basil is the Home app (kiosk use). Rechecked on every resume, since it's
    // changed in Android's settings.
    private var isDefaultHome by mutableStateOf(false)

    // As the Home app, Back on the main screen has nowhere to go: swallow it there instead
    // of dropping to an empty home. Compose's BackHandlers, added later, still win on
    // inner screens (settings, shopping, transfer).
    private val homeBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() { /* Already home */ }
    }

    private fun checkDefaultHome(): Boolean {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = packageManager.resolveActivity(home, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        return resolved?.activityInfo?.packageName == packageName
    }

    override fun onResume() {
        super.onResume()
        isDefaultHome = checkDefaultHome()
        homeBackCallback.isEnabled = isDefaultHome
        noteScreenActivity()
    }

    /** Opens a system settings screen; false if this device doesn't have it. */
    private fun openSystemSettings(action: String): Boolean = try {
        startActivity(Intent(action))
        true
    } catch (e: ActivityNotFoundException) {
        false
    }

    /**
     * The status and navigation bars, light icons on dark plum or dark on cream, and the
     * window behind everything, for the theme on screen.
     */
    private fun applySystemBars(dark: Boolean) {
        val bars = if (dark) SystemBarStyle.dark("#422939".toColorInt())
        else SystemBarStyle.light("#EFE5EB".toColorInt(), "#422939".toColorInt())
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        window.setBackgroundDrawable(ColorDrawable(if (dark) "#5D3A50".toColorInt() else "#F7F1F4".toColorInt()))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(
                "#422939".toColorInt()
            )
        )
        val windowInsetsController = WindowCompat.getInsetsController(window, window.decorView)
        windowInsetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        windowInsetsController.hide(WindowInsetsCompat.Type.navigationBars())
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, homeBackCallback)
        openRestockRequest = intent?.getBooleanExtra(LowStockNotifier.EXTRA_OPEN_RESTOCK, false) == true
        openMealIdeasRequest = intent?.getBooleanExtra(MealIdeasNotifier.EXTRA_OPEN_MEAL_IDEAS, false) == true
        openChoresRequest = intent?.getBooleanExtra(com.basil.grocyscanner.notifications.ChoreCheckWorker.EXTRA_OPEN_CHORES, false) == true
        openRecipesRequest = intent?.getBooleanExtra(com.basil.grocyscanner.notifications.RecipeImportNotifier.EXTRA_OPEN_RECIPES, false) == true

        val sharedPrefs = com.basil.grocyscanner.data.SecurePrefs.get(this)
        val savedUrl = sharedPrefs.getString("API_URL", null)
        val savedToken = sharedPrefs.getString("API_TOKEN", null)
        serverGemini = sharedPrefs.getBoolean(GeminiAccess.PREF_SERVER, false)
        basilServer = sharedPrefs.getBoolean(GeminiAccess.PREF_BASIL_SERVER, false)
        userScanOnly = sharedPrefs.getBoolean(USER_SCAN_ONLY, false)
        aiAllowed = sharedPrefs.getBoolean(GeminiAccess.PREF_ALLOWED, true)

        // Turning the device doesn't restart Basil (see configChanges in the manifest),
        // so scans, results and open prompts survive it
        val initialOrientation = ScreenOrientation.load(sharedPrefs, this)
        requestedOrientation = initialOrientation.activityValue
        val initialScreenTimeout = ScreenTimeout.load(sharedPrefs)
        screenTimeout = initialScreenTimeout

        if (!savedUrl.isNullOrBlank() && !savedToken.isNullOrBlank()) {
            initializeApi(savedUrl, savedToken)
        }

        setContent {
            // Light, dark or as the device is set: this device's choice, never the server's
            var themeChoice by remember { mutableStateOf(ThemeChoice.load(sharedPrefs)) }
            val darkTheme = themeChoice.isDark()
            LaunchedEffect(darkTheme) { applySystemBars(darkTheme) }
            BasilTheme(choice = themeChoice) {
                val currentVm = viewModel
                // The open tab; Scan is home
                var shellTab by rememberSaveable { mutableStateOf(BasilTab.SCAN) }
                // The tab Settings returns to: the last one from the tab bar
                var lastBarTab by rememberSaveable { mutableStateOf(BasilTab.SCAN) }
                // Scan only, for a dedicated scanner: no tab bar, so nothing but Scan and Settings
                var deviceScanOnly by remember { mutableStateOf(sharedPrefs.getBoolean(SCAN_ONLY, false)) }
                // This device's Scan only, or the user's on Basil Server, which the device can't turn off
                val scanOnly = deviceScanOnly || userScanOnly
                if (openRestockRequest) {
                    // A notification opens Shop, except where there are no tabs to leave it by
                    if (!scanOnly) shellTab = BasilTab.RESTOCK
                    openRestockRequest = false
                }
                // Set by a meal ideas notification; the view model reopens them once it's up
                var reopenMealIdeas by remember { mutableStateOf(false) }
                if (openMealIdeasRequest) {
                    if (!scanOnly) {
                        shellTab = BasilTab.PLAN
                        reopenMealIdeas = true
                    }
                    openMealIdeasRequest = false
                }
                var aiEnabledState by remember { mutableStateOf(sharedPrefs.getBoolean("AI_ENABLED", false)) }
                var hasGeminiKey by remember { mutableStateOf(!sharedPrefs.getString("GEMINI_KEY", null).isNullOrBlank()) }
                var resetDurationSeconds by remember { mutableStateOf(sharedPrefs.getInt("RESET_DURATION", 8)) }
                // Scan sounds and vibration, both on unless turned off in Settings
                var soundEnabled by remember { mutableStateOf(sharedPrefs.getBoolean("SOUND_ENABLED", true)) }
                var vibrationEnabled by remember { mutableStateOf(sharedPrefs.getBoolean("VIBRATION_ENABLED", true)) }
                var volumeScanEnabled by remember { mutableStateOf(sharedPrefs.getBoolean("VOLUME_KEY_SCAN", true)) }
                var produceEnabled by remember { mutableStateOf(sharedPrefs.getBoolean(PRODUCE_ENABLED, true)) }
                var geminiModelState by remember { mutableStateOf(GeminiConfig.model(sharedPrefs)) }
                var screenOrientation by remember { mutableStateOf(initialOrientation) }
                var screenTimeoutState by remember { mutableStateOf(initialScreenTimeout) }
                // Device location (null: item defaults), saved per device
                var deviceLocationId by remember { mutableStateOf(savedDeviceLocationId(sharedPrefs)) }
                var deviceLocationName by remember { mutableStateOf(sharedPrefs.getString(PURCHASE_LOCATION_NAME, null)) }

                val hasCamera = remember { CameraScanning.hasCamera(this) }
                // Asked on first run and again after logout. Installs from before camera
                // scanning have no answer saved and stay on the hardware scanner.
                var cameraScanEnabled by remember { mutableStateOf(hasCamera && sharedPrefs.getBoolean(CameraScanning.PREF_KEY, false)) }

                var currentScreen by remember {
                    mutableStateOf(
                        // First run: welcome, then the Grocy sheet, then the extras sheet
                        if (savedUrl.isNullOrBlank()) "welcome"
                        else if (!sharedPrefs.contains("AI_ENABLED")) "extras"
                        else "scanner"
                    )
                }
                var showGrocySheet by remember { mutableStateOf(false) }
                // The scanner question is only for devices with a camera, and only until answered
                var extrasAskScanner by remember { mutableStateOf(hasCamera && !sharedPrefs.contains(CameraScanning.PREF_KEY)) }
                // A hardware scan during setup suggests that's how this device scans
                var sawHardwareScan by remember { mutableStateOf(false) }
                // Settings' Gemini switch with no key yet asks for one
                var showGeminiSheet by remember { mutableStateOf(false) }
                // Scans during setup go to whichever sheet is up. The Grocy one keeps the
                // last scan, since a hardware scan can arrive before the sheet opens.
                val grocySetupScans = remember { MutableSharedFlow<String>(replay = 1, extraBufferCapacity = 4) }
                val extrasScans = remember { MutableSharedFlow<String>(extraBufferCapacity = 4) }
                val inventoryScans = remember { MutableSharedFlow<String>(extraBufferCapacity = 4) }
                val stockScans = remember { MutableSharedFlow<String>(extraBufferCapacity = 4) }
                // The scan audit's scans: each ticks its product off the list
                val auditScans = remember { MutableSharedFlow<String>(extraBufferCapacity = 4) }
                // A custom entity's screen (More › Books) is up: scans search it (BasilShell says)
                var listShown by remember { mutableStateOf(false) }
                val listScans = remember { MutableSharedFlow<String>(extraBufferCapacity = 4) }

                // AI goes on with a key for this device, or with Basil Server's (useServer)
                fun saveGemini(key: String?, useServer: Boolean = false) {
                    val enabled = key != null || useServer
                    sharedPrefs.edit {
                        if (key != null) putString("GEMINI_KEY", key)
                        putBoolean("AI_ENABLED", enabled)
                    }
                    aiEnabledState = enabled
                    if (key != null) hasGeminiKey = true
                    initializeApi(
                        sharedPrefs.getString("API_URL", "")!!,
                        sharedPrefs.getString("API_TOKEN", "")!!,
                    )
                }

                fun finishSetup(useCamera: Boolean?, geminiKey: String?, scanOnlyChoice: Boolean?, useServerGemini: Boolean = false) {
                    if (useCamera != null) {
                        sharedPrefs.edit { putBoolean(CameraScanning.PREF_KEY, useCamera) }
                        cameraScanEnabled = useCamera
                    }
                    if (scanOnlyChoice != null) {
                        sharedPrefs.edit { putBoolean(SCAN_ONLY, scanOnlyChoice) }
                        deviceScanOnly = scanOnlyChoice
                        if (scanOnlyChoice) lastBarTab = BasilTab.SCAN
                    }
                    saveGemini(geminiKey, useServer = geminiKey == null && useServerGemini)
                    currentScreen = "scanner"
                }

                // Every scan lands here, from the hardware scanner's broadcast, a USB or
                // Bluetooth scanner typing like a keyboard, or the camera
                fun handleScan(scannedText: String, fromHardware: Boolean) {
                    val route = ScanRouting.route(
                        screen = currentScreen,
                        tab = shellTab,
                        geminiSheetOpen = showGeminiSheet,
                        listShown = listShown,
                        scanOnlyStock = scanOnly && viewModel?.currentMode?.value == AppMode.INVENTORY,
                    )
                    // A hardware scan during setup suggests that's how this device scans
                    if (fromHardware && currentScreen != "scanner") sawHardwareScan = true
                    when (route) {
                        ScanRoute.GROCY_SETUP -> {
                            showGrocySheet = true
                            grocySetupScans.tryEmit(scannedText)
                        }
                        ScanRoute.EXTRAS_SHEET -> extrasScans.tryEmit(scannedText)
                        // On Inventory a scan looks the product up instead
                        ScanRoute.STOCK_SEARCH -> inventoryScans.tryEmit(scannedText)
                        // On a list's screen it searches the list
                        ScanRoute.LIST_SEARCH -> listScans.tryEmit(scannedText)
                        // Mid-audit a stray scan mustn't jump away and buy or consume
                        ScanRoute.IGNORE -> Unit
                        ScanRoute.AUDIT_SCAN -> auditScans.tryEmit(scannedText)
                        ScanRoute.STOCK_SHEET -> {
                            // Scan only's Stock mode: the product's stock sheet, with its quick buttons
                            shellTab = BasilTab.SCAN
                            stockScans.tryEmit(scannedText)
                        }
                        ScanRoute.SCAN -> {
                            // A scan shows its result, so bring the scanner forward
                            shellTab = BasilTab.SCAN
                            viewModel?.onBarcodeScanned(scannedText)
                        }
                    }
                }

                Surface(modifier = Modifier.fillMaxSize(), color = BasilBackground, contentColor = BasilInk) {

                    val context = LocalContext.current
                    val lifecycleOwner = LocalLifecycleOwner.current

                    // Camera scans feed the same path as the hardware scanner
                    val onCameraScan: ((String) -> Unit)? =
                        if (cameraScanEnabled) { code -> handleScan(code, fromHardware = false) } else null
                    // On every screen of the app, not just Scan
                    val volumeKeysActive = cameraScanEnabled && volumeScanEnabled && currentScreen == "scanner"
                    SideEffect { volumeKeysScan = volumeKeysActive }
                    // Where a volume press goes: Scan's camera, Stock's search camera, or (from a
                    // screen with no scanner) over to Scan with its camera starting
                    val scanCameraToggles = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
                    val searchCameraOpens = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
                    val listCameraOpens = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
                    val auditCameraOpens = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
                    var startScanCamera by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) {
                        cameraTriggers.collect {
                            when {
                                shellTab == BasilTab.SCAN -> scanCameraToggles.tryEmit(Unit)
                                shellTab == BasilTab.INVENTORY -> searchCameraOpens.tryEmit(Unit)
                                // A list's screen: its own search camera, like Stock's
                                shellTab == BasilTab.MORE && listShown -> listCameraOpens.tryEmit(Unit)
                                // The scan audit: its own camera, so the audit stays on screen
                                shellTab == BasilTab.SCAN_AUDIT -> auditCameraOpens.tryEmit(Unit)
                                else -> {
                                    if (shellTab.inBar) lastBarTab = shellTab
                                    shellTab = BasilTab.SCAN
                                    startScanCamera = true
                                }
                            }
                        }
                    }

                    // Without the camera, USB/Bluetooth keyboard-style scanners count as the
                    // hardware scanner too, so they also answer "How will you scan?"
                    val wedgeActive = !cameraScanEnabled
                    SideEffect {
                        onWedgeScan = if (wedgeActive) { code -> handleScan(code, fromHardware = true) } else null
                    }

                    DisposableEffect(lifecycleOwner, currentScreen) {
                        val receiver = object : BroadcastReceiver() {
                            override fun onReceive(context: Context?, intent: Intent?) {
                                val scannedText = intent?.getStringExtra("barcode_data")?.trim()
                                if (scannedText.isNullOrBlank()) return
                                // A scan from the built-in scanner counts as using Basil
                                noteScreenActivity()
                                handleScan(scannedText, fromHardware = true)
                            }
                        }

                        val observer = LifecycleEventObserver { _, event ->
                            if (event == Lifecycle.Event.ON_RESUME) {
                                context.registerReceiver(receiver, IntentFilter("com.basil.grocyscanner.SCAN"), RECEIVER_EXPORTED)
                            } else if (event == Lifecycle.Event.ON_PAUSE) {
                                context.unregisterReceiver(receiver)
                            }
                        }

                        lifecycleOwner.lifecycle.addObserver(observer)

                        onDispose {
                            lifecycleOwner.lifecycle.removeObserver(observer)
                            try { context.unregisterReceiver(receiver) } catch (e: IllegalArgumentException) { /* Ignored */ }
                        }
                    }

                    when (currentScreen) {
                        "welcome", "extras" -> BasilTheme {
                            androidx.compose.material3.Surface(
                                modifier = Modifier.fillMaxSize(),
                                color = MaterialTheme.colorScheme.background,
                                contentColor = MaterialTheme.colorScheme.onBackground,
                            ) {
                                WelcomeScreen(onGetStarted = { showGrocySheet = true })
                            }
                            if (currentScreen == "welcome" && showGrocySheet) {
                                GrocyConnectSheet(
                                    hasCamera = hasCamera,
                                    incomingScans = grocySetupScans,
                                    onTest = { url, key ->
                                        (application as BasilApplication).inventoryRepository.testGrocyConnection(url, key)
                                            .onSuccess { result ->
                                                serverGemini = result.serverGemini
                                                basilServer = result.basilServer
                                                sharedPrefs.edit {
                                                    putBoolean(GeminiAccess.PREF_SERVER, result.serverGemini)
                                                    putBoolean(GeminiAccess.PREF_BASIL_SERVER, result.basilServer)
                                                }
                                                // Setup's next sheet leaves out what an admin set for this user
                                                runCatching { GrocyClientFactory.create(url, key).getSystemInfo() }
                                                    .onSuccess { loadUserOptions(url, key, it.userOptions, sharedPrefs) }
                                            }
                                    },
                                    onConnected = { url, key ->
                                        sharedPrefs.edit {
                                            putString("API_URL", url)
                                            putString("API_TOKEN", key)
                                        }
                                        showGrocySheet = false
                                        grocySetupScans.resetReplayCache()
                                        extrasAskScanner = hasCamera
                                        currentScreen = "extras"
                                    },
                                    onDismiss = {
                                        showGrocySheet = false
                                        grocySetupScans.resetReplayCache()
                                    },
                                )
                            }
                            if (currentScreen == "extras") {
                                SetupExtrasSheet(
                                    askScanner = extrasAskScanner,
                                    hasCamera = hasCamera,
                                    defaultUseCamera = hasCamera && !sawHardwareScan,
                                    incomingScans = extrasScans,
                                    onDone = { useCamera, key, scanOnlyChoice, useServerGemini ->
                                        finishSetup(useCamera, key, scanOnlyChoice, useServerGemini)
                                    },
                                    inSetup = true,
                                    serverGemini = serverGemini,
                                    // A scan from a built-in scanner during setup suggests a dedicated one
                                    defaultScanOnly = scanOnly || sawHardwareScan,
                                    scanOnlyLocked = userScanOnly,
                                    // Basil Server without a key: there's no Gemini to offer
                                    aiAllowed = aiAllowed && (!basilServer || serverGemini),
                                )
                            }
                        }
                        "scanner" -> currentVm?.let {
                            // Keyed by server, so connecting another Grocy starts fresh
                            val grocyUrl = sharedPrefs.getString("API_URL", "").orEmpty()
                            val basilVm: BasilViewModel = viewModel(
                                key = "basil_$grocyUrl",
                                factory = BasilViewModel.factory(
                                    repository = (application as BasilApplication).inventoryRepository,
                                    currentUserId = "grocy",
                                    appContext = applicationContext,
                                ),
                            )
                            LaunchedEffect(reopenMealIdeas) {
                                if (reopenMealIdeas) {
                                    basilVm.reopenMealIdeas()
                                    reopenMealIdeas = false
                                }
                            }
                            // A scanned code no product has may be an item's label (Basil Server's item
                            // labels): Scan finds it, and More opens it. Scan only has no More to open it in.
                            val moreFeatures by basilVm.more.features.collectAsState()
                            // A barcode no lookup knows offers Create product to whoever may add products
                            // (Edit on Stock on Basil Server; anyone on grocy)
                            SideEffect { it.createsProducts = moreFeatures.can("stock", "edit") }
                            LaunchedEffect(it, moreFeatures.itemLabels, scanOnly) {
                                it.findsItems = moreFeatures.itemLabels && !scanOnly
                                it.foundItems.collect { found -> basilVm.more.showFoundItem(found) }
                            }
                            // Basil Server settles the shopping list when Scan buys something, and puts it back
                            // on its undo: the list (and its count on the tab) is read again, as on changing tabs
                            LaunchedEffect(it, moreFeatures.purchaseSettlesList) {
                                it.settlesList = moreFeatures.purchaseSettlesList
                                it.listChanged.collect { basilVm.refreshBackend(silent = true) }
                            }
                            val vmLocations by it.locations.collectAsState()
                            val deviceSettings = DeviceSettings(
                                isAiEnabled = aiEnabledState && aiAllowed,
                                onToggleAi = { enabled ->
                                    aiEnabledState = enabled
                                    sharedPrefs.edit { putBoolean("AI_ENABLED", enabled) }

                                    // With no key of its own, Basil Server's will do; else ask for one
                                    if (enabled && sharedPrefs.getString("GEMINI_KEY", null).isNullOrBlank() && !basilServer) {
                                        showGeminiSheet = true
                                    } else {
                                        initializeApi(
                                            sharedPrefs.getString("API_URL", "")!!,
                                            sharedPrefs.getString("API_TOKEN", "")!!,
                                        )
                                    }
                                },
                                geminiModel = geminiModelState,
                                hasGeminiKey = hasGeminiKey,
                                serverGemini = serverGemini,
                                basilServer = basilServer,
                                onForgetGeminiKey = {
                                    // AI stays on where Basil Server's key can take over
                                    val keepAi = aiEnabledState && serverGemini
                                    sharedPrefs.edit {
                                        remove("GEMINI_KEY")
                                        putBoolean("AI_ENABLED", keepAi)
                                    }
                                    hasGeminiKey = false
                                    aiEnabledState = keepAi
                                    initializeApi(
                                        sharedPrefs.getString("API_URL", "")!!,
                                        sharedPrefs.getString("API_TOKEN", "")!!,
                                    )
                                },
                                onGeminiModelChange = { model ->
                                    geminiModelState = model
                                    sharedPrefs.edit { putString(GeminiConfig.PREF_KEY, model) }
                                    // Rebuild so the scanner's own Gemini calls switch too
                                    initializeApi(
                                        sharedPrefs.getString("API_URL", "")!!,
                                        sharedPrefs.getString("API_TOKEN", "")!!,
                                    )
                                },
                                loadGeminiModels = {
                                    GeminiAccess.available(sharedPrefs)?.let { GeminiModels.fetchFlashModels(it) }.orEmpty()
                                },
                                resetDurationSeconds = resetDurationSeconds,
                                onResetDurationChange = { duration ->
                                    resetDurationSeconds = duration
                                    sharedPrefs.edit { putInt("RESET_DURATION", duration) }
                                },
                                isSoundEnabled = soundEnabled,
                                onToggleSound = { enabled ->
                                    soundEnabled = enabled
                                    sharedPrefs.edit { putBoolean("SOUND_ENABLED", enabled) }
                                },
                                isVibrationEnabled = vibrationEnabled,
                                onToggleVibration = { enabled ->
                                    vibrationEnabled = enabled
                                    sharedPrefs.edit { putBoolean("VIBRATION_ENABLED", enabled) }
                                },
                                // Only offered when scanning with the camera
                                isVolumeScanEnabled = if (cameraScanEnabled) volumeScanEnabled else null,
                                onToggleVolumeScan = { enabled ->
                                    volumeScanEnabled = enabled
                                    sharedPrefs.edit { putBoolean("VOLUME_KEY_SCAN", enabled) }
                                },
                                useCamera = if (hasCamera) cameraScanEnabled else null,
                                onUseCameraChange = { useCamera ->
                                    cameraScanEnabled = useCamera
                                    sharedPrefs.edit { putBoolean(CameraScanning.PREF_KEY, useCamera) }
                                },
                                screenOrientation = screenOrientation,
                                onScreenOrientationChange = { orientation ->
                                    screenOrientation = orientation
                                    sharedPrefs.edit { putString(ScreenOrientation.PREF_KEY, orientation.prefValue) }
                                    requestedOrientation = orientation.activityValue
                                },
                                apiKeyEnding = sharedPrefs.getString("API_TOKEN", null)?.trim()?.takeLast(4)?.takeIf { it.length == 4 },
                                apiKeyUser = grocyKeyUser,
                                screenTimeout = screenTimeoutState,
                                onScreenTimeoutChange = { timeout ->
                                    screenTimeoutState = timeout
                                    sharedPrefs.edit { putString(ScreenTimeout.PREF_KEY, timeout.prefValue) }
                                    applyScreenTimeout(timeout)
                                },
                                theme = themeChoice,
                                onThemeChange = { choice ->
                                    themeChoice = choice
                                    sharedPrefs.edit { putString(ThemeChoice.PREF_KEY, choice.prefValue) }
                                },
                                isProduceEnabled = produceEnabled,
                                onToggleProduce = { enabled ->
                                    produceEnabled = enabled
                                    sharedPrefs.edit { putBoolean(PRODUCE_ENABLED, enabled) }
                                },
                                isScanOnly = scanOnly,
                                scanOnlyLocked = userScanOnly,
                                aiAllowed = aiAllowed,
                                onToggleScanOnly = { enabled ->
                                    deviceScanOnly = enabled
                                    sharedPrefs.edit { putBoolean(SCAN_ONLY, enabled) }
                                    // Scan is the one screen left
                                    if (enabled) {
                                        lastBarTab = BasilTab.SCAN
                                        shellTab = BasilTab.SCAN
                                    }
                                    // Stock mode is Scan only's; without it, back to Purchase
                                    if (!enabled && it.currentMode.value == AppMode.INVENTORY) it.setMode(AppMode.PURCHASE)
                                },
                                locations = vmLocations,
                                onStartBatchMove = { locId, locName ->
                                    it.startBatchMove(locId, locName)
                                    shellTab = BasilTab.SCAN
                                },
                                deviceLocationId = deviceLocationId,
                                deviceLocationName = deviceLocationName,
                                onDeviceLocationChange = { location ->
                                    deviceLocationId = location?.id
                                    deviceLocationName = location?.name
                                    sharedPrefs.edit {
                                        if (location == null) {
                                            remove(PURCHASE_LOCATION_ID)
                                            remove(PURCHASE_LOCATION_NAME)
                                        } else {
                                            putInt(PURCHASE_LOCATION_ID, location.id)
                                            putString(PURCHASE_LOCATION_NAME, location.name)
                                        }
                                    }
                                    it.setDeviceLocationId(location?.id)
                                },
                                isDefaultHome = isDefaultHome,
                                onGrocyListsChanged = { it.reloadLocations() },
                                onOpenAndroidSettings = { openSystemSettings(Settings.ACTION_SETTINGS) },
                                onChangeHomeApp = {
                                    if (!openSystemSettings(Settings.ACTION_HOME_SETTINGS)) openSystemSettings(Settings.ACTION_SETTINGS)
                                },
                                onLogout = {
                                    // Clears everything, the scanner choice included, and
                                    // starts over from the first-run question
                                    sharedPrefs.edit {
                                        clear()
                                        // How the screen is mounted, its theme, and whether it's a
                                        // dedicated scanner aren't about the account; keep them
                                        putString(ScreenOrientation.PREF_KEY, screenOrientation.prefValue)
                                        putString(ScreenTimeout.PREF_KEY, screenTimeoutState.prefValue)
                                        putString(ThemeChoice.PREF_KEY, themeChoice.prefValue)
                                        putBoolean(SCAN_ONLY, deviceScanOnly)
                                    }
                                    // The admin's settings were for that account
                                    userScanOnly = false
                                    aiAllowed = true
                                    // Queued lookups read the server at run time, so one left
                                    // waiting could write into the next Grocy connected
                                    WorkManager.getInstance(applicationContext).cancelAllWork()
                                    lifecycleScope.launch { (application as BasilApplication).clearGrocyConnection() }
                                    shellTab = BasilTab.SCAN
                                    viewModel = null
                                    grocyKeyUser = null
                                    aiEnabledState = false
                                    hasGeminiKey = false
                                    resetDurationSeconds = 8
                                    soundEnabled = true
                                    vibrationEnabled = true
                                    volumeScanEnabled = true
                                    produceEnabled = true
                                    geminiModelState = GeminiConfig.DEFAULT_MODEL
                                    deviceLocationId = null
                                    deviceLocationName = null
                                    cameraScanEnabled = false
                                    sawHardwareScan = false
                                    extrasAskScanner = hasCamera
                                    currentScreen = "welcome"
                                },
                            )
                            // Tab bar back steps to the scanner first, then the usual home handling
                            BackHandler(enabled = shellTab != BasilTab.SCAN && shellTab != BasilTab.AUDIT && shellTab != BasilTab.SCAN_AUDIT) {
                                // Back from Settings returns to where it was opened from
                                shellTab = if (!shellTab.inBar) lastBarTab else BasilTab.SCAN
                            }
                            BasilTheme {
                                BasilShell(
                                    viewModel = basilVm,
                                    selectedTab = shellTab,
                                    onSelectTab = { tab ->
                                        if (shellTab.inBar) lastBarTab = shellTab
                                        shellTab = tab
                                    },
                                    onCloseSettings = { shellTab = lastBarTab },
                                    deviceSettings = deviceSettings,
                                    openChores = openChoresRequest && !scanOnly,
                                    onOpenChoresHandled = { openChoresRequest = false },
                                    openRecipes = openRecipesRequest && !scanOnly,
                                    onOpenRecipesHandled = { openRecipesRequest = false },
                                    productSheet = { target, stock, onEdit, onDismiss, access ->
                                        ProductStockSheet(
                                            // Scan-only devices look things up; editing products is for the full app
                                            scanner = it, target = target, stock = stock, onEdit = onEdit.takeUnless { scanOnly }, onDismiss = onDismiss,
                                            onStockChanged = { basilVm.refreshBackend(silent = true) },
                                            access = access,
                                        )
                                    },
                                    inventoryScans = inventoryScans,
                                    stockScans = stockScans,
                                    cameraSearch = cameraScanEnabled,
                                    searchCameraOpens = if (volumeKeysActive) searchCameraOpens else null,
                                    listScans = listScans,
                                    listCameraOpens = if (volumeKeysActive) listCameraOpens else null,
                                    onListShown = { listShown = it },
                                    auditScans = auditScans,
                                    auditCameraOpens = if (volumeKeysActive) auditCameraOpens else null,
                                    // Something the scan audit didn't expect: bought in through Scan's own
                                    // Purchase, which knows new products, dates and labels
                                    onAuditAdd = { code ->
                                        it.setMode(AppMode.PURCHASE)
                                        shellTab = BasilTab.SCAN
                                        it.onBarcodeScanned(code)
                                    },
                                    scanContent = {
                                        ScanScreen(
                                            viewModel = it,
                                            resetDurationSeconds = resetDurationSeconds,
                                            onCameraScan = onCameraScan,
                                            onManualScan = { code -> handleScan(code, fromHardware = false) },
                                            soundEnabled = soundEnabled,
                                            vibrationEnabled = vibrationEnabled,
                                            cameraTriggers = if (volumeKeysActive) scanCameraToggles else null,
                                            startCamera = startScanCamera,
                                            onCameraStarted = { startScanCamera = false },
                                            scanOnly = scanOnly,
                                            produceEnabled = produceEnabled,
                                        )
                                    },
                                )
                                if (showGeminiSheet) {
                                    SetupExtrasSheet(
                                        askScanner = false,
                                        hasCamera = hasCamera,
                                        defaultUseCamera = cameraScanEnabled,
                                        incomingScans = extrasScans,
                                        onDone = { _, key, _, _ ->
                                            showGeminiSheet = false
                                            saveGemini(key)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun savedDeviceLocationId(prefs: android.content.SharedPreferences): Int? =
        prefs.getInt(PURCHASE_LOCATION_ID, -1).takeIf { it >= 0 }

    private companion object {
        const val PURCHASE_LOCATION_ID = "PURCHASE_LOCATION_ID"
        const val PURCHASE_LOCATION_NAME = "PURCHASE_LOCATION_NAME"
        const val SCAN_ONLY = "SCAN_ONLY"
        // Scan only set for this user on Basil Server (/api/basil/me)
        const val USER_SCAN_ONLY = "USER_SCAN_ONLY"
        // The produce button on Scan; on unless turned off in Settings
        const val PRODUCE_ENABLED = "PRODUCE_ENABLED"
        // The server keeps each user's views (view_prefs), as last seen
        const val PREF_VIEW_PREFS = "VIEW_PREFS_SERVER"
    }

    // What an admin set for this user on Basil Server; a server without it allows everything.
    // Unreachable, the last answer stands.
    private suspend fun loadUserOptions(url: String, token: String, offered: Boolean, prefs: android.content.SharedPreferences) {
        val me = if (offered) runCatching { GrocyClientFactory.create(url, token).getMe() }.getOrNull() else null
        if (me == null && offered) return
        userScanOnly = me?.scanOnly ?: false
        aiAllowed = me?.aiAllowed ?: true
        prefs.edit {
            putBoolean(USER_SCAN_ONLY, userScanOnly)
            putBoolean(GeminiAccess.PREF_ALLOWED, aiAllowed)
        }
    }

    // Acting as someone (Act as), as Basil Web checks on loading: when Basil Server no longer lets this
    // key act as them (they're gone, or its user is no longer an admin), be yourself again. Offline,
    // the acting stands. Otherwise the names it gives go on the banner.
    private suspend fun checkActing(url: String, token: String) {
        val prefs = SecurePrefs.get(this)
        val session = ActAs.session.value ?: return
        if (ActAs.userIdFor(token) == null) {
            // Started on another key: nothing of it applies here
            ActAs.stop(prefs)
            return
        }
        val answer = runCatching { GrocyClientFactory.create(url, token).getAdminMe() }
        val me = answer.getOrNull()
        val code = (answer.exceptionOrNull() as? com.basil.grocyscanner.data.remote.GrocyHttpException)?.code
        if (me == null && code == null) return
        if (ActAs.refused(code, me?.actingBy != null)) {
            Log.w("BasilDebug", "Basil Server no longer lets this key act as user ${session.userId}")
            (application as BasilApplication).changeActing(null, "")
            return
        }
        if (me != null) ActAs.rename(prefs, me.user?.let(ActAs::nameOf) ?: session.name, me.actingBy?.let(ActAs::nameOf) ?: session.by)
    }

    // The user's menu order follows them: Basil Server keeps it, and this device saves changes there
    private suspend fun loadNavOrder(url: String, token: String, prefs: android.content.SharedPreferences) {
        val api = GrocyClientFactory.create(url, token)
        val read: suspend () -> Unit = {
            runCatching { api.getMyNav() }
                .onSuccess { NavOrder.set(prefs, it.items) }
                .onFailure { Log.w("BasilDebug", "Couldn't read the menu order: ${it.message}") }
        }
        read()
        NavOrder.serverSave = { ids -> runCatching { api.setMyNav(ids).isSuccessful }.getOrDefault(false) }
        // Sync now reads it again, for a change made on another device or Basil Web
        NavOrder.resync = read
    }

    // The screen the user opens on follows them too: Basil Server keeps it
    private suspend fun loadStartScreen(url: String, token: String, prefs: android.content.SharedPreferences) {
        val api = GrocyClientFactory.create(url, token)
        runCatching { api.getMyStart() }
            .onSuccess { StartScreen.set(prefs, it.screen) }
            .onFailure { Log.w("BasilDebug", "Couldn't read the start screen: ${it.message}") }
        StartScreen.serverSave = { id -> runCatching { api.setMyStart(id).isSuccessful }.getOrDefault(false) }
    }

    // Stock's sort and view, Chores' view and each list's view follow the user too (ViewPrefs). [offered] is the
    // server's answer, or null when it couldn't be asked: then the last answer stands, so changes made
    // offline wait for it.
    private suspend fun attachViewPrefs(url: String, token: String, offered: Boolean?, prefs: android.content.SharedPreferences) {
        val on = offered ?: prefs.getBoolean(PREF_VIEW_PREFS, false)
        if (offered != null) prefs.edit { putBoolean(PREF_VIEW_PREFS, offered) }
        if (!on) {
            ViewPrefs.serverSave = null
            ViewPrefs.resync = null
            return
        }
        val api = GrocyClientFactory.create(url, token)
        val store = (application as BasilApplication).settingsStore
        ViewPrefs.serverSave = { patch -> runCatching { api.setMyViews(patch) }.getOrNull() }
        ViewPrefs.resync = {
            runCatching { store.syncViews(read = { api.getMyViews() }, write = { api.setMyViews(it) }) }
                .onFailure { Log.w("BasilDebug", "Couldn't sync the views: ${it.message}") }
        }
        if (offered == true) ViewPrefs.resync?.invoke()
    }

    // Once per key: tell Basil Server this phone's name, so a paired key reads "Pixel 8", not "Phone · date"
    private suspend fun nameKey(url: String, token: String, prefs: android.content.SharedPreferences) {
        val marker = KeyName.marker(token)
        if (prefs.getString(KeyName.PREF_NAMED, null) == marker) return
        val name = KeyName.deviceName(
            Settings.Global.getString(contentResolver, Settings.Global.DEVICE_NAME),
            android.os.Build.MANUFACTURER,
            android.os.Build.MODEL,
        )
        runCatching { GrocyClientFactory.create(url, token).nameMyKey(name) }
            .onSuccess { if (it.isSuccessful) prefs.edit { putString(KeyName.PREF_NAMED, marker) } }
            .onFailure { Log.w("BasilDebug", "Couldn't name this phone's key: ${it.message}") }
    }

    // Gemini calls use this device's key, or Basil Server's when it offers one (see GeminiAccess)
    private fun initializeApi(url: String, token: String) {
        // The same Grocy client the tab screens use
        val grocyApi = GrocyScanApi(url, token)
        // The start screen as last seen; the launch waits for the server's (StartScreen.ready)
        StartScreen.load(SecurePrefs.get(this))
        StartScreen.serverSave = null

        lifecycleScope.launch {
            checkActing(url, token)
            // The tab screens read Grocy on their own; point them at the same server
            (application as BasilApplication).syncGrocyConnection(url, token)
            // Whether Basil Server offers its Gemini key, and looks up unknown barcodes, can change:
            // an admin adds a key, allows this user, or turns lookup off. Offline, the last answer stands.
            val prefs = SecurePrefs.get(this@MainActivity)
            // The menu's order as last seen, until the server answers
            NavOrder.load(prefs)
            NavOrder.serverSave = null
            NavOrder.resync = null
            val systemInfo = runCatching { GrocyClientFactory.create(url, token).getSystemInfo() }
            systemInfo
                .onSuccess { info ->
                    serverGemini = info.serverGemini
                    basilServer = info.basilServer
                    prefs.edit {
                        putBoolean(GeminiAccess.PREF_SERVER, info.serverGemini)
                        putBoolean(GeminiAccess.PREF_BASIL_SERVER, info.basilServer)
                    }
                    (application as BasilApplication).settingsStore.setUnknownBarcodeLookup(info.unknownBarcodeLookup)
                    (application as BasilApplication).settingsStore.setProductBrand(info.productBrand)
                    (application as BasilApplication).settingsStore.setDuplicateNames(info.duplicateNames)
                    (application as BasilApplication).settingsStore.setMealFields(info.mealFields)
                    loadUserOptions(url, token, info.userOptions, prefs)
                    // Acting as someone else names nothing of theirs
                    if (info.keyNames && !ActAs.acting) nameKey(url, token, prefs)
                    if (info.navOrder) loadNavOrder(url, token, prefs)
                    if (info.startScreen) loadStartScreen(url, token, prefs)
                    attachViewPrefs(url, token, info.viewPrefs, prefs)
                }
                .onFailure {
                    Log.w("BasilDebug", "Couldn't read the server's features: ${it.message}")
                    attachViewPrefs(url, token, null, prefs)
                }
            StartScreen.markReady()
            try {
                runInitialSetup(
                    grocyApi,
                    flagColumns = systemInfo.getOrNull()?.productFlags == true,
                    fieldColumns = systemInfo.getOrNull()?.productFields == true,
                    mealColumns = systemInfo.getOrNull()?.mealFields == true,
                )
            } catch (e: Exception) {
                Log.e("BasilDebug", "Schema setup failed, but continuing: ${e.message}")
            }
            grocyKeyUser = try {
                grocyApi.getCurrentUserName()
            } catch (e: Exception) {
                Log.w("BasilDebug", "Couldn't ask Grocy who the API key belongs to: ${e.message}")
                null
            }


            viewModel = ScannerViewModel(
                grocyApi,
                GeminiAccess.resolve(prefs),
                EnrichmentScheduler(applicationContext),
                GeminiConfig.model(SecurePrefs.get(this@MainActivity)),
                (application as BasilApplication).inventoryRepository,
                (application as BasilApplication).inventoryRepository,
            ).apply { setDeviceLocationId(savedDeviceLocationId(SecurePrefs.get(this@MainActivity))) }
        }
    }

    // flagColumns: the server keeps Leftover and Do Not Buy in product columns (Basil Server),
    // so their userfields aren't made. fieldColumns: the same for Parent Product, a group's
    // Expiration Strategy and a barcode's Auto Print Label. mealColumns: the same for a meal
    // plan entry's Instructions, AI Generated and Picture.
    private suspend fun runInitialSetup(api: GrocyScanApi, flagColumns: Boolean, fieldColumns: Boolean, mealColumns: Boolean) {
        val existingFields = api.getUserfieldDefinitions()

        // 1. Expiration Strategy for Product Groups
        val expStrategyExists = existingFields.any {
            it.name == "expiration_strategy" && it.entity == "product_groups"
        }
        if (!expStrategyExists && !fieldColumns) {
            Log.d("BasilDebug", "Injecting expiration_strategy field...")
            api.createUserfield(UserfieldCreateRequest())
        }

        // 2. Auto Print Label for Barcodes
        val autoPrintExists = existingFields.any {
            it.name == "auto_print_label" && it.entity == "product_barcodes"
        }
        if (!autoPrintExists && !fieldColumns) {
            Log.d("BasilDebug", "Injecting auto_print_label field...")
            api.createUserfield(UserfieldCreateRequest(
                name = "auto_print_label",
                caption = "Auto Print Label",
                type = "checkbox",
                entity = "product_barcodes",
                config = null
            ))
        }

        // 3. Do Not Buy for Products
        val doNotBuyExists = existingFields.any {
            it.name == "do_not_buy" && it.entity == "products"
        }
        if (!doNotBuyExists && !flagColumns) {
            Log.d("BasilDebug", "Injecting do_not_buy field...")
            api.createUserfield(UserfieldCreateRequest(
                name = "do_not_buy",
                caption = "Do Not Buy",
                type = "checkbox",
                entity = "products",
                config = null
            ))
        }

        // 4. Parent Product flag, set on parents Basil (or the nightly parent script) creates
        val parentProductExists = existingFields.any {
            it.name == "parent_product" && it.entity == "products"
        }
        if (!parentProductExists && !fieldColumns) {
            Log.d("BasilDebug", "Injecting parent_product field...")
            api.createUserfield(UserfieldCreateRequest(
                name = "parent_product",
                caption = "Generic Product",
                type = "checkbox",
                entity = "products",
                config = null
            ))
        }

        // Leftover flag: Basil deletes these products once they're eaten
        if (!flagColumns && existingFields.none { it.name == "leftover" && it.entity == "products" }) {
            Log.d("BasilDebug", "Injecting leftover field...")
            api.createUserfield(UserfieldCreateRequest(
                name = "leftover",
                caption = "Leftover",
                type = "checkbox",
                entity = "products",
                config = null
            ))
        }

        // 5. Meal plan entries: instructions and a picture, for the meal ideas Basil plans.
        // Grocy shows both on the entry, and Basil's Plan tab reads them back. Basil Server
        // has columns for them, and for AI Generated.
        if (!mealColumns && existingFields.none { it.name == "instructions" && it.entity == "meal_plan" }) {
            Log.d("BasilDebug", "Injecting meal_plan instructions field...")
            api.createUserfield(UserfieldCreateRequest(
                name = "instructions",
                caption = "Instructions",
                type = "text-multi-line",
                entity = "meal_plan",
                config = null
            ))
        }
        // And whether Basil's meal ideas (Gemini) came up with the entry
        if (!mealColumns && existingFields.none { it.name == "ai_generated" && it.entity == "meal_plan" }) {
            Log.d("BasilDebug", "Injecting meal_plan ai_generated field...")
            api.createUserfield(UserfieldCreateRequest(
                name = "ai_generated",
                caption = "AI Generated",
                type = "checkbox",
                entity = "meal_plan",
                config = null
            ))
        }
        if (!mealColumns && existingFields.none { it.name == "picture" && it.entity == "meal_plan" }) {
            Log.d("BasilDebug", "Injecting meal_plan picture field...")
            api.createUserfield(UserfieldCreateRequest(
                name = "picture",
                caption = "Picture",
                type = "image",
                entity = "meal_plan",
                config = null
            ))
        }

        Log.d("BasilDebug", "Grocy database schema check complete.")
    }
}