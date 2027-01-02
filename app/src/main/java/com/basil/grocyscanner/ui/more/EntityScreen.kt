package com.basil.grocyscanner.ui.more

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.basil.grocyscanner.data.remote.GrocyMapper
import com.basil.grocyscanner.domain.model.EntityFilter
import com.basil.grocyscanner.domain.model.EntityFilters
import com.basil.grocyscanner.domain.model.EntityItem
import com.basil.grocyscanner.domain.model.EntityScan
import com.basil.grocyscanner.domain.model.EntityValues
import com.basil.grocyscanner.domain.model.EntityView
import com.basil.grocyscanner.domain.model.FieldLookup
import com.basil.grocyscanner.domain.model.FieldSuggestions
import com.basil.grocyscanner.domain.model.LookupResult
import com.basil.grocyscanner.domain.model.SuggestedValue
import com.basil.grocyscanner.domain.model.UserEntity
import com.basil.grocyscanner.domain.model.UserField
import com.basil.grocyscanner.domain.model.ValueMatch
import com.basil.grocyscanner.ui.CameraScanning
import com.basil.grocyscanner.ui.components.EditTitleRow
import com.basil.grocyscanner.ui.components.PinnedFooterBox
import com.basil.grocyscanner.ui.components.PinnedFooterDefaults
import com.basil.grocyscanner.ui.components.ZoomablePhoto
import com.basil.grocyscanner.ui.components.largerPicture
import com.basil.grocyscanner.ui.components.pictureAt
import com.basil.grocyscanner.ui.components.rememberBasilMessage
import com.basil.grocyscanner.ui.rememberCameraScanner
import com.basil.grocyscanner.ui.scan.rememberProductPhotoCapture
import com.basil.grocyscanner.ui.scan.rememberProductPhotoPick
import com.basil.grocyscanner.ui.sheetBelowHeader
import com.basil.grocyscanner.ui.theme.BasilSheet
import com.basil.grocyscanner.ui.theme.BasilScrim
import com.basil.grocyscanner.work.ProductPictureWorker
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * One of Grocy's custom entities, like a library: its items, searched, each opened to change.
 * As in Basil Web they show three ways, kept per entity: a list of compact rows, a grid of cards,
 * or tiles with the picture first. The view is in Settings (the header's gear), the fields the header's pencil.
 */
@Composable
fun EntityScreen(
    entity: UserEntity,
    state: EntitiesUiState,
    onRetry: () -> Unit,
    onQueryChange: (String) -> Unit,
    onOpen: (itemId: Int?) -> Unit,
    modifier: Modifier = Modifier,
    // False for a user with View on this entity (Basil Server); the shell's + button adds
    canEdit: Boolean = true,
    // Opens the entity's own sheet: its name and fields; null for a user without Manage on it.
    // Only a list with no fields yet shows it here; otherwise it's the header's pencil (Edit fields).
    onFields: (() -> Unit)? = null,
    // List, Grid or Tiles, chosen in Settings (the header's gear) and kept per entity
    view: EntityView = EntityView.DEFAULT,
    // The filters set on its fields, by field name, and a change to them (this device keeps them)
    filters: Map<String, EntityFilter> = emptyMap(),
    onFiltersChange: (Map<String, EntityFilter>) -> Unit = {},
    // The search's scan button: the camera, its code searching as the hardware scanner's does
    onScanSearch: (() -> Unit)? = null,
    // Enter in the search: a code one item has opens it
    onFind: (String) -> Unit = {},
    // A scanned code nothing has: a new item with it in its scan field (null: no button)
    onAddWithCode: ((String) -> Unit)? = null,
) {
    val focusManager = LocalFocusManager.current
    val items = state.items[entity.id]
    val shown = remember(entity, items, state.query, filters) { items?.let { EntityFilters.apply(entity, EntityValues.search(entity, it, state.query), filters) } }
    val filtering = remember(entity, filters) { EntityFilters.active(entity, filters).isNotEmpty() }
    // The room the items have, inside the list's 16dp sides
    val width = LocalConfiguration.current.screenWidthDp - 32
    val columns = EntityView.columns(view, width)
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("entity_list"),
        // No way back to More here, for the room: system Back and the More tab both go there
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp), // room for the floating + button
    ) {
        entity.description?.let { description ->
            item { Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 10.dp)) }
        }
        if (entity.fields.isEmpty() && onFields != null) {
            item { FieldsButton(onFields, Modifier.padding(bottom = 12.dp)) }
        }
        if (entity.fields.isNotEmpty()) {
            item {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    placeholder = {
                        Text(if (onScanSearch != null) "Search or scan ${entity.label.lowercase()}" else "Search ${entity.label.lowercase()}", maxLines = 1)
                    },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (items != null) {
                                Text(
                                    if (state.query.isBlank() && !filtering) "${items.size}" else "${shown?.size ?: 0} of ${items.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = if (state.query.isEmpty()) 14.dp else 0.dp),
                                )
                            }
                            // One at a time, as on Stock: the scanner while the search is empty, then the X
                            if (state.query.isNotEmpty()) {
                                IconButton(onClick = { onQueryChange("") }) { Icon(Icons.Default.Close, contentDescription = "Clear search") }
                            } else if (onScanSearch != null) {
                                IconButton(onClick = onScanSearch, modifier = Modifier.testTag("entity_search_scan")) {
                                    Icon(
                                        Icons.Default.QrCodeScanner,
                                        contentDescription = "Scan a barcode to find it in ${entity.label}",
                                        tint = MaterialTheme.colorScheme.secondary,
                                    )
                                }
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        focusManager.clearFocus()
                        onFind(state.query)
                    }),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    ),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).testTag("entity_search"),
                )
            }
            if (entity.fields.any { EntityFilters.filterable(it) }) {
                item { EntityFilterBar(entity, filters, onFiltersChange, Modifier.padding(bottom = 10.dp)) }
            }
        }
        state.error?.let { error -> item { Box(Modifier.padding(bottom = 10.dp)) { MoreErrorCard(error, onRetry) } } }
        when {
            entity.fields.isEmpty() -> item {
                MoreEmpty(
                    Icons.AutoMirrored.Filled.Notes,
                    "No fields yet",
                    if (onFields != null) {
                        "Give ${entity.label} the fields each item has, like a name and a date, under Fields."
                    } else {
                        "Someone who manages ${entity.label} can give it fields, like a name and a date."
                    },
                )
            }
            shown == null -> item {
                Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            shown.isNotEmpty() -> when (view) {
                // One card, its rows divided by lines
                EntityView.LIST -> itemsIndexed(shown, key = { _, item -> item.id }) { i, item ->
                    ItemRow(entity, item, state.serverUrl, first = i == 0, last = i == shown.lastIndex, onClick = { onOpen(item.id) })
                }
                EntityView.GRID, EntityView.TILES -> {
                    val rows = shown.chunked(columns)
                    items(rows, key = { row -> "${view.name}_${row.first().id}" }) { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = if (view == EntityView.TILES) 16.dp else 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            row.forEach { item ->
                                Box(Modifier.weight(1f)) {
                                    if (view == EntityView.TILES) {
                                        ItemTile(entity, item, state.serverUrl, onClick = { onOpen(item.id) })
                                    } else {
                                        ItemCard(entity, item, state.serverUrl, onClick = { onOpen(item.id) })
                                    }
                                }
                            }
                            // The last row keeps its columns' widths
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            // A scanned code nothing has: offer to add the item it's on
            state.scannedCode != null && state.scannedCode == state.query -> item {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().testTag("entity_scan_none")) {
                    MoreEmpty(Icons.Default.Search, "Nothing has ${state.scannedCode}", "No item in ${entity.label} has this code.")
                    if (canEdit && onAddWithCode != null) {
                        val code = state.scannedCode
                        Button(onClick = { onAddWithCode(code) }, modifier = Modifier.testTag("entity_scan_add")) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("Add item", modifier = Modifier.padding(start = 6.dp))
                        }
                    }
                }
            }
            !items.isNullOrEmpty() -> item {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    MoreEmpty(Icons.Default.Search, "Nothing matches", if (filtering) "Try other words or filters." else "Try other words.")
                    if (filtering) {
                        OutlinedButton(onClick = { onFiltersChange(emptyMap()) }, modifier = Modifier.testTag("entity_filters_clear_empty")) { Text("Clear filters") }
                    }
                }
            }
            else -> item { MoreEmpty(Icons.AutoMirrored.Filled.Notes, "Nothing in ${entity.label} yet", if (canEdit) "Add the first one with the + button." else "Nothing has been added yet.") }
        }
    }
}

/** Fields: the entity's own sheet, to rename it and add or change its fields. */
@Composable
private fun FieldsButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(onClick = onClick, modifier = modifier.testTag("entity_fields")) {
        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
        Text("Fields", modifier = Modifier.padding(start = 6.dp))
    }
}

/**
 * List, Grid or Tiles: three icons side by side, the one in use lit. Settings shows it for the list on
 * screen, and Stock beside its chips; each gets its own [tagPrefix], so two on screen never share a test tag.
 */
@Composable
internal fun EntityViewSwitcher(
    view: EntityView,
    onChange: (EntityView) -> Unit,
    modifier: Modifier = Modifier,
    tagPrefix: String = "entity_view",
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(3.dp)
            .selectableGroup()
            .testTag("${tagPrefix}s"),
    ) {
        EntityView.entries.forEach { option ->
            val on = option == view
            Box(
                modifier = Modifier
                    .size(width = 44.dp, height = 36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (on) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .selectable(selected = on, role = Role.RadioButton, onClick = { onChange(option) })
                    .semantics { contentDescription = option.label }
                    .testTag("${tagPrefix}_${option.name.lowercase()}"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    when (option) {
                        EntityView.LIST -> Icons.AutoMirrored.Filled.ViewList
                        EntityView.GRID -> Icons.Default.GridView
                        EntityView.TILES -> Icons.Default.Image
                    },
                    contentDescription = null,
                    tint = if (on) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** List: one compact row, the title on the left and up to three other values on the right. */
@Composable
private fun ItemRow(entity: UserEntity, item: EntityItem, serverUrl: String, first: Boolean, last: Boolean, onClick: () -> Unit) {
    val title = remember(entity, item) { EntityValues.titleOf(entity, item) }
    val meta = remember(entity, item, title) { EntityValues.metaOf(entity, item, title) }
    val ticks = remember(entity, item) { EntityValues.ticksOf(entity, item) }
    val picture = remember(entity, item, serverUrl) { EntityValues.pictureOf(entity, item)?.let { GrocyMapper.buildUserfilePictureUrl(serverUrl, it) } }
    val code = entity.cardCode(item)
    val shape = RoundedCornerShape(
        topStart = if (first) 18.dp else 0.dp,
        topEnd = if (first) 18.dp else 0.dp,
        bottomStart = if (last) 18.dp else 0.dp,
        bottomEnd = if (last) 18.dp else 0.dp,
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .padding(top = if (first) 4.dp else 0.dp, bottom = if (last) 4.dp else 0.dp),
    ) {
        if (!first) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .testTag("entity_item_${item.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (picture != null) {
                SubcomposeAsyncImage(
                    model = picture,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                )
            }
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (meta.isNotEmpty() || ticks.isNotEmpty() || code != null) {
                Row(
                    modifier = Modifier.widthIn(max = (LocalConfiguration.current.screenWidthDp * 0.45f).dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                ) {
                    if (meta.isNotEmpty()) {
                        Text(
                            meta.joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    ticks.forEach { Tag(it, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer, Icons.Default.Check) }
                    code?.let { ItemCode(it) }
                }
            }
        }
    }
}

/** An item's label code, small and muted, on its row, card or tile. */
@Composable
private fun ItemCode(code: String, modifier: Modifier = Modifier) {
    Text(
        code,
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
        maxLines = 1,
        softWrap = false,
        modifier = modifier.testTag("entity_item_code_${code}"),
    )
}

/** Tiles: the picture first, like covers on a shelf, or the title's first letter on its own colour. */
@Composable
private fun ItemTile(entity: UserEntity, item: EntityItem, serverUrl: String, onClick: () -> Unit) {
    val title = remember(entity, item) { EntityValues.titleOf(entity, item) }
    val meta = remember(entity, item, title) { EntityValues.metaOf(entity, item, title, limit = 1) }
    val picture = remember(entity, item, serverUrl) {
        EntityValues.pictureOf(entity, item)?.let { GrocyMapper.buildUserfilePictureUrl(serverUrl, it) }?.let { pictureAt(it, 480) }
    }
    val hue = remember(title) { EntityView.hueOf(title) }
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("entity_item_${item.id}"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(shape)
                .background(Color.hsl(hue.toFloat(), 0.35f, 0.45f, alpha = 0.35f))
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), shape),
            contentAlignment = Alignment.Center,
        ) {
            val letter = @Composable {
                Text(
                    title.take(1).uppercase(),
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (picture != null) {
                SubcomposeAsyncImage(
                    model = picture,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    error = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { letter() } },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                letter()
            }
        }
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
        meta.firstOrNull()?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        entity.cardCode(item)?.let { ItemCode(it) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemCard(entity: UserEntity, item: EntityItem, serverUrl: String, onClick: () -> Unit) {
    val title = remember(entity, item) { EntityValues.titleOf(entity, item) }
    val meta = remember(entity, item, title) { EntityValues.metaOf(entity, item, title) }
    val ticks = remember(entity, item) { EntityValues.ticksOf(entity, item) }
    val picture = remember(entity, item, serverUrl) { EntityValues.pictureOf(entity, item)?.let { GrocyMapper.buildUserfilePictureUrl(serverUrl, it) } }
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("entity_item_${item.id}"),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (picture != null) {
                ZoomablePhoto(
                    key = "entity_photo_${item.id}",
                    model = picture,
                    fullModel = largerPicture(picture),
                    description = title,
                    modifier = Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                ) { imageModifier ->
                    SubcomposeAsyncImage(model = picture, contentDescription = title, contentScale = ContentScale.Crop, modifier = imageModifier)
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                entity.cardCode(item)?.let { ItemCode(it) }
                if (meta.isNotEmpty()) {
                    Text(
                        meta.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (ticks.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ticks.forEach { Tag(it, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer, Icons.Default.Check) }
                    }
                }
            }
        }
    }
}

/**
 * One item of [entity], added or changed: an input for each of its fields as Grocy types it.
 * Pictures can be chosen from the gallery; other files are kept as they are.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EntityItemSheet(
    entity: UserEntity,
    edit: EntityEdit,
    isSaving: Boolean,
    serverUrl: String,
    onSave: (values: Map<String, String>, pictures: Map<String, ByteArray>) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    // False for a user with View on this entity (Basil Server): the item is shown, not changed
    canEdit: Boolean = true,
    // Fields shown but not changed even with [canEdit]: Mine's people fields (Basil Server), sent back as they were
    lockedFields: Set<String> = emptySet(),
    // Delete: Mine changes its user's items but never deletes one
    canDelete: Boolean = canEdit,
    // Basil Server: fields with Scan a barcode get a scan button, and a field's lookup fills the others
    canScan: Boolean = false,
    onLookUp: (suspend (source: String, code: String) -> Result<LookupResult>)? = null,
    onDownloadPicture: suspend (url: String) -> Result<ByteArray> = { Result.failure(UnsupportedOperationException()) },
    // Basil Server's item_labels: the item's label code and what can be done with it (null hides it)
    code: String? = null,
    labelActions: ItemLabelActions? = null,
    // A new item's Add & print label, with the label printer on; null hides it
    onSaveAndPrint: ((values: Map<String, String>, pictures: Map<String, ByteArray>) -> Unit)? = null,
    // The hardware scanner's codes while the sheet is open: into its first empty scan field
    scans: Flow<String>? = null,
    // A code with no empty scan field to go in, over an item nothing was changed in: the item
    // closes and the list looks the code up, as if the sheet weren't open (sabourinj/Basil#11)
    onScanPast: ((String) -> Unit)? = null,
    // The list's items: a text field suggests the values they already use
    items: List<EntityItem> = emptyList(),
    // Basil Server's Log fields (field_log): null where the server has none
    logs: FieldLogActions? = null,
) {
    val values = remember(edit) { mutableStateMapOf<String, String>().apply { putAll(edit.values) } }
    val logFields = remember(entity) { entity.fields.filter { it.log != null }.map { it.name }.toSet() }
    var logData by remember(edit) { mutableStateOf<com.basil.grocyscanner.domain.model.FieldLogData?>(null) }
    LaunchedEffect(edit, logs) {
        val itemId = edit.itemId
        if (logs != null && itemId != null && logFields.isNotEmpty()) logs.load(entity.id, itemId).onSuccess { logData = it }
    }
    val pools = remember(edit, entity) { entity.fields.mapNotNull { f -> FieldSuggestions.pool(f, items, edit.itemId)?.let { f.name to it } }.toMap() }
    // Saved values: a field still being typed in gets the list's spelling too, since tapping Save keeps its focus
    // A log's value is its total, which the server keeps: it's never sent
    fun saving(): Map<String, String> = values.toMap().filterKeys { it !in logFields }.mapValues { (name, v) -> pools[name]?.let { FieldSuggestions.match(it, v)?.snap } ?: v }
    // New pictures by field, waiting to be uploaded with the item
    val pictures = remember(edit) { mutableStateMapOf<String, ByteArray>() }
    val pictureField = remember(entity) { EntityValues.pictureField(entity) }
    // A picture picked for a field, or null to remove the one it has
    fun setPicture(field: UserField, bytes: ByteArray?) {
        if (bytes == null) {
            pictures.remove(field.name)
            values[field.name] = ""
        } else {
            pictures[field.name] = bytes
        }
    }
    var confirmDelete by remember { mutableStateOf(false) }
    val lookups = rememberFieldLookups(entity, edit, values, pictures, if (canEdit) onLookUp else null, onDownloadPicture)
    val sheetMessage = rememberBasilMessage()
    // Keyed on the item too, so a scan reads the values of the item open now
    LaunchedEffect(scans, lookups, canEdit, canScan, edit) {
        scans?.collect { code ->
            val field = if (canEdit && canScan) EntityScan.sheetField(entity, values) else null
            // Nothing typed, picked or photographed since it opened
            val unchanged = pictures.isEmpty() &&
                values.filterValues { it.isNotEmpty() } == edit.values.filterValues { it.isNotEmpty() }
            if (field == null && onScanPast != null && unchanged) {
                onScanPast(code)
            } else if (field == null) {
                sheetMessage("Save or close this item to scan into ${entity.label}", false)
            } else {
                values[field.name] = code
                lookups.run(field, code, typed = false)
            }
        }
    }
    val context = LocalContext.current
    val hasCamera = remember { CameraScanning.hasCamera(context) }
    var scanInto by remember(edit) { mutableStateOf<UserField?>(null) }
    val openScanner = rememberCameraScanner(onScan = { code ->
        scanInto?.let { field ->
            values[field.name] = code.trim()
            lookups.run(field, code.trim(), typed = false)
        }
    })
    val title = edit.itemId?.let { EntityValues.titleOf(entity, EntityItem(it, edit.values)) } ?: "Add to ${entity.label}"
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.sheetBelowHeader(),
        containerColor = BasilSheet,
        scrimColor = BasilScrim,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        PinnedFooterBox(footer = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val addAndPrint = onSaveAndPrint?.takeIf { canEdit && edit.itemId == null }
                if (addAndPrint != null) {
                    OutlinedButton(
                        onClick = { addAndPrint(saving(), pictures.toMap()) },
                        enabled = !isSaving,
                        colors = PinnedFooterDefaults.outlinedButtonColors(),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("entity_item_save_print"),
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Add & print label", modifier = Modifier.padding(start = 6.dp))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = onDismiss, colors = PinnedFooterDefaults.outlinedButtonColors(), modifier = Modifier.weight(1f).height(52.dp)) { Text(if (canEdit) "Cancel" else "Close") }
                    if (canEdit) Button(
                        onClick = { onSave(saving(), pictures.toMap()) },
                        enabled = !isSaving,
                        modifier = Modifier.weight(1f).height(52.dp).testTag("entity_item_save"),
                    ) { Text(if (edit.itemId == null) "Add" else "Save changes") }
                }
            }
        }) { footerSpace ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, bottom = 24.dp + footerSpace)
                    .testTag("entity_item_sheet"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // The first picture field is the item's picture, beside its name, as Edit product has its photo
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (pictureField != null) {
                        ItemPictureTile(
                            name = title,
                            value = values[pictureField.name].orEmpty(),
                            picture = pictures[pictureField.name],
                            serverUrl = serverUrl,
                            onPicture = if (canEdit) ({ bytes -> setPicture(pictureField, bytes) }) else null,
                        )
                    }
                    EditTitleRow(
                        title = title,
                        subtitle = entity.label,
                        titleStyle = MaterialTheme.typography.titleLarge,
                        deleteDescription = "Delete $title",
                        deleteTag = "entity_item_delete",
                        deleteEnabled = !isSaving,
                        onDelete = if (edit.itemId != null && canEdit && canDelete) ({ confirmDelete = true }) else null,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (edit.itemId != null && labelActions != null) ItemLabelSection(code, labelActions)
                FieldLookup.formOrder(entity.fields, canScan).forEach { field ->
                    if (field == pictureField) return@forEach
                    if (field.log != null && logs != null) {
                        LogInput(
                            entity = entity,
                            field = field,
                            itemId = edit.itemId,
                            total = values[field.name].orEmpty(),
                            data = logData,
                            canEdit = canEdit,
                            actions = logs,
                            onLogged = { entry, total ->
                                values[field.name] = total.toString()
                                logData = logData?.let { it.copy(entries = listOf(entry) + it.entries) }
                            },
                            onDeleted = { entryId, total ->
                                values[field.name] = total.toString()
                                logData = logData?.let { it.copy(entries = it.entries.filter { e -> e.id != entryId }) }
                            },
                            onMessage = { text, error -> sheetMessage(text, error) },
                        )
                        return@forEach
                    }
                    if (canEdit && field.name in lockedFields) {
                        LockedFieldInput(field, values[field.name].orEmpty())
                        return@forEach
                    }
                    val scans = canEdit && canScan && hasCamera && field.scanBarcode && FieldLookup.holdsCode(field.type)
                    FieldInput(
                        field = field,
                        value = values[field.name].orEmpty(),
                        onChange = { values[field.name] = it },
                        onScan = if (scans) ({ scanInto = field; openScanner() }) else null,
                        lookingUp = field.name in lookups.busy,
                        onLeave = { lookups.run(field, values[field.name].orEmpty(), typed = false) },
                        suggest = if (canEdit) pools[field.name] else null,
                        picture = pictures[field.name],
                        onPicture = { bytes -> setPicture(field, bytes) },
                        serverUrl = serverUrl,
                    )
                    lookups.credits[field.name]?.let { com.basil.grocyscanner.ui.TmdbCredit(it) }
                }
            }
        }
    }

    lookups.asking?.let { ask -> ReplaceFilledDialog(entity, ask, onReplace = lookups::replace, onKeep = lookups::keep) }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = { Icon(Icons.Default.Delete, contentDescription = null) },
            title = { Text("Delete $title?") },
            text = { Text("It goes from ${entity.label}.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                    modifier = Modifier.testTag("entity_item_delete_confirm"),
                ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

/** A field shown but not changed: who an item names, for someone with Mine on its list (Basil Server). */
@Composable
private fun LockedFieldInput(field: UserField, value: String) {
    OutlinedTextField(
        value = EntityValues.shown(field, value),
        onValueChange = {},
        readOnly = true,
        enabled = false,
        label = { Text(field.label) },
        supportingText = { Text("Only someone with Edit on this list changes it") },
        trailingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
        modifier = Modifier.fillMaxWidth().testTag("entity_field_locked_${field.name}"),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FieldInput(
    field: UserField,
    value: String,
    onChange: (String) -> Unit,
    picture: ByteArray?,
    onPicture: (ByteArray?) -> Unit,
    serverUrl: String,
    // A scan button that fills it (Basil Server's Scan a barcode)
    onScan: (() -> Unit)? = null,
    // Its code is being looked up
    lookingUp: Boolean = false,
    // It lost focus: a typed code is looked up then
    onLeave: () -> Unit = {},
    // Values the list already uses, offered while typing (FieldSuggestions); null offers none
    suggest: List<SuggestedValue>? = null,
) {
    val label = field.label + if (field.required) " *" else ""
    // Leaving the field: the list's spelling of the same value, or one a letter or two away to offer
    var matched by remember(field.name) { mutableStateOf<ValueMatch?>(null) }
    @Composable
    fun text(keyboard: KeyboardType = KeyboardType.Text, multiLine: Boolean = false, placeholder: String? = null, stepper: Boolean = false) {
        var focused by remember { mutableStateOf(false) }
        Column {
            OutlinedTextField(
                value = value,
                onValueChange = onChange,
                label = { Text(label) },
                placeholder = placeholder?.let { { Text(it) } },
                singleLine = !multiLine,
                minLines = if (multiLine) 3 else 1,
                keyboardOptions = KeyboardOptions(keyboardType = keyboard),
                trailingIcon = when {
                    lookingUp -> ({ CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp) })
                    onScan != null -> ({
                        IconButton(onClick = onScan, modifier = Modifier.testTag("entity_field_scan_${field.name}")) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan a barcode into ${field.label}", tint = MaterialTheme.colorScheme.secondary)
                        }
                    })
                    // A whole number counts down and up with − and + at the field's end
                    stepper -> ({
                        val step = { by: Long -> onChange(((value.trim().toLongOrNull() ?: 0L) + by).toString()) }
                        Row {
                            IconButton(onClick = { step(-1) }, modifier = Modifier.testTag("entity_field_less_${field.name}")) {
                                Icon(Icons.Default.Remove, contentDescription = "One less")
                            }
                            IconButton(onClick = { step(1) }, modifier = Modifier.testTag("entity_field_more_${field.name}")) {
                                Icon(Icons.Default.Add, contentDescription = "One more")
                            }
                        }
                    })
                    else -> null
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { state ->
                        if (focused && !state.isFocused) {
                            if (suggest != null) {
                                val m = FieldSuggestions.match(suggest, value)
                                if (m?.snap != null && m.snap != value) onChange(m.snap)
                                matched = m
                            }
                            onLeave()
                        }
                        if (state.isFocused) matched = null
                        focused = state.isFocused
                    }
                    .testTag("entity_field_${field.name}"),
            )
            if (suggest != null) SuggestionRow(
                focused = focused,
                offers = if (focused) FieldSuggestions.suggestions(suggest, value) else emptyList(),
                matched = matched,
                fieldName = field.name,
                onPick = { picked ->
                    onChange(picked)
                    matched = null
                },
            )
        }
    }
    when (field.type) {
        UserField.LONG_TEXT -> text(multiLine = true)
        UserField.WHOLE_NUMBER -> text(KeyboardType.Number, stepper = true)
        UserField.NUMBER, UserField.MONEY -> text(KeyboardType.Decimal)
        UserField.LINK -> Column {
            text(KeyboardType.Uri, placeholder = "https://")
            OpenLink(value)
        }
        UserField.LINK_WITH_TITLE -> {
            val link = EntityValues.parseLink(value)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FieldLabel(label)
                OutlinedTextField(
                    value = link.title,
                    onValueChange = { onChange(EntityValues.linkValue(it, link.link)) },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = link.link,
                    onValueChange = { onChange(EntityValues.linkValue(link.title, it)) },
                    label = { Text("Address") },
                    placeholder = { Text("https://") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                OpenLink(link.link)
            }
        }
        UserField.CHECKBOX -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Switch(
                checked = EntityValues.truthy(value),
                onCheckedChange = { onChange(if (it) "1" else "0") },
                modifier = Modifier.testTag("entity_field_${field.name}"),
            )
        }
        UserField.PRESET, UserField.CHECKLIST, UserField.PEOPLE -> PickInput(field, label, value, onChange)
        UserField.DATE, UserField.DATETIME -> DateInput(field, label, value, onChange)
        UserField.IMAGE -> PictureInput(label, value, picture, onPicture, serverUrl)
        UserField.FILE -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FieldLabel(label)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.AttachFile, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Text(
                    when {
                        picture != null -> "A picture, saved with the item"
                        value.isBlank() -> "None"
                        else -> EntityValues.fileName(value)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                if (picture != null || value.isNotBlank()) TextButton(onClick = { onPicture(null) }) { Text("Remove") }
            }
            Text("Files are added in Basil Web.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        else -> text()
    }
}

/** Under a text field: the list's values while typing, then "Matched the list's spelling" or "Did you mean". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SuggestionRow(focused: Boolean, offers: List<SuggestedValue>, matched: ValueMatch?, fieldName: String, onPick: (String) -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    @Composable
    fun chip(value: String, count: Int) = SuggestionChip(
        onClick = { onPick(value) },
        label = {
            Text(value)
            if (count > 1) Text(" $count", color = muted, style = MaterialTheme.typography.labelSmall)
        },
        modifier = Modifier.testTag("entity_suggest_${fieldName}_$value"),
    )
    when {
        focused && offers.isNotEmpty() -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 2.dp)) {
            offers.forEach { chip(it.value, it.count) }
        }
        !focused && matched?.snap != null -> Text("Matched the list's spelling", style = MaterialTheme.typography.bodySmall, color = muted, modifier = Modifier.padding(top = 4.dp, start = 4.dp))
        !focused && matched?.maybe != null -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.Center, modifier = Modifier.padding(top = 2.dp)) {
            Text("Did you mean", style = MaterialTheme.typography.bodySmall, color = muted, modifier = Modifier.align(Alignment.CenterVertically))
            chip(matched.maybe, 1)
        }
    }
}

/**
 * A pick-from-a-list field folds to one row saying what's chosen ("Fiction, Signed", or None), as on
 * Basil Web; tapping it shows the options as chips. Picking one of a single pick folds it again.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PickInput(field: UserField, label: String, value: String, onChange: (String) -> Unit) {
    var open by remember(field.name) { mutableStateOf(false) }
    val summary = EntityValues.pickedSummary(field, value)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FieldLabel(label)
        Surface(
            onClick = { open = !open },
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            border = BorderStroke(1.dp, if (open) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().testTag("entity_pick_${field.name}"),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Text(
                    summary ?: if (field.type == UserField.PEOPLE) "No one" else "None",
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (summary == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (open) "Hide options" else "Show options",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (open) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (field.picksMany) {
                    val on = EntityValues.checklistOf(value)
                    field.choices.forEach { (option, shown) ->
                        FilterChip(selected = option in on, onClick = { onChange(EntityValues.toggleChecklist(value, option)) }, label = { Text(shown) })
                    }
                } else {
                    field.choices.forEach { (option, shown) ->
                        // A second tap clears it
                        FilterChip(
                            selected = option == value,
                            onClick = {
                                onChange(if (option == value) "" else option)
                                if (option != value) open = false
                            },
                            label = { Text(shown) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun OpenLink(link: String) {
    val uriHandler = LocalUriHandler.current
    val clean = link.trim()
    if (clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)) {
        TextButton(onClick = { runCatching { uriHandler.openUri(clean) } }) { Text("Open link") }
    }
}

/** A date, or a date and time: Grocy's "yyyy-MM-dd" or "yyyy-MM-dd HH:mm:ss". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateInput(field: UserField, label: String, value: String, onChange: (String) -> Unit) {
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf<LocalDate?>(null) }
    val withTime = field.type == UserField.DATETIME
    val current = EntityValues.parseDateTime(value)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FieldLabel(label)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { pickDate = true }, modifier = Modifier.weight(1f).testTag("entity_field_${field.name}")) {
                Icon(Icons.Default.Event, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    if (value.isBlank()) "Pick a date" else EntityValues.shown(field, value),
                    modifier = Modifier.padding(start = 6.dp),
                    maxLines = 1,
                )
            }
            if (value.isNotBlank()) {
                IconButton(onClick = { onChange("") }) { Icon(Icons.Default.Close, contentDescription = "Clear ${field.label}") }
            }
        }
    }
    if (pickDate) {
        val initial = current?.toLocalDate() ?: LocalDate.now()
        val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val day = state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                        pickDate = false
                        if (day != null) {
                            if (withTime) pickTime = day else onChange(day.toString())
                        }
                    },
                    enabled = state.selectedDateMillis != null,
                ) { Text(if (withTime) "Next" else "OK") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }
    pickTime?.let { day ->
        val start = current?.toLocalTime() ?: LocalTime.now()
        val state = rememberTimePickerState(initialHour = start.hour, initialMinute = start.minute)
        AlertDialog(
            onDismissRequest = { pickTime = null },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    pickTime = null
                    onChange(EntityValues.formatDateTime(LocalDateTime.of(day, LocalTime.of(state.hour, state.minute))))
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickTime = null }) { Text("Cancel") } },
        )
    }
}

/**
 * An item's picture at the top of its sheet, as Edit product's photo: tap it to take a photo, choose one, or
 * remove it. [onPicture] null (viewing only) leaves it as it is.
 */
@Composable
private fun ItemPictureTile(name: String, value: String, picture: ByteArray?, serverUrl: String, onPicture: ((ByteArray?) -> Unit)?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val showMessage = rememberBasilMessage()
    val currentOnPicture by rememberUpdatedState(onPicture)
    // A photo taken or chosen arrives as a file: shrunk like product pictures, then the file goes
    val fromFile: (String) -> Unit = { path ->
        scope.launch {
            val jpeg = withContext(Dispatchers.IO) {
                val file = java.io.File(path)
                runCatching { ProductPictureWorker.shrink(file.readBytes()) }.getOrNull().also { file.delete() }
            }
            if (jpeg != null) currentOnPicture?.invoke(jpeg) else showMessage("Couldn't read that picture", true)
        }
    }
    val takePhoto = rememberProductPhotoCapture(productId = 0, productName = name, onPhotoTaken = fromFile, announce = false)
    val choosePhoto = rememberProductPhotoPick(productId = 0, productName = name, onPhotoTaken = fromFile, announce = false)
    val model: Any? = picture ?: value.takeIf { it.isNotBlank() }?.let { GrocyMapper.buildUserfilePictureUrl(serverUrl, it) }
    var choosing by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(76.dp)
            .then(if (onPicture != null) Modifier.clickable(onClickLabel = "Change the picture of $name", onClick = { choosing = true }) else Modifier)
            .testTag("entity_item_picture"),
    ) {
        DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
            DropdownMenuItem(
                text = { Text("Take photo") },
                leadingIcon = { Icon(Icons.Default.PhotoCamera, contentDescription = null) },
                onClick = { choosing = false; takePhoto() },
            )
            DropdownMenuItem(
                text = { Text("Choose from gallery") },
                leadingIcon = { Icon(Icons.Default.Image, contentDescription = null) },
                onClick = { choosing = false; choosePhoto() },
            )
            if (model != null) {
                DropdownMenuItem(
                    text = { Text("Remove picture") },
                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                    onClick = { choosing = false; onPicture?.invoke(null) },
                )
            }
        }
        Box(
            modifier = Modifier.matchParentSize().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (model != null) {
                SubcomposeAsyncImage(model = model, contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(26.dp))
                    if (onPicture != null) Text("Add photo", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (model != null && onPicture != null) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.align(Alignment.BottomEnd).offset(x = 6.dp, y = 6.dp).size(28.dp),
            ) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp)) }
            }
        }
    }
}

/** A picture field: what it has (or the new one), a new one from the gallery, or none. */
@Composable
private fun PictureInput(label: String, value: String, picture: ByteArray?, onPicture: (ByteArray?) -> Unit, serverUrl: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val showMessage = rememberBasilMessage()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val jpeg = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }?.let(ProductPictureWorker::shrink)
                }.getOrNull()
            }
            if (jpeg != null) onPicture(jpeg) else showMessage("Couldn't read that picture", true)
        }
    }
    val model: Any? = picture ?: value.takeIf { it.isNotBlank() }?.let { GrocyMapper.buildUserfilePictureUrl(serverUrl, it) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FieldLabel(label)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center,
            ) {
                if (model != null) {
                    SubcomposeAsyncImage(model = model, contentDescription = label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(Icons.Default.Image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column {
                TextButton(onClick = {
                    try {
                        pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    } catch (e: android.content.ActivityNotFoundException) {
                        showMessage("No gallery to choose a picture from", true)
                    }
                }) { Text(if (model == null) "Choose picture" else "Change picture") }
                if (model != null) TextButton(onClick = { onPicture(null) }) { Text("Remove") }
                if (picture != null) {
                    Text("Saved with the item", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
