package com.basil.grocyscanner.ui.more

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.basil.grocyscanner.data.remote.GrocyMapper
import com.basil.grocyscanner.domain.model.EntityItem
import com.basil.grocyscanner.domain.model.EntityValues
import com.basil.grocyscanner.domain.model.UserEntity
import com.basil.grocyscanner.domain.model.UserField
import com.basil.grocyscanner.ui.components.ZoomablePhoto
import com.basil.grocyscanner.ui.components.largerPicture
import com.basil.grocyscanner.ui.components.rememberBasilMessage
import com.basil.grocyscanner.ui.sheetBelowHeader
import com.basil.grocyscanner.ui.theme.SheetPurple
import com.basil.grocyscanner.ui.theme.SheetScrim
import com.basil.grocyscanner.work.ProductPictureWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

/** One of Grocy's custom entities, like a library: its items, searched, each opened to change. */
@Composable
fun EntityScreen(
    entity: UserEntity,
    state: EntitiesUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onQueryChange: (String) -> Unit,
    onOpen: (itemId: Int?) -> Unit,
    modifier: Modifier = Modifier,
    // False for a user with View on this entity (Basil Server): no Add
    canEdit: Boolean = true,
) {
    val focusManager = LocalFocusManager.current
    val items = state.items[entity.id]
    val shown = remember(entity, items, state.query) { items?.let { EntityValues.search(entity, it, state.query) } }
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("entity_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { BackToMore(onBack) }
        entity.description?.let { description ->
            item { Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (entity.fields.isNotEmpty()) {
            item {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Search ${entity.label.lowercase()}", maxLines = 1) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (items != null) {
                                Text(
                                    if (state.query.isBlank()) "${items.size}" else "${shown?.size ?: 0} of ${items.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = if (state.query.isEmpty()) 14.dp else 0.dp),
                                )
                            }
                            if (state.query.isNotEmpty()) {
                                IconButton(onClick = { onQueryChange("") }) { Icon(Icons.Default.Close, contentDescription = "Clear search") }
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
                    modifier = Modifier.fillMaxWidth().testTag("entity_search"),
                )
            }
            if (canEdit) item {
                Button(onClick = { onOpen(null) }, modifier = Modifier.testTag("entity_add")) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Add to ${entity.label}", modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
        state.error?.let { error -> item { MoreErrorCard(error, onRetry) } }
        when {
            entity.fields.isEmpty() -> item {
                MoreEmpty(
                    Icons.AutoMirrored.Filled.Notes,
                    "No fields yet",
                    "Give ${entity.label} the fields each item has, like a name and a date, in Basil Web or Grocy.",
                )
            }
            shown == null -> item {
                Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            shown.isNotEmpty() -> items(shown, key = { it.id }) { item ->
                ItemCard(entity, item, state.serverUrl, onClick = { onOpen(item.id) })
            }
            !items.isNullOrEmpty() -> item { MoreEmpty(Icons.Default.Search, "Nothing matches", "Try other words.") }
            else -> item { MoreEmpty(Icons.AutoMirrored.Filled.Notes, "Nothing in ${entity.label} yet", "Add the first one with Add.") }
        }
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
) {
    val values = remember(edit) { mutableStateMapOf<String, String>().apply { putAll(edit.values) } }
    // New pictures by field, waiting to be uploaded with the item
    val pictures = remember(edit) { mutableStateMapOf<String, ByteArray>() }
    var confirmDelete by remember { mutableStateOf(false) }
    val title = edit.itemId?.let { EntityValues.titleOf(entity, EntityItem(it, edit.values)) } ?: "Add to ${entity.label}"
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.sheetBelowHeader(),
        containerColor = SheetPurple,
        scrimColor = SheetScrim,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
                .testTag("entity_item_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(entity.label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (edit.itemId != null && canEdit) {
                    IconButton(onClick = { confirmDelete = true }, enabled = !isSaving, modifier = Modifier.testTag("entity_item_delete")) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
            entity.fields.forEach { field ->
                FieldInput(
                    field = field,
                    value = values[field.name].orEmpty(),
                    onChange = { values[field.name] = it },
                    picture = pictures[field.name],
                    onPicture = { bytes ->
                        if (bytes == null) {
                            pictures.remove(field.name)
                            values[field.name] = ""
                        } else {
                            pictures[field.name] = bytes
                        }
                    },
                    serverUrl = serverUrl,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(52.dp)) { Text(if (canEdit) "Cancel" else "Close") }
                if (canEdit) Button(
                    onClick = { onSave(values.toMap(), pictures.toMap()) },
                    enabled = !isSaving,
                    modifier = Modifier.weight(1f).height(52.dp).testTag("entity_item_save"),
                ) { Text(if (edit.itemId == null) "Add" else "Save changes") }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = { Icon(Icons.Default.Delete, contentDescription = null) },
            title = { Text("Delete $title?") },
            text = { Text("It goes from ${entity.label} in Grocy.") },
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FieldInput(
    field: UserField,
    value: String,
    onChange: (String) -> Unit,
    picture: ByteArray?,
    onPicture: (ByteArray?) -> Unit,
    serverUrl: String,
) {
    val label = field.label + if (field.required) " *" else ""
    @Composable
    fun text(keyboard: KeyboardType = KeyboardType.Text, multiLine: Boolean = false, placeholder: String? = null) {
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text(label) },
            placeholder = placeholder?.let { { Text(it) } },
            singleLine = !multiLine,
            minLines = if (multiLine) 3 else 1,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            modifier = Modifier.fillMaxWidth().testTag("entity_field_${field.name}"),
        )
    }
    when (field.type) {
        UserField.LONG_TEXT -> text(multiLine = true)
        UserField.WHOLE_NUMBER -> text(KeyboardType.Number)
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
        UserField.PRESET -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FieldLabel(label)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                field.options.forEach { option ->
                    // A second tap clears it
                    FilterChip(selected = option == value, onClick = { onChange(if (option == value) "" else option) }, label = { Text(option) })
                }
            }
        }
        UserField.CHECKLIST -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FieldLabel(label)
            val on = EntityValues.checklistOf(value)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                field.options.forEach { option ->
                    FilterChip(selected = option in on, onClick = { onChange(EntityValues.toggleChecklist(value, option)) }, label = { Text(option) })
                }
            }
        }
        UserField.DATE, UserField.DATETIME -> DateInput(field, label, value, onChange)
        UserField.IMAGE -> PictureInput(label, value, picture, onPicture, serverUrl)
        UserField.FILE -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FieldLabel(label)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.AttachFile, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Text(
                    if (value.isBlank()) "None" else EntityValues.fileName(value),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                if (value.isNotBlank()) TextButton(onClick = { onChange("") }) { Text("Remove") }
            }
            Text("Files are added in Basil Web or Grocy.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        else -> text()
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
