package com.basil.grocyscanner.ui.scan

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.domain.model.ManualProduct
import com.basil.grocyscanner.domain.model.ManualProductDraft
import com.basil.grocyscanner.domain.model.NewProductChoice
import com.basil.grocyscanner.ui.components.ChoiceChip
import com.basil.grocyscanner.ui.components.ChoiceChips
import com.basil.grocyscanner.ui.components.PinnedFooterBox
import com.basil.grocyscanner.ui.components.PinnedFooterDefaults
import com.basil.grocyscanner.ui.sheetBelowHeader
import com.basil.grocyscanner.ui.theme.BasilScrim
import com.basil.grocyscanner.ui.theme.BasilSheet
import com.basil.grocyscanner.viewmodel.ScannerViewModel.AppState

// The group chips' "no group" choice: no group has this id
private const val NO_GROUP = -1

/**
 * Create product, for a scanned barcode no product has and the lookup didn't find: the barcode,
 * a name (required), a brand where the server has brands, and the product group, default
 * location and stock unit, each picked from the server's. A name another product has is refused
 * on grocy and only noted where the server allows duplicates (duplicate_names). With Gemini on, no group lets Gemini choose one, as it does for a looked-up
 * product. [onCreate] makes it and carries on with the purchase; the sheet stays open, saying
 * what went wrong, when the server refuses. A photo is asked for once it's made.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateProductSheet(
    state: AppState.CreatingProduct,
    aiFillsIn: Boolean,
    onCreate: (ManualProductDraft) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val options = state.options
    val start = state.draft
    var name by rememberSaveable(state.barcode) { mutableStateOf(start?.name.orEmpty()) }
    var brand by rememberSaveable(state.barcode) { mutableStateOf(start?.brand.orEmpty()) }
    // Picked ids; null until the options are in and give a starting choice
    var groupId by rememberSaveable(state.barcode) { mutableStateOf<Int?>(null) }
    var locationId by rememberSaveable(state.barcode) { mutableStateOf<Int?>(null) }
    var unitId by rememberSaveable(state.barcode) { mutableStateOf<Int?>(null) }
    var seeded by rememberSaveable(state.barcode) { mutableStateOf(false) }
    LaunchedEffect(start) {
        if (start != null && !seeded) {
            seeded = true
            if (name.isBlank()) name = start.name
            groupId = start.groupId
            locationId = start.locationId
            unitId = start.unitId
        }
    }
    val focus = remember { FocusRequester() }
    val saving = state.saving
    val ready = options != null && !saving
    val canCreate = ready && ManualProduct.nameError(name) == null &&
        (options?.locations.isNullOrEmpty() || locationId != null)
    val submit = {
        if (canCreate) {
            onCreate(ManualProductDraft(state.barcode, name, groupId, locationId, unitId, brand.takeIf { options?.rules?.brand == true }.orEmpty()))
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!saving) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.sheetBelowHeader(),
        containerColor = BasilSheet,
        scrimColor = BasilScrim,
    ) {
        PinnedFooterBox(modifier = Modifier.fillMaxWidth().imePadding(), footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss, enabled = !saving, colors = PinnedFooterDefaults.textButtonColors()) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { submit() },
                    enabled = canCreate,
                    modifier = Modifier.testTag("create_product_save"),
                ) {
                    if (saving) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("Create")
                }
            }
        }) { footerSpace ->
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 16.dp + footerSpace),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column {
                    Text("Create product", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Barcode ${state.barcode}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(ManualProduct.NAME_MAX) },
                    label = { Text("Name") },
                    placeholder = { Text("Oat milk") },
                    singleLine = true,
                    enabled = !saving,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    // Where two products may share a name: a note, not a refusal
                    supportingText = options?.let { ManualProduct.nameHint(name, it.rules) }?.let { hint -> { Text(hint) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focus)
                        .testTag("create_product_name"),
                )
                if (options?.rules?.brand == true) OutlinedTextField(
                    value = brand,
                    onValueChange = { brand = it.take(ManualProduct.BRAND_MAX) },
                    label = { Text("Brand (optional)") },
                    singleLine = true,
                    enabled = !saving,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_product_brand"),
                )
                when {
                    options == null && state.error != null -> {
                        Text(state.error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = onRetry) { Text("Try again") }
                    }
                    options == null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Reading groups, locations and units...", style = MaterialTheme.typography.bodyMedium)
                    }
                    else -> {
                        val noGroup = if (aiFillsIn) "Let Gemini choose" else "None"
                        FoldedChoice(
                            title = "Product group",
                            choices = listOf(NewProductChoice(NO_GROUP, noGroup)) + options.groups,
                            selected = groupId ?: NO_GROUP,
                            enabled = !saving,
                            onSelect = { groupId = it.takeIf { id -> id != NO_GROUP } },
                            testTagPrefix = "create_product_group",
                        )
                        if (options.locations.isNotEmpty()) FoldedChoice(
                            title = "Default location",
                            choices = options.locations,
                            selected = locationId,
                            enabled = !saving,
                            onSelect = { locationId = it },
                            testTagPrefix = "create_product_location",
                        )
                        if (options.units.isNotEmpty()) FoldedChoice(
                            title = "Stock unit",
                            choices = options.units,
                            selected = unitId,
                            enabled = !saving,
                            onSelect = { unitId = it },
                            testTagPrefix = "create_product_unit",
                        )
                        Text(
                            if (aiFillsIn) "Gemini fills in how long it keeps. You can add a photo once it's made."
                            else "You can add a photo once it's made.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        state.error?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }

    // The name takes the keyboard straight away
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

/**
 * One row saying what's picked; a tap opens the chips to pick another, and picking folds it
 * again, like Edit product's picks.
 */
@Composable
private fun FoldedChoice(
    title: String,
    choices: List<NewProductChoice>,
    selected: Int?,
    enabled: Boolean,
    onSelect: (Int) -> Unit,
    testTagPrefix: String,
) {
    var open by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Surface(
            onClick = { if (enabled) open = !open },
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            border = BorderStroke(1.dp, if (open) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().testTag("${testTagPrefix}_fold"),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Text(
                    choices.firstOrNull { it.id == selected }?.name ?: "Choose",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (open) "Hide options" else "Show options",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (open) ChoiceChips(
            options = choices.map { ChoiceChip(it.id, it.name) },
            selected = selected,
            onSelect = { id ->
                onSelect(id)
                open = false
            },
            testTagPrefix = testTagPrefix,
        )
    }
}
