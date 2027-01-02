package com.basil.grocyscanner.ui.screens

import androidx.compose.foundation.layout.RowScope
import com.basil.grocyscanner.ui.inventory.GroupIcons
import com.basil.grocyscanner.ui.components.clearFocusOnKeyboardClose
import com.basil.grocyscanner.ui.components.clearFocusOnTap
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.basil.grocyscanner.ui.components.ZoomablePhoto
import com.basil.grocyscanner.ui.components.largerPicture
import com.basil.grocyscanner.data.local.DatabaseBackendMode
import com.basil.grocyscanner.domain.model.InventoryCategoryOption
import com.basil.grocyscanner.domain.model.LEFTOVERS_CATEGORY_ID
import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.StockGroup
import com.basil.grocyscanner.domain.model.LifespanState
import com.basil.grocyscanner.domain.model.LifespanStatus
import com.basil.grocyscanner.ui.BasilUiState
import com.basil.grocyscanner.ui.components.bleedHorizontally
import com.basil.grocyscanner.ui.components.trimVertically
import com.basil.grocyscanner.ui.theme.LocalBasilPalette
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TooltipState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.basil.grocyscanner.domain.model.EntityView
import com.basil.grocyscanner.domain.model.StockCards
import com.basil.grocyscanner.domain.model.StockStatus
import com.basil.grocyscanner.domain.model.StockTone
import kotlinx.coroutines.launch

@Composable
fun InventoryScreen(
    uiState: BasilUiState,
    onSelectLocation: (String?) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleLowStockOnly: () -> Unit,
    // Only what's due soon or overdue, as web's Due soon chip
    onToggleDueSoonOnly: () -> Unit = {},
    onToggleShowOutOfStock: () -> Unit,
    // Clears every filter and the search, out of stock included
    onShowAllItems: () -> Unit = onToggleShowOutOfStock,
    onOpenProduct: (StockGroup) -> Unit,
    onOpenScanner: () -> Unit,
    // New product, its name filled in with the search; null without Stock edit access
    onNewProduct: ((String) -> Unit)? = null,
    onRefreshBackend: () -> Unit,
    // Opens the camera to search by barcode; null on hardware scanner devices, where a scan searches
    onScanSearch: (() -> Unit)? = null,
    // List, Grid or Tiles, from the switcher beside the chips; Settings › Stock has it too
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
      Column(
          modifier = Modifier
              .widthIn(max = 720.dp)
              .fillMaxSize()
              // A tap anywhere else lets go of the search
              .clearFocusOnTap(),
      ) {
        // Pinned, not part of the list: it stays put while the list scrolls, in the same
        // spot as the barcode field on Scan (12dp under the header, 16dp in from each side)
        StockSearchField(
            query = uiState.searchQuery,
            onSearchQueryChange = onSearchQueryChange,
            onScanSearch = onScanSearch,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
        )
        // One card per product, in the order picked in Settings
        val sortedGroups = remember(uiState.filteredItems, uiState.settings.stockSort, uiState.settings.expiringSoonDays) {
            uiState.settings.stockSort.arrange(StockGroup.of(uiState.filteredItems), uiState.settings.expiringSoonDays)
        }
        // Products with an item still to buy on any shopping list, for the cards' "On list" chip; ticking
        // one off or adding one refreshes the list, and the chips with it
        val listed = remember(uiState.shoppingListItems) {
            uiState.shoppingListItems.filter { !it.isDone }.mapNotNull { it.productId?.toString() }.toSet()
        }
        // List, Grid or Tiles, and how many columns fit inside the list's 16dp sides
        val view = uiState.settings.stockView
        val columns = StockCards.columns(view, LocalConfiguration.current.screenWidthDp.coerceAtMost(720) - 32)
        // Every gap down the screen is 12dp, the first one included. Each item keeps its own gap below
        // rather than the list spacing them, so List's rows can sit together in one card
        val gap = Modifier.padding(bottom = 12.dp)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        ) {
            item(key = "header") {
                // Product groups first, as the big cards; locations are the chips below
                Box(gap) {
                    GroupCards(
                        uiState = uiState,
                        onSelectCategory = onSelectCategory,
                    )
                }
            }

            item(key = "filters") {
                // What's on hand or everything, low stock, and the locations; they scroll to the
                // screen's edges. The view (List, Grid or Tiles) is picked in Settings, as a custom
                // list's is, so it doesn't crowd the chips
                Row(
                    modifier = gap.bleedHorizontally(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // The chips' 8dp of touch padding above and below is trimmed from the layout
                    // (the touch target stays), so the gaps around this row match the others
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .trimVertically(8.dp)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // Which stock the list shows: what's on hand, or everything Grocy knows
                        FilterChip(
                            selected = uiState.showOutOfStock,
                            onClick = onToggleShowOutOfStock,
                            label = {
                                Text(
                                    if (uiState.showOutOfStock) "All items" else "In stock",
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    if (uiState.showOutOfStock) Icons.Default.Inventory2 else Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            trailingIcon = {
                                Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.testTag("inventory_show_all_toggle"),
                        )

                        FilterChip(
                            selected = uiState.showDueSoonOnly,
                            onClick = onToggleDueSoonOnly,
                            label = {
                                Text("Due Soon (${uiState.dueSoonCount})")
                            },
                            leadingIcon = {
                                // Web's "clock" icon is Material's Event, as on the shopping list's Expiring Soon
                                Icon(
                                    Icons.Default.Event,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                            modifier = Modifier.testTag("filter_due_soon_chip"),
                        )

                        FilterChip(
                            selected = uiState.showLowStockOnly,
                            onClick = onToggleLowStockOnly,
                            label = {
                                Text("Low Stock (${uiState.lowStockCount})")
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.WarningAmber,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                            modifier = Modifier.testTag("filter_low_stock_chip"),
                        )

                        if (uiState.stockLocations.isNotEmpty()) {
                            FilterChip(
                                selected = uiState.selectedLocationId == null,
                                onClick = { onSelectLocation(null) },
                                label = { Text("All locations (${uiState.searchScopeCount})") },
                                modifier = Modifier.testTag("zone_tab_all"),
                            )
                        }
                        // Only the places holding some of the picked group (the view model's list)
                        uiState.stockLocations.forEach { loc ->
                            val selected = uiState.selectedLocationId == loc.id
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectLocation(if (selected) null else loc.id) },
                                label = { Text("${loc.name} (${loc.itemCount})") },
                                leadingIcon = {
                                    Icon(
                                        if (loc.isFreezer) Icons.Default.AcUnit else Icons.Default.LocationOn,
                                        contentDescription = if (loc.isFreezer) "Freezer" else null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                modifier = Modifier.testTag("location_tab_${loc.id}"),
                            )
                        }
                    }
                }
            }

            if (uiState.syncError != null) {
                item(key = "sync_error") {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        modifier = gap.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = uiState.syncError,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            OutlinedButton(
                                onClick = onRefreshBackend,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("inventory_retry_sync_button"),
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry Sync")
                            }
                        }
                    }
                }
            } else if (uiState.isLoadingInventory && uiState.allItems.isEmpty()) {
                item(key = "loading_inventory") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.material3.CircularProgressIndicator()
                    }
                }
            } else if (uiState.filteredItems.isEmpty()) {
                item(key = "empty_state") {
                    Box(gap) {
                        InventoryEmptyCard(
                            hasAnyItems = uiState.allItems.isNotEmpty(),
                            showingOutOfStock = uiState.showOutOfStock,
                            outOfStockCount = uiState.outOfStockCount,
                            onShowAll = onShowAllItems,
                            onNewProduct = onNewProduct?.let { add -> { add(uiState.searchQuery) } },
                            searchQuery = uiState.searchQuery,
                            // Like the search field's scanner: drop what was searched, then scan
                            // for a product already in stock
                            onScan = {
                                onSearchQueryChange("")
                                (onScanSearch ?: onOpenScanner)()
                            },
                        )
                    }
                }
            } else {
                val soonDays = uiState.settings.expiringSoonDays
                // One card per product, however many locations hold it
                when (view) {
                    // One card, its rows divided by lines, as a custom list's List
                    EntityView.LIST -> itemsIndexed(sortedGroups, key = { _, group -> group.productKey }) { i, group ->
                        val last = i == sortedGroups.lastIndex
                        StockRow(
                            group = group,
                            expiringSoonDays = soonDays,
                            first = i == 0,
                            last = last,
                            onList = group.productKey in listed,
                            onClick = { onOpenProduct(group) },
                            modifier = if (last) gap else Modifier,
                        )
                    }
                    EntityView.GRID, EntityView.TILES -> items(
                        items = sortedGroups.chunked(columns),
                        key = { row -> "${view.name}_${row.first().productKey}" },
                    ) { row ->
                        Row(
                            modifier = gap.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            // Cards without a due date drop the track; the row keeps its height if any has one
                            val tall = StockCards.rowKeepsTrackSpace(row)
                            row.forEach { group ->
                                Box(Modifier.weight(1f)) {
                                    if (view == EntityView.TILES) {
                                        StockTile(group, soonDays, onList = group.productKey in listed, tall = tall, onClick = { onOpenProduct(group) })
                                    } else {
                                        StockCard(group, soonDays, onList = group.productKey in listed, tall = tall, onClick = { onOpenProduct(group) })
                                    }
                                }
                            }
                            // The last row keeps its columns' widths
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(72.dp))
                }
            }
        }
      }
    }
}

/** The Stock search: the list below narrows as you type. */
@Composable
private fun StockSearchField(
    query: String,
    onSearchQueryChange: (String) -> Unit,
    onScanSearch: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = query,
        onValueChange = onSearchQueryChange,
        placeholder = {
            Text(
                when {
                    focused -> "A product's name, or every barcode digit"
                    onScanSearch != null -> "Search or scan a barcode"
                    else -> "Search, or scan to look up"
                },
                maxLines = 1,
            )
        },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
            // One at a time: the scanner while the field is empty, then the X to clear it
            Row {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear search")
                    }
                } else if (onScanSearch != null) {
                    IconButton(onClick = onScanSearch) {
                        Icon(
                            Icons.Default.QrCodeScanner,
                            contentDescription = "Scan a barcode to look it up",
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        ),
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .clearFocusOnKeyboardClose()
            .testTag("inventory_search_input"),
    )
}

/** [name] with the typed part in bold, so it's clear why each product came up. */
internal fun highlightMatch(name: String, query: String): AnnotatedString = buildAnnotatedString {
    val at = if (query.isEmpty()) -1 else name.indexOf(query, ignoreCase = true)
    if (at < 0) {
        append(name)
    } else {
        append(name.substring(0, at))
        withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) { append(name.substring(at, at + query.length)) }
        append(name.substring(at + query.length))
    }
}

/**
 * The product groups as cards, "All" first, each with how many products it has (and how
 * many are low) at the picked location. A group with nothing there is left out, unless
 * it's the one picked.
 */
@Composable
private fun GroupCards(
    uiState: BasilUiState,
    onSelectCategory: (String?) -> Unit,
) {
    val groups = uiState.categories.filter { it.itemCount > 0 || it.lowCount > 0 || it.id == uiState.selectedCategoryId }
    val isGrocy = uiState.settings.backendMode == DatabaseBackendMode.GROCY
    @Composable
    fun allCard(modifier: Modifier) = ZoneSummaryCard(
        title = if (isGrocy) "All groups" else "All",
        count = uiState.groupScopeCount,
        lowCount = uiState.groupScopeLowCount,
        selected = uiState.selectedCategoryId == null,
        accentColor = MaterialTheme.colorScheme.primary,
        icon = Icons.Default.Inventory2,
        onClick = { onSelectCategory(null) },
        modifier = modifier.testTag("group_tab_all"),
    )
    @Composable
    fun groupCard(group: InventoryCategoryOption, modifier: Modifier) {
        val selected = uiState.selectedCategoryId == group.id
        ZoneSummaryCard(
            title = group.name,
            count = group.itemCount,
            lowCount = group.lowCount,
            selected = selected,
            accentColor = MaterialTheme.colorScheme.primary,
            icon = if (group.id == LEFTOVERS_CATEGORY_ID) GroupIcons.LEFTOVERS else GroupIcons.forName(group.name),
            onClick = { onSelectCategory(if (selected) null else group.id) },
            modifier = modifier.testTag("filter_category_chip_${group.id}"),
        )
    }
    if (groups.size <= 2) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            allCard(Modifier.weight(0.85f))
            groups.forEach { groupCard(it, Modifier.weight(1f)) }
        }
    } else {
        Row(
            modifier = Modifier
                .bleedHorizontally(16.dp)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            allCard(Modifier.widthIn(min = 104.dp, max = 148.dp))
            groups.forEach { groupCard(it, Modifier.widthIn(min = 116.dp, max = 168.dp)) }
        }
    }
}

@Composable
private fun ZoneSummaryCard(
    title: String,
    count: Int,
    lowCount: Int,
    selected: Boolean,
    accentColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        // Picked, it fills like a picked location chip; otherwise the app's light card outline
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
        contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                )
                if (lowCount > 0) {
                    Text(
                        text = "$lowCount low",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
            }
        }
    }
}

// What every view works out for a product: its statuses, most urgent first, and its lifespan
private class StockFacts(val statuses: List<StockStatus>, val lifespan: LifespanState?)

@Composable
private fun rememberStockFacts(group: StockGroup, expiringSoonDays: Int): StockFacts {
    // Due date and lifespan come from whichever location's stock is due soonest
    val due = group.soonestDue ?: group.primary
    return remember(group, expiringSoonDays) {
        StockFacts(
            statuses = StockCards.statuses(group, expiringSoonDays),
            lifespan = LifespanState.compute(
                purchasedDate = due.purchasedDate,
                dueDate = due.bestBeforeDate,
                warningDays = expiringSoonDays,
            ),
        )
    }
}

// As today's card: red for do not buy or out of stock, amber when low, else the light outline
@Composable
private fun stockBorder(group: StockGroup): Color = when {
    group.doNotBuy -> MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
    group.isOutOfStock -> MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
    group.isLowStock -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)
    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
}

/**
 * The whole card opens the product; a long press shows the full name, which the card cuts to fit.
 * Returns the modifier for the card and the tip's state, for [FullNameTip] around the name.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun Modifier.stockClick(onClick: () -> Unit, tip: TooltipState): Modifier {
    val scope = rememberCoroutineScope()
    return combinedClickable(onClick = onClick, onLongClick = { scope.launch { tip.show() } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullNameTip(name: String, tip: TooltipState, content: @Composable () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(name) } },
        state = tip,
        // The card's long press opens it, not the name's own
        enableUserInput = false,
        content = content,
    )
}

/** The product's photo, or the box icon on a tint when it has none (or it doesn't load). */
@Composable
private fun StockPicture(item: InventoryItem, modifier: Modifier, iconSize: Dp = 26.dp) {
    val tint = MaterialTheme.colorScheme.primary
    val fallback: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.Inventory2,
                contentDescription = item.effectiveLocationName,
                tint = tint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
        if (item.imageUrl.isNullOrBlank()) {
            fallback()
        } else {
            SubcomposeAsyncImage(
                model = item.imageUrl,
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                loading = { fallback() },
                error = { fallback() },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * The lifespan as a thin track, drawn only for stock with a due date ([StockCards.hasDueDate]); empty
 * until there's a purchase date too.
 */
@Composable
private fun LifespanTrack(lifespan: LifespanState?, productKey: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(2.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .testTag("item_lifespan_$productKey"),
    ) {
        if (lifespan != null) {
            Box(
                Modifier
                    .fillMaxWidth(lifespan.fraction)
                    .fillMaxHeight()
                    .clip(shape)
                    .background(lifespanColor(lifespan.status)),
            )
        }
    }
}

@Composable
@ReadOnlyComposable
private fun lifespanColor(status: LifespanStatus): Color = when (status) {
    LifespanStatus.FRESH -> MaterialTheme.colorScheme.secondary
    LifespanStatus.ENDING_SOON -> LifespanWarningAmber
    LifespanStatus.DUE -> MaterialTheme.colorScheme.error
}

// A status's words in its colour, for rows and tiles
@Composable
@ReadOnlyComposable
private fun toneInk(tone: StockTone?): Color {
    val palette = LocalBasilPalette.current
    return when (tone) {
        StockTone.RED -> palette.dangerContent
        StockTone.AMBER -> palette.warnContent
        StockTone.GREEN -> palette.accent
        StockTone.PLAIN, null -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

/**
 * One status as a small tag. [solid] for a tag over a picture, so it reads on any photo. Its test tag
 * is the badge's the card had before, for the kinds that had one.
 */
@Composable
private fun StatusChip(status: StockStatus, productKey: String, solid: Boolean = false, modifier: Modifier = Modifier) {
    val palette = LocalBasilPalette.current
    val surface = MaterialTheme.colorScheme.surface
    val (container, content) = when (status.tone) {
        StockTone.RED -> palette.dangerContainer to palette.dangerContent
        StockTone.AMBER -> palette.warnContainer to palette.warnContent
        StockTone.GREEN -> palette.accent.copy(alpha = 0.16f).let { if (solid) it.compositeOver(surface) else it } to palette.accent
        StockTone.PLAIN -> (if (solid) surface.copy(alpha = 0.9f) else palette.sunken) to MaterialTheme.colorScheme.onSurfaceVariant
    }
    val tag = when (status.kind) {
        StockStatus.Kind.DO_NOT_BUY -> "item_do_not_buy_badge_$productKey"
        StockStatus.Kind.OPENED -> "item_opened_badge_$productKey"
        StockStatus.Kind.DUE, StockStatus.Kind.DUE_SOON -> "item_expiring_badge_$productKey"
        else -> "item_status_badge_$productKey"
    }
    Surface(color = container, shape = RoundedCornerShape(6.dp), modifier = modifier.testTag(tag)) {
        Text(
            text = status.text.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = content,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/** "On list", with the cart: the product has an item still to buy on a shopping list. [solid] on a picture. */
@Composable
private fun OnListChip(productKey: String, solid: Boolean = false, modifier: Modifier = Modifier) {
    val palette = LocalBasilPalette.current
    val surface = MaterialTheme.colorScheme.surface
    Surface(
        color = palette.accent.copy(alpha = 0.16f).let { if (solid) it.compositeOver(surface) else it },
        contentColor = palette.accent,
        shape = RoundedCornerShape(6.dp),
        modifier = modifier.testTag("item_on_list_badge_$productKey"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(Icons.Filled.ShoppingCart, contentDescription = null, modifier = Modifier.size(12.dp))
            Text(text = "ON LIST", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
        }
    }
}

/** The product's name on one line, and "On list" right after it when [onList]: the name gives way first. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NameLine(name: String, tip: TooltipState, style: TextStyle, onList: Boolean, productKey: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f, fill = false)) {
            FullNameTip(name, tip) {
                Text(text = name, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (onList) OnListChip(productKey, modifier = Modifier.padding(start = 6.dp))
    }
}

/** "+2": how many more statuses there are than the chip shows. */
@Composable
private fun MoreChip(text: String) {
    Surface(color = LocalBasilPalette.current.sunken, shape = RoundedCornerShape(6.dp)) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/** The brand brighter and bolder, then where it is: one line, or just the places with no brand. */
@Composable
private fun brandAndPlaces(brand: String?, places: String?): AnnotatedString {
    val ink = MaterialTheme.colorScheme.onSurface
    val name = brand?.trim()?.takeIf { it.isNotEmpty() }
    val where = places?.takeIf { it.isNotBlank() }
    return buildAnnotatedString {
        name?.let { withStyle(SpanStyle(color = ink, fontWeight = FontWeight.SemiBold)) { append(it) } }
        if (name != null && where != null) append(" · ")
        where?.let { append(it) }
    }
}

/**
 * Grid: one line each for the name, the brand and where it is, and the amount with one status (and
 * "+N" for the rest); the lifespan track at the bottom when it has a due date. [tall] keeps the track's
 * height even without one, so a row with a due card stays one height; otherwise the card ends below its
 * last line.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StockCard(group: StockGroup, expiringSoonDays: Int, onList: Boolean, tall: Boolean, onClick: () -> Unit) {
    val item = group.primary
    val facts = rememberStockFacts(group, expiringSoonDays)
    val tip = rememberTooltipState()
    val shape = RoundedCornerShape(18.dp)
    Card(
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, stockBorder(group)),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (tall) Modifier.height(104.dp) else Modifier)
            .clip(shape)
            .stockClick(onClick, tip)
            .testTag("inventory_item_card_${group.productKey}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (tall) Modifier.fillMaxHeight() else Modifier)
                .padding(start = 16.dp, end = 16.dp, top = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val photoModifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(14.dp))
            if (!item.imageUrl.isNullOrBlank()) {
                // Tapping the photo shows it larger, as before
                ZoomablePhoto(
                    key = "stock_photo_${item.id}_${item.name}",
                    model = item.imageUrl,
                    fullModel = largerPicture(item.imageUrl),
                    description = item.name,
                    modifier = photoModifier,
                ) { imageModifier ->
                    StockPicture(item, imageModifier)
                }
            } else {
                StockPicture(item, photoModifier)
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .then(if (tall) Modifier.fillMaxHeight() else Modifier)
                    .padding(bottom = 12.dp),
            ) {
                NameLine(item.name, tip, MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), onList, group.productKey)
                Text(
                    text = brandAndPlaces(item.brand, group.locationSummary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("inventory_item_brand_${group.productKey}"),
                )
                // The amount, then one status and how many more: one line that never wraps
                Row(
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .height(24.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${group.quantity} ${group.unit}".trim(),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("item_qty_${group.productKey}"),
                    )
                    facts.statuses.firstOrNull()?.let { StatusChip(it, group.productKey) }
                    StockCards.more(facts.statuses)?.let { MoreChip(it) }
                }
                if (StockCards.hasDueDate(group)) {
                    Spacer(Modifier.weight(1f))
                    LifespanTrack(facts.lifespan, group.productKey)
                }
            }
        }
    }
}

/**
 * Tiles: the picture first, cropped to fill, with the status and amount over it. Below, the brand
 * (its line kept when there's none), the name in two lines however short, then where it is with the
 * other statuses; the lifespan track at the bottom when it has a due date. [tall] keeps the track's
 * height without one, as [StockCard] does.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StockTile(group: StockGroup, expiringSoonDays: Int, onList: Boolean, tall: Boolean, onClick: () -> Unit) {
    val item = group.primary
    val facts = rememberStockFacts(group, expiringSoonDays)
    val tip = rememberTooltipState()
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (tall) Modifier.height(272.dp) else Modifier)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, stockBorder(group), shape)
            .stockClick(onClick, tip)
            .testTag("inventory_item_card_${group.productKey}"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp),
        ) {
            StockPicture(item, Modifier.fillMaxSize())
            facts.statuses.firstOrNull()?.let {
                StatusChip(it, group.productKey, solid = true, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp))
            }
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp),
            ) {
                Text(
                    text = "${group.quantity} ${group.unit}".trim(),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("item_qty_${group.productKey}"),
                )
            }
            // Across from the amount
            if (onList) {
                OnListChip(group.productKey, solid = true, modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp))
            }
        }
        Column(
            modifier = Modifier
                .then(if (tall) Modifier.weight(1f) else Modifier)
                .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
        ) {
            Text(
                text = item.brand?.trim().orEmpty().uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                letterSpacing = 0.06.em,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("inventory_item_brand_${group.productKey}"),
            )
            FullNameTip(item.name, tip) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            Text(
                text = StockCards.tileLine(group.locationSummary, facts.statuses),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp),
            )
            if (StockCards.hasDueDate(group)) {
                Spacer(Modifier.weight(1f))
                LifespanTrack(facts.lifespan, group.productKey)
            }
        }
    }
}

/**
 * List: a compact row in one card with the others, divided by lines, as a custom list's List. The name
 * over the brand and places; on the right, the amount over the statuses in words. Every row the same height.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StockRow(
    group: StockGroup,
    expiringSoonDays: Int,
    first: Boolean,
    last: Boolean,
    onList: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val item = group.primary
    val facts = rememberStockFacts(group, expiringSoonDays)
    val laterDue = remember(group, expiringSoonDays) { StockCards.laterDue(group, expiringSoonDays) }
    val tip = rememberTooltipState()
    val shape = RoundedCornerShape(
        topStart = if (first) 18.dp else 0.dp,
        topEnd = if (first) 18.dp else 0.dp,
        bottomStart = if (last) 18.dp else 0.dp,
        bottomEnd = if (last) 18.dp else 0.dp,
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .padding(top = if (first) 4.dp else 0.dp, bottom = if (last) 4.dp else 0.dp),
    ) {
        if (!first) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .stockClick(onClick, tip)
                .padding(horizontal = 14.dp)
                .testTag("inventory_item_card_${group.productKey}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StockPicture(
                item,
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp)),
                iconSize = 20.dp,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                NameLine(item.name, tip, MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), onList, group.productKey)
                Text(
                    text = brandAndPlaces(item.brand, group.locationSummary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("inventory_item_brand_${group.productKey}"),
                )
            }
            Column(
                modifier = Modifier.width(132.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "${group.quantity} ${group.unit}".trim(),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("item_qty_${group.productKey}"),
                )
                Text(
                    text = StockCards.rowLine(facts.statuses, laterDue),
                    style = MaterialTheme.typography.bodySmall,
                    color = toneInk(facts.statuses.firstOrNull()?.tone),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.testTag("item_status_words_${group.productKey}"),
                )
            }
        }
    }
}

private val LifespanWarningAmber: Color @Composable @ReadOnlyComposable get() = LocalBasilPalette.current.consume

@Composable
private fun InventoryEmptyCard(
    hasAnyItems: Boolean,
    showingOutOfStock: Boolean,
    outOfStockCount: Int,
    onShowAll: () -> Unit,
    onScan: () -> Unit,
    onNewProduct: (() -> Unit)? = null,
    searchQuery: String = "",
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (hasAnyItems && !showingOutOfStock) {
                    "No matching stock found"
                } else if (hasAnyItems) {
                    "No matching items"
                } else {
                    "Your Basil inventory is empty"
                },
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = if (hasAnyItems && !showingOutOfStock) {
                    "Only in-stock items are shown by default ($outOfStockCount out of stock)."
                } else if (hasAnyItems) {
                    "Try clearing your search or category filter."
                } else {
                    "Scan any barcode with your camera—Basil looks up unknown items and organizes them into your locations."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // Clear and Scan side by side. With products in Grocy, a filter or the search hid
            // them all: undoing that is the likely next step, so Clear is the highlighted one.
            // New product, under them, makes what was searched for when it isn't in Grocy at all.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (hasAnyItems) {
                    Button(
                        onClick = onShowAll,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("empty_show_all_button"),
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Clear")
                    }
                }
                val scanContent: @Composable RowScope.() -> Unit = {
                    Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Scan")
                }
                val scanModifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("empty_scan_button")
                if (hasAnyItems) {
                    OutlinedButton(onClick = onScan, modifier = scanModifier, content = scanContent)
                } else {
                    Button(onClick = onScan, modifier = scanModifier, content = scanContent)
                }
            }
            if (onNewProduct != null) {
                TextButton(onClick = onNewProduct, modifier = Modifier.testTag("empty_new_product_button")) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (searchQuery.isNotBlank()) "New product \u201c${searchQuery.trim()}\u201d" else "New product")
                }
            }
        }
    }
}
