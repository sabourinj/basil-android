package com.basil.grocyscanner.ui.screens

import com.basil.grocyscanner.ui.inventory.GroupIcons
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.basil.grocyscanner.ui.components.EditTitleRow
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.basil.grocyscanner.ui.scan.ProduceIcon
import com.basil.grocyscanner.data.repository.GrocyEntity
import com.basil.grocyscanner.data.remote.ActAs
import androidx.compose.ui.draw.clip
import com.basil.grocyscanner.domain.model.ApiKeyEntry
import com.basil.grocyscanner.domain.model.ServerLists
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.launch
import com.basil.grocyscanner.domain.model.MealPlanSection
import com.basil.grocyscanner.domain.model.StockSort
import com.basil.grocyscanner.domain.model.UNGROUPED_CATEGORY_ID
import com.basil.grocyscanner.ui.sheetBelowHeader
import com.basil.grocyscanner.ui.theme.BasilScrim
import com.basil.grocyscanner.ui.scan.RESULT_FOREVER
import android.content.Context
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import com.basil.grocyscanner.ui.ScanSounds
import com.basil.grocyscanner.viewmodel.ScanSound
import com.basil.grocyscanner.ui.components.ChoiceChips
import com.basil.grocyscanner.ui.components.ChoiceChip
import com.basil.grocyscanner.data.local.PLAN_DAY_CHOICES
import com.basil.grocyscanner.data.local.UnknownBarcodeLookup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.BuildConfig
import com.basil.grocyscanner.R
import androidx.compose.ui.res.painterResource
import com.basil.grocyscanner.ScreenOrientation
import com.basil.grocyscanner.ScreenTimeout
import com.basil.grocyscanner.ui.components.FitText
import com.basil.grocyscanner.ui.BasilUiState
import com.basil.grocyscanner.data.GeminiModelOption
import com.basil.grocyscanner.data.GrocyLocation
import com.basil.grocyscanner.ui.DeviceLocationPicker
import com.basil.grocyscanner.ui.GeminiModelPicker
import com.basil.grocyscanner.ui.AttributionsDialog
import com.basil.grocyscanner.ui.OpenSourceLicensesDialog
import com.basil.grocyscanner.ui.theme.ThemeChoice
import com.basil.grocyscanner.ui.theme.isDark
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import com.basil.grocyscanner.ui.modelLabel

/**
 * Basil's own scanner and device settings, kept in SecurePrefs by MainActivity.
 * Built there and handed to the Settings tab, so every setting lives on one screen.
 */
class DeviceSettings(
    val isAiEnabled: Boolean,
    val onToggleAi: (Boolean) -> Unit,
    val geminiModel: String,
    val onGeminiModelChange: (String) -> Unit,
    // A Gemini key is saved on this device, whether or not AI is switched on
    val hasGeminiKey: Boolean,
    // Basil Server offers its own Gemini key
    val serverGemini: Boolean = false,
    // Basil Server rather than grocy: only the server's key is used, never this device's
    val basilServer: Boolean = false,
    val onForgetGeminiKey: () -> Unit,
    val loadGeminiModels: suspend () -> List<GeminiModelOption>,
    val resetDurationSeconds: Int,
    val onResetDurationChange: (Int) -> Unit,
    val isSoundEnabled: Boolean,
    val onToggleSound: (Boolean) -> Unit,
    val isVibrationEnabled: Boolean,
    val onToggleVibration: (Boolean) -> Unit,
    // Null hides the switch (hardware scanner devices)
    val isVolumeScanEnabled: Boolean?,
    val onToggleVolumeScan: (Boolean) -> Unit,
    // Camera or a hardware/keyboard scanner; null on devices without a camera
    val useCamera: Boolean?,
    val onUseCameraChange: (Boolean) -> Unit,
    val screenOrientation: ScreenOrientation,
    val onScreenOrientationChange: (ScreenOrientation) -> Unit,
    // The last few characters of the API key this device uses, and the Grocy user it
    // belongs to: Grocy keeps settings like new-product presets per user
    val apiKeyEnding: String?,
    val apiKeyUser: String?,
    val screenTimeout: ScreenTimeout,
    val onScreenTimeoutChange: (ScreenTimeout) -> Unit,
    // A dedicated scanner (PDA): only the Scan screen, without the tab bar
    val isScanOnly: Boolean,
    val onToggleScanOnly: (Boolean) -> Unit,
    // Scan only is set for this user on Basil Server, so the device can't turn it off
    val scanOnlyLocked: Boolean = false,
    // False: an admin turned AI off for this user on Basil Server, a key of their own included
    val aiAllowed: Boolean = true,
    val locations: List<GrocyLocation>,
    // Null id is "Item defaults"; the name is what was saved, for showing a location
    // that has since been deleted in Grocy
    val deviceLocationId: Int?,
    val deviceLocationName: String?,
    val onDeviceLocationChange: (GrocyLocation?) -> Unit,
    val onStartBatchMove: (Int, String) -> Unit,
    // Basil is Android's Home app (kiosk); offers the way back out
    val isDefaultHome: Boolean,
    val onOpenAndroidSettings: () -> Unit,
    val onChangeHomeApp: () -> Unit,
    val onLogout: () -> Unit,
    // Grocy's locations changed from Settings: Basil's own copy of them is read again
    val onGrocyListsChanged: () -> Unit = {},
    // The produce button on Scan, for fruit and vegetables without a barcode
    val isProduceEnabled: Boolean = true,
    val onToggleProduce: (Boolean) -> Unit = {},
    // Light, dark or as the device is set; this device's alone
    val theme: ThemeChoice = ThemeChoice.SYSTEM,
    val onThemeChange: (ThemeChoice) -> Unit = {},
)


/**
 * Which tab Settings was opened from: its settings come first, the rest wait behind Show all.
 * LIST is a custom list's screen, under More.
 */
enum class SettingsMode { SCAN, STOCK, SHOP, PLAN, MORE, LIST }

/** The custom list on screen, for its own card at the top of Settings: how it shows. Its fields are the header's pencil. */
class ListSettings(
    val label: String,
    val view: com.basil.grocyscanner.domain.model.EntityView,
    val onViewChange: (com.basil.grocyscanner.domain.model.EntityView) -> Unit,
)

private enum class SettingsSection { LIST, MENU, SCANNING, STOCK, SHOP, NOTIFICATIONS, MEAL_PLANNER, CHORES, INTELLIGENCE, DEVICE, GROCY, ABOUT }

private fun SettingsMode.sections(): List<SettingsSection> = when (this) {
    SettingsMode.SCAN -> listOf(SettingsSection.SCANNING)
    SettingsMode.STOCK -> listOf(SettingsSection.STOCK)
    SettingsMode.SHOP -> listOf(SettingsSection.SHOP, SettingsSection.NOTIFICATIONS)
    SettingsMode.PLAN -> listOf(SettingsSection.MEAL_PLANNER)
    // More's Settings card: the menu, this device and the server
    SettingsMode.MORE -> listOf(SettingsSection.MENU, SettingsSection.CHORES, SettingsSection.DEVICE, SettingsSection.GROCY)
    SettingsMode.LIST -> listOf(SettingsSection.LIST)
}

/**
 * The menu: which of its items ([items], id to label, in order) Basil opens on ([startId], null for
 * Scan), and a way into arranging the tab bar.
 */
class MenuSettings(
    val items: List<Pair<String, String>>,
    val startId: String?,
    val onStartChange: (String?) -> Unit,
    val onArrange: (() -> Unit)?,
)

/** One row of a settings card, and the words a search finds it by besides its card's heading. */
private class SettingRow(val words: String, val content: @Composable () -> Unit)

/** A heading and the card of rows under it. */
private class SettingBlock(
    val section: SettingsSection,
    val key: String,
    val label: String,
    val rows: List<SettingRow>,
)

/** Every word of [query] is somewhere in the card's heading or the row's words, ignoring case. */
private fun settingMatches(query: String, label: String, words: String): Boolean {
    val text = "$label $words".lowercase()
    return query.lowercase().split(' ').filter { it.isNotBlank() }.all { it in text }
}

private fun daysLabel(days: Int): String = if (days == 1) "1 day" else "$days days"

/** Adds, changes and deletes Grocy's locations, product groups and meal plan sections. */
class GrocyListActions(
    val onSave: (entity: GrocyEntity, id: Int?, fields: Map<String, Any?>, name: String) -> Unit,
    val onDelete: (entity: GrocyEntity, id: Int, name: String) -> Unit,
    val onReorderMealSections: (orderedIds: List<Int>) -> Unit,
)

/**
 * What Settings shows from the server besides locations, groups and meals, as Basil Web does: quantity
 * units, unit conversions, shopping lists and stores, the chores' Due soon, and on Basil Server the
 * admin page and your API keys.
 */
class ServerSettings(
    val lists: ServerLists,
    // Grocy's several shopping lists are on (or there are several anyway), and stores with prices
    val showShoppingLists: Boolean,
    val showStores: Boolean,
    val basilServer: Boolean,
    // How far ahead Chores shows what's coming up; null where Chores is off
    val choresSoonDays: Int?,
    val onChoresSoonDaysChange: (Int) -> Unit,
    val loadApiKeys: suspend () -> Result<List<ApiKeyEntry>>,
    val revokeApiKey: suspend (Int) -> Result<Unit>,
    // Basil Server lets admins act as another user (act_as)
    val actAs: Boolean = false,
    // Basil Server: a meal period can stop being suggested on Plan (meal_suggest)
    val mealSuggest: Boolean = false,
    val loadActAsChoices: suspend () -> Result<List<ActAs.Choice>> = { Result.success(emptyList()) },
    // Acts as the one picked, or stops (null); Basil starts again as them
    val onActAs: (ActAs.Choice?) -> Unit = {},
)

/**
 * Settings, in a sheet that comes up to just below the header; swipe it down to close.
 * It opens on the settings for [mode], the tab it was opened from, with every other
 * setting one tap away.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SettingsSheet(
    mode: SettingsMode,
    uiState: BasilUiState,
    device: DeviceSettings,
    onRefreshBackend: () -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onToggleExpiringAlerts: (Boolean) -> Unit,
    onChangeExpiringSoonDays: (Int) -> Unit,
    // The Default location for new products, kept on the server; null for Automatic
    onNewProductLocationChange: (Int?) -> Unit = {},
    // Plan's Days to show, on this device
    onPlanDaysChange: (Int) -> Unit = {},
    onStockSortChange: (StockSort) -> Unit,
    // Stock's List, Grid or Tiles
    onStockViewChange: (com.basil.grocyscanner.domain.model.EntityView) -> Unit = {},
    // Chores' By due date, By person or Mine; null where Chores is off
    onChoresViewChange: ((com.basil.grocyscanner.domain.model.ChoresView) -> Unit)?,
    // Overdue chore alerts; null where Chores is off
    onChoreAlertsChange: ((com.basil.grocyscanner.data.local.ChoreAlerts) -> Unit)? = null,
    // Grocy's meal plan sections, in its order
    mealSections: List<MealPlanSection>,
    grocyLists: GrocyListActions,
    onDismiss: () -> Unit,
    // The custom list on screen (SettingsMode.LIST); null elsewhere
    list: ListSettings? = null,
    // The menu's start screen and arranging; null where there's no menu (Scan only)
    menu: MenuSettings? = null,
    // Units, conversions, shopping lists, stores, Chores' Due soon and the Basil Server rows
    server: ServerSettings? = null,
    // Whether this user has a level ("view", "edit" or "manage") in a module, as Basil Server sets it
    // (GrocyFeatures.can): a module's settings show to those who can see it, its lists (locations,
    // shopping lists, the meals of a day) to those who can set it up. Everything, on grocy
    can: (module: String, level: String) -> Boolean = { _, _ -> true },
    // The outside sources whose data the household keeps, for Attributions (MoreController.sourceCredits)
    sourceCredits: suspend () -> List<com.basil.grocyscanner.ui.Attribution> = { emptyList() },
) {
    var showStartPicker by remember { mutableStateOf(false) }
    // Turning an alert on asks Android to allow notifications, if it hasn't yet (the cards that
    // offer it on Shop and Chores can be swiped away)
    val askNotify = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { }
    val notifyContext = LocalContext.current
    fun withNotify(on: Boolean) {
        if (on && androidx.core.content.ContextCompat.checkSelfPermission(notifyContext, android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) askNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }
    var showModelPicker by remember { mutableStateOf(false) }
    var showDeviceLocationPicker by remember { mutableStateOf(false) }
    var showScreenTimeoutPicker by remember { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }
    var showAttributions by remember { mutableStateOf(false) }
    var confirmDisconnect by remember { mutableStateOf(false) }
    var confirmForgetGemini by remember { mutableStateOf(false) }
    // A location, product group or meal being added or changed, and one about to be deleted
    var editing by remember { mutableStateOf<ListEdit?>(null) }
    var deleting by remember { mutableStateOf<ListEdit?>(null) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    var showDueSoonPicker by remember { mutableStateOf(false) }
    var showNewProductLocationPicker by remember { mutableStateOf(false) }
    var showChoresSoonPicker by remember { mutableStateOf(false) }
    var showApiKeys by remember { mutableStateOf(false) }
    var showActAs by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    var showPlanDaysPicker by remember { mutableStateOf(false) }
    // Searches every section, not just the tab's own
    var query by rememberSaveable { mutableStateOf("") }
    // Turning Sounds or Vibration on gives a sample of it, so you know it works
    val context = LocalContext.current
    val sounds = remember { ScanSounds(context.applicationContext) }
    DisposableEffect(sounds) { onDispose { sounds.release() } }
    val vibrator = remember {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
            ?.defaultVibrator?.takeIf { it.hasVibrator() }
    }
    val freezerIds = device.locations.filter { it.is_freezer == 1 }.map { it.id }.toSet()
    val locations = uiState.locations.mapNotNull { loc ->
        loc.id.toIntOrNull()?.let { id -> ListEdit(GrocyEntity.LOCATIONS, id, loc.name, isFreezer = id in freezerIds) }
    }
    val groups = uiState.categories
        .filter { it.id != UNGROUPED_CATEGORY_ID }
        .mapNotNull { group ->
            group.id.toIntOrNull()?.let { ListEdit(GrocyEntity.PRODUCT_GROUPS, it, group.name, strategy = group.expirationStrategy) }
        }
    val canSuggest = server?.mealSuggest == true
    val meals = mealSections.map { ListEdit(GrocyEntity.MEAL_PLAN_SECTIONS, it.id, it.name, timeInfo = it.timeInfo.orEmpty(), suggest = it.suggest, canSuggest = canSuggest) }
    val dueSoonDays = uiState.settings.expiringSoonDays
    // Unset, or a location the server no longer has, reads as Automatic
    val newProductLocationId = uiState.settings.newProductLocationId?.takeIf { id -> locations.any { it.id == id } }
    val lists = server?.lists ?: ServerLists()
    val units = lists.sortedUnits.map {
        ListEdit(GrocyEntity.QUANTITY_UNITS, it.id, it.name, plural = it.plural, description = it.description, originalDescription = it.description)
    }
    val conversions = lists.sharedConversions.map {
        ListEdit(GrocyEntity.QUANTITY_UNIT_CONVERSIONS, it.id, lists.conversionText(it), fromId = it.fromId, toId = it.toId, factor = it.factor)
    }
    val shoppingLists = lists.shoppingLists.map { ListEdit(GrocyEntity.SHOPPING_LISTS, it.id, it.name) }
    val stores = lists.stores.map {
        ListEdit(GrocyEntity.STORES, it.id, it.name, description = it.description, originalDescription = it.description)
    }
    val account = lists.account
    val adminAddress = ServerLists.adminAddress(account?.publicUrl, uiState.settings.grocyServerUrl)

    // Every setting, as headed cards of rows, each with the words a search finds it by
    val blocks = buildList {
        // The custom list on screen: List, Grid or Tiles
        list?.let { l ->
            add(SettingBlock(SettingsSection.LIST, "list", l.label, buildList {
                add(SettingRow("View list grid tiles layout") { ListViewRow(l.view, l.onViewChange) })
            }))
        }

        // The menu: where Basil opens, and the tab bar's order
        menu?.let { m ->
            add(SettingBlock(SettingsSection.MENU, "menu", "Menu", buildList {
                add(SettingRow("Opens on start screen launch home default") {
                    ValueRow(
                        icon = Icons.Default.Home,
                        title = "Opens on",
                        subtitle = "The screen Basil starts on",
                        value = m.items.firstOrNull { it.first == m.startId }?.second ?: "Scan",
                        onClick = { showStartPicker = true },
                    )
                })
                m.onArrange?.let { onArrange ->
                    add(SettingRow("Arrange tab bar order reorder icons more") {
                        NavRow(
                            icon = Icons.Default.Apps,
                            title = "Arrange the bar",
                            subtitle = "Or hold any icon on the bar",
                            onClick = onArrange,
                            testTag = "settings_arrange_bar",
                        )
                    })
                }
            }))
        }

        // Scanning: how barcodes come in, and what a scan does with them
        add(SettingBlock(SettingsSection.SCANNING, "scanning", "Scanning", buildList {
            device.useCamera?.let { useCamera ->
                add(SettingRow("scanner camera hardware keyboard") { ScannerChoiceRow(useCamera, device.onUseCameraChange) })
            }
            add(SettingRow("Scan only PDA tab bar") {
                SwitchRow(
                    icon = Icons.Default.Apps,
                    title = "Scan only",
                    subtitle = if (device.scanOnlyLocked) "Set for your account by an admin on Basil Server."
                        else "For a dedicated PDA: just the Scan screen, with no tab bar.",
                    checked = device.isScanOnly,
                    onCheckedChange = device.onToggleScanOnly,
                    enabled = !device.scanOnlyLocked,
                    testTag = "settings_scan_only_switch",
                )
            })
            add(SettingRow("Produce without barcodes fruit vegetables sticker PLU") {
                SwitchRow(
                    icon = null,
                    // The same pepper as the button on Scan
                    leading = { ProduceIcon(size = 24.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    title = "Produce without barcodes",
                    subtitle = "A button on Scan: pick fruit and vegetables by name or the code on their sticker.",
                    checked = device.isProduceEnabled,
                    onCheckedChange = device.onToggleProduce,
                    testTag = "settings_produce_switch",
                )
            })
            add(SettingRow("Device location purchases consumes") {
                val deviceLocation = device.deviceLocationId?.let { id -> device.locations.find { it.id == id } }
                val locationMissing = device.deviceLocationId != null && deviceLocation == null && device.locations.isNotEmpty()
                ValueRow(
                    icon = Icons.Default.Place,
                    title = "Device location",
                    subtitle = if (locationMissing) {
                        "No longer on the server; using item defaults"
                    } else {
                        "Purchases go here, and consumes take from here first. Best for fixed location devices."
                    },
                    subtitleColor = if (locationMissing) MaterialTheme.colorScheme.error else null,
                    value = when {
                        device.deviceLocationId == null -> "Item defaults"
                        deviceLocation != null -> deviceLocation.name
                        else -> device.deviceLocationName ?: "Item defaults"
                    },
                    valueColor = if (locationMissing) MaterialTheme.colorScheme.error else null,
                    onClick = { showDeviceLocationPicker = true },
                )
            })
            add(SettingRow("Scan result stays on screen seconds forever timer") {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    val forever = device.resetDurationSeconds == RESULT_FOREVER
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        RowIcon(Icons.Default.Timer)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Scan result stays on screen", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (forever) "Until you tap X or scan something else" else "You can always scan before result clears.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            if (forever) "Forever" else "${device.resetDurationSeconds}s",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    // 2 to 10 seconds, then Forever at the far end
                    Slider(
                        value = if (forever) FOREVER_STOP else device.resetDurationSeconds.toFloat(),
                        onValueChange = {
                            val seconds = it.roundToInt()
                            device.onResetDurationChange(if (seconds >= FOREVER_STOP.toInt()) RESULT_FOREVER else seconds)
                        },
                        valueRange = 2f..FOREVER_STOP,
                        steps = 8,
                        modifier = Modifier.padding(start = 38.dp),
                    )
                }
            })
            add(SettingRow("Sounds beep audio") {
                SwitchRow(
                    icon = Icons.AutoMirrored.Filled.VolumeUp,
                    title = "Sounds",
                    checked = device.isSoundEnabled,
                    onCheckedChange = { on ->
                        device.onToggleSound(on)
                        if (on) sounds.play(ScanSound.PRINTED)
                    },
                )
            })
            add(SettingRow("Vibration haptic") {
                SwitchRow(
                    icon = Icons.Default.Vibration,
                    title = "Vibration",
                    checked = device.isVibrationEnabled,
                    onCheckedChange = { on ->
                        device.onToggleVibration(on)
                        if (on) vibrator?.vibrate(VibrationEffect.createOneShot(200, VibrationEffect.DEFAULT_AMPLITUDE))
                    },
                )
            })
            device.isVolumeScanEnabled?.let { enabled ->
                add(SettingRow("Volume buttons scan camera") {
                    SwitchRow(
                        icon = Icons.Default.VolumeDown,
                        title = "Volume buttons scan",
                        subtitle = "Press a volume button to start the camera",
                        checked = enabled,
                        onCheckedChange = device.onToggleVolumeScan,
                    )
                })
            }
        }))

        val stockManage = can("stock", "manage")
        add(SettingBlock(SettingsSection.STOCK, "stock", "Stock", listOfNotNull(
            SettingRow("Sort order needs attention due date name") {
                StockSortRow(uiState.settings.stockSort, onStockSortChange)
            }.takeIf { can("stock", "view") },
            // The same three views as a custom list's, with the same switcher
            SettingRow("View list grid tiles layout cards rows") {
                ListViewRow(uiState.settings.stockView, onStockViewChange, tagPrefix = "settings_stock_view")
            }.takeIf { can("stock", "view") },
            SettingRow("Theme light dark system appearance") {
                ThemeRow(device.theme, device.onThemeChange)
            },
        )))
        // Where a new product goes when nothing chooses one, as Basil Web and iOS offer it
        val newProductLocationRow = SettingRow("Default location for new products automatic preset") {
            ValueRow(
                icon = Icons.Default.Place,
                title = "Default location for new products",
                subtitle = "Where a new product goes when nothing chooses one. Kept on the server, for every Basil app.",
                value = newProductLocationId?.let { id -> locations.firstOrNull { it.id == id }?.name } ?: "Automatic",
                onClick = { showNewProductLocationPicker = true },
            )
        }
        if (stockManage) add(SettingBlock(SettingsSection.STOCK, "locations", "Locations", listOf(newProductLocationRow) + grocyListRows(
            entries = locations,
            icon = { if (it.isFreezer) Icons.Default.AcUnit else Icons.Default.Place },
            subtitle = { if (it.isFreezer) "Freezer" else null },
            addLabel = "Add location",
            onEdit = { editing = it },
            onAdd = { editing = ListEdit(GrocyEntity.LOCATIONS, null, "") },
            testTagPrefix = "settings_location",
        )))
        if (stockManage) add(SettingBlock(SettingsSection.STOCK, "groups", "Product groups", grocyListRows(
            entries = groups,
            // The icon Stock shows for it, and its due date rule, as Basil Web shows them
            icon = { GroupIcons.forName(it.name) },
            subtitle = { "Due dates: " + strategyLabel(it.strategy) },
            addLabel = "Add product group",
            onEdit = { editing = it },
            onAdd = { editing = ListEdit(GrocyEntity.PRODUCT_GROUPS, null, "") },
            testTagPrefix = "settings_group",
        )))
        if (server != null && stockManage) {
            add(SettingBlock(SettingsSection.STOCK, "units", "Quantity units", grocyListRows(
                entries = units,
                icon = { Icons.Default.Inventory2 },
                subtitle = { ServerLists.pluralLabel(com.basil.grocyscanner.domain.model.QuantityUnit(0, it.name, it.plural)) },
                addLabel = "Add unit",
                onEdit = { editing = it },
                onAdd = { editing = ListEdit(GrocyEntity.QUANTITY_UNITS, null, "") },
                testTagPrefix = "settings_unit",
            )))
            add(SettingBlock(SettingsSection.STOCK, "conversions", "Unit conversions", grocyListRows(
                entries = conversions,
                icon = { Icons.Default.SwapHoriz },
                subtitle = { "Every product" },
                addLabel = "Add conversion",
                addSubtitle = "Like 1 pack = 6 cans",
                onEdit = { editing = it },
                onAdd = { editing = ListEdit(GrocyEntity.QUANTITY_UNIT_CONVERSIONS, null, "") },
                testTagPrefix = "settings_conversion",
                note = lists.productConversionCount.takeIf { it > 0 }?.let { n ->
                    "$n more for single products are in their Edit product on Basil Web."
                },
            )))
        }

        add(SettingBlock(SettingsSection.SHOP, "shop", "Shop", listOfNotNull(
            SettingRow("Due soon expiring days") {
                ValueRow(
                    icon = Icons.Default.Timer,
                    title = "Due soon",
                    subtitle = "What Shop, Stock and meal ideas count as due soon. Kept on the server, for every Basil app.",
                    value = daysLabel(dueSoonDays),
                    onClick = { showDueSoonPicker = true },
                )
            }.takeIf { can("stock", "view") || can("shopping_list", "view") },
        )))
        if (server?.showShoppingLists == true && can("shopping_list", "manage")) {
            add(SettingBlock(SettingsSection.SHOP, "shopping_lists", "Shopping lists", grocyListRows(
                entries = shoppingLists,
                icon = { Icons.Default.ShoppingCart },
                subtitle = { null },
                addLabel = "Add shopping list",
                onEdit = { editing = it },
                onAdd = { editing = ListEdit(GrocyEntity.SHOPPING_LISTS, null, "") },
                testTagPrefix = "settings_shopping_list",
            )))
        }
        if (server?.showStores == true && stockManage) {
            add(SettingBlock(SettingsSection.SHOP, "stores", "Stores", grocyListRows(
                entries = stores,
                icon = { Icons.Default.Storefront },
                subtitle = { it.description.ifBlank { null } },
                addLabel = "Add store",
                addSubtitle = "Where you buy things; a product can name its usual store",
                onEdit = { editing = it },
                onAdd = { editing = ListEdit(GrocyEntity.STORES, null, "") },
                testTagPrefix = "settings_store",
            )))
        }

        // Notifications: what Basil tells you about on its own, both about what's in stock
        if (can("stock", "view")) add(SettingBlock(SettingsSection.NOTIFICATIONS, "notifications", "Notifications", listOf(
            SettingRow("Low stock minimum digest alerts") {
                SwitchRow(
                    icon = Icons.Default.NotificationsActive,
                    title = "Low stock",
                    subtitle = "When a product drops below its minimum stock, plus a 12-hour digest",
                    checked = uiState.settings.notificationsEnabled,
                    onCheckedChange = { withNotify(it); onToggleNotifications(it) },
                    testTag = "settings_notifications_switch",
                )
            },
            SettingRow("Expiring soon due expired alerts photos") {
                SwitchRow(
                    icon = Icons.Default.Event,
                    title = "Expiring soon",
                    subtitle = "With product photos, for items that are expired or due within ${daysLabel(dueSoonDays)} (Due soon, under Shop)",
                    checked = uiState.settings.expiringAlertsEnabled,
                    onCheckedChange = { withNotify(it); onToggleExpiringAlerts(it) },
                    testTag = "settings_expiring_alerts_switch",
                )
            },
        )))

        // Days to show, as on Basil Web, then the meals of a day for someone who can set the plan up
        val planManage = can("meal_plan", "manage")
        if (can("meal_plan", "view")) add(SettingBlock(SettingsSection.MEAL_PLANNER, "meals", "Meal planner sections", listOf(
            SettingRow("Days to show plan days at a time") {
                ValueRow(
                    icon = Icons.Default.CalendarMonth,
                    title = "Days to show",
                    subtitle = "How many days Plan shows at a time",
                    value = daysLabel(uiState.settings.planDays),
                    onClick = { showPlanDaysPicker = true },
                )
            },
        ) + if (!planManage) emptyList() else grocyListRows(
            entries = meals,
            icon = { Icons.Default.Restaurant },
            subtitle = { listOfNotNull(it.timeInfo.ifBlank { null }, "Not suggested".takeIf { _ -> it.canSuggest && !it.suggest }).joinToString(" · ").ifBlank { null } },
            addLabel = "Add meal",
            onEdit = { editing = it },
            onAdd = { editing = ListEdit(GrocyEntity.MEAL_PLAN_SECTIONS, null, "", canSuggest = canSuggest) },
            onMove = { entry, by ->
                val ids = meals.mapNotNull { it.id }.toMutableList()
                val from = ids.indexOf(entry.id)
                val to = from + by
                if (from >= 0 && to in ids.indices) {
                    ids.add(to, ids.removeAt(from))
                    grocyLists.onReorderMealSections(ids)
                }
            },
            testTagPrefix = "settings_meal",
        )))

        onChoresViewChange?.let { onChange ->
            add(SettingBlock(SettingsSection.CHORES, "chores", "Chores", listOfNotNull(
                server?.choresSoonDays?.let { soon ->
                    SettingRow("Due soon chores days coming up ahead") {
                        ValueRow(
                            icon = Icons.Default.Timer,
                            title = "Due soon",
                            subtitle = "How far ahead Chores shows what's coming up. Kept on the server, for every Basil app.",
                            value = daysLabel(soon),
                            onClick = { showChoresSoonPicker = true },
                        )
                    }
                },
                SettingRow("Show chores view by due date by person mine") { ChoresViewRow(uiState.settings.choresView, onChange) },
            ) + listOfNotNull(onChoreAlertsChange?.let { onAlerts ->
                SettingRow("Overdue chores alerts notifications mine everyone") { ChoreAlertsRow(uiState.settings.choreAlerts, onAlerts) }
            })))
        }

        // Intelligence: what Basil asks Gemini
        add(SettingBlock(SettingsSection.INTELLIGENCE, "intelligence", "Intelligence", buildList {
            add(SettingRow("Gemini AI products expiry dates prices") {
                SwitchRow(
                    icon = Icons.Default.Psychology,
                    title = "Gemini AI",
                    subtitle = if (!device.aiAllowed) {
                        "Turned off for your account by an admin on Basil Server"
                    } else if (device.basilServer && !device.serverGemini) {
                        "Basil Server has no Gemini key. An admin adds one on the server's admin page"
                    } else if (device.basilServer || (device.serverGemini && !device.hasGeminiKey)) {
                        "Names products, reads expiry dates and estimates prices, with Basil Server's key"
                    } else {
                        "Names products, reads expiry dates and estimates prices"
                    },
                    checked = device.isAiEnabled,
                    onCheckedChange = device.onToggleAi,
                    enabled = device.aiAllowed && (!device.basilServer || device.serverGemini),
                )
            })
            if (device.isAiEnabled) {
                add(SettingRow("Gemini model AI") {
                    ValueRow(
                        icon = Icons.Default.AutoAwesome,
                        title = "Gemini model",
                        value = modelLabel(device.geminiModel),
                        onClick = { showModelPicker = true },
                    )
                })
            }
            if (device.hasGeminiKey) {
                add(SettingRow("Remove Gemini key API AI forget") {
                    NavRow(
                        icon = Icons.Default.LinkOff,
                        title = "Remove Gemini key",
                        subtitle = when {
                            device.basilServer -> "Not used on Basil Server, which uses its own key"
                            device.serverGemini -> "Use Basil Server's key instead"
                            else -> "Forget the API key saved on this device"
                        },
                        onClick = { confirmForgetGemini = true },
                        showChevron = false,
                        testTag = "settings_forget_gemini",
                    )
                })
            }
        }))

        // This device: its screen, and the way out to Android
        add(SettingBlock(SettingsSection.DEVICE, "device", "This device", buildList {
            add(SettingRow("Screen orientation rotation portrait landscape") {
                OrientationRow(device.screenOrientation, device.onScreenOrientationChange)
            })
            add(SettingRow("Screen timeout stays on") {
                ValueRow(
                    icon = Icons.Default.LightMode,
                    title = "Screen timeout",
                    subtitle = "How long the screen stays on without use while Basil is open",
                    value = device.screenTimeout.label,
                    onClick = { showScreenTimeoutPicker = true },
                )
            })
            add(SettingRow("Android settings system") {
                NavRow(
                    icon = Icons.Default.Settings,
                    title = "Android settings",
                    onClick = device.onOpenAndroidSettings,
                )
            })
            if (device.isDefaultHome) {
                add(SettingRow("Change Home app kiosk launcher") {
                    NavRow(
                        icon = Icons.Default.Home,
                        title = "Change Home app",
                        subtitle = "Basil is this device's Home app, so it opens on startup and when Home is pressed",
                        onClick = device.onChangeHomeApp,
                    )
                })
            }
        }))

        // The server: where everything is stored
        add(SettingBlock(SettingsSection.GROCY, "server", "Server", listOf(
            SettingRow("Basil Server Grocy address API key user sync now disconnect ${uiState.settings.grocyServerUrl} ${device.apiKeyUser.orEmpty()}") {
                GrocyServerRow(uiState, device, onRefreshBackend, onDisconnect = { confirmDisconnect = true })
            },
        ) + listOfNotNull(
            adminAddress?.takeIf { server?.basilServer == true && account?.isAdmin == true }?.let { url ->
                SettingRow("Server admin page accounts users API keys AI product lookup school menu") {
                    NavRow(
                        icon = Icons.Default.AdminPanelSettings,
                        title = "Server admin page",
                        subtitle = "Accounts, API keys, AI, product lookup, the school menu and more, in your browser",
                        onClick = { runCatching { uriHandler.openUri(url) } },
                        testTag = "settings_admin_page",
                    )
                }
            },
            // An admin acting as someone else signs nothing in as them
            server?.takeIf { it.basilServer && account != null && account.actingBy == null }?.let {
                SettingRow("Your API keys phones apps signed in revoke") {
                    NavRow(
                        icon = Icons.Default.Key,
                        title = "Your API keys",
                        subtitle = "The phones and apps signed in as you",
                        onClick = { showApiKeys = true },
                        testTag = "settings_api_keys",
                    )
                }
            },
            // As Basil Web: an admin may use Basil as someone else, and stop
            account?.takeIf { server?.basilServer == true && ActAs.offered(server.actAs, it.isAdmin, it.actingBy) }?.let { acc ->
                val actingBy = acc.actingBy
                SettingRow("Act as another user stop acting impersonate") {
                    NavRow(
                        icon = Icons.Default.SwapHoriz,
                        title = if (actingBy != null) "Stop acting as ${acc.userName ?: "this user"}" else "Act as…",
                        subtitle = if (actingBy != null) "Back to $actingBy" else "Use Basil as another user, with their access, until you stop",
                        onClick = { if (actingBy != null) server?.onActAs?.invoke(null) else showActAs = true },
                        testTag = if (actingBy != null) "settings_act_stop" else "settings_act_as",
                    )
                }
            },
        )))

        add(SettingBlock(SettingsSection.ABOUT, "about", "About", listOf(
            SettingRow("Basil version ${BuildConfig.VERSION_NAME}") {
                ValueRow(
                    icon = Icons.Default.Info,
                    title = "Basil",
                    subtitle = "Developed with ❤️ in Massachusetts\nby Justin Sabourin",
                    value = "v${BuildConfig.VERSION_NAME}",
                    onClick = null,
                )
            },
            SettingRow("Attributions PLU codes sounds fonts product data Open Food Facts") {
                NavRow(
                    icon = null,
                    title = "Attributions",
                    subtitle = "PLU codes, sounds and fonts",
                    onClick = { showAttributions = true },
                    testTag = "settings_attributions",
                )
            },
            SettingRow("Open source licenses") {
                NavRow(
                    icon = null,
                    title = "Open source licenses",
                    onClick = { showLicenses = true },
                )
            },
        )))
    }

    val own = mode.sections()
    val order = own + SettingsSection.entries.filter { it !in own }
    val searching = query.isNotBlank()
    val shown = order
        .filter { searching || showAll || it in own }
        .flatMap { section -> blocks.filter { it.section == section } }
        .mapNotNull { block ->
            val rows = if (searching) block.rows.filter { settingMatches(query, block.label, it.words) } else block.rows
            rows.takeIf { it.isNotEmpty() }?.let { block to it }
        }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.sheetBelowHeader(),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        scrimColor = BasilScrim,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .testTag("settings_sheet"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // The search box stays at the top while the settings scroll under it
            stickyHeader(key = "search") {
                SettingsSearchField(query = query, onQueryChange = { query = it })
            }
            shown.forEach { (block, rows) ->
                item(key = "${block.key}_label") { SectionLabel(block.label) }
                item(key = block.key) {
                    SettingsCard {
                        rows.forEachIndexed { index, row ->
                            if (index > 0) RowDivider()
                            row.content()
                        }
                    }
                }
            }
            if (searching && shown.isEmpty()) {
                item(key = "no_match") {
                    Text(
                        "No settings match “${query.trim()}”",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                    )
                }
            }
            if (!showAll && !searching) {
                item(key = "show_all") {
                    OutlinedButton(
                        onClick = { showAll = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .height(48.dp)
                            .testTag("settings_show_all"),
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Show all settings")
                    }
                }
            }
        }
    }

    if (showPlanDaysPicker) {
        AlertDialog(
            onDismissRequest = { showPlanDaysPicker = false },
            title = { Text("Days to show") },
            text = {
                Column {
                    Text(
                        "How many days Plan shows at a time, and how far its arrows move. On this device only.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    ChoiceChips(
                        options = PLAN_DAY_CHOICES.map { ChoiceChip(it, daysLabel(it)) },
                        selected = uiState.settings.planDays,
                        onSelect = { days ->
                            showPlanDaysPicker = false
                            if (days != uiState.settings.planDays) onPlanDaysChange(days)
                        },
                        testTagPrefix = "plan_days",
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showPlanDaysPicker = false }) { Text("Cancel") } },
        )
    }

    if (showDueSoonPicker) {
        val choices = (listOf(1, 2, 3, 5, 7, 10, 14, 30) + dueSoonDays).distinct().sorted()
        AlertDialog(
            onDismissRequest = { showDueSoonPicker = false },
            title = { Text("Due soon") },
            text = {
                Column {
                    Text(
                        "Products due within this many days count as due soon on Shop and Stock, and in meal ideas. It's kept on the server, so Basil's other apps use it too.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    ChoiceChips(
                        options = choices.map { ChoiceChip(it, daysLabel(it)) },
                        selected = dueSoonDays,
                        onSelect = { days ->
                            showDueSoonPicker = false
                            if (days != dueSoonDays) onChangeExpiringSoonDays(days)
                        },
                        testTagPrefix = "due_soon",
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showDueSoonPicker = false }) { Text("Cancel") } },
        )
    }

    if (showNewProductLocationPicker) {
        // 0 is Automatic: the setting's -1 on the server
        val choices = listOf(ChoiceChip(0, "Automatic")) +
            locations.mapNotNull { loc -> loc.id?.let { ChoiceChip(it, loc.name) } }
        AlertDialog(
            onDismissRequest = { showNewProductLocationPicker = false },
            title = { Text("Default location for new products") },
            text = {
                Column {
                    Text(
                        "Where a new product goes when nothing chooses one. Kept on the server, for every Basil app.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                    Text(
                        "Automatic: A location named Default, else the first one added; produce goes to a fridge",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    ChoiceChips(
                        options = choices,
                        selected = newProductLocationId ?: 0,
                        onSelect = { id ->
                            showNewProductLocationPicker = false
                            val picked = id.takeIf { it > 0 }
                            if (picked != newProductLocationId) onNewProductLocationChange(picked)
                        },
                        testTagPrefix = "new_product_location",
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showNewProductLocationPicker = false }) { Text("Cancel") } },
        )
    }

    if (showChoresSoonPicker && server?.choresSoonDays != null) {
        val now = server.choresSoonDays
        AlertDialog(
            onDismissRequest = { showChoresSoonPicker = false },
            title = { Text("Chores due soon") },
            text = {
                Column {
                    Text(
                        "Chores due within this many days show as coming up. It's kept on the server, so Basil's other apps use it too.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    ChoiceChips(
                        options = (listOf(1, 2, 3, 5, 7, 14) + now).distinct().sorted().map { ChoiceChip(it, daysLabel(it)) },
                        selected = now,
                        onSelect = { days ->
                            showChoresSoonPicker = false
                            if (days != now) server.onChoresSoonDaysChange(days)
                        },
                        testTagPrefix = "chores_soon",
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showChoresSoonPicker = false }) { Text("Cancel") } },
        )
    }
    if (showActAs && server != null) {
        ActAsDialog(
            load = server.loadActAsChoices,
            onPick = { showActAs = false; server.onActAs(it) },
            onDismiss = { showActAs = false },
        )
    }
    if (showApiKeys && server != null) {
        ApiKeysDialog(
            load = server.loadApiKeys,
            revoke = server.revokeApiKey,
            onRevokedThisDevice = { showApiKeys = false; device.onLogout() },
            onDismiss = { showApiKeys = false },
        )
    }

    editing?.let { edit ->
        val save = { saved: ListEdit ->
            editing = null
            grocyLists.onSave(saved.entity, saved.id, saved.fields(meals.size), saved.name)
            // The device location picker reads Basil's own copy of the locations
            if (saved.entity == GrocyEntity.LOCATIONS) device.onGrocyListsChanged()
        }
        val delete = {
            editing = null
            deleting = edit
        }
        if (edit.entity == GrocyEntity.QUANTITY_UNIT_CONVERSIONS) {
            ConversionEditDialog(
                edit = edit,
                lists = lists,
                onSave = save,
                onDelete = delete,
                onDismiss = { editing = null },
            )
        } else {
            ListEditDialog(
                edit = edit,
                onSave = save,
                onDelete = delete,
                onDismiss = { editing = null },
            )
        }
    }
    deleting?.let { edit ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            icon = { Icon(Icons.Default.Delete, contentDescription = null) },
            title = { Text("Delete ${edit.name}?") },
            text = { Text(edit.deleteNote()) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleting = null
                        edit.id?.let { id -> grocyLists.onDelete(edit.entity, id, edit.name) }
                        if (edit.entity == GrocyEntity.LOCATIONS) device.onGrocyListsChanged()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("settings_delete_confirm"),
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }

    if (showModelPicker) {
        GeminiModelPicker(
            current = device.geminiModel,
            loadModels = device.loadGeminiModels,
            onSelect = { model ->
                showModelPicker = false
                if (model != device.geminiModel) device.onGeminiModelChange(model)
            },
            onDismiss = { showModelPicker = false },
        )
    }
    if (showStartPicker && menu != null) {
        AlertDialog(
            onDismissRequest = { showStartPicker = false },
            title = { Text("Opens on") },
            text = {
                ChoiceChips(
                    options = listOf(ChoiceChip<String?>(null, "Scan")) +
                        menu.items.filter { it.first != "scan" }.map { ChoiceChip<String?>(it.first, it.second) },
                    selected = menu.startId?.takeIf { id -> menu.items.any { it.first == id } },
                    onSelect = { id ->
                        showStartPicker = false
                        menu.onStartChange(id)
                    },
                    testTagPrefix = "start_screen",
                )
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showStartPicker = false }) { Text("Cancel") } },
        )
    }
    if (showScreenTimeoutPicker) {
        AlertDialog(
            onDismissRequest = { showScreenTimeoutPicker = false },
            title = { Text("Screen timeout") },
            text = {
                Column {
                    Text(
                        "While Basil is open, the screen stays on this long after the last touch or scan. Device setting leaves it to Android.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    ChoiceChips(
                        options = ScreenTimeout.entries.map { ChoiceChip(it, it.label) },
                        selected = device.screenTimeout,
                        onSelect = { option ->
                            showScreenTimeoutPicker = false
                            device.onScreenTimeoutChange(option)
                        },
                        testTagPrefix = "screen_timeout",
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showScreenTimeoutPicker = false }) { Text("Cancel") } },
        )
    }

    if (showDeviceLocationPicker) {
        DeviceLocationPicker(
            locations = device.locations,
            currentId = device.deviceLocationId,
            onPick = { location ->
                showDeviceLocationPicker = false
                device.onDeviceLocationChange(location)
            },
            onDismiss = { showDeviceLocationPicker = false },
        )
    }
    if (showAttributions) {
        AttributionsDialog(onDismiss = { showAttributions = false }, sources = sourceCredits)
    }
    if (showLicenses) {
        OpenSourceLicensesDialog(onDismiss = { showLicenses = false })
    }
    if (confirmForgetGemini) {
        AlertDialog(
            onDismissRequest = { confirmForgetGemini = false },
            icon = { Icon(Icons.Default.LinkOff, contentDescription = null) },
            title = { Text("Disconnect Gemini") },
            text = {
                Text(
                    if (device.serverGemini) "Basil forgets your Gemini API key and uses Basil Server's key from now on."
                    else "Basil forgets your Gemini API key and turns Gemini AI off. To use it again, you'll enter or scan a key again."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmForgetGemini = false
                        device.onForgetGeminiKey()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { confirmForgetGemini = false }) { Text("Cancel") }
            },
        )
    }
    if (confirmDisconnect) {
        AlertDialog(
            onDismissRequest = { confirmDisconnect = false },
            icon = { Icon(Icons.Default.LinkOff, contentDescription = null) },
            title = { Text("Disconnect from the server?") },
            text = {
                Text("Basil forgets this server, its API key and this device's settings. Nothing on the server is touched.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDisconnect = false
                        device.onLogout()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Disconnect") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDisconnect = false }) { Text("Cancel") }
            },
        )
    }
}

/** Searches the settings as you type; the X clears it. */
@Composable
private fun SettingsSearchField(query: String, onQueryChange: (String) -> Unit) {
    val focus = LocalFocusManager.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(top = 4.dp, bottom = 4.dp),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text("Search settings") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = if (query.isNotEmpty()) {
                { IconButton(onClick = { onQueryChange("") }) { Icon(Icons.Default.Close, contentDescription = "Clear search") } }
            } else null,
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_search"),
        )
    }
}

/** The server Basil uses (Basil Server or grocy), with Sync now and Disconnect. */
@Composable
private fun GrocyServerRow(
    uiState: BasilUiState,
    device: DeviceSettings,
    onRefreshBackend: () -> Unit,
    onDisconnect: () -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            RowIcon(Icons.Default.Dns)
            Column(modifier = Modifier.weight(1f)) {
                Text("Server", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = uiState.settings.grocyServerUrl.ifBlank { "Not connected" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                device.apiKeyEnding?.let { ending ->
                    Text(
                        text = listOfNotNull(
                            device.apiKeyUser?.takeIf { it.isNotBlank() }?.let { "User: $it" },
                            "API Key: ****$ending",
                        ).joinToString(" | "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = onRefreshBackend,
                enabled = !uiState.isRefreshingBackend,
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("settings_grocy_sync_button"),
            ) {
                if (uiState.isRefreshingBackend) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(8.dp))
                FitText("Sync now")
            }
            OutlinedButton(
                onClick = onDisconnect,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
            ) {
                Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                FitText("Disconnect")
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.secondary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 6.dp, top = 12.dp, bottom = 2.dp),
    )
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp), content = content)
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
        modifier = Modifier.padding(start = 54.dp),
    )
}

@Composable
private fun RowIcon(icon: ImageVector?) {
    Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RowText(title: String, subtitle: String?, subtitleColor: Color? = null, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        subtitle?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = subtitleColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SwitchRow(
    icon: ImageVector?,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    testTag: String? = null,
    // Drawn in place of [icon], for an icon that isn't a vector
    leading: (@Composable () -> Unit)? = null,
    // False: shown, but set elsewhere (by an admin on Basil Server)
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (leading != null) Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) { leading() } else RowIcon(icon)
        RowText(title, subtitle, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier,
        )
    }
}

@Composable
private fun ValueRow(
    icon: ImageVector,
    title: String,
    value: String,
    onClick: (() -> Unit)?,
    subtitle: String? = null,
    subtitleColor: Color? = null,
    valueColor: Color? = null,
) {
    BoxWithConstraints {
        // A small screen (a PDA) gives the title most of the row and lets the value wrap
        val narrow = maxWidth < 360.dp
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            RowIcon(icon)
            RowText(title, subtitle, subtitleColor, modifier = Modifier.weight(1f))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = valueColor ?: MaterialTheme.colorScheme.secondary,
                fontWeight = FontWeight.Bold,
                maxLines = if (narrow) 2 else 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = if (narrow) Modifier.weight(0.6f, fill = false) else Modifier.widthIn(max = 160.dp),
            )
        }
    }
}

@Composable
private fun NavRow(
    icon: ImageVector?,
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
    showChevron: Boolean = true,
    testTag: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        RowIcon(icon)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (showChevron) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OrientationRow(current: ScreenOrientation, onChange: (ScreenOrientation) -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            RowIcon(Icons.Default.ScreenRotation)
            Text("Screen orientation", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(modifier = Modifier.height(10.dp))
        val options = ScreenOrientation.entries
        ChoiceSegments(
            labels = options.map { it.label },
            selectedIndex = options.indexOf(current),
            onSelect = { onChange(options[it]) },
        )
    }
}

//** Chores by due date, by person, or just this user's: the same choice as the toggle on Chores. */
@Composable
private fun ChoresViewRow(view: com.basil.grocyscanner.domain.model.ChoresView, onChange: (com.basil.grocyscanner.domain.model.ChoresView) -> Unit) {
    val views = com.basil.grocyscanner.domain.model.ChoresView.entries
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            RowIcon(Icons.Default.Groups)
            RowText(
                "Show chores",
                when (view) {
                    com.basil.grocyscanner.domain.model.ChoresView.PERSON -> "A card per person, once chores are assigned"
                    com.basil.grocyscanner.domain.model.ChoresView.MINE -> "Just your turns, once chores are assigned"
                    else -> "Overdue, today, soon and later"
                },
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        ChoiceSegments(
            labels = views.map { it.label },
            selectedIndex = views.indexOf(view),
            onSelect = { onChange(views[it]) },
            modifier = Modifier.testTag("settings_chores_view"),
        )
    }
}

/** Overdue chore alerts: off, only this user's turns, or everyone's. Turning them on asks Android to allow notifications. */
@Composable
private fun ChoreAlertsRow(
    current: com.basil.grocyscanner.data.local.ChoreAlerts,
    onChange: (com.basil.grocyscanner.data.local.ChoreAlerts) -> Unit,
) {
    val options = com.basil.grocyscanner.data.local.ChoreAlerts.entries
    val askPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { }
    val context = LocalContext.current
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            RowIcon(Icons.Default.NotificationsActive)
            RowText(
                "Overdue alerts",
                when (current) {
                    com.basil.grocyscanner.data.local.ChoreAlerts.OFF -> "No alerts when chores are late"
                    com.basil.grocyscanner.data.local.ChoreAlerts.MINE -> "When a chore that's your turn is overdue"
                    com.basil.grocyscanner.data.local.ChoreAlerts.EVERYONE -> "When anyone's chore is overdue"
                },
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        ChoiceSegments(
            labels = options.map { it.label },
            selectedIndex = options.indexOf(current),
            onSelect = { i ->
                val picked = options[i]
                if (picked != com.basil.grocyscanner.data.local.ChoreAlerts.OFF &&
                    androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
                    android.content.pm.PackageManager.PERMISSION_GRANTED
                ) askPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                onChange(picked)
            },
            modifier = Modifier.testTag("settings_chore_alerts"),
        )
    }
}

/**
 * A custom list's view, or Stock's: compact rows, cards, or tiles with the picture first, as the list's
 * icons. Kept per list.
 */
@Composable
private fun ListViewRow(
    current: com.basil.grocyscanner.domain.model.EntityView,
    onChange: (com.basil.grocyscanner.domain.model.EntityView) -> Unit,
    tagPrefix: String = "entity_view",
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        RowIcon(Icons.Default.Apps)
        RowText("View", current.label, modifier = Modifier.weight(1f))
        com.basil.grocyscanner.ui.more.EntityViewSwitcher(current, onChange, tagPrefix = tagPrefix)
    }
}

// The slider stop past 10 seconds that means Forever
private const val FOREVER_STOP = 11f

@Composable
private fun ScannerChoiceRow(useCamera: Boolean, onChange: (Boolean) -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            RowIcon(Icons.Default.QrCodeScanner)
            Column {
                Text("Scan with", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (useCamera) "This device's camera" else "A built-in, USB or Bluetooth barcode scanner",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        ChoiceSegments(
            labels = listOf("Camera", "Barcode scanner"),
            selectedIndex = if (useCamera) 0 else 1,
            onSelect = { onChange(it == 0) },
            modifier = Modifier.testTag("settings_scanner_choice"),
        )
    }
}

/**
 * A pick-one row of segments, indented under its setting's title. The fill marks the
 * choice, with no tick, and a label too long for its segment shrinks to fit.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoiceSegments(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = Modifier.padding(start = 38.dp)) {
        SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
            labels.forEachIndexed { index, label ->
                SegmentedButton(
                    selected = index == selectedIndex,
                    onClick = { onSelect(index) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = labels.size),
                    icon = {},
                ) {
                    FitText(label)
                }
            }
        }
    }
}

/**
 * One row of Grocy's lists as Settings edits it (a location, product group, meal, unit, conversion,
 * shopping list or store); [id] null is a new one. A conversion's [name] is how it reads, "1 Pack = 6 Cans".
 */
private data class ListEdit(
    val entity: GrocyEntity,
    val id: Int?,
    val name: String,
    val isFreezer: Boolean = false,
    val timeInfo: String = "",
    // A meal Plan offers to fill when it's open, where the server has the setting ([canSuggest])
    val suggest: Boolean = true,
    val canSuggest: Boolean = false,
    val strategy: String? = null,
    // A unit's plural; a unit's or store's description, and what it was, so it's only sent when changed
    // (grocy keeps it as HTML, which plain text would replace)
    val plural: String = "",
    val description: String = "",
    val originalDescription: String = "",
    // A conversion: 1 [fromId] is [factor] [toId]
    val fromId: Int? = null,
    val toId: Int? = null,
    val factor: Double? = null,
) {
    val what: String
        get() = when (entity) {
            GrocyEntity.LOCATIONS -> "location"
            GrocyEntity.PRODUCT_GROUPS -> "product group"
            GrocyEntity.MEAL_PLAN_SECTIONS -> "meal"
            GrocyEntity.QUANTITY_UNITS -> "unit"
            GrocyEntity.QUANTITY_UNIT_CONVERSIONS -> "conversion"
            GrocyEntity.SHOPPING_LISTS -> "shopping list"
            GrocyEntity.STORES -> "store"
        }

    /** Grocy's first shopping list is the one every app falls back to, so it stays. */
    val canDelete: Boolean get() = id != null && !(entity == GrocyEntity.SHOPPING_LISTS && id == 1)

    /** The dialog's title: a shopping list has only its name, so changing it is renaming it. */
    val dialogTitle: String
        get() = when {
            id == null -> "Add $what"
            entity == GrocyEntity.SHOPPING_LISTS -> "Rename shopping list"
            else -> "Edit $what"
        }

    private fun MutableMap<String, Any?>.putDescription() {
        if (description != originalDescription) put("description", description)
    }

    /** What Grocy is sent; a new meal goes after the [mealCount] there are. */
    fun fields(mealCount: Int): Map<String, Any?> = when (entity) {
        GrocyEntity.LOCATIONS -> mapOf("name" to name, "is_freezer" to if (isFreezer) 1 else 0)
        // The due date rule: Basil Server's column, or grocy's userfield (the data source sorts out which)
        GrocyEntity.PRODUCT_GROUPS -> mapOf("name" to name, GROUP_STRATEGY to (strategy ?: STRATEGIES.first().first))
        GrocyEntity.MEAL_PLAN_SECTIONS -> buildMap {
            put("name", name)
            put("time_info", timeInfo.ifBlank { null })
            if (canSuggest) put("suggest", if (suggest) 1 else 0)
            if (id == null) put("sort_number", (mealCount + 1) * 10)
        }
        GrocyEntity.QUANTITY_UNITS -> buildMap {
            put("name", name)
            put("name_plural", plural.ifBlank { name })
            putDescription()
        }
        // From Settings, a conversion is for every product
        GrocyEntity.QUANTITY_UNIT_CONVERSIONS -> mapOf("from_qu_id" to fromId, "to_qu_id" to toId, "factor" to factor, "product_id" to null)
        GrocyEntity.SHOPPING_LISTS -> mapOf("name" to name)
        GrocyEntity.STORES -> buildMap {
            put("name", name)
            putDescription()
        }
    }

    fun deleteNote(): String = when (entity) {
        GrocyEntity.LOCATIONS -> "It comes off the server, which won't delete a location that still holds stock or is a product's default."
        GrocyEntity.PRODUCT_GROUPS -> "It comes off the server, and its products are left without a group."
        GrocyEntity.MEAL_PLAN_SECTIONS -> "It comes out of the meal planner. Meals planned in it lose their section."
        GrocyEntity.QUANTITY_UNITS -> "It comes off the server, which won't delete a unit a product still uses."
        GrocyEntity.QUANTITY_UNIT_CONVERSIONS -> "It comes off the server; every product stops converting these units."
        GrocyEntity.SHOPPING_LISTS -> "It comes off the server, and its items are deleted with it."
        GrocyEntity.STORES -> "It comes off the server, and products that name it as their store are left without one."
    }
}

private const val GROUP_STRATEGY = "expiration_strategy"

/** A product group's due date rules, as Basil Web and the userfield's presets name them. */
private val STRATEGIES = listOf(
    "ai_estimate" to "AI Estimate",
    "user_entry" to "User Entry",
    "not_required" to "Not Required",
)

/** A product group's due date rule, in words: unset is AI Estimate, as scanning treats it. */
private fun strategyLabel(strategy: String?): String =
    STRATEGIES.firstOrNull { it.first == (strategy ?: "ai_estimate") }?.second ?: strategy.orEmpty()

/** The Stock list's order: one chip per way to sort, with what the chosen one does. */
@Composable
private fun StockSortRow(current: StockSort, onChange: (StockSort) -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            RowIcon(Icons.AutoMirrored.Filled.Sort)
            RowText("Sort order", current.description, modifier = Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(8.dp))
        ChoiceChips(
            options = StockSort.entries.map { ChoiceChip(it, it.label) },
            selected = current,
            onSelect = onChange,
            testTagPrefix = "stock_sort",
            modifier = Modifier.padding(start = 38.dp),
        )
    }
}

/** Light, dark or as the device is set, as Basil Web's Theme row offers: kept on this device. */
@Composable
private fun ThemeRow(current: ThemeChoice, onChange: (ThemeChoice) -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            RowIcon(if (current.isDark()) Icons.Default.DarkMode else Icons.Default.LightMode)
            RowText("Theme", current.description, modifier = Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(8.dp))
        ChoiceChips(
            options = ThemeChoice.entries.map { ChoiceChip(it, it.label) },
            selected = current,
            onSelect = onChange,
            testTagPrefix = "theme",
            modifier = Modifier.padding(start = 38.dp),
        )
    }
}

/**
 * One of Grocy's lists: a row each, tapped to rename or delete, and a last row to add one.
 * With [onMove], each row has arrows to move it up or down the list.
 */
/** A row per location, product group or meal, each opening its editor, then the Add row. */
private fun grocyListRows(
    entries: List<ListEdit>,
    icon: (ListEdit) -> ImageVector,
    subtitle: (ListEdit) -> String?,
    addLabel: String,
    onEdit: (ListEdit) -> Unit,
    onAdd: () -> Unit,
    testTagPrefix: String,
    onMove: ((ListEdit, by: Int) -> Unit)? = null,
    addSubtitle: String? = null,
    // A line of words after the rows, before Add
    note: String? = null,
): List<SettingRow> = entries.mapIndexed { index, entry ->
    SettingRow("${entry.name} ${subtitle(entry).orEmpty()}") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(onClickLabel = "Edit ${entry.name}") { onEdit(entry) }
                .testTag("${testTagPrefix}_${entry.id}")
                .padding(start = 16.dp, end = if (onMove != null) 4.dp else 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            RowIcon(icon(entry))
            RowText(entry.name, subtitle(entry), modifier = Modifier.weight(1f))
            if (onMove != null) {
                IconButton(onClick = { onMove(entry, -1) }, enabled = index > 0) {
                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move ${entry.name} up")
                }
                IconButton(onClick = { onMove(entry, 1) }, enabled = index < entries.lastIndex) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move ${entry.name} down")
                }
            } else {
                Icon(
                    Icons.Default.Edit,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
} + listOfNotNull(note?.let { text ->
    SettingRow(text) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 54.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        )
    }
}) + SettingRow("$addLabel ${addSubtitle.orEmpty()}") {
    NavRow(
        icon = Icons.Default.Add,
        title = addLabel,
        subtitle = addSubtitle,
        onClick = onAdd,
        showChevron = false,
        testTag = "${testTagPrefix}_add",
    )
}

/** Names a new location, product group or meal, or renames one; a freezer switch or a time where Grocy has one. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ListEditDialog(
    edit: ListEdit,
    onSave: (ListEdit) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(edit) { mutableStateOf(edit.name) }
    var freezer by remember(edit) { mutableStateOf(edit.isFreezer) }
    var time by remember(edit) { mutableStateOf(edit.timeInfo) }
    var suggest by remember(edit) { mutableStateOf(edit.suggest) }
    var strategy by remember(edit) { mutableStateOf(edit.strategy ?: STRATEGIES.first().first) }
    var plural by remember(edit) { mutableStateOf(edit.plural) }
    var description by remember(edit) { mutableStateOf(edit.description) }
    // What Basil Web suggests in an empty name
    val example = when (edit.entity) {
        GrocyEntity.MEAL_PLAN_SECTIONS -> "Dinner"
        GrocyEntity.QUANTITY_UNITS -> "Can"
        GrocyEntity.SHOPPING_LISTS -> "Costco run"
        GrocyEntity.STORES -> "Costco"
        else -> null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            EditTitleRow(
                title = edit.dialogTitle,
                deleteDescription = "Delete ${edit.what}",
                deleteTag = "settings_edit_delete",
                onDelete = if (edit.canDelete) onDelete else null,
            )
        },
        text = {
            // Scrolls under Save and Cancel, which the dialog keeps in sight
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    placeholder = example?.let { { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_edit_name"),
                )
                if (edit.entity == GrocyEntity.QUANTITY_UNITS) {
                    OutlinedTextField(
                        value = plural,
                        onValueChange = { plural = it },
                        label = { Text("Plural") },
                        placeholder = { Text("Cans") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        modifier = Modifier.fillMaxWidth().testTag("settings_edit_plural"),
                    )
                }
                if (edit.entity == GrocyEntity.QUANTITY_UNITS || edit.entity == GrocyEntity.STORES) {
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Description") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth().testTag("settings_edit_description"),
                    )
                }
                if (edit.entity == GrocyEntity.LOCATIONS) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { freezer = !freezer },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Freezer", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Stock put here uses the product's frozen shelf life",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = freezer, onCheckedChange = { freezer = it })
                    }
                }
                if (edit.entity == GrocyEntity.PRODUCT_GROUPS) {
                    Text("Due dates when scanned in", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        STRATEGIES.forEach { (key, label) ->
                            androidx.compose.material3.FilterChip(
                                selected = strategy == key,
                                onClick = { strategy = key },
                                label = { Text(label) },
                                modifier = Modifier.testTag("settings_edit_strategy_$key"),
                            )
                        }
                    }
                    Text(
                        "AI Estimate uses the product's shelf life (or Gemini's guess); User Entry asks each time; Not Required books without a date.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (edit.entity == GrocyEntity.MEAL_PLAN_SECTIONS) {
                    OutlinedTextField(
                        value = time,
                        onValueChange = { time = it },
                        label = { Text("Time") },
                        placeholder = { Text("e.g. 18:00") },
                        supportingText = { Text("Meal ideas and leftovers use it to know when a meal has passed") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (edit.canSuggest) Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Suggest meals", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Off, Plan doesn't offer to fill it when it's open, as for snacks or desserts planned now and then. You can still add to it with +.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = suggest, onCheckedChange = { suggest = it }, modifier = Modifier.testTag("settings_meal_suggest"))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        edit.copy(
                            name = name.trim(), isFreezer = freezer, timeInfo = time.trim(), suggest = suggest, strategy = strategy,
                            plural = plural.trim(), description = description.trim(),
                        )
                    )
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("settings_edit_save"),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** A conversion for every product: 1 of one unit is so many of another, as Basil Web edits it. */
@Composable
private fun ConversionEditDialog(
    edit: ListEdit,
    lists: ServerLists,
    onSave: (ListEdit) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val units = lists.sortedUnits
    var from by remember(edit) { mutableStateOf(edit.fromId) }
    var to by remember(edit) { mutableStateOf(edit.toId) }
    var amount by remember(edit) { mutableStateOf(edit.factor?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }.orEmpty()) }
    val factor = amount.trim().replace(',', '.').toDoubleOrNull()
    val problem = ServerLists.conversionProblem(from, to, factor)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            EditTitleRow(
                title = edit.dialogTitle,
                subtitle = "For every product that uses these units",
                deleteDescription = "Delete conversion",
                deleteTag = "settings_edit_delete",
                onDelete = if (edit.canDelete) onDelete else null,
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (units.isEmpty()) {
                    Text("Add a quantity unit first.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    UnitPicker("1 of this unit", units, from, { from = it }, "settings_conversion_from")
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("is this many") },
                        placeholder = { Text("6") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth().testTag("settings_conversion_factor"),
                    )
                    UnitPicker("of this unit", units, to, { to = it }, "settings_conversion_to")
                    // Says what's missing once something is picked or typed
                    if (problem != null && (from != null || to != null || amount.isNotBlank())) {
                        Text(problem, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val saved = edit.copy(fromId = from, toId = to, factor = factor)
                    val text = lists.conversionText(
                        com.basil.grocyscanner.domain.model.UnitConversion(0, null, from ?: 0, to ?: 0, factor ?: 0.0),
                    )
                    onSave(saved.copy(name = text))
                },
                enabled = problem == null,
                modifier = Modifier.testTag("settings_edit_save"),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** A quantity unit, picked from a menu of them by name. */
@Composable
private fun UnitPicker(
    label: String,
    units: List<com.basil.grocyscanner.domain.model.QuantityUnit>,
    selected: Int?,
    onSelect: (Int) -> Unit,
    testTag: String,
) {
    var open by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            OutlinedButton(
                onClick = { open = true },
                modifier = Modifier.fillMaxWidth().testTag(testTag),
            ) {
                Text(
                    units.firstOrNull { it.id == selected }?.name ?: "Pick a unit",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                units.forEach { unit ->
                    DropdownMenuItem(text = { Text(unit.name) }, onClick = { open = false; onSelect(unit.id) })
                }
            }
        }
    }
}

/** Act as: everyone on Basil Server but you, to use Basil as until you stop, as Basil Web lists them. */
@Composable
private fun ActAsDialog(
    load: suspend () -> Result<List<ActAs.Choice>>,
    onPick: (ActAs.Choice) -> Unit,
    onDismiss: () -> Unit,
) {
    var people by remember { mutableStateOf<List<ActAs.Choice>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        load().onSuccess { people = it }.onFailure { error = "Couldn't list users: " + (it.message ?: "the server said no") }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.SwapHoriz, contentDescription = null) },
        title = { Text("Act as") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Basil works as this user, with their access, until you stop. What you do is done in their name.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
                when {
                    error != null -> Text(error.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    people == null -> CircularProgressIndicator(modifier = Modifier.size(24.dp).align(Alignment.CenterHorizontally))
                    people.orEmpty().isEmpty() -> Text("There's no one else to act as.", style = MaterialTheme.typography.bodyMedium)
                    else -> people.orEmpty().forEach { person ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onPick(person) }
                                .padding(horizontal = 8.dp, vertical = 10.dp)
                                .testTag("settings_act_as_${person.id}"),
                        ) {
                            Text(person.label, style = MaterialTheme.typography.titleSmall)
                            person.sub?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * The phones and apps signed in as you on Basil Server, each by its name, last four characters and
 * when it was last used, with Revoke. Revoking the key this device uses signs Basil out here too.
 */
@Composable
private fun ApiKeysDialog(
    load: suspend () -> Result<List<ApiKeyEntry>>,
    revoke: suspend (Int) -> Result<Unit>,
    onRevokedThisDevice: () -> Unit,
    onDismiss: () -> Unit,
) {
    var keys by remember { mutableStateOf<List<ApiKeyEntry>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var revoking by remember { mutableStateOf<ApiKeyEntry?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        load().onSuccess { keys = it }.onFailure { error = "Couldn't list your keys: " + (it.message ?: "the server said no") }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Key, contentDescription = null) },
        title = { Text("Your API keys") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Each phone or app signed in as you has its own key. Revoke one and it's signed out at once.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                when {
                    error != null -> Text(error.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    keys == null -> CircularProgressIndicator(modifier = Modifier.size(24.dp).align(Alignment.CenterHorizontally))
                    keys.orEmpty().isEmpty() -> Text("No keys.", style = MaterialTheme.typography.bodyMedium)
                    else -> keys.orEmpty().forEach { key ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().testTag("settings_api_key_${key.id}")) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(key.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    listOfNotNull(key.preview, ServerLists.lastUsedLabel(key.lastUsed), "this device".takeIf { key.thisDevice })
                                        .joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(
                                onClick = { revoking = key },
                                enabled = !busy,
                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            ) { Text("Revoke") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
    revoking?.let { key ->
        AlertDialog(
            onDismissRequest = { revoking = null },
            title = { Text("Revoke ${key.name}?") },
            text = {
                Text(
                    if (key.thisDevice) "This device uses this key: Basil signs out here too."
                    else "Whatever uses it is signed out at once. This can't be undone."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        revoking = null
                        busy = true
                        scope.launch {
                            revoke(key.id)
                                .onSuccess {
                                    if (key.thisDevice) onRevokedThisDevice()
                                    else load().onSuccess { keys = it }
                                }
                                .onFailure { error = "Couldn't revoke it: " + (it.message ?: "the server said no") }
                            busy = false
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("settings_api_key_revoke_confirm"),
                ) { Text("Revoke") }
            },
            dismissButton = { TextButton(onClick = { revoking = null }) { Text("Cancel") } },
        )
    }
}
