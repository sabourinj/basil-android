package com.basil.grocyscanner.ui.more

import com.basil.grocyscanner.ui.components.PinnedFooter
import com.basil.grocyscanner.ui.components.EditTitleRow
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.domain.model.EntitySetup
import com.basil.grocyscanner.domain.model.FieldDraft
import com.basil.grocyscanner.domain.model.UserEntity
import com.basil.grocyscanner.domain.model.UserField
import com.basil.grocyscanner.ui.sheetBelowHeader
import com.basil.grocyscanner.ui.theme.SheetPurple
import com.basil.grocyscanner.ui.theme.SheetScrim

/**
 * A custom entity added ([entity] null) or changed, as Basil Web's sheet does it: its name,
 * description, then, once it exists, its fields, which open one at a
 * time to change and move up or down. [itemCount], when known, is what deleting it takes along.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntitySetupSheet(
    entity: UserEntity?,
    itemCount: Int?,
    isSaving: Boolean,
    onSave: (caption: String, description: String, inMenu: Boolean) -> Unit,
    onDelete: () -> Unit,
    onOpenField: (fieldId: Int?) -> Unit,
    onMoveField: (fieldId: Int, by: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    // A new entity is shown again as itself once added, so this starts over then
    var caption by remember(entity?.id) { mutableStateOf(entity?.label.orEmpty()) }
    var description by remember(entity?.id) { mutableStateOf(entity?.description.orEmpty()) }
    // No switch for it: a new list joins the menu, and tap and hold arranges where it sits
    val inMenu = entity?.showInMenu ?: true
    var confirmDelete by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(entity?.id) { if (entity == null) runCatching { focus.requestFocus() } }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.sheetBelowHeader(),
        containerColor = SheetPurple,
        scrimColor = SheetScrim,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
                    .testTag("entity_setup_sheet"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                EditTitleRow(
                    title = if (entity == null) "Add a list" else "Change ${entity.label}",
                    subtitle = if (entity == null) "A list of your own, with the fields you choose" else "Its name, and the fields each item has",
                    titleStyle = MaterialTheme.typography.titleLarge,
                    deleteDescription = "Delete ${entity?.label.orEmpty()}",
                    deleteTag = "entity_setup_delete",
                    deleteEnabled = !isSaving,
                    onDelete = if (entity != null) ({ confirmDelete = true }) else null,
                )
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it.take(100) },
                    label = { Text("Name") },
                    placeholder = { Text("Warranties") },
                    supportingText = {
                        Text(
                            if (entity == null) "It also gets a short name from this, which can't change later" else "Its short name is ${entity.name}",
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("entity_setup_name"),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(200) },
                    label = { Text("Description") },
                    placeholder = { Text("What goes in it") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().testTag("entity_setup_description"),
                )
                if (entity != null) {
                    Text("Fields", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
                    if (entity.fields.isEmpty()) {
                        Text("None yet: add the first", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    entity.fields.forEachIndexed { i, field ->
                        FieldRow(
                            field = field,
                            canUp = i > 0,
                            canDown = i < entity.fields.lastIndex,
                            enabled = !isSaving,
                            onOpen = { onOpenField(field.id) },
                            onMove = { by -> onMoveField(field.id, by) },
                        )
                    }
                    OutlinedButton(
                        onClick = { onOpenField(null) },
                        enabled = !isSaving,
                        modifier = Modifier.fillMaxWidth().testTag("entity_setup_add_field"),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Add field", modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
            PinnedFooter {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(52.dp)) { Text("Cancel") }
                    Button(
                        onClick = { onSave(caption, description, inMenu) },
                        enabled = !isSaving && caption.isNotBlank(),
                        modifier = Modifier.weight(1f).height(52.dp).testTag("entity_setup_save"),
                    ) { Text(if (entity == null) "Next: fields" else "Save changes") }
                }
            }
        }
    }

    if (confirmDelete && entity != null) {
        val goes = when (itemCount) {
            null -> "Its items and fields go"
            0 -> "Its fields go"
            1 -> "Its 1 item and fields go"
            else -> "Its $itemCount items and fields go"
        }
        // Typing its name exactly (case and all) is what turns Delete on, as on Basil Web
        var typed by remember(entity.id) { mutableStateOf("") }
        val named = typed == entity.label
        AlertDialog(
            onDismissRequest = { confirmDelete = false; typed = "" },
            icon = { Icon(Icons.Default.Delete, contentDescription = null) },
            title = { Text("Delete ${entity.label}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("$goes from the server too. This can't be undone.")
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { typed = it },
                        label = { Text("Type ${entity.label} to confirm") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                        modifier = Modifier.fillMaxWidth().testTag("entity_setup_delete_name"),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        typed = ""
                        onDelete()
                    },
                    enabled = named,
                    modifier = Modifier.testTag("entity_setup_delete_confirm"),
                ) { Text("Delete", color = if (named) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false; typed = "" }) { Text("Cancel") } },
        )
    }
}

/** One field in the entity's sheet: its name and kind, opened to change, with arrows to move it. */
@Composable
private fun FieldRow(field: UserField, canUp: Boolean, canDown: Boolean, enabled: Boolean, onOpen: () -> Unit, onMove: (Int) -> Unit) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(enabled = enabled, onClick = onOpen).testTag("entity_setup_field_${field.id}"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)) {
            Column(modifier = Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text(
                    field.label + if (field.required) " · Required" else "",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    EntitySetup.describe(field),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (canUp || canDown) {
                IconButton(onClick = { onMove(-1) }, enabled = enabled && canUp) {
                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move ${field.label} up")
                }
                IconButton(onClick = { onMove(1) }, enabled = enabled && canDown) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move ${field.label} down")
                }
            }
        }
    }
}

/** One field, added ([field] null) or changed: its name, its kind, a list's choices, and Required. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FieldDialog(
    field: UserField?,
    isSaving: Boolean,
    onSave: (FieldDraft) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(field?.id) { mutableStateOf(FieldDraft.of(field)) }
    var confirmDelete by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(field?.id) { if (field == null) runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            EditTitleRow(
                title = if (field == null) "Add field" else "Change field",
                deleteDescription = "Delete ${field?.label.orEmpty()}",
                deleteTag = "entity_field_delete",
                deleteEnabled = !isSaving,
                onDelete = if (field != null) ({ confirmDelete = true }) else null,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).testTag("entity_field_dialog"),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = draft.caption,
                    onValueChange = { draft = draft.copy(caption = it.take(100)) },
                    label = { Text("Name") },
                    placeholder = { Text("Expires") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("entity_field_name"),
                )
                Text("Kind", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EntitySetup.KINDS.forEach { kind ->
                        FilterChip(
                            selected = draft.type == kind.type,
                            onClick = { draft = draft.copy(type = kind.type) },
                            label = { Text(kind.label) },
                            modifier = Modifier.testTag("entity_field_kind_${kind.type}"),
                        )
                    }
                }
                if (draft.isList) {
                    OutlinedTextField(
                        value = draft.options,
                        onValueChange = { draft = draft.copy(options = it) },
                        label = { Text("Choices, one a line") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("entity_field_choices"),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Required", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Switch(checked = draft.required, onCheckedChange = { draft = draft.copy(required = it) }, modifier = Modifier.testTag("entity_field_required"))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(draft) }, enabled = !isSaving, modifier = Modifier.testTag("entity_field_save")) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )

    if (confirmDelete && field != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${field.label}?") },
            text = { Text("Each item's value for this field is deleted too. This can't be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                    modifier = Modifier.testTag("entity_field_delete_confirm"),
                ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
