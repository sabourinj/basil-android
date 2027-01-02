package com.basil.grocyscanner.ui.scan

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.basil.grocyscanner.domain.model.ManualProduct
import com.basil.grocyscanner.ui.components.BrandField
import com.basil.grocyscanner.domain.model.ManualProductDraft
import com.basil.grocyscanner.domain.model.NewProduct
import com.basil.grocyscanner.domain.model.NewProductChoice
import com.basil.grocyscanner.domain.model.NewProductOptions
import com.basil.grocyscanner.domain.model.NewProductStock
import com.basil.grocyscanner.domain.model.WeightConversion
import com.basil.grocyscanner.domain.model.Weights
import com.basil.grocyscanner.ui.components.ChoiceChip
import com.basil.grocyscanner.ui.components.ChoiceChips
import com.basil.grocyscanner.ui.components.PinnedFooterBox
import com.basil.grocyscanner.ui.components.PinnedFooterDefaults
import com.basil.grocyscanner.ui.sheetBelowHeader
import com.basil.grocyscanner.ui.theme.BasilScrim
import com.basil.grocyscanner.ui.theme.BasilSheet
import com.basil.grocyscanner.viewmodel.ScannerViewModel.AppState
import java.io.File

// The group chips' "no group" choice: no group has this id
private const val NO_GROUP = -1

/**
 * Create product, for a scanned barcode no product has and the lookup didn't find: the product
 * form with the barcode shown. [onCreate] makes it and carries on with the purchase; the sheet
 * stays open, saying what went wrong, when the server refuses. Identified with Gemini, it opens
 * with the photo taken and waits, saying so, until Gemini has filled it in.
 */
@Composable
fun CreateProductSheet(
    state: AppState.CreatingProduct,
    aiFillsIn: Boolean,
    onCreate: (ManualProductDraft, photoPath: String?) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    ProductFormSheet(
        barcode = state.barcode,
        options = state.options.takeUnless { state.identifying },
        start = state.draft.takeUnless { state.identifying },
        saving = state.saving,
        error = state.error,
        aiFillsIn = aiFillsIn,
        newProduct = null,
        onSubmit = { draft, _, photo, _ -> onCreate(draft, photo) },
        onRetry = onRetry,
        onDismiss = onDismiss,
        startPhoto = state.photoPath,
        waiting = if (state.identifying) "Gemini is identifying it..." else null,
    )
}

/**
 * Create product's first question, with Gemini on: Identify with Gemini, from a photo taken
 * ([onPhoto] gets its path; it becomes the product's picture), or Enter manually ([onManual]).
 * As Add recipe asks, importing from a photo or entering it by hand.
 */
@Composable
fun CreateProductChoiceDialog(
    barcode: String,
    onPhoto: (String) -> Unit,
    onManual: () -> Unit,
    onDismiss: () -> Unit,
) {
    val takePhoto = rememberProductPhotoCapture(productId = 0, productName = "the new product", onPhotoTaken = onPhoto, announce = false)
    val choosePhoto = rememberProductPhotoPick(productId = 0, productName = "the new product", onPhotoTaken = onPhoto, announce = false)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create product", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(64.dp)
                        .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f), RoundedCornerShape(20.dp)),
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(34.dp))
                }
                Text(
                    "Take a picture of it and Gemini fills in its name, brand, group, location and unit. The picture becomes its photo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Text(
                    "Barcode $barcode",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
                Button(onClick = takePhoto, modifier = Modifier.fillMaxWidth().height(50.dp).testTag("identify_product_camera")) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Identify with Gemini")
                }
                OutlinedButton(onClick = choosePhoto, modifier = Modifier.fillMaxWidth().height(50.dp).testTag("identify_product_gallery")) {
                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Choose a picture")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onManual, modifier = Modifier.testTag("create_product_manual")) { Text("Enter manually") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** New product's extras: whether it offers Print label (label printing is set up). */
data class NewProductMode(val printsLabels: Boolean)

/**
 * What Identify with Gemini read, for the sheet to fill in: [run] counts the times it was asked,
 * so reading the same product twice still fills the sheet again after it was edited.
 */
data class IdentifiedProduct(val run: Int, val draft: ManualProductDraft) {
    companion object {
        fun next(previous: IdentifiedProduct?, draft: ManualProductDraft) = IdentifiedProduct((previous?.run ?: 0) + 1, draft)
    }
}

/**
 * A product made by hand: for a scanned [barcode] no lookup knew (Create product), or with none
 * ([barcode] null, [newProduct] given: New product, a roast for the freezer, say). It asks for a
 * name (required), a brand where the server has brands, the product group, default location
 * and stock unit, each picked from the server's, and a photo. A name another product has is
 * refused on grocy and only noted where the server allows duplicates (duplicate_names). With
 * Gemini on, no group lets Gemini choose one. New product adds an amount, the days until it's
 * due and whether it goes into stock, and where labels print, a Print label switch (on to start);
 * its button says when it'll print. [onSubmit] gets the product, its stock (New product with Add
 * to stock on), the photo and whether to print.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductFormSheet(
    barcode: String?,
    options: NewProductOptions?,
    start: ManualProductDraft?,
    saving: Boolean,
    error: String?,
    aiFillsIn: Boolean,
    newProduct: NewProductMode?,
    onSubmit: (ManualProductDraft, NewProductStock?, photoPath: String?, print: Boolean) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    // A photo it opens with (Identify with Gemini's)
    startPhoto: String? = null,
    // Said, with a spinner, in place of the choices while they wait on something (Gemini, identifying it)
    waiting: String? = null,
    // New product's Identify with Gemini, where Gemini is reachable: the photo (taken now when there's
    // none, and kept as its picture) and what the sheet holds; [identified] comes back to fill it in
    onIdentify: ((photoPath: String, current: ManualProductDraft) -> Unit)? = null,
    identifying: Boolean = false,
    identified: IdentifiedProduct? = null,
) {
    val key = barcode ?: "new"
    var name by rememberSaveable(key) { mutableStateOf(start?.name.orEmpty()) }
    var brand by rememberSaveable(key) { mutableStateOf(start?.brand.orEmpty()) }
    // Picked ids; null until the options are in and give a starting choice
    var groupId by rememberSaveable(key) { mutableStateOf<Int?>(null) }
    var locationId by rememberSaveable(key) { mutableStateOf<Int?>(null) }
    var unitId by rememberSaveable(key) { mutableStateOf<Int?>(null) }
    var seeded by rememberSaveable(key) { mutableStateOf(false) }
    var photoPath by rememberSaveable(key) { mutableStateOf(startPhoto) }
    var amountText by rememberSaveable(key) { mutableStateOf("1") }
    var daysText by rememberSaveable(key) { mutableStateOf(NewProduct.DEFAULT_DUE_DAYS.toString()) }
    var addToStock by rememberSaveable(key) { mutableStateOf(true) }
    var printLabel by rememberSaveable(key) { mutableStateOf(true) }
    LaunchedEffect(start) {
        if (start != null && !seeded) {
            seeded = true
            if (name.isBlank()) name = start.name
            if (brand.isBlank()) brand = start.brand
            groupId = start.groupId
            locationId = start.locationId
            unitId = start.unitId
        }
    }
    // Gemini's reading replaces what it names; the rest stays as picked
    // Once each: turning the phone doesn't undo edits made since
    var appliedRun by rememberSaveable(key) { mutableStateOf(0) }
    LaunchedEffect(identified?.run) {
        val read = identified?.takeIf { it.run != appliedRun } ?: return@LaunchedEffect
        appliedRun = read.run
        name = read.draft.name
        if (read.draft.brand.isNotBlank()) brand = read.draft.brand
        groupId = read.draft.groupId
        locationId = read.draft.locationId
        unitId = read.draft.unitId
    }
    val focus = remember { FocusRequester() }
    val ready = options != null && !saving && !identifying
    val stockFieldsOk = newProduct == null || !addToStock ||
        (NewProduct.amountError(amountText) == null && NewProduct.daysError(daysText) == null)
    val canCreate = ready && ManualProduct.nameError(name) == null && stockFieldsOk &&
        (options?.locations.isNullOrEmpty() || locationId != null)
    val prints = newProduct?.printsLabels == true && printLabel
    val current = {
        ManualProductDraft(
            barcode = barcode.orEmpty(),
            name = name,
            groupId = groupId,
            locationId = locationId,
            unitId = unitId,
            brand = brand.takeIf { options?.rules?.brand == true }.orEmpty(),
        )
    }
    val submit = {
        if (canCreate) {
            val draft = current()
            val stock = if (newProduct != null && addToStock) {
                NewProductStock(NewProduct.parseAmount(amountText) ?: NewProduct.DEFAULT_AMOUNT, NewProduct.parseDays(daysText))
            } else {
                null
            }
            onSubmit(draft, stock, photoPath, prints)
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
                        Icon(if (prints) Icons.Default.Print else Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(if (newProduct == null) "Create" else NewProduct.buttonLabel(addToStock, prints))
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
                // The name beside the photo, where the sheet's title was
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    PhotoTile(
                        path = photoPath,
                        name = name,
                        enabled = !saving,
                        onPhoto = { photoPath = it },
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it.take(ManualProduct.NAME_MAX) },
                            label = { Text("Name") },
                            placeholder = { Text(if (newProduct == null) "Oat milk" else "Beef roast") },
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
                        Text(
                            if (barcode != null) "Barcode $barcode" else "No barcode: its label is what gets scanned",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                        )
                    }
                }
                if (options?.rules?.brand == true) BrandField(
                    value = brand,
                    onValueChange = { brand = it.take(ManualProduct.BRAND_MAX) },
                    brands = options.rules.existingBrands,
                    label = "Brand (optional)",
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
                if (onIdentify != null && options != null) IdentifyButton(
                    photoPath = photoPath,
                    identifying = identifying,
                    enabled = !saving,
                    onPhoto = { taken ->
                        photoPath = taken
                        onIdentify(taken, current())
                    },
                    onIdentify = { onIdentify(it, current()) },
                )
                when {
                    options == null && error != null -> {
                        Text(error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = onRetry) { Text("Try again") }
                    }
                    options == null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(waiting ?: "Reading groups, locations and units...", style = MaterialTheme.typography.bodyMedium)
                    }
                    else -> {
                        if (newProduct != null) StockFields(
                            addToStock = addToStock,
                            onAddToStock = { addToStock = it },
                            // Only where labels print: off makes it without a label
                            printLabel = printLabel.takeIf { newProduct.printsLabels },
                            onPrintLabel = { printLabel = it },
                            amountText = amountText,
                            onAmount = { amountText = it.take(8) },
                            daysText = daysText,
                            onDays = { daysText = it.filter(Char::isDigit).take(4) },
                            enabled = !saving,
                            unit = options.units.firstOrNull { it.id == unitId },
                            units = options.units,
                            conversions = options.conversions,
                            // Left blank, the group's rule decides (no group: Gemini estimates, as for a scan)
                            dueHint = NewProduct.dueHint(options.groups.firstOrNull { it.id == groupId }?.strategy, aiFillsIn),
                        )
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
                            title = if (newProduct != null && addToStock) "Location" else "Default location",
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
                        if (aiFillsIn) Text(
                            "Gemini fills in how long it keeps.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        error?.let {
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

/** New product's Add to stock switch, and with it on, how many and the days until it's due. */
@Composable
private fun StockFields(
    addToStock: Boolean,
    onAddToStock: (Boolean) -> Unit,
    // Null where label printing isn't set up: no switch
    printLabel: Boolean?,
    onPrintLabel: (Boolean) -> Unit,
    amountText: String,
    onAmount: (String) -> Unit,
    daysText: String,
    onDays: (String) -> Unit,
    enabled: Boolean,
    // The stock unit picked: a weight (Ounce, Pound...) asks for the weight, with a helper in its companion unit
    unit: NewProductChoice? = null,
    units: List<NewProductChoice> = emptyList(),
    conversions: List<WeightConversion> = emptyList(),
    // What a blank Due after does for the group picked: "Ask when saving", "Gemini estimates", "No due date"
    dueHint: String = "No due date",
) {
    val weight = unit?.let { Weights.unitOf(it.name, it.plural) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Add to stock", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Switch(
                checked = addToStock,
                onCheckedChange = onAddToStock,
                enabled = enabled,
                modifier = Modifier.testTag("new_product_add_to_stock"),
            )
        }
        if (addToStock) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val amountError = NewProduct.amountError(amountText)
            OutlinedTextField(
                value = amountText,
                onValueChange = onAmount,
                label = { Text(if (weight != null) "Weight (${weight.short})" else "Amount") },
                singleLine = true,
                enabled = enabled,
                isError = amountError != null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                modifier = Modifier.weight(1f).testTag("new_product_amount"),
            )
            val daysError = NewProduct.daysError(daysText)
            OutlinedTextField(
                value = daysText,
                onValueChange = onDays,
                label = { Text("Due after (days)") },
                placeholder = { Text(dueHint, maxLines = 1) },
                supportingText = if (daysText.isBlank() && daysError == null) ({ Text(dueHint) }) else null,
                singleLine = true,
                enabled = enabled,
                isError = daysError != null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                modifier = Modifier.weight(1f).testTag("new_product_due_days"),
            )
        }
        if (printLabel != null) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Print label", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Switch(
                checked = printLabel,
                onCheckedChange = onPrintLabel,
                enabled = enabled,
                modifier = Modifier.testTag("new_product_print_label"),
            )
        }
        // Typed in the other unit (1.2 lb for an ounce product), the weight fills in, by the server's
        // conversion when it has one, else the standard factor; the amount stored is in the stock unit
        if (addToStock && weight != null && unit != null) {
            val other = weight.companion
            val otherChoice = units.firstOrNull { Weights.unitOf(it.name, it.plural) == other }
            val factor = remember(unit.id, otherChoice?.id, conversions) {
                otherChoice?.let { Weights.factor(it.id, unit.id, conversions, other, weight) } ?: (other.grams / weight.grams)
            }
            var otherText by rememberSaveable(unit.id) { mutableStateOf("") }
            OutlinedTextField(
                value = otherText,
                onValueChange = { typed ->
                    otherText = typed.take(8)
                    typed.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }?.let { value ->
                        onAmount(Weights.format(Weights.convert(value, factor)))
                    }
                },
                label = { Text("Or in ${other.short}") },
                singleLine = true,
                enabled = enabled,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                supportingText = { Text("1 ${other.short} = ${Weights.format(Weights.convert(1.0, factor))} ${weight.short}") },
                modifier = Modifier.fillMaxWidth().testTag("new_product_weight_helper"),
            )
        }
    }
}

/**
 * New product's Identify with Gemini: Gemini reads the product from its photo. With none yet, a
 * tap offers taking or choosing one ([onPhoto]: it becomes the product's photo too); with one,
 * Gemini reads that ([onIdentify]).
 */
@Composable
private fun IdentifyButton(
    photoPath: String?,
    identifying: Boolean,
    enabled: Boolean,
    onPhoto: (String) -> Unit,
    onIdentify: (String) -> Unit,
) {
    val takePhoto = rememberProductPhotoCapture(productId = 0, productName = "the new product", onPhotoTaken = onPhoto, announce = false)
    val choosePhoto = rememberProductPhotoPick(productId = 0, productName = "the new product", onPhotoTaken = onPhoto, announce = false)
    var choosing by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(
            onClick = { if (photoPath != null) onIdentify(photoPath) else choosing = true },
            enabled = enabled && !identifying,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("new_product_identify"),
        ) {
            if (identifying) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(if (identifying) "Gemini is identifying it..." else "Identify with Gemini")
        }
        DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
            DropdownMenuItem(
                text = { Text("Take photo") },
                leadingIcon = { Icon(Icons.Default.PhotoCamera, contentDescription = null) },
                onClick = { choosing = false; takePhoto() },
                modifier = Modifier.testTag("new_product_identify_camera"),
            )
            DropdownMenuItem(
                text = { Text("Choose from gallery") },
                leadingIcon = { Icon(Icons.Default.Image, contentDescription = null) },
                onClick = { choosing = false; choosePhoto() },
                modifier = Modifier.testTag("new_product_identify_gallery"),
            )
        }
    }
}

/** The product's photo, taken or chosen now and sent once it's made; a tap offers both. */
@Composable
private fun PhotoTile(path: String?, name: String, enabled: Boolean, onPhoto: (String?) -> Unit) {
    val takePhoto = rememberProductPhotoCapture(productId = 0, productName = name, onPhotoTaken = { onPhoto(it) }, announce = false)
    val choosePhoto = rememberProductPhotoPick(productId = 0, productName = name, onPhotoTaken = { onPhoto(it) }, announce = false)
    var choosing by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(64.dp)
            .clickable(enabled = enabled, onClickLabel = "Add a photo", onClick = { choosing = true })
            .testTag("create_product_photo"),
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
            if (path != null) DropdownMenuItem(
                text = { Text("Remove photo") },
                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                onClick = { choosing = false; onPhoto(null) },
            )
        }
        Box(
            modifier = Modifier.matchParentSize().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (path != null) {
                AsyncImage(model = File(path), contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            } else {
                Icon(Icons.Default.PhotoCamera, contentDescription = "Add a photo", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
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
