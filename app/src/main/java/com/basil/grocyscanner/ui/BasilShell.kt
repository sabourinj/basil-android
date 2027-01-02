package com.basil.grocyscanner.ui

import com.basil.grocyscanner.domain.model.ManualProduct
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.MoveDown
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.SnackbarResult
import com.basil.grocyscanner.ui.more.ChoreSheet
import com.basil.grocyscanner.ui.more.ChoresScreen
import com.basil.grocyscanner.ui.more.DashboardScreen
import com.basil.grocyscanner.ui.more.ActivityScreen
import com.basil.grocyscanner.ui.more.EntityItemSheet
import com.basil.grocyscanner.ui.more.EntitySetupSheet
import com.basil.grocyscanner.ui.more.FieldDialog
import com.basil.grocyscanner.ui.more.FieldLogActions
import com.basil.grocyscanner.ui.more.ItemLabelActions
import com.basil.grocyscanner.domain.model.ItemLabels
import com.basil.grocyscanner.ui.more.EntityScreen
import com.basil.grocyscanner.ui.more.MoreHub
import com.basil.grocyscanner.ui.more.MorePage
import com.basil.grocyscanner.ui.more.RecipeSheet
import com.basil.grocyscanner.ui.more.RecipesScreen
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.TakeoutDining
import com.basil.grocyscanner.ui.components.LeftoverSheet
import androidx.compose.material3.AlertDialog
import com.basil.grocyscanner.ui.more.AddRecipeDialog
import com.basil.grocyscanner.ui.more.RecipeImportProgress
import com.basil.grocyscanner.ui.more.rememberRecipeImportPickers
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import com.basil.grocyscanner.ui.screens.AuditScreen
import com.basil.grocyscanner.ui.screens.ScanAuditScreen
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import kotlinx.coroutines.launch
import com.basil.grocyscanner.data.NavOrder
import com.basil.grocyscanner.data.local.DatabaseBackendMode
import com.basil.grocyscanner.data.StartScreen
import com.basil.grocyscanner.data.SecurePrefs
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import com.basil.grocyscanner.ui.components.BasilSnackbar
import com.basil.grocyscanner.ui.components.BasilSnackbarVisuals
import com.basil.grocyscanner.ui.components.LocalBasilMessage
import com.basil.grocyscanner.ui.components.isErrorMessage
import com.basil.grocyscanner.ui.components.OfflineChip
import com.basil.grocyscanner.ui.components.offlineExplanation
import com.basil.grocyscanner.ui.components.offlineMessage
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalContext
import com.basil.grocyscanner.ui.theme.BasilAccent
import com.basil.grocyscanner.ui.components.AiSparkle
import com.basil.grocyscanner.ui.components.PhotoViewerHost
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Lifecycle
import com.basil.grocyscanner.R
import com.basil.grocyscanner.ui.components.BasilHeader
import com.basil.grocyscanner.ui.components.EditItemSheet
import com.basil.grocyscanner.ui.components.ProductBarcodeActions
import com.basil.grocyscanner.ui.components.ProductMoreActions
import com.basil.grocyscanner.ui.screens.InventoryScreen
import com.basil.grocyscanner.ui.screens.RestockScreen
import com.basil.grocyscanner.ui.screens.PlanScreen
import com.basil.grocyscanner.ui.components.StockIcons
import com.basil.grocyscanner.ui.screens.DeviceSettings
import com.basil.grocyscanner.ui.screens.ServerSettings
import com.basil.grocyscanner.ui.inventory.ProductTarget
import com.basil.grocyscanner.ui.inventory.SheetAccess
import com.basil.grocyscanner.ui.inventory.SheetStock
import com.basil.grocyscanner.domain.model.StockGroup
import com.basil.grocyscanner.ui.rememberCameraScanner
import kotlinx.coroutines.flow.Flow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.basil.grocyscanner.ui.screens.SettingsSheet
import com.basil.grocyscanner.ui.screens.SettingsMode
import com.basil.grocyscanner.ui.screens.ListSettings
import com.basil.grocyscanner.ui.screens.MenuSettings
import com.basil.grocyscanner.ui.screens.GrocyListActions
import com.basil.grocyscanner.ui.theme.BasilHeader

/** The tabs. Saved by name, so the open tab survives turning the device. */
enum class BasilTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    // Settings isn't in the tab bar: the header's gear opens it
    val inBar: Boolean = true,
) {
    // Scan first: scanning is what Basil is for, and the tab it opens on
    SCAN(R.string.nav_scan, Icons.Filled.QrCodeScanner, Icons.Outlined.QrCodeScanner),
    INVENTORY(R.string.nav_inventory, StockIcons.Filled, StockIcons.Outlined),
    PLAN(R.string.nav_plan, Icons.Filled.Restaurant, Icons.Outlined.Restaurant),
    RESTOCK(R.string.nav_restock, Icons.Filled.ShoppingCart, Icons.Outlined.ShoppingCart),
    // Recipes, Chores and what's moved off the bar, as Basil Web's More
    MORE(R.string.nav_more, Icons.Filled.GridView, Icons.Outlined.GridView),
    SETTINGS(R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, inBar = false),
    // Opened from the Stock tab's header
    AUDIT(R.string.nav_audit, Icons.Filled.Style, Icons.Outlined.Style, inBar = false),
    // The audit by scanning, opened from the same place
    SCAN_AUDIT(R.string.nav_scan_audit, Icons.Filled.QrCodeScanner, Icons.Outlined.QrCodeScanner, inBar = false),
    ;

    companion object {
        val barTabs: List<BasilTab> = entries.filter { it.inBar }
    }
}

/** Whether this user may see [tab] (Basil Server's module levels; everything on grocy). */
fun com.basil.grocyscanner.data.remote.GrocyFeatures.shows(tab: BasilTab): Boolean = when (tab) {
    BasilTab.SCAN -> scan
    BasilTab.INVENTORY, BasilTab.AUDIT, BasilTab.SCAN_AUDIT -> stock
    BasilTab.PLAN -> mealPlan
    BasilTab.RESTOCK -> shoppingList
    BasilTab.MORE, BasilTab.SETTINGS -> true
}

/**
 * Basil's tabbed layout. Inventory, Shop and Settings read Grocy through [viewModel];
 * Scan is the scanner, passed in as [scanContent] with its header actions in [scanActions].
 * Every tab shares one Basil header.
 */
@Composable
fun BasilShell(
    viewModel: BasilViewModel,
    selectedTab: BasilTab,
    onSelectTab: (BasilTab) -> Unit,
    // Where Settings' close button goes back to
    onCloseSettings: () -> Unit,
    deviceSettings: DeviceSettings,
    scanActions: @Composable RowScope.() -> Unit = {},
    scanContent: @Composable () -> Unit,
    // The product sheet with Basil's stock actions, for a product picked or scanned on Inventory
    // onEdit is null for a user without Edit on Stock (Basil Server)
    productSheet: @Composable (target: ProductTarget, stock: List<SheetStock>, onEdit: ((productId: Int) -> Unit)?, onDismiss: () -> Unit, access: SheetAccess) -> Unit,
    // Scans from a hardware scanner while Inventory is open: they search
    inventoryScans: Flow<String>? = null,
    // Whether the Inventory search offers the camera
    cameraSearch: Boolean = false,
    // Volume presses on Stock: each opens the search camera (and the next closes it)
    searchCameraOpens: Flow<Unit>? = null,
    // Scans in Scan only's Stock mode: they open the product's stock sheet, on any tab
    stockScans: Flow<String>? = null,
    // Scans while a custom entity's screen is up (More › Books): they search it
    listScans: Flow<String>? = null,
    // Volume presses there: each opens its search camera
    listCameraOpens: Flow<Unit>? = null,
    // Told whether a custom entity's screen is up, so scans go to it rather than to Scan
    onListShown: (Boolean) -> Unit = {},
    // Scans while the scan audit is up: each ticks its product off the list
    auditScans: Flow<String>? = null,
    // Volume presses there: each opens its camera
    auditCameraOpens: Flow<Unit>? = null,
    // A scan the audit didn't expect, to be bought in through Scan's Purchase
    onAuditAdd: ((String) -> Unit)? = null,
    // An overdue chores notification was tapped: open Chores
    openChores: Boolean = false,
    onOpenChoresHandled: () -> Unit = {},
    openRecipes: Boolean = false,
    onOpenRecipesHandled: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingSteps by viewModel.pendingSteps.collectAsStateWithLifecycle()
    var productTarget by remember { mutableStateOf<ProductTarget?>(null) }
    // A scanned barcode searches, and opens its product when Grocy knows it
    fun searchFromScan(code: String) {
        viewModel.setSearchQuery(code)
        productTarget = ProductTarget.Scanned(code)
    }
    LaunchedEffect(inventoryScans) { inventoryScans?.collect { searchFromScan(it) } }
    LaunchedEffect(stockScans) { stockScans?.collect { productTarget = ProductTarget.Scanned(it, fromScanScreen = true) } }
    var showTransferPicker by remember { mutableStateOf(false) }
    // Settings: a sheet over the tab it was opened from
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var showLeftover by remember { mutableStateOf(false) }
    var confirmDiscardAudit by remember { mutableStateOf(false) }
    val audit by viewModel.audit.collectAsStateWithLifecycle()
    // Leaving an audit with swipes not yet applied asks first
    fun closeAudit() {
        val session = audit.session
        if (session != null && audit.outcome == null && session.goneCount > 0) {
            confirmDiscardAudit = true
        } else {
            viewModel.endAudit()
            onCloseSettings()
        }
    }
    BackHandler(enabled = selectedTab == BasilTab.AUDIT) { closeAudit() }

    var confirmDiscardScanAudit by remember { mutableStateOf(false) }
    val scanAudit by viewModel.scanAudit.collectAsStateWithLifecycle()
    // Leaving with rows found but the review not applied asks first
    fun closeScanAudit() {
        val session = scanAudit.session
        if (session != null && scanAudit.outcome == null && session.foundCount > 0) {
            confirmDiscardScanAudit = true
        } else {
            viewModel.endScanAudit()
            onCloseSettings()
        }
    }
    BackHandler(enabled = selectedTab == BasilTab.SCAN_AUDIT && scanAudit.session?.reviewing != true) { closeScanAudit() }
    LaunchedEffect(selectedTab, scanAudit.session) {
        if (selectedTab == BasilTab.SCAN_AUDIT && scanAudit.session == null) onCloseSettings()
    }
    LaunchedEffect(auditScans) { auditScans?.collect { viewModel.scanAuditScan(it) } }
    val openAuditCamera = rememberCameraScanner(onScan = { viewModel.scanAuditScan(it) }, closeOnVolumeKeys = auditCameraOpens != null)
    LaunchedEffect(auditCameraOpens, cameraSearch) {
        if (cameraSearch) auditCameraOpens?.collect { openAuditCamera() }
    }
    // After the app was closed in the middle of one, there's no audit left to show
    LaunchedEffect(selectedTab, audit.session) {
        if (selectedTab == BasilTab.AUDIT && audit.session == null) onCloseSettings()
    }
    val openSearchCamera = rememberCameraScanner(onScan = { searchFromScan(it) }, closeOnVolumeKeys = searchCameraOpens != null)
    LaunchedEffect(searchCameraOpens, cameraSearch) {
        if (cameraSearch) searchCameraOpens?.collect { openSearchCamera() }
    }
    val snackbarHostState = remember { SnackbarHostState() }

    // Scans change stock behind these screens' backs: re-read Grocy when they come up
    LaunchedEffect(selectedTab) {
        when (selectedTab) {
            BasilTab.INVENTORY, BasilTab.RESTOCK -> viewModel.refreshBackend(silent = true)
            BasilTab.PLAN -> viewModel.loadMealPlan()
            else -> Unit
        }
    }
    val mealPlan by viewModel.mealPlan.collectAsStateWithLifecycle()
    val planNews by viewModel.planNews.collectAsStateWithLifecycle()
    // The household's pantry staples, on meal ideas and recipe import, with Basil Server
    val pantryStaples by viewModel.more.staples.collectAsStateWithLifecycle()
    val recipeNews by viewModel.recipeNews.collectAsStateWithLifecycle()
    val recipeImportHidden by viewModel.recipeImportHidden.collectAsStateWithLifecycle()

    // More: Grocy's feature flags decide which of its pages show
    val features by viewModel.more.features.collectAsStateWithLifecycle()
    val recipes by viewModel.more.recipes.collectAsStateWithLifecycle()
    val dashboard by viewModel.more.dashboard.collectAsStateWithLifecycle()
    val recent by viewModel.more.recent.collectAsStateWithLifecycle()
    val activityState by viewModel.more.activity.collectAsStateWithLifecycle()
    val chores by viewModel.more.chores.collectAsStateWithLifecycle()
    val choreUndo by viewModel.more.choreUndo.collectAsStateWithLifecycle()
    val entities by viewModel.more.entities.collectAsStateWithLifecycle()
    var morePage by rememberSaveable { mutableStateOf(MorePage.HUB) }
    LaunchedEffect(openChores) {
        if (!openChores) return@LaunchedEffect
        morePage = MorePage.CHORES
        onSelectTab(BasilTab.MORE)
        onOpenChoresHandled()
    }
    LaunchedEffect(features.pantryStaples) { viewModel.more.loadStaples() }
    val staplesPicker: (@Composable () -> Unit)? = if (!features.pantryStaples) null else ({
        com.basil.grocyscanner.ui.more.PantryStaplesPicker(
            state = pantryStaples,
            canEdit = features.can("recipes", "edit"),
            onChange = viewModel.more::setStaples,
        )
    })
    // A recipe import's notification was tapped: Recipes, where the new recipe opens
    LaunchedEffect(openRecipes) {
        if (!openRecipes) return@LaunchedEffect
        if (features.recipes) {
            morePage = MorePage.RECIPES
            onSelectTab(BasilTab.MORE)
        }
        onOpenRecipesHandled()
    }
    // A recipe imported while you were elsewhere opens when you come to Recipes
    LaunchedEffect(selectedTab, morePage, recipeNews) {
        if (selectedTab == BasilTab.MORE && morePage == MorePage.RECIPES && recipeNews != null) {
            viewModel.takeRecipeNews()?.let { viewModel.more.openRecipe(it) }
        }
    }
    // The custom entity open under More
    var entityId by rememberSaveable { mutableStateOf<Int?>(null) }
    // The shopping list's add box, opened by the floating + button
    var shopAddOpen by rememberSaveable { mutableStateOf(false) }
    // The flags, and what's due for More's badge, once Basil opens
    LaunchedEffect(Unit) { viewModel.more.load() }
    LaunchedEffect(selectedTab, morePage) {
        if (selectedTab != BasilTab.MORE) return@LaunchedEffect
        when (morePage) {
            MorePage.HUB -> viewModel.more.load()
            MorePage.RECIPES -> viewModel.more.loadRecipes()
            MorePage.CHORES -> viewModel.more.loadChores()
            MorePage.ENTITY -> entityId?.let { viewModel.more.loadItems(it) }
            MorePage.DASHBOARDS -> viewModel.more.loadDashboard()
            MorePage.ACTIVITY -> viewModel.more.openActivity()
        }
    }
    // A tab this user can't see (a module set to None, or Scan without Edit on Stock) opens the first they can
    LaunchedEffect(features, selectedTab) {
        if (!features.shows(selectedTab)) BasilTab.barTabs.firstOrNull { features.shows(it) }?.let(onSelectTab)
    }
    // A page Grocy has turned off, or this user can't see, goes back to More's list
    LaunchedEffect(features, morePage) {
        if ((morePage == MorePage.RECIPES && !features.recipes) || (morePage == MorePage.CHORES && !features.chores) ||
            (morePage == MorePage.DASHBOARDS && !features.dashboardsPage) || (morePage == MorePage.ACTIVITY && !features.activityPage)
        ) morePage = MorePage.HUB
    }
    // Each entity has a search of its own
    LaunchedEffect(entityId) { viewModel.more.setEntityQuery("") }
    // The custom entity whose screen is up, if one is: a scan searches it, never buys it as groceries
    val listOnScreen = entityId.takeIf { selectedTab == BasilTab.MORE && morePage == MorePage.ENTITY }
    // The list whose History (its Log fields added up) is open, from the header
    var historyFor by remember { mutableStateOf<Int?>(null) }
    val currentListOnScreen by rememberUpdatedState(listOnScreen)
    SideEffect { onListShown(listOnScreen != null) }
    DisposableEffect(Unit) { onDispose { onListShown(false) } }
    fun scanIntoList(code: String) {
        currentListOnScreen?.let { viewModel.more.scanIntoList(it, code) }
    }
    LaunchedEffect(listScans) { listScans?.collect { scanIntoList(it) } }
    val openListCamera = rememberCameraScanner(onScan = { scanIntoList(it) }, closeOnVolumeKeys = listCameraOpens != null)
    LaunchedEffect(listCameraOpens, cameraSearch) {
        if (cameraSearch) listCameraOpens?.collect { openListCamera() }
    }
    BackHandler(enabled = selectedTab == BasilTab.MORE && morePage != MorePage.HUB) { morePage = MorePage.HUB }
    // The More tab tapped again from one of its pages goes back to its list, like Back
    val reselectOrSelect: (BasilTab) -> Unit = { tab ->
        if (tab == BasilTab.MORE && selectedTab == BasilTab.MORE) morePage = MorePage.HUB else onSelectTab(tab)
    }

    // Basil on screen or not: meal ideas notify only while it isn't
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val activity = LocalContext.current as? android.app.Activity
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.setAppInFront(true)
                // A rotation stops the activity too, but Basil hasn't been left
                Lifecycle.Event.ON_STOP -> if (activity?.isChangingConfigurations != true) viewModel.setAppInFront(false)
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val mealIdeas by viewModel.mealIdeas.collectAsStateWithLifecycle()
    val shoppingNotes by viewModel.shoppingListNotes.collectAsStateWithLifecycle()
    val shopListId by viewModel.shopListId.collectAsStateWithLifecycle()
    val shopStores by viewModel.shopStores.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage ?: return@LaunchedEffect
        val isError = isErrorMessage(msg)
        snackbarHostState.showSnackbar(
            message = msg,
            duration = if (isError) SnackbarDuration.Long else SnackbarDuration.Short,
        )
        viewModel.consumeSnackbar()
    }

    // What is still to buy: items on the shopping list not yet ticked off
    val restockBadge = uiState.shoppingListItems.count { !it.isDone }
    // The menu in this user's order (NavOrder, arranged by holding a tab: NavEditBar): the first four are the tab
    // bar's, the rest are on More, after any tab moved there
    val navOrder by NavOrder.ids.collectAsStateWithLifecycle()
    val navItems = listOf(BasilTab.SCAN, BasilTab.INVENTORY, BasilTab.PLAN, BasilTab.RESTOCK)
        .filter { features.shows(it) }
        .map { NavItem(it.navId()!!, stringResource(it.labelRes), it.selectedIcon, it.unselectedIcon, it) } +
        (if (features.recipes) listOf(recipesItem()) else emptyList()) +
        (if (features.chores) listOf(choresItem()) else emptyList()) +
        entities.entities.map { entityItem(it.id, it.label, it.iconClass) } +
        (if (features.dashboardsPage) listOf(dashboardsItem()) else emptyList()) +
        (if (features.activityPage) listOf(activityItem()) else emptyList())
    val arranged = NavOrder.arrange(navItems, navOrder) { it.id }
    val barItems = arranged.take(NavOrder.BAR)
    val moreItems = arranged.drop(NavOrder.BAR)
    fun isOn(item: NavItem) = if (item.page == null) selectedTab == item.tab
        else selectedTab == BasilTab.MORE && morePage == item.page && (item.entityId == null || entityId == item.entityId)
    fun open(item: NavItem) {
        if (item.page != null) {
            entityId = item.entityId
            morePage = item.page
        }
        onSelectTab(item.tab)
    }
    val moreOn = selectedTab == BasilTab.MORE && barItems.none { isOn(it) }
    // The bar's items wait for the menu (the device's copy or the server), so they don't shift
    val menuReady by viewModel.more.menuReady.collectAsStateWithLifecycle()
    // More's tab only when its list has something: an item past the bar's four, or Add a list. Kept
    // until More has loaded, so it doesn't flash in once the lists arrive.
    val moreLoaded by viewModel.more.loaded.collectAsStateWithLifecycle()
    val showMoreTab = !moreLoaded || moreItems.isNotEmpty() || features.canAddEntity
    // An empty More (the tab gone) opens the first tab instead
    LaunchedEffect(showMoreTab, moreOn) {
        if (!showMoreTab && moreOn) barItems.firstOrNull()?.let(::open)
    }

    // On launch, the user's start screen (StartScreen), once the server has said what it is and what
    // this user may open. Only from Scan, where Basil starts: a notification that opened Shop or Plan
    // wins, and so does a tab tapped while waiting. Too slow, and Basil stays where it is.
    val startId by StartScreen.id.collectAsStateWithLifecycle()
    val startReady by StartScreen.ready.collectAsStateWithLifecycle()
    var startDone by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(8_000)
        startDone = true
    }
    LaunchedEffect(startReady, moreLoaded) {
        if (startDone || !startReady || !moreLoaded) return@LaunchedEffect
        startDone = true
        if (selectedTab != BasilTab.SCAN) return@LaunchedEffect
        StartScreen.choose(
            saved = startId,
            items = arranged,
            id = { it.id },
            canOpen = { item -> item.entityId?.let { features.canEntity(it, "view") } ?: (item.page != null || features.shows(item.tab)) },
            scanOnly = deviceSettings.isScanOnly,
        )?.let { open(it) }
    }
    val navScope = rememberCoroutineScope()
    val navContext = LocalContext.current

    // Chores overdue or due today, and new products that need a look on Activity, on More's tab while they're on More
    val recentBadge = if (features.recentPage) recent.count else 0
    val moreBadge = (if (features.chores && moreItems.any { it.id == "chores" }) chores.dueNow() else 0) +
        (if (moreItems.any { it.id == "activity" }) recentBadge else 0)

    @Composable
    fun TabIcon(tab: BasilTab, selected: Boolean) {
        val badge = when (tab) {
            BasilTab.RESTOCK -> restockBadge
            BasilTab.MORE -> moreBadge
            else -> 0
        }
        // Meal ideas (or a planned meal) ready while Plan isn't showing: the icon turns green
        // and the AI sparkle twinkles around it until Plan is opened
        val news = ((tab == BasilTab.PLAN && planNews) || (tab == BasilTab.MORE && recipeNews != null)) && !selected
        if (news) {
            AiSparkle(color = BasilAccent) {
                Icon(
                    imageVector = tab.selectedIcon,
                    contentDescription = stringResource(tab.labelRes) + ", meal ideas ready",
                    tint = BasilAccent,
                )
            }
            return
        }
        BadgedBox(
            badge = { if (badge > 0) Badge { Text(badge.toString()) } },
        ) {
            Icon(
                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                contentDescription = stringResource(tab.labelRes),
            )
        }
    }

    @Composable
    fun NavIcon(item: NavItem, selected: Boolean) {
        if (item.page == null) return TabIcon(item.tab, selected)
        val badge = when (item.id) {
            "chores" -> chores.dueNow()
            "activity" -> recentBadge
            else -> 0
        }
        BadgedBox(badge = { if (badge > 0) Badge { Text(badge.toString()) } }) {
            Icon(if (selected) item.selectedIcon else item.unselectedIcon, contentDescription = item.label)
        }
    }

    fun navTag(item: NavItem) = if (item.page == null) "nav_${item.tab.name.lowercase()}" else "nav_${item.id}"

    // Messages from deeper in (the camera) land in the same snackbar as everything else
    val snackbarScope = rememberCoroutineScope()
    val showMessage: (String, Boolean) -> Unit = remember(snackbarHostState) {
        { message, isError -> snackbarScope.launch { snackbarHostState.showSnackbar(BasilSnackbarVisuals(message, isError)) } }
    }
    // A module this user can only view (Basil Server): its actions say so rather than ask the server
    val stockEdit = features.can("stock", "edit")
    val listEdit = features.can("shopping_list", "edit")
    val planEdit = features.can("meal_plan", "edit")
    // Edit and up check off any chore; Mine (Basil Server) only those that are this user's turn
    val choreRights = features.choreRights.let { if (it.myUserId == null) it.copy(myUserId = chores.myUserId) else it }
    val recipesEdit = features.can("recipes", "edit")
    // Recipes' +: a recipe imported from a photo or a file
    var addRecipeOpen by rememberSaveable { mutableStateOf(false) }
    val recipeImport by viewModel.recipeImport.collectAsStateWithLifecycle()
    val recipePickers = rememberRecipeImportPickers(viewModel::importRecipe)
    fun viewOnly(name: String) = showMessage("You can only view $name", true)
    // Offline, controls that need the server say so instead of failing
    val connection by viewModel.connection.collectAsStateWithLifecycle()
    val pendingChanges by viewModel.pendingChanges.collectAsStateWithLifecycle()
    val online = connection.isOnline
    fun offline(what: String) = showMessage(offlineMessage(what), false)
    /** Runs [action] if this user may change [name] and the server can be reached; otherwise says why not. */
    fun edit(can: Boolean, name: String, action: () -> Unit) = when {
        !can -> viewOnly(name)
        !online -> offline("Changing $name")
        else -> action()
    }
    /** As [edit], for what works offline too: it's kept and sent once the server's back. */
    fun editAnyway(can: Boolean, name: String, action: () -> Unit) = if (can) action() else viewOnly(name)
    // A chore just done: its message offers Undo
    LaunchedEffect(choreUndo) {
        val undo = choreUndo ?: return@LaunchedEffect
        viewModel.more.consumeChoreUndo()
        val result = snackbarHostState.showSnackbar(BasilSnackbarVisuals(undo.message, isError = false, actionLabel = "Undo"))
        if (result == SnackbarResult.ActionPerformed) viewModel.more.undoChore(undo.logId, undo.choreId)
    }
    // Holding a tab on the bar: its icons shake and can be dragged to and from a tray of the rest
    var editingNav by remember { mutableStateOf(false) }
    var navDraft by remember { mutableStateOf(arranged) }
    var startDraft by remember { mutableStateOf<String?>(null) }
    val buzz = rememberBuzz()
    fun startEditingNav() {
        if (editingNav) return
        navDraft = arranged
        startDraft = startId
        editingNav = true
        buzz()
    }
    fun finishEditingNav() {
        editingNav = false
        val ids = navDraft.map { it.id }
        val start = startDraft
        navScope.launch {
            val prefs = SecurePrefs.get(navContext)
            if (ids != arranged.map { it.id } && !NavOrder.save(prefs, ids)) showMessage("Couldn't save the menu order to Basil Server", true)
            if (start != startId && !StartScreen.save(prefs, start)) showMessage("Couldn't save the start screen to Basil Server", true)
        }
    }
    BackHandler(enabled = editingNav) { finishEditingNav() }
    // Act as (Basil Server): who this admin is using Basil as, until they stop
    val actingAs by com.basil.grocyscanner.data.remote.ActAs.session.collectAsState()
    CompositionLocalProvider(LocalBasilMessage provides showMessage) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            // Scan only (a dedicated scanner): no tab bar or rail, just Scan and Settings
            val showTabs = !deviceSettings.isScanOnly
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) { data -> BasilSnackbar(data) } },
                floatingActionButton = {
                    // Each list screen adds with the same + in the corner, shown only to someone who can add there
                    val shownEntity = entities.entity(entityId)?.takeIf { selectedTab == BasilTab.MORE && morePage == MorePage.ENTITY }
                    when {
                        // Stock's + is New product, as on Basil Web: one sheet for a product made by hand
                        selectedTab == BasilTab.INVENTORY && stockEdit -> AddFab("New product", "inventory_add_fab", dimmed = !online) {
                            if (online) viewModel.openNewProduct() else offline("Adding products")
                        }
                        selectedTab == BasilTab.RESTOCK && listEdit && uiState.settings.backendMode == DatabaseBackendMode.GROCY ->
                            AddFab("Add to the shopping list", "shopping_list_add_fab") { shopAddOpen = true }
                        selectedTab == BasilTab.MORE && morePage == MorePage.RECIPES && recipesEdit ->
                            AddFab("Add recipe", "recipe_add_fab", dimmed = !online) {
                                if (online) addRecipeOpen = true else offline("Adding a recipe")
                            }
                        shownEntity != null && shownEntity.fields.isNotEmpty() && features.canEntity(shownEntity.id, "edit") ->
                            AddFab("Add to ${shownEntity.label}", "entity_add_fab") { viewModel.more.openItem(shownEntity.id, null) }
                    }
                },
                bottomBar = {
                    // Arranging shows at the bottom, on a tablet's rail too
                    if (showTabs && editingNav) {
                        NavEditBar(
                            items = navDraft,
                            defaults = navItems,
                            onChange = { navDraft = it },
                            startId = startDraft,
                            onStart = { startDraft = it },
                            onDone = { finishEditingNav() },
                        )
                    } else if (showTabs && !useRail) {
                        NavigationBar {
                            if (menuReady) barItems.forEach { item ->
                                val selected = isOn(item)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { open(item) },
                                    icon = { NavIcon(item, selected) },
                                    label = { Text(item.label, maxLines = 1) },
                                    modifier = Modifier.onHold { startEditingNav() }.testTag(navTag(item)),
                                )
                            }
                            if (menuReady && showMoreTab) {
                                NavigationBarItem(
                                    selected = moreOn,
                                    onClick = { morePage = MorePage.HUB; onSelectTab(BasilTab.MORE) },
                                    icon = { TabIcon(BasilTab.MORE, moreOn) },
                                    label = { Text(stringResource(BasilTab.MORE.labelRes)) },
                                    modifier = Modifier.onHold { startEditingNav() }.testTag("nav_more"),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        // The shared header already sits below the status bar
                        .consumeWindowInsets(innerPadding),
                ) {
                    if (showTabs && useRail) {
                        NavigationRail {
                            if (menuReady) barItems.forEach { item ->
                                val selected = isOn(item)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { open(item) },
                                    icon = { NavIcon(item, selected) },
                                    label = { Text(item.label, maxLines = 1) },
                                    modifier = Modifier.onHold { startEditingNav() },
                                )
                            }
                            if (menuReady && showMoreTab) {
                                NavigationRailItem(
                                    selected = moreOn,
                                    onClick = { morePage = MorePage.HUB; onSelectTab(BasilTab.MORE) },
                                    icon = { TabIcon(BasilTab.MORE, moreOn) },
                                    label = { Text(stringResource(BasilTab.MORE.labelRes)) },
                                    modifier = Modifier.onHold { startEditingNav() },
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        // Settings lives behind the gear at the top right of every tab
                        val settingsAction: @Composable RowScope.() -> Unit = {
                            when (selectedTab) {
                                BasilTab.AUDIT -> IconButton(onClick = { closeAudit() }, modifier = Modifier.testTag("header_close_audit")) {
                                    Icon(Icons.Default.Close, contentDescription = "Close the audit")
                                }
                                BasilTab.SCAN_AUDIT -> IconButton(onClick = { closeScanAudit() }, modifier = Modifier.testTag("header_close_scan_audit")) {
                                    Icon(Icons.Default.Close, contentDescription = "Close the audit")
                                }
                                else -> {
                                    IconButton(onClick = { settingsOpen = true }, modifier = Modifier.testTag("header_settings")) {
                                        Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.nav_settings))
                                    }
                                }
                            }
                        }
                        // Each screen's own tool, beside the gear: Transfer on Scan, the audit on Stock
                        val transferAction: @Composable RowScope.() -> Unit = {
                            IconButton(onClick = { if (online) showTransferPicker = true else offline("Moving stock") }, modifier = Modifier.testTag("header_transfer")) {
                                Icon(Icons.Default.MoveDown, contentDescription = "Move")
                            }
                        }
                        val leftoverAction: @Composable RowScope.() -> Unit = {
                            IconButton(onClick = { if (online) showLeftover = true else offline("Adding leftovers") }, modifier = Modifier.testTag("header_leftover")) {
                                Icon(Icons.Outlined.TakeoutDining, contentDescription = "Add leftovers")
                            }
                        }
                        // A product with no barcode (a roast for the freezer): made, put in stock, labelled
                        val newProductAction: @Composable RowScope.() -> Unit = {
                            IconButton(onClick = { edit(stockEdit, "Stock") { viewModel.openNewProduct() } }, modifier = Modifier.testTag("header_new_product")) {
                                Icon(Icons.Default.Add, contentDescription = "New product")
                            }
                        }
                        // Two ways to audit what the Stock screen lists: swiping cards, or scanning the shelves
                        val auditAction: @Composable RowScope.() -> Unit = {
                            Box {
                                var auditMenu by remember { mutableStateOf(false) }
                                IconButton(
                                    onClick = { if (online) auditMenu = true else offline("A stock audit") },
                                    modifier = Modifier.testTag("header_audit"),
                                ) {
                                    Icon(Icons.Outlined.Style, contentDescription = "Stock audit")
                                }
                                DropdownMenu(expanded = auditMenu, onDismissRequest = { auditMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Swipe audit") },
                                        leadingIcon = { Icon(Icons.Outlined.Style, contentDescription = null) },
                                        onClick = {
                                            auditMenu = false
                                            viewModel.startAudit()
                                            onSelectTab(BasilTab.AUDIT)
                                        },
                                        modifier = Modifier.testTag("audit_menu_swipe"),
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Scan audit") },
                                        leadingIcon = { Icon(Icons.Outlined.QrCodeScanner, contentDescription = null) },
                                        onClick = {
                                            auditMenu = false
                                            viewModel.startScanAudit()
                                            onSelectTab(BasilTab.SCAN_AUDIT)
                                        },
                                        modifier = Modifier.testTag("audit_menu_scan"),
                                    )
                                }
                            }
                        }
                        // Bought in from the scan audit: the way back to it
                        val backToAuditAction: @Composable RowScope.() -> Unit = {
                            if (scanAudit.session != null && scanAudit.outcome == null) {
                                IconButton(onClick = { onSelectTab(BasilTab.SCAN_AUDIT) }, modifier = Modifier.testTag("header_back_to_scan_audit")) {
                                    Icon(Icons.Outlined.Style, contentDescription = "Back to the audit")
                                }
                            }
                        }
                        val title = when {
                            selectedTab == BasilTab.MORE && morePage == MorePage.RECIPES -> "Recipes"
                            selectedTab == BasilTab.MORE && morePage == MorePage.CHORES -> "Chores"
                            selectedTab == BasilTab.MORE && morePage == MorePage.DASHBOARDS -> "Dashboards"
                            selectedTab == BasilTab.MORE && morePage == MorePage.ACTIVITY -> "Activity"
                            selectedTab == BasilTab.MORE && morePage == MorePage.ENTITY -> entities.entity(entityId)?.label ?: "More"
                            else -> stringResource(tab = selectedTab)
                        }
                        BasilHeader(
                            screenTitle = title,
                            actions = {
                                if (!online || pendingChanges > 0) {
                                    OfflineChip(
                                        state = connection,
                                        pending = pendingChanges,
                                        onClick = { showMessage(offlineExplanation(connection, pendingChanges), false) },
                                    )
                                }
                                when (selectedTab) {
                                    // Stock, Shop and Plan refresh with a pull down, so no sync button
                                    // New product is the + in the corner
                                    BasilTab.INVENTORY -> if (stockEdit) auditAction()
                                    // Leftovers sit beside the gear, where Plan has them
                                    BasilTab.SCAN -> {
                                        backToAuditAction()
                                        scanActions()
                                        transferAction()
                                        if (stockEdit) newProductAction()
                                        leftoverAction()
                                    }
                                    // Leftovers from the meal just eaten, where the meals are
                                    BasilTab.PLAN -> if (stockEdit) leftoverAction()
                                    // A custom list: Edit fields for whoever manages it, as the pencil by the
                                    // list's name on Basil Web, and its History when it has Log fields
                                    BasilTab.MORE -> entities.entity(listOnScreen)?.let { e ->
                                        if (features.canEntity(e.id, "manage")) {
                                            IconButton(onClick = { viewModel.more.openSetup(e.id) }, modifier = Modifier.testTag("entity_edit_fields")) {
                                                Icon(Icons.Default.Edit, contentDescription = "Edit fields")
                                            }
                                        }
                                        if (features.fieldLog && e.fields.any { it.log != null }) {
                                            IconButton(onClick = { historyFor = e.id }, modifier = Modifier.testTag("entity_log_report_open")) {
                                                Icon(Icons.Default.History, contentDescription = "History")
                                            }
                                        }
                                    }
                                    BasilTab.RESTOCK, BasilTab.SETTINGS, BasilTab.AUDIT, BasilTab.SCAN_AUDIT -> Unit
                                }
                                settingsAction()
                            },
                        )
                    // An admin acting as someone else sees so on every screen, with the way back
                    actingAs?.let { ActingBar(name = it.name, onStop = { viewModel.changeActing(null) }) }
                    // A photo tapped in Stock or Plan opens large over the tab
                    PhotoViewerHost(modifier = Modifier.weight(1f)) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        when (selectedTab) {
                            BasilTab.INVENTORY -> PullToRefresh(uiState.isRefreshingBackend, { viewModel.refreshBackend(what = "Stock") }) { InventoryScreen(
                                uiState = uiState,
                                onSelectLocation = viewModel::setLocationFilter,
                                onSelectCategory = viewModel::setCategoryFilter,
                                onSearchQueryChange = viewModel::setSearchQuery,
                                onToggleLowStockOnly = viewModel::toggleLowStockOnly,
                                onToggleDueSoonOnly = viewModel::toggleDueSoonOnly,
                                onToggleShowOutOfStock = viewModel::toggleShowOutOfStock,
                                onShowAllItems = viewModel::showAllItems,
                                onOpenProduct = { group ->
                                    val productId = group.productKey.toIntOrNull()
                                    if (productId != null) {
                                        productTarget = ProductTarget.Picked(productId, group.primary.name)
                                    } else {
                                        viewModel.openEditItem(group.primary)
                                    }
                                },
                                onScanSearch = if (cameraSearch) openSearchCamera else null,
                                onOpenScanner = { onSelectTab(BasilTab.SCAN) },
                                // Nothing matched the search: New product, with the search as its name
                                onNewProduct = if (stockEdit) ({ name -> edit(stockEdit, "Stock") { viewModel.openNewProduct(name) } }) else null,
                                onRefreshBackend = { viewModel.refreshBackend() },
                            ) }

                            BasilTab.SCAN -> scanContent()

                            BasilTab.PLAN -> PullToRefresh(mealPlan.isLoading, viewModel::refreshMealPlan) { PlanScreen(
                                state = mealPlan,
                                onPreviousWeek = { viewModel.shiftMealPlanWeek(-1) },
                                onNextWeek = { viewModel.shiftMealPlanWeek(1) },
                                onThisWeek = viewModel::showUpcomingMeals,
                                onRetry = { viewModel.loadMealPlan() },
                                mealIdeas = mealIdeas,
                                aiAvailable = deviceSettings.isAiEnabled && (deviceSettings.serverGemini || (deviceSettings.hasGeminiKey && !deviceSettings.basilServer)),
                                onSuggestMeals = viewModel::askMealIdeas,
                                onRequestMeals = viewModel::suggestMeals,
                                mealIdeaStaples = staplesPicker,
                                stock = uiState.allItems,
                                onPlanLeftover = { item, slot -> edit(planEdit, "the meal plan") { viewModel.planLeftover(item, slot) } },
                                onAddMealIdea = { suggestion, day, section ->
                                    edit(planEdit, "the meal plan") { viewModel.addMealIdeaToPlan(suggestion, day, section?.id, section?.name) }
                                },
                                onDismissMealIdeas = viewModel::dismissMealIdeas,
                                onPlanOnScreen = viewModel::setPlanOnScreen,
                                onSetMealDone = { meal, done -> editAnyway(planEdit, "the meal plan") { viewModel.setMealDone(meal, done) } },
                                onDeleteMeal = { editAnyway(planEdit, "the meal plan") { viewModel.deleteMeal(it) } },
                                onEditNote = { meal, text -> editAnyway(planEdit, "the meal plan") { viewModel.editMealNote(meal, text) } },
                                onMoveMeal = { meal, day, section -> editAnyway(planEdit, "the meal plan") { viewModel.moveMeal(meal, day, section) } },
                                onHideSchoolMeal = { edit(planEdit, "the meal plan") { viewModel.hideSchoolMeal(it) } },
                                onShowSchoolMeal = { edit(planEdit, "the meal plan") { viewModel.showSchoolMeal(it) } },
                                onToggleSchoolKid = { meal, kid -> edit(planEdit, "the meal plan") { viewModel.toggleSchoolKid(meal, kid) } },
                                canAdd = planEdit,
                                recipes = recipes.recipes,
                                recipesLoading = recipes.isLoading,
                                recipeRequests = if (recipes.requestsOn) recipes.requests else emptyList(),
                                onLoadRecipes = { viewModel.more.loadRecipes() },
                                showStock = features.can("stock", "view"),
                                onAddToPlan = { addition, day, section -> edit(planEdit, "the meal plan") { viewModel.addToMealPlan(addition, day, section) } },
                                onSaveLeftovers = if (stockEdit) ({ if (online) showLeftover = true else offline("Adding leftovers") }) else null,
                                planDays = uiState.settings.planDays,
                                onOpenEntry = { entry ->
                                    val recipeId = entry.recipeId.takeIf { features.can("recipes", "view") }
                                    val item = entry.productId?.takeIf { features.can("stock", "view") }
                                        ?.let { id -> uiState.allItems.firstOrNull { it.productKey == id.toString() } }
                                    when {
                                        recipeId != null -> {
                                            // The card needs Recipes loaded, which they may not be yet from Plan
                                            if (recipes.recipes.isEmpty()) viewModel.more.loadRecipes()
                                            viewModel.more.openRecipe(recipeId)
                                            true
                                        }
                                        item != null -> { viewModel.openEditItem(item); true }
                                        else -> false
                                    }
                                },
                                onOpenRecipe = if (features.can("recipes", "view")) ({ id -> viewModel.more.openRecipe(id) }) else null,
                            ) }

                            BasilTab.RESTOCK -> PullToRefresh(uiState.isRefreshingBackend, { viewModel.refreshBackend(what = "Shopping list") }) { RestockScreen(
                                uiState = uiState,
                                shoppingNotes = shoppingNotes,
                                shopListId = shopListId,
                                onShopListChange = viewModel::setShopList,
                                stores = shopStores,
                                storeFilter = uiState.settings.shopStores,
                                onStoreFilterChange = viewModel::setShopStores,
                                onSaveShoppingNotes = { id, text -> edit(listEdit, "the shopping list") { viewModel.saveShoppingListNotes(id, text) } },
                                onEditItem = viewModel::openEditItem,
                                onToggleShoppingItemDone = { if (listEdit) viewModel.toggleShoppingListItemDone(it) else viewOnly("the shopping list") },
                                onRemoveShoppingItem = { editAnyway(listEdit, "the shopping list") { viewModel.removeShoppingListItem(it) } },
                                onAddNoteToShoppingList = { note, amount, group, store -> editAnyway(listEdit, "the shopping list") { viewModel.addNoteToShoppingList(note, amount, group, store) } },
                                noteDetails = features.shoppingNoteDetails,
                                onAddProductToShoppingList = { productId, amount ->
                                    editAnyway(listEdit, "the shopping list") { viewModel.addProductToShoppingList(productId, amount, null) }
                                },
                                produceEnabled = deviceSettings.isProduceEnabled,
                                onAddProduceToShoppingList = { plu, name, emoji, amount -> editAnyway(listEdit, "the shopping list") { viewModel.addProduceToShoppingList(plu, name, emoji, amount) } },
                                onAddLowStockItemToShoppingList = { editAnyway(listEdit, "the shopping list") { viewModel.addLowStockItemToShoppingList(it) } },
                                onAddExpiringItemToShoppingList = { editAnyway(listEdit, "the shopping list") { viewModel.addExpiringItemToShoppingList(it) } },
                                onAddMissingLowStockToShoppingList = { editAnyway(listEdit, "the shopping list") { viewModel.addMissingLowStockToShoppingList() } },
                                onClearDoneShoppingListItems = { editAnyway(listEdit, "the shopping list") { viewModel.clearDoneShoppingListItems() } },
                                onOpenShoppingItemProduct = viewModel::openShoppingListProductDetails,
                                onRefreshBackend = { viewModel.refreshBackend() },
                                addItemOpen = shopAddOpen,
                                onAddItemOpenChange = { shopAddOpen = it },
                            ) }

                            BasilTab.MORE -> when (morePage) {
                                MorePage.HUB -> MoreHub(
                                    acting = actingAs,
                                    onStopActing = { viewModel.changeActing(null) },
                                    items = moreItems,
                                    recipes = recipes,
                                    chores = chores,
                                    recentCount = if (features.recentPage) recent.count else 0,
                                    entities = entities.entities,
                                    onOpenItem = { open(it) },
                                    onAddList = if (features.canAddEntity) ({ viewModel.more.openSetup(null) }) else null,
                                )
                                MorePage.RECIPES -> PullToRefresh(recipes.isLoading, { viewModel.more.loadRecipes(announce = true) }) {
                                    RecipesScreen(
                                        state = recipes,
                                        onRetry = { viewModel.more.loadRecipes() },
                                        onQueryChange = viewModel.more::setRecipeQuery,
                                        onFilterChange = viewModel.more::setRecipeFilter,
                                        onOpen = viewModel.more::openRecipe,
                                    )
                                }
                                MorePage.ACTIVITY -> PullToRefresh(recent.isLoading || activityState.isLoading, { viewModel.more.loadActivity(announce = true) }) {
                                    ActivityScreen(
                                        state = activityState,
                                        feed = features.activityFeed,
                                        reviews = features.recentPage,
                                        reviewCount = recent.count,
                                        sourceIcon = { id -> navItems.firstOrNull { it.id == "entity/" + id.removePrefix("entity:") }?.selectedIcon },
                                        more = features.activityFilters2,
                                        onModules = viewModel.more::setActivityModules,
                                        onFilters = viewModel.more::setActivityFilters,
                                        onClear = viewModel.more::clearActivityFilters,
                                        onQuery = viewModel.more::setActivityQuery,
                                        onReview = viewModel.more::toggleNeedsALook,
                                        onOlder = viewModel.more::loadOlderActivity,
                                        onUndo = if (stockEdit) viewModel.more::undoActivity else null,
                                        recent = recent,
                                        groups = uiState.categories,
                                        locations = uiState.locations,
                                        onPick = viewModel.more::toggleRecentPick,
                                        onPickAll = viewModel.more::toggleRecentPickAll,
                                        onFine = viewModel.more::markRecentFine,
                                        onFix = viewModel.more::openRecentFix,
                                        onEditFix = viewModel.more::editRecentFix,
                                        onCancelFix = viewModel.more::closeRecentFix,
                                        onSaveFix = viewModel.more::saveRecentFix,
                                        onRetry = { viewModel.more.loadActivity() },
                                        off = if (features.offShare) viewModel.more.offShare else null,
                                        deleteWarning = viewModel.more::recentDeleteWarning,
                                        onDelete = viewModel.more::deleteRecent,
                                    )
                                }
                                MorePage.DASHBOARDS -> PullToRefresh(dashboard.isLoading, { viewModel.more.loadDashboard(announce = true) }) {
                                    // Gemini's insights: the server offers them and Gemini AI is on (admin allowing)
                                    LaunchedEffect(features.dashboardInsights, deviceSettings.isAiEnabled) {
                                        viewModel.more.setDashboardInsightsOn(deviceSettings.isAiEnabled)
                                    }
                                    DashboardScreen(
                                        state = dashboard,
                                        onDays = viewModel.more::setDashboardDays,
                                        onSection = viewModel.more::setDashboardSection,
                                        onRetry = { viewModel.more.loadDashboard() },
                                        onRefreshInsights = { viewModel.more.loadDashboardInsights(refresh = true) },
                                    )
                                }
                                MorePage.CHORES -> PullToRefresh(chores.isLoading, { viewModel.more.loadChores(announce = true) }) {
                                    ChoresScreen(
                                        state = chores,
                                        onRetry = { viewModel.more.loadChores() },
                                        onView = viewModel.more::setChoresView,
                                        onDone = if (choreRights.track) ({ id -> editAnyway(true, "Chores") { viewModel.more.trackChore(id) } }) else null,
                                        canDone = choreRights::canDone,
                                        onOpen = viewModel.more::openChore,
                                        onTurnOnAlerts = { mineOnly ->
                                            if (uiState.settings.choreAlerts == com.basil.grocyscanner.data.local.ChoreAlerts.OFF) {
                                                viewModel.setChoreAlerts(
                                                    if (mineOnly) com.basil.grocyscanner.data.local.ChoreAlerts.MINE
                                                    else com.basil.grocyscanner.data.local.ChoreAlerts.EVERYONE,
                                                )
                                            }
                                        },
                                    )
                                }
                                MorePage.ENTITY -> {
                                    val entity = entities.entity(entityId)
                                    if (entity == null) {
                                        // Not read yet after the app came back, or gone from Grocy
                                        LaunchedEffect(entities.entities) { if (entities.entities.isNotEmpty()) morePage = MorePage.HUB }
                                    } else {
                                        PullToRefresh(entity.id in entities.loadingItems, { viewModel.more.loadItems(entity.id, announce = true) }) {
                                            EntityScreen(
                                                entity = entity,
                                                state = entities,
                                                onRetry = { viewModel.more.loadItems(entity.id) },
                                                onQueryChange = viewModel.more::setEntityQuery,
                                                onOpen = { itemId -> viewModel.more.openItem(entity.id, itemId) },
                                                canEdit = features.canEntity(entity.id, "edit"),
                                                onFields = if (features.canEntity(entity.id, "manage")) ({ viewModel.more.openSetup(entity.id) }) else null,
                                                view = com.basil.grocyscanner.domain.model.EntityView.of(uiState.settings.entityViews, entity.id),
                                                filters = uiState.settings.entityFilters[entity.id].orEmpty(),
                                                onFiltersChange = { viewModel.setEntityFilters(entity.id, it) },
                                                onScanSearch = if (cameraSearch) openListCamera else null,
                                                onFind = { viewModel.more.findInList(entity.id, it) },
                                                onAddWithCode = if (features.canEntity(entity.id, "edit")) ({ code -> viewModel.more.openItem(entity.id, null, code) }) else null,
                                            )
                                        }
                                    }
                                }
                            }

                            // Settings opens as a sheet; this is never the tab on screen
                            BasilTab.SETTINGS -> Unit

                            BasilTab.AUDIT -> AuditScreen(
                                state = audit,
                                onSwipe = viewModel::auditSwipe,
                                onUndo = viewModel::auditUndo,
                                onReview = viewModel::auditReview,
                                onToggle = viewModel::auditToggle,
                                onApply = viewModel::applyAudit,
                                onClose = { closeAudit() },
                            )

                            BasilTab.SCAN_AUDIT -> ScanAuditScreen(
                                state = scanAudit,
                                onFound = viewModel::scanAuditFound,
                                onUnfind = viewModel::scanAuditUnfind,
                                onAdd = { scan ->
                                    if (onAuditAdd != null) {
                                        viewModel.scanAuditAdded(scan.barcode)
                                        onAuditAdd(scan.barcode)
                                    }
                                },
                                onReview = viewModel::scanAuditReview,
                                onToggle = viewModel::scanAuditToggle,
                                onToggleAll = viewModel::scanAuditToggleAll,
                                onApply = viewModel::applyScanAudit,
                                onClose = { closeScanAudit() },
                                onCamera = if (cameraSearch) openAuditCamera else null,
                                soundEnabled = deviceSettings.isSoundEnabled,
                                vibrationEnabled = deviceSettings.isVibrationEnabled,
                            )
                        }
                    }
                    }
                    }
                }
            }
        }
    }

    productTarget?.let { target ->
        // Every location holding the product, kept live so the counts follow each tap
        val productKey = when (target) {
            is ProductTarget.Picked -> target.productId.toString()
            is ProductTarget.Scanned -> uiState.allItems
                .filter { it.barcode == target.barcode }
                .map { it.productKey }
                .distinct()
                .singleOrNull()
        }
        val rows = productKey?.let { key -> StockGroup.of(uiState.allItems.filter { it.productKey == key }).singleOrNull() }
            ?.let { group -> listOf(group.primary) + (group.rows - group.primary) }
            .orEmpty()
            // Places that ran out drop off, unless it's the product's only place
            .let { list -> if (list.size > 1) list.filter { it.quantity > 0 }.ifEmpty { list.take(1) } else list }
        productSheet(
            target,
            rows.map { item ->
                SheetStock(
                    quantity = item.quantity,
                    unit = item.unit,
                    locationName = item.locationName,
                    pending = pendingSteps[item.id] ?: 0,
                    onIncrement = { viewModel.adjustItemQuantity(item.id, 1) },
                    onDecrement = { viewModel.adjustItemQuantity(item.id, -1) },
                )
            },
            if (stockEdit) { productId ->
                productTarget = null
                uiState.allItems.firstOrNull { it.productKey == productId.toString() }
                    ?.let(viewModel::openEditItem)
            } else null,
            {
                productTarget = null
                // Opening or printing changes what Grocy holds
                viewModel.refreshBackend(silent = true)
            },
            SheetAccess(stock = stockEdit, shop = listEdit),
        )
    }

    if (settingsOpen) {
        // The meal planner's sections come with the plan, which only loads with the Plan tab
        LaunchedEffect(Unit) { if (mealPlan.week == null) viewModel.loadMealPlan() }
        // Units, conversions, lists, stores and the account, read each time; Chores' Due soon comes with the chores
        LaunchedEffect(Unit) {
            viewModel.loadServerLists()
            if (features.chores && !chores.loaded) viewModel.more.loadChores()
        }
        val serverLists by viewModel.serverLists.collectAsStateWithLifecycle()
        SettingsSheet(
            mode = when (selectedTab) {
                BasilTab.INVENTORY, BasilTab.AUDIT, BasilTab.SCAN_AUDIT -> SettingsMode.STOCK
                BasilTab.RESTOCK -> SettingsMode.SHOP
                BasilTab.PLAN -> SettingsMode.PLAN
                BasilTab.MORE -> if (entities.entity(listOnScreen) != null) SettingsMode.LIST else SettingsMode.MORE
                BasilTab.SCAN, BasilTab.SETTINGS -> SettingsMode.SCAN
            },
            // A custom list's view, which its screen leaves to the gear (its fields are the header's pencil)
            list = entities.entity(listOnScreen)?.let { entity ->
                ListSettings(
                    label = entity.label,
                    view = com.basil.grocyscanner.domain.model.EntityView.of(uiState.settings.entityViews, entity.id),
                    onViewChange = { viewModel.setEntityView(entity.id, it) },
                )
            },
            // Where Basil opens, and arranging the bar; a scan-only device has neither
            menu = if (deviceSettings.isScanOnly) null else MenuSettings(
                items = arranged.map { it.id to it.label },
                startId = startId,
                onStartChange = { id ->
                    navScope.launch {
                        if (!StartScreen.save(SecurePrefs.get(navContext), id)) showMessage("Couldn't save the start screen to Basil Server", true)
                    }
                },
                onArrange = { settingsOpen = false; startEditingNav() },
            ),
            uiState = uiState,
            device = deviceSettings,
            onRefreshBackend = { viewModel.refreshBackend() },
            onToggleNotifications = viewModel::setNotificationsEnabled,
            onToggleExpiringAlerts = viewModel::setExpiringAlertsEnabled,
            onChangeExpiringSoonDays = viewModel::setExpiringSoonDays,
            onNewProductLocationChange = viewModel::setNewProductLocation,
            onPlanDaysChange = viewModel::setPlanDays,
            onStockSortChange = viewModel::setStockSort,
            onStockViewChange = viewModel::setStockView,
            onChoresViewChange = if (features.chores) viewModel.more::setChoresView else null,
            onChoreAlertsChange = if (features.chores) viewModel::setChoreAlerts else null,
            mealSections = mealPlan.week?.sections.orEmpty(),
            grocyLists = remember(viewModel) {
                GrocyListActions(
                    onSave = viewModel::saveGrocyListItem,
                    onDelete = viewModel::deleteGrocyListItem,
                    onReorderMealSections = viewModel::reorderMealSections,
                )
            },
            onDismiss = { settingsOpen = false },
            server = ServerSettings(
                lists = serverLists,
                showShoppingLists = features.multipleLists || serverLists.shoppingLists.size > 1,
                showStores = features.priceTracking,
                basilServer = features.basilServer,
                choresSoonDays = if (features.chores) chores.soonDays else null,
                onChoresSoonDaysChange = viewModel.more::setSoonDays,
                loadApiKeys = { viewModel.yourApiKeys(deviceSettings.apiKeyEnding) },
                revokeApiKey = viewModel::revokeApiKey,
                actAs = features.actAs,
                mealSuggest = features.mealSuggest,
                loadActAsChoices = viewModel::actAsChoices,
                onActAs = viewModel::changeActing,
            ),
            can = features::can,
            sourceCredits = { viewModel.more.sourceCredits() },
        )
    }

    // A recipe's card opens from Recipes, and from a meal tapped on Plan
    if ((selectedTab == BasilTab.MORE || selectedTab == BasilTab.PLAN) && recipes.open != null) {
        // Plan it needs the meal plan's sections, which load with the Plan tab
        LaunchedEffect(Unit) { if (features.mealPlan && mealPlan.week == null) viewModel.loadMealPlan() }
        RecipeSheet(
            state = recipes,
            // Plan it needs Edit on the meal plan; Use ingredients, steps and amount checks Edit on Recipes,
            // Missing to list Edit on the shopping list, as on Basil Web
            mealSections = if (features.mealPlan && planEdit) mealPlan.week?.sections.orEmpty() else null,
            onServings = { by -> recipes.openId?.let { viewModel.more.changeServings(it, by) } },
            onCook = if (recipesEdit) ({ recipes.openId?.let(viewModel.more::cook) }) else null,
            onShopMissing = if (listEdit) ({ recipes.openId?.let(viewModel.more::addMissingToShoppingList) }) else null,
            canEditSteps = recipesEdit,
            onRequest = if (recipes.requestsOn) ({ recipes.openId?.let(viewModel.more::toggleRequest) }) else null,
            // Sharing and stopping need Edit on Recipes, as Basil Server's PUT and DELETE do
            onShare = if (recipes.shareOn && recipesEdit) ({ send -> recipes.openId?.let { viewModel.more.shareRecipe(it, send) } }) else null,
            onStopSharing = { recipes.openId?.let(viewModel.more::stopSharing) },
            onCloseShare = viewModel.more::closeShare,
            onLinkCopied = viewModel.more::linkCopied,
            onPlan = { day, sectionId, whenText ->
                recipes.openId?.let { id ->
                    viewModel.more.planRecipe(id, day, sectionId, whenText) {
                        if (mealPlan.week != null) viewModel.loadMealPlan()
                    }
                }
            },
            onCookingMode = viewModel.more::setCooking,
            onEditSteps = viewModel.more::setEditingSteps,
            onSaveSteps = { steps -> recipes.openId?.let { viewModel.more.saveSteps(it, steps) } },
            onDismiss = viewModel.more::closeRecipe,
            onAmountCheck = if (recipesEdit) viewModel.more::settleAmountCheck else null,
            // Linking or removing an ingredient linked to no product, and a count's word (Basil Server's recipe_text_ingredients)
            edits = if (recipesEdit && features.recipeTextIngredients) {
                com.basil.grocyscanner.ui.more.RecipeIngredientEdits(
                    products = recipes.productChoices,
                    loadProducts = viewModel.more::loadProductChoices,
                    link = viewModel.more::linkTextIngredient,
                    remove = viewModel.more::removeTextIngredient,
                    countLabel = viewModel.more::setCountLabel,
                )
            } else {
                null
            },
        )
    }

    // A new entity's page once it's added; More's list once the one on screen is deleted
    LaunchedEffect(entities.navigate) {
        val go = entities.navigate ?: return@LaunchedEffect
        // An item a scan found, from Scan: its entity's page, on the More tab
        if (go.toMore && selectedTab != BasilTab.MORE) onSelectTab(BasilTab.MORE)
        if (go.from == null || (morePage == MorePage.ENTITY && entityId == go.from)) {
            entityId = go.to
            morePage = if (go.to == null) MorePage.HUB else MorePage.ENTITY
        }
        viewModel.more.consumeNavigate()
    }

    entities.setup?.let { open ->
        val entity = entities.entity(open.entityId)
        if (selectedTab == BasilTab.MORE && (open.entityId == null || entity != null)) {
            EntitySetupSheet(
                entity = entity,
                itemCount = entity?.let { entities.items[it.id]?.size },
                isSaving = entities.isSettingUp,
                onSave = viewModel.more::saveEntity,
                onDelete = viewModel.more::deleteEntity,
                onOpenField = { fieldId -> entity?.let { viewModel.more.openField(it.id, fieldId) } },
                onMoveField = { fieldId, by -> entity?.let { viewModel.more.moveField(it.id, fieldId, by) } },
                onDismiss = viewModel.more::closeSetup,
                itemLabels = features.itemLabels,
                canHideCodes = features.codesOnCards,
                dashboards = features.dashboards,
                canStopLabels = features.labelSwitch,
                prefixLocked = entity != null && com.basil.grocyscanner.domain.model.ItemLabels.prefixIssued(entity, entities.items[entity.id]),
            )
        }
    }

    entities.field?.let { open ->
        val entity = entities.entity(open.entityId)
        if (selectedTab == BasilTab.MORE && entity != null) {
            FieldDialog(
                field = open.fieldId?.let { id -> entity.fields.firstOrNull { it.id == id } },
                isSaving = entities.isSettingUp,
                onSave = viewModel.more::saveField,
                onDelete = viewModel.more::deleteField,
                onDismiss = viewModel.more::closeField,
                error = open.error,
                onEdited = viewModel.more::clearFieldError,
                fields = entity.fields,
                canScan = features.fieldScan,
                canLookUp = features.fieldLookup,
                sources = entities.lookupSources,
                canLabel = features.itemLabels,
                canLog = features.fieldLog,
                canPeople = features.userFields,
                previewPeople = viewModel.more::peoplePreview,
            )
        }
    }

    entities.editing?.let { edit ->
        val entity = entities.entity(edit.entityId)
        if (selectedTab == BasilTab.MORE && entity != null) {
            EntityItemSheet(
                entity = entity,
                edit = edit,
                items = entities.items[entity.id].orEmpty(),
                isSaving = entities.isSaving,
                serverUrl = entities.serverUrl,
                onSave = viewModel.more::saveItem,
                onDelete = viewModel.more::deleteItem,
                onDismiss = viewModel.more::closeItem,
                onScanPast = { code -> viewModel.more.scanPastItem(entity.id, code) },
                // Edit on the list, or Mine on an item that names this user (its people fields locked)
                canEdit = features.canEditItem(entity, entities.item(entity.id, edit.itemId)),
                lockedFields = features.lockedFields(entity),
                canDelete = features.canDeleteItem(entity),
                // Basil Server only: grocy's fields have no scan button or lookup
                canScan = features.fieldScan,
                onLookUp = if (features.fieldLookup) viewModel.more::lookUp else null,
                onDownloadPicture = viewModel.more::downloadPicture,
                // Basil Server's item labels: the item's code, Print label with the label printer on
                code = entities.item(entity.id, edit.itemId)?.code,
                labelActions = if (!features.itemLabels) null else {
                    val item = entities.item(entity.id, edit.itemId)
                    val canEditItem = features.canEditItem(entity, item)
                    ItemLabelActions(
                        // Printing an item without a code numbers it, which needs Edit
                        onPrint = if (features.labelPrinter && entity.printsLabels && (canEditItem || item?.code != null)) viewModel.more::printItemLabel else null,
                        onChange = if (canEditItem) ({ change, done, error ->
                            if (error != null) viewModel.more.setItemCode(change, done, error) else viewModel.more.setItemCode(change, done)
                        }) else null,
                        canNumber = ItemLabels.canNumber(entity, item),
                        isPrinting = entities.isPrinting,
                        isSaving = entities.isSaving,
                        online = online,
                    )
                },
                onSaveAndPrint = if (features.itemLabels && features.labelPrinter && entity.printsLabels) ({ values, pictures ->
                    viewModel.more.saveItem(values, pictures, print = true)
                }) else null,
                scans = viewModel.more.sheetScans,
                logs = if (!features.fieldLog) null else FieldLogActions(
                    load = viewModel.more::fieldLog,
                    add = viewModel.more::addFieldLog,
                    delete = viewModel.more::deleteFieldLog,
                ),
            )
        }
    }

    historyFor?.let { id ->
        entities.entity(id)?.let { entity ->
            com.basil.grocyscanner.ui.more.FieldLogHistoryDialog(
                entity, entities.items[entity.id].orEmpty(), viewModel.more::fieldLog, onDismiss = { historyFor = null },
            )
        }
    }

    if (selectedTab == BasilTab.MORE && chores.open != null) {
        ChoreSheet(
            state = chores,
            onDone = { day -> chores.openId?.let { viewModel.more.trackChore(it, day = day) } },
            onSkip = { chores.openId?.let { viewModel.more.trackChore(it, skipped = true) } },
            onUndo = { logId -> chores.openId?.let { viewModel.more.undoChore(logId, it) } },
            canTrack = chores.open?.let(choreRights::canDone) == true,
            canSkip = choreRights.canSkip,
            canUndo = choreRights::canUndo,
            // Pausing changes the chore itself, so it needs Manage on Chores, as on Basil Web
            canPause = features.chorePause && features.can("chores", "manage"),
            onPause = { from, until -> chores.openId?.let { viewModel.more.pauseChore(it, from, until) } },
            // Reschedule changes the chore too, so it needs Manage on Chores, as on Basil Web
            canReschedule = features.can("chores", "manage"),
            onReschedule = { day, userId, backToUsual -> chores.openId?.let { viewModel.more.rescheduleChore(it, day, userId, backToUsual) } },
            onDismiss = viewModel.more::closeChore,
        )
    }

    // The brands products have, suggested in a Brand field as one is typed
    val productBrands = remember(uiState.allItems) { ManualProduct.brands(uiState.allItems.map { it.brand }) }

    uiState.editingItem?.let { item ->
        EditItemSheet(
            item = remember(item.id, uiState.locations) { viewModel.withProductDefaultLocation(item) },
            availableLocations = uiState.locations,
            availableCategories = uiState.categories,
            isGrocyMode = true,
            isSaving = uiState.isSavingItem,
            errorMessage = uiState.sheetErrorMessage,
            dueRules = remember(item.id) { viewModel.productDueRules(item) },
            onSave = viewModel::saveEditedItem,
            // Deleting a product is setup: Manage on Stock
            onDelete = if (features.can("stock", "manage")) viewModel::deleteItem else null,
            deleteImpact = { viewModel.deleteImpact(item) },
            onDismiss = viewModel::dismissEditItem,
            onPhotoTaken = viewModel::addProductPhoto,
            showBrand = uiState.settings.productBrand,
            brands = productBrands,
            barcodeActions = remember(viewModel) {
                ProductBarcodeActions(
                    load = viewModel::productBarcodes,
                    save = viewModel::saveProductBarcode,
                    delete = viewModel::deleteProductBarcode,
                )
            },
            moreActions = remember(viewModel) {
                ProductMoreActions(
                    load = viewModel::productMoreSettings,
                    saveConversion = viewModel::saveProductConversion,
                    deleteConversion = viewModel::deleteProductConversion,
                )
            },
        )
    }

    if (showTransferPicker) {
        BatchMoveModal(
            locations = deviceSettings.locations,
            onConfirm = { id, name ->
                showTransferPicker = false
                deviceSettings.onStartBatchMove(id, name)
            },
            onDismiss = { showTransferPicker = false },
        )
    }

    val newProduct by viewModel.newProduct.collectAsState()
    newProduct?.let { sheet ->
        val prints = features.labelPrinter
        com.basil.grocyscanner.ui.scan.ProductFormSheet(
            barcode = null,
            options = sheet.options,
            start = sheet.draft,
            saving = sheet.saving,
            error = sheet.error,
            aiFillsIn = remember { viewModel.aiFillsNewProducts() },
            newProduct = com.basil.grocyscanner.ui.scan.NewProductMode(printsLabels = prints),
            onSubmit = { draft, stock, photo, print -> viewModel.saveNewProduct(draft, stock, photo, print = print) },
            onRetry = viewModel::retryNewProductOptions,
            onDismiss = viewModel::closeNewProduct,
            // Only where Gemini is reachable (Basil Server's key, or this device's own on grocy)
            onIdentify = if (remember { viewModel.aiFillsNewProducts() }) viewModel::identifyNewProduct else null,
            identifying = sheet.identifying,
            identified = sheet.identified,
        )
        // The group asks for a date (User entry, or AI estimate without Gemini): the Purchase scan's prompt
        sheet.askDate?.let { asking ->
            com.basil.grocyscanner.ui.ExpirationDatePrompt(
                product = com.basil.grocyscanner.data.ProductDetails(id = 0, name = asking.draft.name),
                estimatedPrice = null,
                defaultDays = 0,
                onSubmit = viewModel::confirmNewProductDate,
                onCancel = viewModel::cancelNewProductDate,
            )
        }
    }

    if (showLeftover) {
        // The plan only loads with the Plan tab; the sheet needs it for the last meals' chips
        LaunchedEffect(Unit) { if (mealPlan.week == null) viewModel.loadMealPlan() }
        val lastMeal = remember(mealPlan.week) {
            com.basil.grocyscanner.domain.model.Leftovers.mealsFrom(
                mealPlan.week?.lastMealEntries(java.time.LocalDate.now(), java.time.LocalTime.now()).orEmpty(),
            )
        }
        LeftoverSheet(
            lastMeal = lastMeal,
            onAdd = viewModel::addLeftover,
            onDismiss = { showLeftover = false },
        )
    }

    if (addRecipeOpen) {
        AddRecipeDialog(
            staples = staplesPicker,
            canImport = viewModel.canImportRecipes(),
            needsGemini = viewModel.recipeImportNeedsGemini(),
            onTakePicture = { addRecipeOpen = false; recipePickers.takePicture() },
            onChooseFile = { addRecipeOpen = false; recipePickers.chooseFiles() },
            onCreate = { name -> addRecipeOpen = false; viewModel.more.createRecipe(name) },
            onDismiss = { addRecipeOpen = false },
        )
    }
    if (!recipeImportHidden) recipeImport?.let { RecipeImportProgress(it, onLeave = viewModel::hideRecipeImport) }

    if (confirmDiscardScanAudit) {
        AlertDialog(
            onDismissRequest = { confirmDiscardScanAudit = false },
            title = { Text("Leave the audit?") },
            text = { Text("You've found ${scanAudit.session?.foundCount ?: 0} by scanning. Nothing has changed in stock yet, and leaving drops the list.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscardScanAudit = false
                    viewModel.scanAuditReview(true)
                }) { Text("Review the rest") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        confirmDiscardScanAudit = false
                        viewModel.endScanAudit()
                        onCloseSettings()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Leave") }
            },
        )
    }

    if (confirmDiscardAudit) {
        AlertDialog(
            onDismissRequest = { confirmDiscardAudit = false },
            title = { Text("Leave the audit?") },
            text = { Text("You've swiped ${audit.session?.goneCount ?: 0} gone. Nothing has changed in stock yet, and leaving drops them.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscardAudit = false
                    viewModel.auditReview(true)
                }) { Text("Review them") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        confirmDiscardAudit = false
                        viewModel.endAudit()
                        onCloseSettings()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Leave") }
            },
        )
    }

    // A +1 on the Inventory tab for a product marked Do Not Buy in Grocy
    uiState.pendingDoNotBuyPurchase?.let { pending ->
        DoNotBuyWarningDialog(
            productName = pending.item.name,
            message = "${pending.item.name} is marked Do Not Buy. Purchase ${pending.delta} ${pending.item.unit} anyway?",
            onConfirm = viewModel::confirmDoNotBuyPurchase,
            onCancel = viewModel::dismissDoNotBuyPurchase,
        )
    }
}

@Composable
private fun stringResource(tab: BasilTab): String = stringResource(tab.labelRes)

/**
 * Pull down to re-read Grocy, on every tab with a sync button. [refreshing] is that
 * button's spinner state; the pull's own spinner shows from the pull until the refresh
 * it started ends, not for the refreshes Basil starts by itself.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PullToRefresh(refreshing: Boolean, onRefresh: () -> Unit, content: @Composable () -> Unit) {
    var pulled by remember { mutableStateOf(false) }
    val isRefreshing by rememberUpdatedState(refreshing)
    LaunchedEffect(refreshing) { if (!refreshing) pulled = false }
    // A pull that never started a refresh (nothing to do) lets go on its own
    LaunchedEffect(pulled) {
        if (pulled) {
            delay(600)
            if (!isRefreshing) pulled = false
        }
    }
    PullToRefreshBox(
        isRefreshing = pulled,
        onRefresh = {
            pulled = true
            onRefresh()
        },
        modifier = Modifier.fillMaxSize(),
    ) { content() }
}

// The round + in the bottom-right corner that adds to the screen it's on: Stock, the shopping list, a custom entity
@Composable
private fun AddFab(description: String, tag: String, dimmed: Boolean = false, onClick: () -> Unit) {
    FloatingActionButton(
        onClick = onClick,
        // Dimmed while offline when adding needs the server
        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = if (dimmed) 0.38f else 1f),
        contentColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = if (dimmed) 0.6f else 1f),
        modifier = Modifier.testTag(tag),
    ) {
        Icon(Icons.Default.Add, contentDescription = description)
    }
}
