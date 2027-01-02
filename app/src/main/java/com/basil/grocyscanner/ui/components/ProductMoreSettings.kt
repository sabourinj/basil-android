package com.basil.grocyscanner.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.domain.model.MoreSettings
import com.basil.grocyscanner.domain.model.MoreSettingsData
import com.basil.grocyscanner.domain.model.MoreSwitch
import com.basil.grocyscanner.domain.model.ProductMoreSettings
import com.basil.grocyscanner.domain.model.ServerLists
import com.basil.grocyscanner.domain.model.UnitConversion
import kotlinx.coroutines.launch

/** How Edit product's More settings reads the product and saves its own unit conversions. */
class ProductMoreActions(
    val load: suspend (productId: Int) -> Result<MoreSettingsData>,
    val saveConversion: suspend (id: Int?, fields: Map<String, Any?>) -> Result<Unit>,
    val deleteConversion: suspend (id: Int) -> Result<Unit>,
)

/**
 * The generic product this one is a kind of ("Tortilla Chips" for "Café Style Tortilla Chips"): grocy's
 * parent product. Edit product shows it under Product Group, since both say what kind of thing it is
 * (sabourinj/Basil#52). It edits [settings] like More settings' fields, so Save sends it only if changed.
 */
@Composable
fun GenericProductPicker(
    productId: Int,
    data: MoreSettingsData,
    settings: ProductMoreSettings,
    onChange: (ProductMoreSettings) -> Unit,
) {
    if (!settings.has(MoreSettings.PARENT)) return
    val generics = MoreSettings.parentChoices(data.products, productId)
    val chosen = settings.id(MoreSettings.PARENT)
    // Its generic product is named even if it isn't one offered now
    val extra = data.products.firstOrNull { it.id == chosen && generics.none { p -> p.id == chosen } }
    MorePicker(
        label = "Generic product",
        options = listOf<Pair<Int?, String>>(null to "None") + (generics + listOfNotNull(extra)).map { it.id to it.name },
        selected = chosen,
        onSelect = { onChange(settings.withId(MoreSettings.PARENT, it)) },
        testTag = "edit_generic_product",
    )
}

/**
 * More settings, folded like Notes and Barcodes, as Basil Web's: the units, the product's own unit
 * conversions, its usual store, amounts, the Behaviour switches and labels. A field the
 * server's product lacks isn't shown. [settings] is as edited; Save sends only what changed. Conversions
 * save at once, apart from Save changes, and [onConversionsChanged] reads them again.
 */
@Composable
fun ProductMoreSettingsSection(
    productId: Int,
    productName: String,
    data: MoreSettingsData?,
    loadError: String?,
    settings: ProductMoreSettings?,
    onChange: (ProductMoreSettings) -> Unit,
    actions: ProductMoreActions,
    onConversionsChanged: () -> Unit,
) {
    var open by remember(productId) { mutableStateOf(false) }
    // The conversion being edited; id 0 is a new one
    var editing by remember(productId) { mutableStateOf<UnitConversion?>(null) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { open = !open }
                .padding(vertical = 8.dp)
                .testTag("edit_more_toggle"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.ExpandMore,
                contentDescription = null,
                modifier = Modifier.rotate(if (open) 0f else -90f),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(6.dp))
            Text("More settings", style = MaterialTheme.typography.titleSmall)
        }
        AnimatedVisibility(visible = open) {
            when {
                data == null && loadError != null -> Text(
                    loadError,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
                data == null || settings == null -> CircularProgressIndicator(modifier = Modifier.size(24.dp).padding(start = 4.dp))
                else -> MoreSettingsFields(
                    productId = productId,
                    productName = productName,
                    data = data,
                    settings = settings,
                    onChange = onChange,
                    onEditConversion = { editing = it },
                )
            }
        }
    }

    val current = editing
    if (current != null && data != null) {
        ProductConversionDialog(
            conversion = current,
            productName = productName,
            data = data,
            onDismiss = { editing = null },
            actions = actions,
            onSaved = {
                editing = null
                onConversionsChanged()
            },
        )
    }
}

@Composable
private fun MoreSettingsFields(
    productId: Int,
    productName: String,
    data: MoreSettingsData,
    settings: ProductMoreSettings,
    onChange: (ProductMoreSettings) -> Unit,
    onEditConversion: (UnitConversion) -> Unit,
) {
    val units = data.units.map { it.id to it.name }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val shownUnits = MoreSettings.UNITS.filter { settings.has(it.first) }
        if (shownUnits.isNotEmpty()) {
            MoreLabel("Units")
            shownUnits.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { (key, label) ->
                        MorePicker(
                            label = label,
                            options = units,
                            selected = settings.id(key),
                            onSelect = { onChange(settings.withId(key, it)) },
                            testTag = "edit_more_$key",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        // The product's own conversions; the ones for every product are in Settings
        Text(
            "Unit conversions for $productName",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val own = MoreSettings.conversionsOf(data.conversions, productId)
        if (own.isEmpty()) {
            Text(
                "None of its own. Conversions for every product still apply.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            own.forEach { c -> ConversionRow(data.conversionText(c)) { onEditConversion(c) } }
        }
        OutlinedButton(
            onClick = { onEditConversion(UnitConversion(0, productId, 0, 0, 0.0)) },
            modifier = Modifier.testTag("edit_more_add_conversion"),
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Add conversion")
        }

        if (data.showsStore()) {
            MoreLabel("Where")
            MorePicker(
                label = "Usual store",
                options = listOf<Pair<Int?, String>>(null to "None") + data.stores.map { it.id to it.name },
                selected = settings.id(MoreSettings.STORE),
                onSelect = { onChange(settings.withId(MoreSettings.STORE, it)) },
                testTag = "edit_more_store",
            )
        }

        val amounts = MoreSettings.AMOUNTS.filter { settings.has(it.first) }
        if (amounts.isNotEmpty()) {
            MoreLabel("Amounts")
            amounts.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { (key, label) ->
                        AmountField(label, key, settings, onChange, Modifier.weight(1f))
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        if (settings.has(MoreSettings.TARE.key)) {
            MoreSwitchRow(MoreSettings.TARE, settings, onChange)
            if (settings.has(MoreSettings.TARE_WEIGHT)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AmountField(MoreSettings.TARE_WEIGHT_LABEL, MoreSettings.TARE_WEIGHT, settings, onChange, Modifier.weight(1f))
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        val switches = MoreSettings.SWITCHES.filter { settings.has(it.key) }
        if (switches.isNotEmpty()) {
            MoreLabel("Behaviour")
            switches.forEach { MoreSwitchRow(it, settings, onChange) }
        }

        if (data.showsLabels()) {
            MoreLabel("Labels")
            MorePicker(
                label = "When it’s bought",
                options = MoreSettings.LABEL_TYPES.map { (k, v) -> k to v },
                selected = settings[MoreSettings.LABEL_TYPE]?.toInt() ?: 0,
                onSelect = { onChange(settings.with(MoreSettings.LABEL_TYPE, it.toDouble())) },
                testTag = "edit_more_label_type",
            )
            if (settings.has(MoreSettings.REPRINT.key)) MoreSwitchRow(MoreSettings.REPRINT, settings, onChange)
        }
    }
}

@Composable
private fun MoreLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
    )
}

/** One of a short list, picked from a menu, as web's select. */
@Composable
private fun <T> MorePicker(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            OutlinedButton(
                onClick = { open = true },
                modifier = Modifier.fillMaxWidth().testTag(testTag),
            ) {
                Text(
                    options.firstOrNull { it.first == selected }?.second ?: "None",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { (value, name) ->
                    DropdownMenuItem(
                        text = { Text(name, fontWeight = if (value == selected) FontWeight.SemiBold else null) },
                        onClick = {
                            open = false
                            onSelect(value)
                        },
                    )
                }
            }
        }
    }
}

/** An amount; blank is none. Text that isn't a number is shown as a mistake and not kept. */
@Composable
private fun AmountField(
    label: String,
    key: String,
    settings: ProductMoreSettings,
    onChange: (ProductMoreSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by remember(key) { mutableStateOf(ProductMoreSettings.amountText(settings[key])) }
    val bad = ProductMoreSettings.parseAmount(text).isFailure
    OutlinedTextField(
        value = text,
        onValueChange = { typed ->
            text = typed
            ProductMoreSettings.parseAmount(typed).onSuccess { onChange(settings.with(key, it)) }
        },
        label = { Text(label) },
        isError = bad,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier.testTag("edit_more_$key"),
    )
}

@Composable
private fun MoreSwitchRow(sw: MoreSwitch, settings: ProductMoreSettings, onChange: (ProductMoreSettings) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(sw.label, style = MaterialTheme.typography.bodyLarge)
            Text(sw.help, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = settings.isOn(sw.key),
            onCheckedChange = { onChange(settings.withSwitch(sw.key, it)) },
            modifier = Modifier.testTag("edit_more_${sw.key}"),
        )
    }
}

@Composable
private fun ConversionRow(text: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("edit_more_conversion_row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Default.SwapHoriz,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * A conversion of the product's own, as Basil Web's: 1 of one unit is so many of another. A new one
 * starts from the unit it's bought in to the one it's kept in. Saved or deleted at once.
 */
@Composable
private fun ProductConversionDialog(
    conversion: UnitConversion,
    productName: String,
    data: MoreSettingsData,
    onDismiss: () -> Unit,
    actions: ProductMoreActions,
    onSaved: () -> Unit,
) {
    val isNew = conversion.id == 0
    val product = data.settings
    var from by remember { mutableStateOf(if (isNew) product.id("qu_id_purchase") ?: product.id("qu_id_stock") else conversion.fromId) }
    var to by remember { mutableStateOf(if (isNew) product.id("qu_id_stock") else conversion.toId) }
    var amount by remember { mutableStateOf(if (isNew) "" else ProductMoreSettings.amountText(conversion.factor)) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val factor = amount.trim().replace(',', '.').toDoubleOrNull()
    val problem = ServerLists.conversionProblem(from, to, factor)
    val units: List<Pair<Int?, String>> = data.units.map { it.id to it.name }
    val run: (suspend () -> Result<Unit>) -> Unit = { call ->
        busy = true
        scope.launch {
            val result = call()
            busy = false
            if (result.isSuccess) onSaved() else error = result.exceptionOrNull()?.message ?: "The server refused the change"
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { if (!busy) confirmDelete = false },
            title = { Text("Delete ${data.conversionText(conversion)}?") },
            text = { Text("It comes off the server; $productName stops converting these units.") },
            confirmButton = {
                TextButton(
                    onClick = { run { actions.deleteConversion(conversion.id) } },
                    enabled = !busy,
                    modifier = Modifier.testTag("edit_more_conversion_delete_confirm"),
                ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }, enabled = !busy) { Text("Cancel") } },
        )
        return
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = {
            EditTitleRow(
                title = if (isNew) "Add conversion" else "Edit conversion",
                subtitle = "Only for $productName",
                deleteDescription = "Delete conversion",
                deleteTag = "edit_more_conversion_delete",
                onDelete = if (isNew) null else ({ confirmDelete = true }),
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (units.isEmpty()) {
                    Text("Add a quantity unit first.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    MorePicker("1 of this unit", units, from, { from = it }, "edit_more_conversion_from")
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("is this many") },
                        placeholder = { Text("6") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth().testTag("edit_more_conversion_factor"),
                    )
                    MorePicker("of this unit", units, to, { to = it }, "edit_more_conversion_to")
                    val shown = error ?: problem?.takeIf { amount.isNotBlank() || from != to }
                    if (shown != null) {
                        Text(shown, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    error = null
                    val fields = MoreSettings.conversionFields(from, to, factor, conversion.productId ?: 0)
                    run { actions.saveConversion(conversion.id.takeIf { it > 0 }, fields) }
                },
                enabled = problem == null && !busy,
                modifier = Modifier.testTag("edit_more_conversion_save"),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") } },
    )
}
