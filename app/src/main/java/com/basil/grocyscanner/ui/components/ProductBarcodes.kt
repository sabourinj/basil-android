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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.domain.model.BarcodeEdit
import com.basil.grocyscanner.domain.model.ProductBarcode
import com.basil.grocyscanner.domain.model.ProductBarcodeData
import com.basil.grocyscanner.domain.model.barcodeProblem
import com.basil.grocyscanner.domain.model.barcodeSubtitle
import com.basil.grocyscanner.ui.CameraScanning
import com.basil.grocyscanner.ui.PromptDialog
import com.basil.grocyscanner.ui.rememberCameraScanner
import kotlinx.coroutines.launch

/** How Edit product's Barcodes section reads and changes the server's barcodes. */
class ProductBarcodeActions(
    val load: suspend () -> Result<ProductBarcodeData>,
    val save: suspend (productId: Int, id: Int?, edit: BarcodeEdit) -> Result<Unit>,
    val delete: suspend (id: Int) -> Result<Unit>,
)

/**
 * A collapsible "Barcodes · n" section: one row per barcode of [productId]; a row opens it
 * to change or delete, and Add barcode adds another. Changes save straight away.
 */
@Composable
fun ProductBarcodesSection(productId: Int, actions: ProductBarcodeActions) {
    val scope = rememberCoroutineScope()
    var data by remember(productId) { mutableStateOf<ProductBarcodeData?>(null) }
    var loadError by remember(productId) { mutableStateOf<String?>(null) }
    var open by remember(productId) { mutableStateOf(false) }
    // The row being edited; a ProductBarcode with id 0 is a new one
    var editing by remember(productId) { mutableStateOf<ProductBarcode?>(null) }
    var reload by remember { mutableStateOf(0) }

    LaunchedEffect(productId, reload) {
        actions.load()
            .onSuccess { data = it; loadError = null }
            .onFailure { loadError = it.message ?: "Couldn't load the barcodes" }
    }
    val mine = data?.barcodes.orEmpty().filter { it.productId == productId }.sortedBy { it.id }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { open = !open }
                .padding(vertical = 8.dp)
                .testTag("edit_barcodes_toggle"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.ExpandMore,
                contentDescription = null,
                modifier = Modifier.rotate(if (open) 0f else -90f),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(6.dp))
            Text("Barcodes", style = MaterialTheme.typography.titleSmall)
            if (mine.isNotEmpty()) {
                Text(
                    " · ${mine.size}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        AnimatedVisibility(visible = open) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    data == null && loadError != null -> Text(
                        loadError.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    data == null -> CircularProgressIndicator(modifier = Modifier.size(24.dp).padding(start = 4.dp))
                    mine.isEmpty() -> Text(
                        "No barcodes yet. Add one to scan it straight to this product.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    else -> mine.forEach { b ->
                        BarcodeRow(b, barcodeSubtitle(b, data?.units.orEmpty())) { editing = b }
                    }
                }
                OutlinedButton(
                    onClick = { editing = ProductBarcode(id = 0, productId = productId, barcode = "") },
                    enabled = data != null,
                    modifier = Modifier.testTag("edit_barcode_add"),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add barcode")
                }
            }
        }
    }

    val current = editing
    val known = data
    if (current != null && known != null) {
        BarcodeDialog(
            barcode = current,
            data = known,
            onDismiss = { editing = null },
            onSave = { edit, done ->
                scope.launch {
                    val id = current.id.takeIf { it > 0 }
                    val result = actions.save(productId, id, edit)
                    done(result.exceptionOrNull()?.message)
                    if (result.isSuccess) {
                        editing = null
                        reload++
                    }
                }
            },
            onDelete = { done ->
                scope.launch {
                    val result = actions.delete(current.id)
                    done(result.exceptionOrNull()?.message)
                    if (result.isSuccess) {
                        editing = null
                        reload++
                    }
                }
            },
        )
    }
}

@Composable
private fun BarcodeRow(barcode: ProductBarcode, subtitle: String?, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("edit_barcode_row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Default.QrCode,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(barcode.barcode, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * Adds or changes one barcode. [onSave] and [onDelete] report back through their callback:
 * an error message keeps the dialog open with it; null means it worked.
 */
@Composable
private fun BarcodeDialog(
    barcode: ProductBarcode,
    data: ProductBarcodeData,
    onDismiss: () -> Unit,
    onSave: (BarcodeEdit, (String?) -> Unit) -> Unit,
    onDelete: ((String?) -> Unit) -> Unit,
) {
    val isNew = barcode.id == 0
    var code by remember { mutableStateOf(barcode.barcode) }
    var amount by remember {
        mutableStateOf(barcode.amount?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }.orEmpty())
    }
    var unitId by remember { mutableStateOf(barcode.unitId) }
    var note by remember { mutableStateOf(barcode.note) }
    var autoPrint by remember { mutableStateOf(barcode.autoPrint) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var unitMenu by remember { mutableStateOf(false) }
    val scan = rememberCameraScanner(onScan = { code = it.trim() })
    val context = LocalContext.current
    val canScan = remember { CameraScanning.hasCamera(context) }
    val finished: (String?) -> Unit = { message -> busy = false; error = message }

    PromptDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        padding = 20.dp,
        highlight = if (confirmDelete) MaterialTheme.colorScheme.error else null,
        top = {
            if (confirmDelete) {
                Text(
                    "Delete barcode ${barcode.barcode}?",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Scanning it won't find this product any more.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Text(
                    if (isNew) "Add barcode" else "Edit barcode",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it; error = null },
                    label = { Text("Barcode") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    trailingIcon = if (canScan) {
                        {
                            IconButton(onClick = scan) {
                                Icon(
                                    Icons.Default.QrCodeScanner,
                                    contentDescription = "Scan the barcode",
                                    tint = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth().testTag("barcode_code"),
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it.filter { c -> c.isDigit() || c == '.' || c == ',' } },
                        label = { Text("One scan is") },
                        placeholder = { Text("1") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        val unitName = unitId?.let { id -> data.units.firstOrNull { it.id == id }?.name } ?: "Stock unit"
                        OutlinedButton(
                            onClick = { unitMenu = true },
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(52.dp),
                        ) {
                            Text(unitName, maxLines = 1, modifier = Modifier.weight(1f))
                            Icon(Icons.Default.ExpandMore, contentDescription = "Unit")
                        }
                        DropdownMenu(expanded = unitMenu, onDismissRequest = { unitMenu = false }) {
                            DropdownMenuItem(text = { Text("Stock unit") }, onClick = { unitId = null; unitMenu = false })
                            data.units.forEach { unit ->
                                DropdownMenuItem(text = { Text(unit.name) }, onClick = { unitId = unit.id; unitMenu = false })
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note") },
                    placeholder = { Text("6-pack") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { autoPrint = !autoPrint }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto print label", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Scanning it prints the product's label",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = autoPrint, onCheckedChange = { autoPrint = it })
                }
                if (!isNew) {
                    TextButton(
                        onClick = { confirmDelete = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Delete barcode")
                    }
                }
            }
            error?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
        },
        bottom = { sideBySide ->
            if (!sideBySide) Spacer(Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = { if (confirmDelete) confirmDelete = false else onDismiss() },
                    enabled = !busy,
                    modifier = Modifier.weight(1f).height(48.dp),
                ) { Text("Cancel") }
                Button(
                    onClick = {
                        if (confirmDelete) {
                            busy = true
                            onDelete(finished)
                            return@Button
                        }
                        val problem = barcodeProblem(code, barcode.productId, barcode.id.takeIf { it > 0 }, data)
                        if (problem != null) {
                            error = problem
                            return@Button
                        }
                        busy = true
                        onSave(
                            BarcodeEdit(
                                barcode = code.trim(),
                                amount = amount.replace(',', '.').toDoubleOrNull(),
                                unitId = unitId,
                                note = note.trim(),
                                autoPrint = autoPrint,
                            ),
                            finished,
                        )
                    },
                    enabled = !busy,
                    colors = if (confirmDelete) {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        )
                    } else {
                        ButtonDefaults.buttonColors()
                    },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("barcode_save"),
                ) { Text(if (confirmDelete) "Delete" else "Save") }
            }
        },
    )
}
