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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.domain.model.Activity
import com.basil.grocyscanner.domain.model.ActivityEntry
import com.basil.grocyscanner.domain.model.InventoryCategoryOption
import com.basil.grocyscanner.domain.model.InventoryLocationOption
import com.basil.grocyscanner.domain.model.RecentFix
import com.basil.grocyscanner.ui.components.StockIcons

/**
 * Activity, as Basil Web's page has it: what's happened across the household, newest first under each day,
 * from stock, new products, shopping, recipes, the meal plan, chores and custom entities, and for an admin
 * people, keys, devices and sign-ins, each with who did it and how they were connected. The server shows each
 * module to the people who manage it. Chips at the top pick the sources (kept on this device); To review
 * opens the new products no one has looked over yet in place of the timeline. Where the server can ([who],
 * activity_filters) two pickers under them narrow it to one person ("Anyone") and one device ("Any device"),
 * kept on this device too. On a server before 0.8.32 ([feed] false) the page is To review alone.
 */
@Composable
fun ActivityScreen(
    state: ActivityUiState,
    feed: Boolean,
    reviews: Boolean,
    reviewCount: Int,
    // A custom entity's menu icon, by its source id ("entity:3")
    sourceIcon: (String) -> ImageVector?,
    onSource: (String?) -> Unit,
    // The server filters by who and which device (activity_filters)
    who: Boolean,
    onUser: (Int?) -> Unit,
    onDevice: (String?) -> Unit,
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
    modifier: Modifier = Modifier,
) {
    val iconOf: (String) -> ImageVector = { id -> iconForSource(id, sourceIcon) }
    val filters: (@Composable () -> Unit)? = if (feed) {
        {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ActivityFilters(state, reviews, reviewCount, iconOf, onSource, onReview)
                if (who && !state.reviewing) ActivityPickers(state, onUser, onDevice)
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

/** The chips at the top: To review, then All and each source this user may see. */
@Composable
private fun ActivityFilters(
    state: ActivityUiState,
    reviews: Boolean,
    reviewCount: Int,
    iconOf: (String) -> ImageVector,
    onSource: (String?) -> Unit,
    onReview: () -> Unit,
) {
    val picked = state.picked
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
        FilterChip(
            selected = !state.reviewing && picked.isEmpty(),
            onClick = { onSource(null) },
            label = { Text("All") },
            leadingIcon = { Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp)) },
            modifier = Modifier.testTag("activity_all"),
        )
        state.sources.forEach { source ->
            FilterChip(
                selected = !state.reviewing && source.id in picked,
                onClick = { onSource(source.id) },
                label = { Text(source.label) },
                leadingIcon = { Icon(iconOf(source.id), contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("activity_source_${source.id}"),
            )
        }
    }
}

@Composable
private fun OlderButton(loading: Boolean, onOlder: () -> Unit) {
    OutlinedButton(onClick = onOlder, enabled = !loading, modifier = Modifier.testTag("activity_older")) {
        Text(if (loading) "Loading…" else "Show older")
    }
}

/** By whom and by device: one choice each, "Anyone" and "Any device" when cleared, as on Basil Web. */
@Composable
private fun ActivityPickers(state: ActivityUiState, onUser: (Int?) -> Unit, onDevice: (String?) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("activity_pickers"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Picker(
            label = Activity.personLabel(state.user, state.people),
            picked = state.user != null,
            icon = Icons.Default.Person,
            cleared = "Anyone",
            choices = Activity.personChoices(state.user, state.people).map { it.id to it.name },
            current = state.user,
            onPick = onUser,
            tag = "activity_user",
        )
        Picker(
            label = Activity.deviceLabel(state.via),
            picked = state.via != null,
            icon = Icons.Default.Devices,
            cleared = "Any device",
            choices = Activity.deviceChoices(state.via, state.devices).map { it to it },
            current = state.via,
            onPick = onDevice,
            tag = "activity_device",
        )
    }
}

// A chip that opens a menu of one choice each: [cleared] first, then [choices] (value to its name)
@Composable
private fun <T> Picker(
    label: String,
    picked: Boolean,
    icon: ImageVector,
    cleared: String,
    choices: List<Pair<T, String>>,
    current: T?,
    onPick: (T?) -> Unit,
    tag: String,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = picked,
            onClick = { open = true },
            label = { Text(label) },
            leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp)) },
            modifier = Modifier.testTag(tag),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(cleared, fontWeight = if (current == null) FontWeight.Bold else null) },
                onClick = { open = false; onPick(null) },
                modifier = Modifier.testTag("${tag}_any"),
            )
            choices.forEachIndexed { i, (value, name) ->
                DropdownMenuItem(
                    text = { Text(name, fontWeight = if (value == current) FontWeight.Bold else null) },
                    onClick = { open = false; onPick(value) },
                    modifier = Modifier.testTag("${tag}_$i"),
                )
            }
        }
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
