package com.basil.grocyscanner.ui.more

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.domain.model.Activity
import com.basil.grocyscanner.domain.model.ActivityDays
import com.basil.grocyscanner.domain.model.ActivityEntry
import com.basil.grocyscanner.domain.model.ActivityFilters
import com.basil.grocyscanner.domain.model.ActivityWhen
import com.basil.grocyscanner.domain.model.InventoryCategoryOption
import com.basil.grocyscanner.domain.model.InventoryLocationOption
import com.basil.grocyscanner.domain.model.RecentFix
import com.basil.grocyscanner.ui.components.StockIcons

/**
 * Activity, as Basil Web's page has it: what's happened across the household, newest first under each day,
 * from stock, new products, shopping, recipes, the meal plan, chores and custom entities, and for an admin
 * people, keys, devices and sign-ins, each with who did it and how they were connected. The server shows each
 * module to the people who manage it. Its filters work as a custom list's do: a search box, then To review
 * (the new products no one has looked over yet, in place of the timeline) and a chip for each filter, Module
 * and, where the server can ([more], activity_filters_2), Who, Device and When, each opening a dialog to tick
 * any of its choices, then Clear. The filters are kept on this device; the search isn't. Without
 * activity_filters_2 there's Module alone, and no search. On a server before 0.8.32 ([feed] false) the page
 * is To review alone.
 */
@Composable
fun ActivityScreen(
    state: ActivityUiState,
    feed: Boolean,
    reviews: Boolean,
    reviewCount: Int,
    // A custom entity's menu icon, by its source id ("entity:3")
    sourceIcon: (String) -> ImageVector?,
    // The server filters by who, device, day and words (activity_filters_2)
    more: Boolean,
    onModules: (List<String>) -> Unit,
    onFilters: (ActivityFilters) -> Unit,
    onClear: () -> Unit,
    onQuery: (String) -> Unit,
    onReview: () -> Unit,
    onOlder: () -> Unit,
    // Undo on a stock change that stands; null where this user can't change stock
    onUndo: ((ActivityEntry) -> Unit)?,
    recent: RecentUiState,
    groups: List<InventoryCategoryOption>,
    locations: List<InventoryLocationOption>,
    onPick: (Int) -> Unit,
    onPickAll: () -> Unit,
    onFine: (List<Int>) -> Unit,
    onFix: (Int) -> Unit,
    onEditFix: ((RecentFix) -> RecentFix) -> Unit,
    onCancelFix: () -> Unit,
    onSaveFix: () -> Unit,
    onRetry: () -> Unit,
    // To review's Share with Open Food Facts; null where the server has no OFF account
    off: OffShareActions? = null,
    // To review's Delete: a product's warning, and deleting it; null hides it
    deleteWarning: (suspend (com.basil.grocyscanner.domain.model.RecentProduct) -> String)? = null,
    onDelete: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val iconOf: (String) -> ImageVector = { id -> iconForSource(id, sourceIcon) }
    val filters: (@Composable () -> Unit)? = if (feed) {
        {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (more && !state.reviewing) ActivitySearch(state.query, onQuery)
                ActivityFilterBar(state, reviews, reviewCount, more, onReview, onModules, onFilters, onClear)
            }
        }
    } else null
    if (!feed || state.reviewing) {
        RecentScreen(
            state = recent,
            groups = groups,
            locations = locations,
            onPick = onPick,
            onPickAll = onPickAll,
            onFine = onFine,
            onFix = onFix,
            onEditFix = onEditFix,
            onCancelFix = onCancelFix,
            onSaveFix = onSaveFix,
            onRetry = onRetry,
            top = filters,
            off = off,
            deleteWarning = deleteWarning,
            onDelete = onDelete,
            modifier = modifier,
        )
        return
    }
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("activity"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "filters") { filters?.invoke() }
        when {
            !state.loaded && state.error != null -> item(key = "error") { MoreErrorCard(state.error, onRetry) }
            !state.loaded -> item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            state.items.isEmpty() && state.next == null && (Activity.filtering(state.picked, state.filters, more) || (more && state.query.isNotBlank())) -> item(key = "no_match") {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    MoreEmpty(Icons.Default.Search, "Nothing matches", "Try other words or filters.")
                    OutlinedButton(onClick = onClear, modifier = Modifier.testTag("activity_clear_filters")) { Text("Clear filters") }
                }
            }
            state.items.isEmpty() && state.next == null -> item(key = "empty") {
                MoreEmpty(Icons.Default.History, "Nothing yet", "What happens across the household shows up here.")
            }
            // A filter found nothing among the newest entries, but there are older ones to look through
            state.items.isEmpty() -> item(key = "none_yet") {
                Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "Nothing in the latest activity. Older entries may still match.",
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                    OlderButton(state.loadingMore, onOlder)
                }
            }
            else -> {
                Activity.days(state.items).forEachIndexed { i, (day, entries) ->
                    item(key = "day:$i:$day") {
                        Text(
                            day,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = if (i == 0) 0.dp else 6.dp, start = 4.dp),
                        )
                    }
                    item(key = "list:$i:${entries.first().id}") {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            entries.forEachIndexed { j, entry ->
                                if (j > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                                ActivityRow(entry, iconOf(entry.source), reviews, onReview, onUndo?.takeIf { Activity.undoable(entry, true) })
                            }
                        }
                    }
                }
                if (state.next != null) item(key = "older") {
                    Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.Center) { OlderButton(state.loadingMore, onOlder) }
                }
            }
        }
    }
}

// Each source's icon, as the menu shows its module; a custom entity's own
private fun iconForSource(id: String, entityIcon: (String) -> ImageVector?): ImageVector = when (id) {
    "products" -> Icons.Default.NewReleases
    "stock" -> StockIcons.Filled
    "shopping" -> Icons.Default.ShoppingCart
    "recipes" -> Icons.AutoMirrored.Filled.MenuBook
    "meal_plan" -> Icons.Default.Restaurant
    "chores" -> Icons.Default.Home
    "admin" -> Icons.Default.Settings
    else -> entityIcon(id) ?: ListIconVectors.PLAIN.filled
}

/** Activity's search, as a custom list's: it looks through what entries say, their detail, who and the device. */
@Composable
private fun ActivitySearch(query: String, onQuery: (String) -> Unit) {
    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        value = query,
        onValueChange = onQuery,
        placeholder = { Text("Search activity", maxLines = 1) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Default.Close, contentDescription = "Clear search") }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        ),
        modifier = Modifier.fillMaxWidth().testTag("activity_search"),
    )
}

private enum class ActivityFilterKind(val label: String, val title: String) {
    MODULE("Module", "Filter by module"),
    WHO("Who", "Filter by person"),
    DEVICE("Device", "Filter by device"),
    WHEN("When", "Filter by day"),
}

/**
 * The chips at the top, as a custom list has them: To review, then a chip for each filter, lit with what it's
 * set to, and Clear while any is on. A chip opens its filter's dialog.
 */
@Composable
private fun ActivityFilterBar(
    state: ActivityUiState,
    reviews: Boolean,
    reviewCount: Int,
    more: Boolean,
    onReview: () -> Unit,
    onModules: (List<String>) -> Unit,
    onFilters: (ActivityFilters) -> Unit,
    onClear: () -> Unit,
) {
    var open by remember { mutableStateOf<ActivityFilterKind?>(null) }
    val f = state.filters
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("activity_filters"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (reviews) {
            FilterChip(
                selected = state.reviewing,
                onClick = onReview,
                label = { Text(Activity.reviewLabel(reviewCount)) },
                leadingIcon = { Icon(Icons.Default.NewReleases, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("activity_review"),
            )
        }
        ActivityFilterKind.entries.filter { it == ActivityFilterKind.MODULE || more }.forEach { kind ->
            val text = when (kind) {
                ActivityFilterKind.MODULE -> Activity.moduleText(state.picked, state.sources)
                ActivityFilterKind.WHO -> Activity.whoText(f.users, state.people)
                ActivityFilterKind.DEVICE -> Activity.deviceText(f.vias, state.devices)
                ActivityFilterKind.WHEN -> Activity.whenText(f.days)
            }
            val on = !state.reviewing && text.isNotEmpty()
            FilterChip(
                selected = on,
                onClick = { open = kind },
                label = { Text(Activity.chip(kind.label, if (on) text else ""), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("activity_filter_${kind.name.lowercase()}"),
            )
        }
        if (!state.reviewing && Activity.filtering(state.picked, f, more)) {
            FilterChip(
                selected = false,
                onClick = onClear,
                label = { Text("Clear") },
                leadingIcon = { Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("activity_filters_clear"),
            )
        }
    }
    when (open) {
        null -> Unit
        ActivityFilterKind.MODULE -> TickDialog(
            kind = ActivityFilterKind.MODULE,
            note = "Entries from any of these",
            none = null,
            choices = Activity.moduleChoices(state.picked, state.sources),
            current = state.picked,
            onDismiss = { open = null },
            onApply = { open = null; onModules(it) },
        )
        ActivityFilterKind.WHO -> TickDialog(
            kind = ActivityFilterKind.WHO,
            note = "Entries by any of these",
            none = Activity.NONE to Activity.noneLabel(true),
            choices = Activity.personChoices(f.users, state.people),
            current = f.users,
            onDismiss = { open = null },
            onApply = { open = null; onFilters(f.copy(users = it)) },
        )
        ActivityFilterKind.DEVICE -> TickDialog(
            kind = ActivityFilterKind.DEVICE,
            note = "Entries from any of these",
            none = Activity.NONE to Activity.noneLabel(false),
            choices = Activity.deviceChoices(f.vias, state.devices),
            current = f.vias,
            onDismiss = { open = null },
            onApply = { open = null; onFilters(f.copy(vias = it)) },
        )
        ActivityFilterKind.WHEN -> WhenDialog(
            current = f.days,
            onDismiss = { open = null },
            onApply = { open = null; onFilters(f.copy(days = it)) },
        )
    }
}

/** Module's, Who's or Device's dialog: its choices to tick, several at once, None set apart; Clear or Show. */
@Composable
private fun TickDialog(
    kind: ActivityFilterKind,
    note: String,
    none: Pair<String, String>?,
    choices: List<Pair<String, String>>,
    current: List<String>,
    onDismiss: () -> Unit,
    onApply: (List<String>) -> Unit,
) {
    // In the order ticked, as the chip names them
    var picked by remember { mutableStateOf(current.toSet()) }
    val tag = "activity_filter_${kind.name.lowercase()}"
    FilterDialogFrame(
        title = kind.title,
        onDismiss = onDismiss,
        onClear = { onApply(emptyList()) },
        onShow = { onApply(picked.toList()) },
        tag = tag,
    ) {
        FilterTicks(note, none, choices, picked, onToggle = { c -> picked = if (c in picked) picked - c else picked + c }, tag = tag)
    }
}

/** When's dialog: any time, a span of days, or Between… two days; Clear or Show. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WhenDialog(current: ActivityDays?, onDismiss: () -> Unit, onApply: (ActivityDays?) -> Unit) {
    var preset by remember { mutableStateOf(current?.preset) }
    var from by remember { mutableStateOf(current?.from) }
    var to by remember { mutableStateOf(current?.to) }
    FilterDialogFrame(
        title = ActivityFilterKind.WHEN.title,
        onDismiss = onDismiss,
        onClear = { onApply(null) },
        onShow = { onApply(if (preset == ActivityWhen.RANGE) Activity.range(from, to) else preset?.let { ActivityDays(it) }) },
        tag = "activity_filter_when",
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = preset == null, onClick = { preset = null }, label = { Text("Any time") }, modifier = Modifier.testTag("activity_when_any"))
            ActivityWhen.entries.forEach { p ->
                FilterChip(selected = preset == p, onClick = { preset = p }, label = { Text(p.label) }, modifier = Modifier.testTag("activity_when_${p.key}"))
            }
        }
        if (preset == ActivityWhen.RANGE) FilterRange(from, to, onFrom = { from = it }, onTo = { to = it })
    }
}

@Composable
private fun OlderButton(loading: Boolean, onOlder: () -> Unit) {
    OutlinedButton(onClick = onOlder, enabled = !loading, modifier = Modifier.testTag("activity_older")) {
        Text(if (loading) "Loading…" else "Show older")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActivityRow(entry: ActivityEntry, icon: ImageVector, reviews: Boolean, onReview: () -> Unit, onUndo: ((ActivityEntry) -> Unit)?) {
    val faded = if (entry.undone) 0.6f else 1f
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp).testTag("activity_item_${entry.id}"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    entry.text,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = faded),
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
                if (entry.undone) Pill("Undone", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                if (entry.needsReview && reviews) {
                    Pill(
                        "To review",
                        MaterialTheme.colorScheme.tertiaryContainer,
                        MaterialTheme.colorScheme.onTertiaryContainer,
                        Modifier.clickable(onClickLabel = "Open To review") { onReview() }.testTag("activity_needs_look_${entry.id}"),
                    )
                }
            }
            entry.detail?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = faded))
            }
            Activity.meta(entry).takeIf { it.isNotEmpty() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f * faded))
            }
        }
        if (onUndo != null) {
            IconButton(onClick = { onUndo(entry) }, modifier = Modifier.align(Alignment.CenterVertically).testTag("activity_undo_${entry.id}")) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo ${entry.text}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Pill(text: String, color: Color, contentColor: Color, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(10.dp), color = color, contentColor = contentColor, modifier = modifier.clip(RoundedCornerShape(10.dp))) {
        Text(text, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
    }
}
