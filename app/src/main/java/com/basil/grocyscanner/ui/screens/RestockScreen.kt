package com.basil.grocyscanner.ui.screens

import com.basil.grocyscanner.ui.components.PinnedFooterDefaults
import com.basil.grocyscanner.ui.components.EditTitleRow
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.filled.Edit
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.basil.grocyscanner.ui.PromptDialog
import androidx.compose.material.icons.filled.EditNote
import com.basil.grocyscanner.domain.model.ShoppingListNote
import com.basil.grocyscanner.domain.model.shoppingGroups
import com.basil.grocyscanner.domain.model.ShopStore
import com.basil.grocyscanner.domain.model.ShopStoreFilter
import com.basil.grocyscanner.ui.components.StoreFilterChip
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.Delete
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.SubcomposeAsyncImage
import com.basil.grocyscanner.R
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import com.basil.grocyscanner.ui.sheetBelowHeader
import com.basil.grocyscanner.ui.scan.ProduceButton
import com.basil.grocyscanner.ui.theme.BasilSheet
import com.basil.grocyscanner.ui.theme.BasilScrim
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.focus.onFocusChanged
import com.basil.grocyscanner.domain.model.ProduceCatalog
import com.basil.grocyscanner.domain.model.StockGroup
import com.basil.grocyscanner.ui.scan.ProduceSheet
import com.basil.grocyscanner.ui.theme.BasilAccent
import com.basil.grocyscanner.viewmodel.AppMode
import com.basil.grocyscanner.data.local.DatabaseBackendMode
import com.basil.grocyscanner.domain.model.ExpirationHelper
import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.ShoppingListItem
import com.basil.grocyscanner.ui.BasilUiState
import com.basil.grocyscanner.ui.components.QuantityStepperBox
import com.basil.grocyscanner.ui.components.bleedHorizontally

@Composable
fun RestockScreen(
    uiState: BasilUiState,
    // Each Grocy shopping list's Notes, empty or not, and saving them
    shoppingNotes: List<ShoppingListNote> = emptyList(),
    onSaveShoppingNotes: (listId: Int, text: String) -> Unit = { _, _ -> },
    // With more than one Grocy shopping list, the one shown (and added to), picked on the header's right,
    // as on Basil Web
    shopListId: Int = 1,
    onShopListChange: (Int) -> Unit = {},
    // The store filter: the stores there are, the ones picked (ids and "none"), and picking them
    stores: List<ShopStore> = emptyList(),
    storeFilter: Set<String> = emptySet(),
    onStoreFilterChange: (Set<String>) -> Unit = {},
    onEditItem: (InventoryItem) -> Unit,
    onToggleShoppingItemDone: (ShoppingListItem) -> Unit,
    onRemoveShoppingItem: (ShoppingListItem) -> Unit,
    onAddNoteToShoppingList: (note: String, amount: Double, groupId: Int?, storeId: Int?) -> Unit,
    // Basil Server: a note can say its product group and store, as a product does
    noteDetails: Boolean = false,
    // A Grocy product picked in the add box: on the list as itself, so buying it clears it
    onAddProductToShoppingList: (productId: Int, amount: Double) -> Unit = { _, _ -> },
    // The produce picker beside the add box (the Produce setting), and what it adds
    produceEnabled: Boolean = false,
    onAddProduceToShoppingList: (plu: String, name: String, emoji: String, amount: Double) -> Unit = { _, _, _, _ -> },
    onAddLowStockItemToShoppingList: (InventoryItem) -> Unit,
    onAddExpiringItemToShoppingList: (InventoryItem) -> Unit,
    onAddMissingLowStockToShoppingList: () -> Unit,
    onClearDoneShoppingListItems: () -> Unit,
    onOpenShoppingItemProduct: (ShoppingListItem) -> Unit,
    onRefreshBackend: () -> Unit,
    modifier: Modifier = Modifier,
    // The add box, opened by the shell's floating + button
    addItemOpen: Boolean = false,
    onAddItemOpenChange: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val isGrocy = uiState.settings.backendMode == DatabaseBackendMode.GROCY
    var showProduce by remember { mutableStateOf(false) }
    var editingNotes by remember { mutableStateOf<ShoppingListNote?>(null) }
    // The shopping list starts open; low stock and expiring soon fold away until asked for
    var lowStockExpanded by rememberSaveable { mutableStateOf(false) }
    var expiringExpanded by rememberSaveable { mutableStateOf(false) }

    var hasNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                true
            },
        )
    }

    // Swiped away: gone, slot and all
    var alertsCardDismissed by com.basil.grocyscanner.ui.components.rememberAlertsCardDismissed("dismissed_shop")

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotificationPermission = granted
    }

    // More than one list: one at a time, so its items needn't each say which list they're on
    val pickedList = if (shoppingNotes.size > 1) shoppingNotes.firstOrNull { it.listId == shopListId } ?: shoppingNotes.first() else null
    val shoppingListItems = remember(uiState.shoppingListItems, pickedList) {
        pickedList?.let { list -> uiState.shoppingListItems.filter { it.shoppingListId == list.listId }.map { it.copy(shoppingListName = null) } }
            ?: uiState.shoppingListItems
    }
    val notesShown = pickedList?.let { listOf(it) } ?: shoppingNotes
    // The list kept is gone (or never was): the one shown is where things get added
    LaunchedEffect(pickedList?.listId) { pickedList?.let { if (it.listId != shopListId) onShopListChange(it.listId) } }
    val remainingShoppingCount = remember(shoppingListItems) { shoppingListItems.count { !it.isDone } }
    val doneShoppingCount = remember(shoppingListItems) { shoppingListItems.count { it.isDone } }
    // What the store filter lets through; a store deleted since drops out of it
    val pickedStores = remember(storeFilter, stores) { ShopStoreFilter.active(storeFilter, stores) }
    val shownShoppingItems = remember(shoppingListItems, pickedStores) { ShopStoreFilter.apply(shoppingListItems, pickedStores) }
    val shownRemainingCount = remember(shownShoppingItems) { shownShoppingItems.count { !it.isDone } }
    val productIdsOnShoppingList = remember(shoppingListItems) {
        shoppingListItems.filter { !it.isDone }.mapNotNull { it.productId }.toSet()
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            // Room at the bottom for the floating + button
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!hasNotificationPermission && !alertsCardDismissed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                item(key = "notification_permission_card") {
                    com.basil.grocyscanner.ui.components.EnableAlertsCard(
                        text = stringResource(R.string.notification_permission_rationale),
                        onEnable = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                        testTag = "enable_notifications_permission_button",
                        dismissKey = "dismissed_shop",
                        onDismissed = { alertsCardDismissed = true },
                    )
                }
            }

            // 1. Grocy Shopping List section (first!)
            if (isGrocy) {
                item(key = "shopping_list_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CollapsibleSectionHeader(
                            icon = Icons.Default.ShoppingCart,
                            iconTint = MaterialTheme.colorScheme.primary,
                            // The list's own name; with more than one list, tapping it switches lists
                            title = shopListTitle(pickedList ?: shoppingNotes.firstOrNull()),
                            count = remainingShoppingCount,
                            countText = if (pickedStores.isNotEmpty()) "$shownRemainingCount of $remainingShoppingCount" else "$remainingShoppingCount",
                            countContainer = MaterialTheme.colorScheme.primaryContainer,
                            countContent = MaterialTheme.colorScheme.onPrimaryContainer,
                            // The list always shows, so there's no Collapse
                            expanded = true,
                            onToggle = {},
                            testTag = "shopping_list_toggle",
                            canToggle = false,
                            titleContent = pickedList?.let { list -> { ShopListHeading(list, shoppingNotes, onShopListChange) } },
                        )

                        // One row that scrolls sideways; it runs into the list's side padding so
                        // chips slide off the screen edge rather than being cut 16dp short of it.
                        Row(
                            modifier = Modifier
                                .bleedHorizontally(16.dp)
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                                notesShown.forEach { note ->
                                    OutlinedButton(
                                        onClick = { editingNotes = note },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("shopping_note_${note.listId}"),
                                    ) {
                                        Icon(
                                            Icons.Default.EditNote,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (notesShown.size > 1) "Notes · ${note.listName}" else "Notes")
                                        // A dot says there's something written without showing it
                                        if (!note.isEmpty) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary),
                                            )
                                        }
                                    }
                                }
                                if (ShopStoreFilter.offered(shoppingListItems, pickedStores)) {
                                    StoreFilterChip(
                                        items = shoppingListItems,
                                        stores = stores,
                                        picked = pickedStores,
                                        onChange = onStoreFilterChange,
                                    )
                                }
                                // Always shown so it's easy to find; greyed out until something is ticked
                                OutlinedButton(
                                    onClick = onClearDoneShoppingListItems,
                                    enabled = doneShoppingCount > 0,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("shopping_list_clear_done_button"),
                                ) {
                                    Icon(
                                        Icons.Default.DoneAll,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (doneShoppingCount > 0) "Clear done ($doneShoppingCount)" else "Clear done")
                                }
                                if (uiState.lowStockItems.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = onAddMissingLowStockToShoppingList,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("shopping_list_add_missing_button"),
                                    ) {
                                        Icon(
                                            Icons.Default.PlaylistAdd,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Add low stock")
                                    }
                                }
                        }
                    }
                }

                if (shoppingListItems.isEmpty()) {
                    item(key = "shopping_list_empty") {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ShoppingCart,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(28.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Your shopping list is empty",
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Text(
                                        text = "Add items manually or send low-stock alerts below straight to your list.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                } else if (shownShoppingItems.isEmpty()) {
                    item(key = "shopping_list_none_from_stores") {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(28.dp),
                                )
                                Text(
                                    text = "Nothing on the shopping list from " +
                                        (if (pickedStores.size == 1) ShopStoreFilter.name(pickedStores.first(), stores) else "these stores") + ".",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = { onStoreFilterChange(emptySet()) },
                                    modifier = Modifier.testTag("shop_store_filter_clear"),
                                ) { Text("Clear filter") }
                            }
                        }
                    }
                } else {
                    // Leftovers first, then by product group, A to Z; notes and ungrouped products last, under Other
                    val grouped = shoppingGroups(shownShoppingItems)
                    val showGroupLabels = grouped.any { it.first != null }
                    grouped.forEach { (groupName, groupItems) ->
                        if (showGroupLabels) {
                            item(key = "shop_group_${groupName ?: "other"}") {
                                Text(
                                    text = (groupName ?: "Other").uppercase(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.padding(start = 6.dp, top = 4.dp),
                                )
                            }
                        }
                        items(
                            items = groupItems,
                            key = { "shop_${it.id}" },
                        ) { shoppingItem ->
                            ShoppingListItemCard(
                                item = shoppingItem,
                                onToggleDone = { onToggleShoppingItemDone(shoppingItem) },
                                onRemove = { onRemoveShoppingItem(shoppingItem) },
                                onClick = if (shoppingItem.productId != null) {
                                    { onOpenShoppingItemProduct(shoppingItem) }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
            }

            // 2. Low stock: what to buy next, folded away until asked for
            item(key = "low_stock_header") {
                if (isGrocy) {
                    Spacer(modifier = Modifier.height(6.dp))
                }
                CollapsibleSectionHeader(
                    icon = Icons.Default.WarningAmber,
                    iconTint = if (uiState.lowStockItems.isNotEmpty()) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    title = "Low Stock",
                    count = uiState.lowStockItems.size,
                    countContainer = MaterialTheme.colorScheme.secondaryContainer,
                    countContent = MaterialTheme.colorScheme.onSecondaryContainer,
                    expanded = lowStockExpanded,
                    onToggle = { lowStockExpanded = !lowStockExpanded },
                    testTag = "low_stock_toggle",
                )
            }

            if (uiState.lowStockItems.isEmpty()) {
                item(key = "all_stocked") {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(30.dp),
                            )
                            Column {
                                Text(
                                    text = "Everything is well stocked",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "Tracked items with a defined minimum are all above their low-stock thresholds.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            } else if (lowStockExpanded) {
                items(
                    items = uiState.lowStockItems,
                    key = { "low_${it.id}" },
                ) { item ->
                    val productId = item.id.substringBefore('@').toIntOrNull()
                    val isAlreadyOnList = isGrocy && productId != null && productId in productIdsOnShoppingList
                    LowStockCard(
                        item = item,
                        isGrocyMode = isGrocy,
                        isOnShoppingList = isAlreadyOnList,
                        onAddToShoppingList = { onAddLowStockItemToShoppingList(item) },
                        onClick = { onEditItem(item) },
                    )
                }
            }

            // 3. Expiring soon: folded away until asked for
            if (uiState.expiringSoonItems.isNotEmpty()) {
                item(key = "expiring_soon_header") {
                    Spacer(modifier = Modifier.height(6.dp))
                    CollapsibleSectionHeader(
                        icon = Icons.Default.Event,
                        iconTint = MaterialTheme.colorScheme.error,
                        title = "Expiring Soon",
                        count = uiState.expiringSoonItems.size,
                        countContainer = MaterialTheme.colorScheme.errorContainer,
                        countContent = MaterialTheme.colorScheme.onErrorContainer,
                        expanded = expiringExpanded,
                        onToggle = { expiringExpanded = !expiringExpanded },
                        testTag = "expiring_soon_toggle",
                    )
                }

                if (expiringExpanded) {
                    items(
                        items = uiState.expiringSoonItems,
                        key = { "exp_${it.id}" },
                    ) { item ->
                        val productId = item.id.substringBefore('@').toIntOrNull()
                        ExpiringSoonCard(
                            item = item,
                            isGrocyMode = isGrocy,
                            isOnShoppingList = isGrocy && productId != null && productId in productIdsOnShoppingList,
                            onAddToShoppingList = { onAddExpiringItemToShoppingList(item) },
                            onClick = { onEditItem(item) },
                        )
                    }
                }
            }
        }
    }

    editingNotes?.let { note ->
        ShoppingNotesEditor(
            note = note,
            onSave = { text ->
                onSaveShoppingNotes(note.listId, text)
                editingNotes = null
            },
            onDismiss = { editingNotes = null },
        )
    }

    if (addItemOpen) {
        AddShoppingListItemSheet(
            products = uiState.allItems,
            produceEnabled = produceEnabled,
            groups = if (noteDetails) uiState.categories.mapNotNull { c -> c.id.toIntOrNull()?.let { it to c.name } } else emptyList(),
            stores = if (noteDetails) stores.map { it.id to it.name } else emptyList(),
            onDismiss = { onAddItemOpenChange(false) },
            onAddNote = { note, qty, group, store ->
                onAddItemOpenChange(false)
                onAddNoteToShoppingList(note, qty.toDouble(), group, store)
            },
            onAddProduct = { productId, qty ->
                onAddItemOpenChange(false)
                onAddProductToShoppingList(productId, qty.toDouble())
            },
            onPickProduce = {
                onAddItemOpenChange(false)
                showProduce = true
            },
        )
    }

    if (showProduce) {
        // Produce Grocy has, by sticker code, with how much is in stock: listed first
        val produceInGrocy = remember(uiState.allItems) {
            uiState.allItems
                .mapNotNull { item -> item.barcode?.trim()?.takeIf(ProduceCatalog::isProduceCode)?.let { it to item } }
                .groupBy({ it.first }, { it.second })
                .mapValues { (_, rows) -> rows.sumOf { it.quantity }.toDouble() }
        }
        ProduceSheet(
            mode = AppMode.PURCHASE,
            accent = BasilAccent,
            onPick = onAddProduceToShoppingList,
            onDismiss = { showProduce = false },
            grocyLoader = { produceInGrocy },
            toShoppingList = true,
        )
    }
}

@Composable
private fun ShoppingListItemCard(
    item: ShoppingListItem,
    onToggleDone: () -> Unit,
    onRemove: () -> Unit,
    onClick: (() -> Unit)?,
) {
    val contentAlpha = if (item.isDone) 0.58f else 1f
    // The same light outline as the app's other cards; a soft red for Do Not Buy
    val borderColor = when {
        item.isDone -> MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
        item.doNotBuy -> MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .testTag("shopping_list_card_${item.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Checkbox(
                checked = item.isDone,
                onCheckedChange = { onToggleDone() },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("shopping_list_checkbox_${item.id}"),
            )

            if (!item.imageUrl.isNullOrBlank()) {
                SubcomposeAsyncImage(
                    model = item.imageUrl,
                    contentDescription = item.displayTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .alpha(contentAlpha)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
                Spacer(modifier = Modifier.width(4.dp))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .alpha(contentAlpha),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = item.displayTitle,
                    style = MaterialTheme.typography.titleMedium.copy(
                        textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                val metaParts = buildList {
                    add(item.formattedAmount)
                    if (!item.shoppingListName.isNullOrBlank()) add(item.shoppingListName)
                    if (item.currentStock != null) add("In stock: ${item.currentStock}")
                    if (!item.locationName.isNullOrBlank()) add(item.locationName)
                }
                Text(
                    text = metaParts.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (item.doNotBuy) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = stringResource(R.string.do_not_buy_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }

                if (!item.productName.isNullOrBlank() && item.note.isNotBlank()) {
                    Text(
                        text = item.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            IconButton(
                onClick = onRemove,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("shopping_list_remove_${item.id}"),
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Remove ${item.displayTitle} from shopping list",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Adding to the shopping list, as a sheet like the rest of Basil. Products matching what's
 * typed are listed right under the box, ahead of the rest, so several fit above the keyboard; picking one (or typing its whole name) puts that
 * product on the list, so Grocy takes it off once it's bought. Any other text goes on as a
 * note. The pepper beside the box picks produce instead.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddShoppingListItemSheet(
    products: List<InventoryItem>,
    produceEnabled: Boolean,
    // A note's choices (Basil Server): product groups and stores, by id and name; empty for none
    groups: List<Pair<Int, String>> = emptyList(),
    stores: List<Pair<Int, String>> = emptyList(),
    onDismiss: () -> Unit,
    onAddNote: (note: String, quantity: Int, groupId: Int?, storeId: Int?) -> Unit,
    onAddProduct: (productId: Int, quantity: Int) -> Unit,
    onPickProduce: () -> Unit,
) {
    var note by rememberSaveable { mutableStateOf("") }
    var quantity by rememberSaveable { mutableIntStateOf(1) }
    var groupId by rememberSaveable { mutableStateOf<Int?>(null) }
    var storeId by rememberSaveable { mutableStateOf<Int?>(null) }
    // The text a product was picked at: no list again until the text changes
    var pickedAt by rememberSaveable { mutableStateOf<String?>(null) }
    val suggestions = remember(note, products) { StockGroup.suggest(products, note, limit = 50) }
    val match = suggestions.firstOrNull { it.primary.name.equals(note.trim(), ignoreCase = true) }
    val matchId = match?.primary?.id?.substringBefore('@')?.toIntOrNull()
    val showList = note != pickedAt && suggestions.isNotEmpty() && !(suggestions.size == 1 && match != null)
    val focus = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    var typing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    fun add() {
        val text = note.trim()
        if (text.isEmpty()) return
        val amount = quantity.coerceAtLeast(1)
        if (matchId != null) onAddProduct(matchId, amount) else onAddNote(text, amount, groupId, storeId)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.sheetBelowHeader(),
        containerColor = BasilSheet,
        scrimColor = BasilScrim,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        ) {
            Text("Add to Shopping List", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                if (produceEnabled) "A product, produce, or a note" else "A product or a note",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    placeholder = { Text("Paper towels or olive oil", maxLines = 1) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (note.isNotEmpty()) {
                            IconButton(onClick = { note = "" }) { Icon(Icons.Filled.Close, contentDescription = "Clear") }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { add() }),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .onFocusChanged { typing = it.isFocused }
                        .testTag("add_shopping_item_note_input"),
                )
                if (produceEnabled) {
                    ProduceButton(
                        enabled = true,
                        onClick = onPickProduce,
                        modifier = Modifier.testTag("add_shopping_item_produce"),
                    )
                }
            }
            // The matches go right under the box and get the room first, ahead of the amount and button, so
            // several show above the keyboard (sabourinj/Basil#10). Weighted after the button, they were left one
            // row. Until one is picked the button may sit under the keyboard; the keyboard's Done still adds.
            if (showList && typing) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .heightIn(max = 264.dp)
                            .testTag("add_shopping_item_suggestions"),
                    ) {
                        items(suggestions, key = { it.productKey }) { group ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        // Completes the typing: the whole name, which makes it this product
                                        note = group.primary.name
                                        pickedAt = group.primary.name
                                    }
                                    .padding(horizontal = 16.dp, vertical = 9.dp)
                                    .testTag("add_shopping_item_suggestion_${group.productKey}"),
                            ) {
                                Text(
                                    highlightMatch(group.primary.name, note.trim()),
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    // The brand too: a search by brand finds it
                                    listOfNotNull(
                                        group.primary.brand?.takeIf { it.isNotBlank() },
                                        if (group.isOutOfStock) "Out of stock" else "${group.quantity} ${group.unit}".trim() + " in stock",
                                    ).joinToString(" \u00B7 "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            } else {
                Text(
                    when {
                        match != null -> "A product: it comes off the list once it's bought"
                        note.isNotBlank() -> "Goes on the list as a note"
                        else -> ""
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, top = 4.dp),
                )
            }
            // A note can say where it files and where it's bought, as a product does (Basil Web the same)
            if (note.isNotBlank() && match == null && (groups.isNotEmpty() || stores.isNotEmpty())) {
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NoteDetailPicker("Product group", groups, groupId, { groupId = it }, Modifier.weight(1f).testTag("add_shopping_item_group"))
                    NoteDetailPicker("Store", stores, storeId, { storeId = it }, Modifier.weight(1f).testTag("add_shopping_item_store"))
                }
            }
            Spacer(Modifier.height(12.dp))
            QuantityStepperBox(
                label = "Amount",
                value = quantity,
                onValueChange = { quantity = it.coerceAtLeast(1) },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    focus.clearFocus()
                    add()
                },
                enabled = note.isNotBlank(),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("add_shopping_item_confirm_button"),
            ) {
                Text(
                    if (match != null) "Add $quantity to list" else "Add note",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun LowStockCard(
    item: InventoryItem,
    isGrocyMode: Boolean,
    isOnShoppingList: Boolean,
    onAddToShoppingList: () -> Unit,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (item.doNotBuy || item.isOutOfStock) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            },
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val warningBadge: @Composable () -> Unit = {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (item.isOutOfStock) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = if (item.isOutOfStock) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                if (!item.imageUrl.isNullOrBlank()) {
                    SubcomposeAsyncImage(
                        model = item.imageUrl,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        loading = { warningBadge() },
                        error = { warningBadge() },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                } else {
                    warningBadge()
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${item.effectiveLocationName} • ${item.quantity} ${item.unit} left (min ${item.lowStockThreshold})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (item.doNotBuy) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = stringResource(R.string.do_not_buy_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                }
            }

            if (isGrocyMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onAddToShoppingList,
                        enabled = !isOnShoppingList,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("low_stock_add_to_list_${item.id}"),
                    ) {
                        Icon(
                            imageVector = if (isOnShoppingList) Icons.Default.Check else Icons.Default.PlaylistAdd,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isOnShoppingList) "On List" else "Add to List")
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpiringSoonCard(
    item: InventoryItem,
    isGrocyMode: Boolean,
    isOnShoppingList: Boolean,
    onAddToShoppingList: () -> Unit,
    onClick: () -> Unit,
) {
    val daysUntil = remember(item.bestBeforeDate) {
        ExpirationHelper.daysUntilExpiration(item.bestBeforeDate)
    }
    val isExpired = (daysUntil ?: 0) < 0
    val statusLabel = daysUntil?.let { ExpirationHelper.formatExpirationLabel(it) } ?: "Expiring soon"

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (isExpired) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("expiring_soon_card_${item.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val fallbackBadge: @Composable () -> Unit = {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isExpired) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Event,
                            contentDescription = null,
                            tint = if (isExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                if (!item.imageUrl.isNullOrBlank()) {
                    SubcomposeAsyncImage(
                        model = item.imageUrl,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        loading = { fallbackBadge() },
                        error = { fallbackBadge() },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                } else {
                    fallbackBadge()
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildList {
                            add(item.effectiveLocationName)
                            add("${item.quantity} ${item.unit}")
                            if (!item.bestBeforeDate.isNullOrBlank()) add(item.bestBeforeDate)
                        }.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Surface(
                        color = if (isExpired) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        },
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = statusLabel.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isExpired) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            // Same as Low Stock: put it on the list to replace, rather than eat it from here
            if (isGrocyMode) {
                OutlinedButton(
                    onClick = onAddToShoppingList,
                    enabled = !isOnShoppingList,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("expiring_add_to_list_${item.id}"),
                ) {
                    Icon(
                        imageVector = if (isOnShoppingList) Icons.Default.Check else Icons.Default.PlaylistAdd,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isOnShoppingList) "On List" else "Add to List")
                }
            }
        }
    }
}

/**
 * Edits a shopping list's Notes as plain text; saving writes them back to Grocy as
 * paragraphs. Unchanged notes aren't saved, so Grocy's own formatting stays until edited.
 */
@Composable
private fun ShoppingNotesEditor(
    note: ShoppingListNote,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val original = remember(note) { note.plainText }
    var text by rememberSaveable(note.listId) { mutableStateOf(original) }
    var confirmClear by rememberSaveable(note.listId) { mutableStateOf(false) }
    if (confirmClear) {
        ClearNotesPrompt(
            listName = note.listName,
            onConfirm = {
                confirmClear = false
                onSave("")
            },
            onCancel = { confirmClear = false },
        )
        return
    }
    PromptDialog(
        onDismissRequest = onDismiss,
        padding = 20.dp,
        top = {
            // Clearing saves straight to Grocy, so it only shows when there's something saved to clear
            EditTitleRow(
                title = if (note.isEmpty) "Add notes" else "Edit notes",
                modifier = Modifier.fillMaxWidth(),
                titleStyle = MaterialTheme.typography.headlineSmall,
                deleteDescription = "Clear notes",
                deleteTag = "shopping_note_clear",
                onDelete = if (!note.isEmpty) ({ confirmClear = true }) else null,
            )
            Text(
                "Saved to ${note.listName.ifBlank { "the shopping list" }}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("Store hours, coupons, who's buying what…") },
                minLines = 5,
                maxLines = 12,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("shopping_note_editor"),
            )
        },
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    colors = PinnedFooterDefaults.outlinedButtonColors(),
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) { Text("Cancel") }
                Button(
                    onClick = { onSave(text) },
                    enabled = text.trim() != original.trim(),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("shopping_note_save"),
                ) { Text("Save") }
            }
        },
    )
}

/** Asks before wiping a shopping list's Notes in Grocy. */
@Composable
private fun ClearNotesPrompt(
    listName: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    val warning = MaterialTheme.colorScheme.error
    PromptDialog(
        onDismissRequest = onCancel,
        padding = 20.dp,
        highlight = warning,
        top = {
            Icon(
                Icons.Default.Delete,
                contentDescription = null,
                tint = warning,
                modifier = Modifier.size(48.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Clear the notes?",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "This empties the Notes on ${listName.ifBlank { "the shopping list" }}. It can't be undone.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        },
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    colors = PinnedFooterDefaults.outlinedButtonColors(),
                    onClick = onCancel,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("shopping_note_clear_cancel"),
                ) { Text("Cancel") }
                Button(
                    onClick = onConfirm,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = warning,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("shopping_note_clear_confirm"),
                ) { Text("Clear") }
            }
        },
    )
}

/** A Shop section's title, its count, and Expand/Collapse: the whole row toggles it. */
@Composable
private fun CollapsibleSectionHeader(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: androidx.compose.ui.graphics.Color,
    title: String,
    count: Int,
    countContainer: androidx.compose.ui.graphics.Color,
    countContent: androidx.compose.ui.graphics.Color,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String,
    canToggle: Boolean = count > 0,
    // What the count reads as: "3 of 5" while a filter hides some
    countText: String = "$count",
    // Shown at the end in place of Expand/Collapse, e.g. the shopping list's store filter
    trailing: (@Composable () -> Unit)? = null,
    // Shown in place of the title's text, e.g. the shopping list's name that switches lists
    titleContent: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = canToggle, onClick = onToggle)
            .heightIn(min = 48.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
            if (titleContent != null) titleContent() else Text(text = title, style = MaterialTheme.typography.titleLarge)
            if (count > 0) {
                Surface(shape = RoundedCornerShape(10.dp), color = countContainer) {
                    Text(
                        text = countText,
                        style = MaterialTheme.typography.labelMedium,
                        color = countContent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }
        if (trailing != null) {
            trailing()
        } else if (canToggle) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = if (expanded) "Collapse" else "Expand",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** Shop's heading: the shopping list's own name, or "Shopping list" while it has none (as web words it). */
private fun shopListTitle(list: ShoppingListNote?): String = list?.listName?.takeIf { it.isNotBlank() } ?: "Shopping list"

/**
 * Shop's heading with more than one shopping list: the list's name and a small chevron, which open the lists;
 * picking one switches to it. With one list the heading is plain text.
 */
@Composable
private fun ShopListHeading(picked: ShoppingListNote, lists: List<ShoppingListNote>, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val name = shopListTitle(picked)
    Box {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clearAndSetSemantics {
                    contentDescription = "Shopping list: $name, switch list"
                    role = Role.Button
                    onClick(label = "Switch list") { open = true; true }
                }
                .clickable { open = true }
                .padding(start = 4.dp, end = 2.dp, top = 2.dp, bottom = 2.dp)
                .testTag("shop_list_picker"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp))
            Icon(Icons.Default.ExpandMore, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        }
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            lists.forEach { list ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(shopListTitle(list)) },
                    onClick = { open = false; onPick(list.listId) },
                    modifier = Modifier.testTag("shop_list_${list.listId}"),
                )
            }
        }
    }
}

/** One of a note's choices: [label] over a button naming the one picked (None to begin with), opening the rest. */
@Composable
private fun NoteDetailPicker(label: String, choices: List<Pair<Int, String>>, picked: Int?, onPick: (Int?) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
        Box {
            OutlinedButton(onClick = { open = true }, shape = RoundedCornerShape(14.dp), contentPadding = PaddingValues(start = 14.dp, end = 8.dp), modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text(choices.firstOrNull { it.first == picked }?.second ?: "None", maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
            }
            androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                androidx.compose.material3.DropdownMenuItem(text = { Text("None") }, onClick = { open = false; onPick(null) })
                choices.forEach { (id, name) ->
                    androidx.compose.material3.DropdownMenuItem(text = { Text(name) }, onClick = { open = false; onPick(id) })
                }
            }
        }
    }
}
