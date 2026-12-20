package com.basil.grocyscanner.ui.more

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.domain.model.ItemCodeChange
import com.basil.grocyscanner.domain.model.ItemLabels
import com.basil.grocyscanner.ui.CameraScanning
import com.basil.grocyscanner.ui.components.ActionPill
import com.basil.grocyscanner.ui.rememberCameraScanner

/** What the item sheet's label section can do; null actions don't show. */
class ItemLabelActions(
    // Print label: only with the label printer turned on
    val onPrint: (() -> Unit)?,
    // Changing its code: Use a sticker, Give it a number, Remove code; null for a user with View
    val onChange: ((change: ItemCodeChange, onDone: () -> Unit, onError: ((String) -> Unit)?) -> Unit)?,
    // Its entity numbers items, so one without a code can take the next number
    val canNumber: Boolean,
    val isPrinting: Boolean,
    val isSaving: Boolean,
    // Offline these need the server: they show dimmed, and say so when tapped
    val online: Boolean,
)

/**
 * An item's label (Basil Server's item_labels): its code, as a sticker or its entity's number,
 * and Print label, Use a sticker, Give it a number and Remove code.
 */
@Composable
fun ItemLabelSection(code: String?, actions: ItemLabelActions) {
    var stickerOpen by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth().testTag("entity_item_label"),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.QrCode2, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Label code", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        code ?: "None yet",
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = if (code != null) FontFamily.Monospace else null,
                        color = if (code != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("entity_item_code"),
                    )
                }
            }
            val pills = buildList<@Composable (Modifier) -> Unit> {
                actions.onPrint?.let { print ->
                    add { m -> ActionPill("Print label", Icons.Default.Print, print, m.testTag("entity_item_print"), busy = actions.isPrinting) }
                }
                actions.onChange?.let { change ->
                    add { m -> ActionPill("Use a sticker", Icons.Default.Sell, { stickerOpen = true }, m.testTag("entity_item_sticker"), enabled = !actions.isSaving) }
                    if (code == null && actions.canNumber) {
                        add { m ->
                            ActionPill(
                                "Give it a number", Icons.Default.Numbers,
                                { change(ItemCodeChange.Number, {}, null) },
                                m.testTag("entity_item_number"), enabled = !actions.isSaving,
                            )
                        }
                    }
                    if (code != null) {
                        add { m -> ActionPill("Remove code", Icons.Default.LinkOff, { confirmRemove = true }, m.testTag("entity_item_uncode"), enabled = !actions.isSaving) }
                    }
                }
            }
            pills.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.alpha(if (actions.online) 1f else 0.5f)) {
                    row.forEach { pill -> pill(Modifier.weight(1f).height(44.dp)) }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }

    val change = actions.onChange
    if (stickerOpen && change != null) {
        StickerDialog(
            current = code,
            isSaving = actions.isSaving,
            onSave = { typed, onError -> change(ItemCodeChange.Sticker(typed), { stickerOpen = false }, onError) },
            onDismiss = { stickerOpen = false },
        )
    }
    if (confirmRemove && change != null && code != null) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            icon = { Icon(Icons.Default.LinkOff, contentDescription = null) },
            title = { Text("Remove its code?") },
            text = { Text("Its label, $code, won't find it any more, and the code is free for another item.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmRemove = false
                        change(ItemCodeChange.Remove, {}, null)
                    },
                    modifier = Modifier.testTag("entity_item_uncode_confirm"),
                ) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel") } },
        )
    }
}

/** Use a sticker: a pre-printed label's code, scanned with the camera or typed. */
@Composable
private fun StickerDialog(
    current: String?,
    isSaving: Boolean,
    onSave: (code: String, onError: (String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    var typed by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val hasCamera = remember { CameraScanning.hasCamera(context) }
    fun save(code: String) {
        error = ItemLabels.stickerProblem(code)
        if (error == null) onSave(code.trim()) { error = it }
    }
    val openScanner = rememberCameraScanner(onScan = { code ->
        typed = code.trim()
        save(code)
    })
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Sell, contentDescription = null) },
        title = { Text("Use a sticker") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (current != null) "Its code is $current. A sticker's code takes its place." else "Scan the sticker's code, or type it.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it.take(64); error = null },
                    label = { Text("Code") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    trailingIcon = if (hasCamera) ({
                        IconButton(onClick = openScanner, modifier = Modifier.testTag("entity_item_sticker_scan")) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan the sticker", tint = MaterialTheme.colorScheme.secondary)
                        }
                    }) else null,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { save(typed) }),
                    modifier = Modifier.fillMaxWidth().testTag("entity_item_sticker_code"),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { save(typed) }, enabled = !isSaving && typed.isNotBlank(), modifier = Modifier.testTag("entity_item_sticker_save")) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
