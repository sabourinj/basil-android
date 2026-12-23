package com.basil.grocyscanner.ui.more

import com.basil.grocyscanner.ui.components.PinnedFooterBox
import com.basil.grocyscanner.ui.components.PinnedFooterDefaults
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
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.basil.grocyscanner.domain.model.FieldLookup
import com.basil.grocyscanner.domain.model.FieldLookupSetting
import com.basil.grocyscanner.domain.model.LookupAttribute
import com.basil.grocyscanner.domain.model.FieldLookupSource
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
import androidx.compose.ui.text.input.KeyboardType
import com.basil.grocyscanner.domain.model.EntityNumbering
import com.basil.grocyscanner.domain.model.ItemLabels
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.domain.model.EntitySetup
import com.basil.grocyscanner.domain.model.FieldDraft
import com.basil.grocyscanner.domain.model.FieldProblem
import com.basil.grocyscanner.domain.model.ListIcons
import com.basil.grocyscanner.domain.model.UserEntity
import com.basil.grocyscanner.domain.model.UserField
import com.basil.grocyscanner.ui.sheetBelowHeader
import com.basil.grocyscanner.ui.theme.BasilSheet
import com.basil.grocyscanner.ui.theme.BasilScrim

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
    onSave: (caption: String, description: String, inMenu: Boolean, numbering: EntityNumbering?, icon: String?, onDashboard: Boolean?) -> Unit,
    onDelete: () -> Unit,
    onOpenField: (fieldId: Int?) -> Unit,
    onMoveField: (fieldId: Int, by: Int) -> Unit,
    onDismiss: () -> Unit,
    // Basil Server's item_labels: its items are numbered from a code prefix
    itemLabels: Boolean = false,
    // Labels numbered with its prefix are out (ItemLabels.prefixIssued): the prefix can't change
    prefixLocked: Boolean = false,
    // Basil Server's codes_on_cards: its cards may leave out the items' codes
    canHideCodes: Boolean = false,
    // Basil Server's dashboards: the list can show on Dashboards
    dashboards: Boolean = false,
    // Basil Server's label_switch: its items may not print labels
    canStopLabels: Boolean = false,
) {
    // A new entity is shown again as itself once added, so this starts over then
    var caption by remember(entity?.id) { mutableStateOf(entity?.label.orEmpty()) }
    var description by remember(entity?.id) { mutableStateOf(entity?.description.orEmpty()) }
    // A ListIcons id; null is the plain list icon
    var icon by remember(entity?.id) { mutableStateOf(ListIcons.fromClass(entity?.iconClass)?.id) }
    var pickingIcon by remember { mutableStateOf(false) }
    var codePrefix by remember(entity?.id) { mutableStateOf(entity?.codePrefix.orEmpty()) }
    var codeNext by remember(entity?.id) { mutableStateOf((entity?.codeNext ?: 1).toString()) }
    // Null where the server has no such setting: then there's no switch
    var codesOnCards by remember(entity?.id) { mutableStateOf(entity?.codesOnCards?.takeIf { canHideCodes }) }
    // Null where the server has no such setting: then there's no switch, and nothing is sent
    var onDashboard by remember(entity?.id) { mutableStateOf((entity?.onDashboard ?: false).takeIf { dashboards }) }
    var printLabels by remember(entity?.id) { mutableStateOf(if (canStopLabels) entity?.printsLabels ?: true else null) }
    val numbering = if (itemLabels && entity != null) EntityNumbering(codePrefix, codeNext, codesOnCards, printLabels) else null
    val numberingProblem = numbering?.problem()
    // No switch for it: a new list joins the menu, and tap and hold arranges where it sits
    val inMenu = entity?.showInMenu ?: true
    var confirmDelete by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(entity?.id) { if (entity == null) runCatching { focus.requestFocus() } }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.sheetBelowHeader(),
        containerColor = BasilSheet,
        scrimColor = BasilScrim,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        PinnedFooterBox(footer = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onDismiss, colors = PinnedFooterDefaults.outlinedButtonColors(), modifier = Modifier.weight(1f).height(52.dp)) { Text("Cancel") }
                Button(
                    onClick = { onSave(caption, description, inMenu, numbering, icon, onDashboard) },
                    enabled = !isSaving && caption.isNotBlank() && numberingProblem == null,
                    modifier = Modifier.weight(1f).height(52.dp).testTag("entity_setup_save"),
                ) { Text(if (entity == null) "Next: fields" else "Save changes") }
            }
        }) { footerSpace ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, bottom = 24.dp + footerSpace)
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
                IconRow(icon, enabled = !isSaving, onClick = { pickingIcon = true })
                if (numbering != null) {
                    Text("Item labels", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = codePrefix,
                            onValueChange = { codePrefix = it.take(9) },
                            enabled = !prefixLocked,
                            label = { Text("Code prefix") },
                            placeholder = { Text("BK") },
                            isError = ItemLabels.prefixProblem(codePrefix) != null,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
                            modifier = Modifier.weight(1f).testTag("entity_setup_code_prefix"),
                        )
                        OutlinedTextField(
                            value = codeNext,
                            onValueChange = { typed -> codeNext = typed.filter { it.isDigit() }.take(9) },
                            label = { Text("Next number") },
                            isError = ItemLabels.nextProblem(codeNext) != null,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f).testTag("entity_setup_code_next"),
                        )
                    }
                    Text(
                        numberingProblem ?: buildString {
                            if (prefixLocked) append("Labels with this prefix are out, so it stays. ")
                            append(ItemLabels.numberingHint(codePrefix, codeNext))
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (numberingProblem != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("entity_setup_code_hint"),
                    )
                    printLabels?.let { on ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Print labels", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                Switch(checked = on, onCheckedChange = { printLabels = it }, modifier = Modifier.testTag("entity_setup_print_labels"))
                            }
                            Text(
                                "Off, its items don't offer Print label. Codes, stickers and scanning still work.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    codesOnCards?.let { on ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Show codes on cards", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                Switch(checked = on, onCheckedChange = { codesOnCards = it }, modifier = Modifier.testTag("entity_setup_codes_on_cards"))
                            }
                            Text(
                                "Off, an item's code shows only when it's opened. Scanning and search still find it.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                onDashboard?.let { on ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Show on Dashboards", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Switch(checked = on, onCheckedChange = { onDashboard = it }, modifier = Modifier.testTag("entity_setup_on_dashboard"))
                        }
                        Text(
                            "How many were added over a period, its Log fields' totals by person, and counts by its pick-from-a-list fields.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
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
        }
    }

    if (pickingIcon) {
        ListIconPicker(
            chosen = icon,
            onPick = { icon = it; pickingIcon = false },
            onDismiss = { pickingIcon = false },
        )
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

/**
 * A code field's scan button and lookup: which database, and which of the other fields each thing it
 * knows fills. The lookup shows only while scan is on, where the server has scanning.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CodeSettings(
    draft: FieldDraft,
    onChange: (FieldDraft) -> Unit,
    fields: List<UserField>,
    codeField: String?,
    canScan: Boolean,
    canLookUp: Boolean,
    sources: List<FieldLookupSource>?,
) {
    if (canScan) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Scan a barcode into this field", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Switch(
                checked = draft.scanBarcode,
                onCheckedChange = { onChange(draft.copy(scanBarcode = it)) },
                modifier = Modifier.testTag("entity_field_scan"),
            )
        }
    }
    val lookupShown = canLookUp && (!canScan || draft.scanBarcode)
    if (lookupShown) {
        Text("Look up", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
        Text(
            "Fills in the item's other fields from a public database once a code is scanned or typed here",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val chosen = draft.lookup
        // One saved before that the server no longer lists (Products, with the catalogs off) still shows
        val listed = sources.orEmpty() +
            listOfNotNull(chosen?.takeIf { c -> sources.orEmpty().none { it.id == c.source } }?.let { FieldLookupSource(it.source, it.source, "Code") })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = chosen == null,
                onClick = { onChange(draft.copy(lookup = null)) },
                label = { Text("None") },
                modifier = Modifier.testTag("entity_field_lookup_none"),
            )
            listed.forEach { source ->
                FilterChip(
                    selected = chosen?.source == source.id,
                    onClick = {
                        if (chosen?.source != source.id) {
                            onChange(draft.copy(lookup = FieldLookupSetting(source.id, FieldLookup.suggestFill(source, fields, codeField))))
                        }
                    },
                    label = { Text("${source.name} (${source.code})") },
                    modifier = Modifier.testTag("entity_field_lookup_${source.id}"),
                )
            }
        }
        if (sources == null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text("Reading the databases", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val source = chosen?.let { c -> listed.firstOrNull { it.id == c.source } }
        if (chosen != null && source != null) {
            if (source.hint.isNotBlank()) {
                Text(source.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (source.attributes.isNotEmpty()) {
                Text("Fills in", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
            }
            source.attributes.forEach { attribute ->
                AttributeFill(
                    attribute = attribute,
                    targets = FieldLookup.targets(attribute, fields, codeField),
                    selected = chosen.fill[attribute.id],
                    onSelect = { name ->
                        val fill = if (name == null) chosen.fill - attribute.id else chosen.fill + (attribute.id to name)
                        onChange(draft.copy(lookup = chosen.copy(fill = fill)))
                    },
                )
            }
        }
    }
    if (FieldLookup.isNumber(draft.type) && (draft.scanBarcode || (lookupShown && draft.lookup != null))) {
        Text(
            "Codes are best kept in a Text field: a Number field drops a leading 0, can't hold an ISBN's X, and shows commas.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.testTag("entity_field_number_hint"),
        )
    }
}

/** One thing a lookup knows, and the field it fills: a menu of the fields it fits, or Don't fill. */
@Composable
private fun AttributeFill(attribute: LookupAttribute, targets: List<UserField>, selected: String?, onSelect: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val current = targets.firstOrNull { it.name == selected }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(attribute.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Box {
            OutlinedButton(
                onClick = { open = true },
                enabled = targets.isNotEmpty(),
                modifier = Modifier.testTag("entity_field_fill_${attribute.id}"),
            ) {
                Text(
                    current?.label ?: if (targets.isEmpty() && attribute.isImage) "No picture field" else "Don't fill",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 140.dp),
                )
                Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(text = { Text("Don't fill") }, onClick = { open = false; onSelect(null) })
                targets.forEach { target ->
                    DropdownMenuItem(text = { Text(target.label) }, onClick = { open = false; onSelect(target.name) })
                }
            }
        }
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
                    EntitySetup.describe(field) +
                        (if (field.scanBarcode) " · Scans a barcode" else "") +
                        (if (field.lookup != null) " · Looks it up" else "") +
                        (if (!field.onCards) " · Not on cards" else "") +
                        (if (field.onLabel && ItemLabels.canBeOnLabel(field.type)) " · On label" else ""),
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

/**
 * One field, added ([field] null) or changed: its name, its kind, a list's choices, and Required.
 * On Basil Server a text or number field may also scan a barcode ([canScan]) and look its code
 * up in one of [sources] ([canLookUp]) to fill the entity's other [fields].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FieldDialog(
    field: UserField?,
    isSaving: Boolean,
    onSave: (FieldDraft) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    fields: List<UserField> = emptyList(),
    canScan: Boolean = false,
    canLookUp: Boolean = false,
    sources: List<FieldLookupSource>? = null,
    // Basil Server's item_labels: Print on label
    canLabel: Boolean = false,
    // Basil Server's field_log: the Log kind
    canLog: Boolean = false,
    // Basil Server's user_fields: the People kind, and what a field changed into one keeps
    canPeople: Boolean = false,
    previewPeople: (suspend (Int) -> Result<com.basil.grocyscanner.data.remote.PeoplePreviewDto>)? = null,
    // What stopped the last save: shown here, the dialog and what was typed staying
    error: FieldProblem? = null,
    onEdited: () -> Unit = {},
) {
    var draft by remember(field?.id) { mutableStateOf(FieldDraft.of(field, canScan)) }
    var confirmDelete by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(field?.id) { if (field == null) runCatching { focus.requestFocus() } }
    LaunchedEffect(error) { if (error?.onName == true) runCatching { focus.requestFocus() } }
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
                    onValueChange = {
                        draft = draft.copy(caption = it.take(100))
                        if (error?.onName == true) onEdited()
                    },
                    label = { Text("Name") },
                    placeholder = { Text("Expires") },
                    isError = error?.onName == true,
                    supportingText = error?.takeIf { it.onName }?.let { e -> { Text(e.text, modifier = Modifier.testTag("entity_field_name_error")) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("entity_field_name"),
                )
                Text("Kind", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (EntitySetup.KINDS + listOfNotNull(
                        EntitySetup.PEOPLE_KIND.takeIf { canPeople || draft.type == UserField.PEOPLE },
                        EntitySetup.LOG_KIND.takeIf { canLog || draft.isLog },
                    )).forEach { kind ->
                        FilterChip(
                            selected = draft.type == kind.type,
                            onClick = { draft = draft.copy(type = kind.type) },
                            label = { Text(kind.label) },
                            modifier = Modifier.testTag("entity_field_kind_${kind.type}"),
                        )
                    }
                }
                // A field changed into People keeps the names that match someone; say beforehand which don't
                val from = field?.let { if (it.log != null) UserField.LOG else it.type }
                var preview by remember(field?.id) { mutableStateOf<com.basil.grocyscanner.data.remote.PeoplePreviewDto?>(null) }
                LaunchedEffect(field?.id, draft.type) {
                    if (field != null && preview == null && draft.type == UserField.PEOPLE && from != UserField.PEOPLE) {
                        preview = previewPeople?.invoke(field.id)?.getOrNull()
                    }
                }
                EntitySetup.peopleHint(from, draft.type, preview?.kept, preview?.unmatched.orEmpty())?.let { hint ->
                    Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("entity_field_people_hint"))
                }
                if (draft.isLog) {
                    Text(
                        "Each time is logged with who and when, like minutes read or a tool used, and the field shows the total. The list's History adds them up by person.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = draft.unit,
                            onValueChange = { draft = draft.copy(unit = it.take(24)) },
                            label = { Text("Counts") },
                            placeholder = { Text("minutes") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("entity_field_log_unit"),
                        )
                        OutlinedTextField(
                            value = draft.step,
                            onValueChange = { draft = draft.copy(step = it) },
                            label = { Text("Each tap adds") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                            modifier = Modifier.weight(1f).testTag("entity_field_log_step"),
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
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Show on cards", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Switch(
                            checked = draft.onCards,
                            onCheckedChange = { draft = draft.copy(onCards = it) },
                            modifier = Modifier.testTag("entity_field_on_cards"),
                        )
                    }
                    Text(
                        "Off, it shows only when an item is opened. Search still finds it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (canLabel && draft.canBeOnLabel) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Print on label", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Switch(
                                checked = draft.onLabel,
                                onCheckedChange = { draft = draft.copy(onLabel = it) },
                                modifier = Modifier.testTag("entity_field_on_label"),
                            )
                        }
                        Text(
                            "The first ticked field is the label's name; the rest print under it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (draft.holdsCode && (canScan || canLookUp)) {
                    CodeSettings(
                        draft = draft,
                        onChange = { draft = it },
                        fields = fields,
                        codeField = field?.name,
                        canScan = canScan,
                        canLookUp = canLookUp,
                        sources = sources,
                    )
                }
                if (error != null && !error.onName) {
                    Text(
                        error.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("entity_field_error"),
                    )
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
