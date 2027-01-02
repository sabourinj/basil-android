package com.basil.grocyscanner.ui.more

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.basil.grocyscanner.data.SecurePrefs
import com.basil.grocyscanner.data.remote.ActAs
import com.basil.grocyscanner.domain.model.InventoryCategoryOption
import com.basil.grocyscanner.domain.model.InventoryLocationOption
import com.basil.grocyscanner.domain.model.RecentFix
import com.basil.grocyscanner.domain.model.RecentProduct
import com.basil.grocyscanner.domain.model.RecentlyAdded
import com.basil.grocyscanner.ui.components.DeleteProductPrompt
import com.basil.grocyscanner.ui.components.rememberBasilMessage
import com.basil.grocyscanner.ui.productImageUrl
import com.basil.grocyscanner.ui.scan.rememberProductPhotoCapture
import com.basil.grocyscanner.ui.scan.rememberProductPhotoPick
import com.basil.grocyscanner.work.ProductPictureWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Activity's To review, as Basil Web's has it: the products made since someone last looked them over,
 * newest first, each with its brand, group and location and when, who and how it was made (never a parent:
 * the server leaves them out). Tapping one opens its name, brand, group, location and picture in place;
 * saving takes it off the list. Tick some and Dismiss them, or Dismiss with none ticked for all of them:
 * either way they come off the list for everyone, in every app. Each row's Delete deletes the product, after
 * Edit product's warning, which starts with what's in stock ([deleteWarning] reads it). Produce from the
 * produce picker never waits: the server leaves out a product with a PLU barcode.
 * With [off] (the server has an Open Food Facts account), the fix card has Share with Open Food Facts.
 */
@Composable
fun RecentScreen(
    state: RecentUiState,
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
    // Activity's filter chips, in place of the heading (none on a server before 0.8.32: To review alone)
    top: (@Composable () -> Unit)? = null,
    // Share with Open Food Facts (Basil Server's off_contribute); null hides it
    off: OffShareActions? = null,
    // Delete: the warning for a product (read from the server), and deleting it; null hides it
    deleteWarning: (suspend (RecentProduct) -> String)? = null,
    onDelete: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var deleting by remember { mutableStateOf<RecentProduct?>(null) }
    val showMessage = rememberBasilMessage()
    var sharing by remember { mutableStateOf<RecentProduct?>(null) }
    // Not this one, this visit: the button goes (the dialog says so on the next visit)
    var declined by remember { mutableStateOf(emptySet<Int>()) }
    val groupName: (Int) -> String? = { id -> groups.firstOrNull { it.id == id.toString() }?.name }
    val locationName: (Int) -> String? = { id -> locations.firstOrNull { it.id == id.toString() }?.name }
    var confirmAll by remember { mutableStateOf(false) }
    val items = state.items
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("recent"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (top != null) item(key = "top") { top() } else item(key = "head") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.NewReleases, contentDescription = null)
                Text("To review", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (state.loaded) {
                    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Text("${items.size}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 9.dp, vertical = 1.dp))
                    }
                }
            }
        }
        if (items.isNotEmpty()) item(key = "bar") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = false,
                    onClick = onPickAll,
                    label = { Text(if (state.picked.size == items.size) "Select none" else "Select all") },
                    leadingIcon = { Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("recent_pick_all"),
                )
                Spacer(Modifier.weight(1f))
                // Dismiss sits at the end of its row: the ones ticked, or with none ticked all of them, after asking
                val some = state.picked.size
                FilterChip(
                    selected = some > 0,
                    onClick = { if (some > 0) onFine(state.picked.toList()) else confirmAll = true },
                    label = { Text(if (some > 0) "Dismiss ($some)" else "Dismiss") },
                    leadingIcon = { Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("recent_dismiss"),
                )
            }
        }
        when {
            !state.loaded && state.error != null -> item(key = "error") { MoreErrorCard(state.error, onRetry) }
            !state.loaded -> item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            items.isEmpty() -> item(key = "empty") {
                MoreEmpty(Icons.Default.CheckCircle, "All caught up", "New products show up here until someone looks them over.")
            }
            else -> items(items, key = { it.id }) { product ->
                val fix = state.fix?.takeIf { it.productId == product.id }
                if (fix != null) {
                    RecentFixCard(product, fix, groups, locations, onEditFix, onCancelFix, onSaveFix,
                        onShareOff = if (off != null && product.id !in declined) ({ sharing = product }) else null)
                } else {
                    RecentRow(
                        product = product,
                        picked = product.id in state.picked,
                        details = RecentlyAdded.details(product, groupName, locationName),
                        origin = RecentlyAdded.origin(product),
                        onPick = { onPick(product.id) },
                        onFix = { onFix(product.id) },
                        onDelete = if (onDelete != null && deleteWarning != null) ({ deleting = product }) else null,
                    )
                }
            }
        }
    }
    val shared = sharing
    if (shared != null && off != null) {
        OffShareDialog(shared, off) { said, wasDeclined ->
            sharing = null
            if (wasDeclined) declined = declined + shared.id
            if (said != null) showMessage(said, said.startsWith("Sent, but"))
        }
    }
    val doomed = deleting
    if (doomed != null && onDelete != null && deleteWarning != null) {
        // What goes with it, read once the prompt opens (null while reading: Delete waits)
        var warning by remember(doomed.id) { mutableStateOf<String?>(null) }
        LaunchedEffect(doomed.id) { warning = deleteWarning(doomed) }
        DeleteProductPrompt(
            productName = doomed.name,
            message = warning,
            onConfirm = { deleting = null; onDelete(doomed.id) },
            onCancel = { deleting = null },
        )
    }
    if (confirmAll) {
        val ids = items.map { it.id }
        val one = items.singleOrNull()
        AlertDialog(
            onDismissRequest = { confirmAll = false },
            icon = { Icon(Icons.Default.CheckCircle, contentDescription = null) },
            title = { Text(if (one != null) "Dismiss ${one.name}?" else "Dismiss all ${ids.size}?") },
            text = { Text(if (one != null) "It comes off To review for everyone." else "They come off To review for everyone.") },
            confirmButton = {
                Button(onClick = { confirmAll = false; onFine(ids) }, modifier = Modifier.testTag("recent_dismiss_ok")) {
                    Text("Dismiss")
                }
            },
            dismissButton = { TextButton(onClick = { confirmAll = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun RecentCard(highlight: Boolean, content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) { content() }
}

@Composable
private fun RecentRow(
    product: RecentProduct,
    picked: Boolean,
    details: String,
    origin: String,
    onPick: () -> Unit,
    onFix: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    RecentCard(highlight = picked) {
        Row(
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 8.dp).testTag("recent_item_${product.id}"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = picked, onCheckedChange = { onPick() }, modifier = Modifier.testTag("recent_pick_${product.id}"))
            // Tapping the product opens its fix
            Row(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .clickable(onClickLabel = "Fix") { onFix() }
                    .padding(end = 12.dp, top = 2.dp, bottom = 2.dp)
                    .testTag("recent_fix_${product.id}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RecentThumb(product.name, product.pictureFileName, null, 52.dp)
                Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(product.name, style = MaterialTheme.typography.titleMedium)
                    Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (origin.isNotEmpty()) {
                        Text(origin, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                    }
                }
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete, modifier = Modifier.testTag("recent_delete_${product.id}")) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete ${product.name}", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

/** The product's picture, or a new one not yet sent, or its initials as Basil Web shows a product with none. */
@Composable
private fun RecentThumb(name: String, pictureFileName: String?, picture: ByteArray?, size: Dp) {
    val context = LocalContext.current
    val url = if (LocalInspectionMode.current) null else productImageUrl(context, pictureFileName)
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier.size(size).clip(shape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        when {
            picture != null -> AsyncImage(model = picture, contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            url != null -> {
                val token = SecurePrefs.get(context).getString("API_TOKEN", "") ?: ""
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(url)
                        .addHeader("GROCY-API-KEY", token)
                        .apply { ActAs.headerFor(token)?.let { addHeader(ActAs.HEADER, it) } }
                        .crossfade(true)
                        .build(),
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
            }
            else -> Text(
                name.split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1) }.uppercase(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecentFixCard(
    product: RecentProduct,
    fix: RecentFix,
    groups: List<InventoryCategoryOption>,
    locations: List<InventoryLocationOption>,
    onEdit: ((RecentFix) -> RecentFix) -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    onShareOff: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val showMessage = rememberBasilMessage()
    val currentOnEdit by rememberUpdatedState(onEdit)
    // A photo taken or chosen arrives as a file: shrunk like product pictures, then the file goes
    val fromFile: (String) -> Unit = { path ->
        scope.launch {
            val jpeg = withContext(Dispatchers.IO) {
                val file = java.io.File(path)
                runCatching { ProductPictureWorker.shrink(file.readBytes()) }.getOrNull().also { file.delete() }
            }
            if (jpeg != null) currentOnEdit { it.copy(picture = jpeg) } else showMessage("Couldn't read that picture", true)
        }
    }
    val takePhoto = rememberProductPhotoCapture(productId = product.id, productName = product.name, onPhotoTaken = fromFile, announce = false)
    val choosePhoto = rememberProductPhotoPick(productId = product.id, productName = product.name, onPhotoTaken = fromFile, announce = false)
    var choosing by remember { mutableStateOf(false) }
    RecentCard(highlight = true) {
        Column(modifier = Modifier.padding(16.dp).testTag("recent_fix"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(modifier = Modifier.clickable(onClickLabel = "Change picture") { choosing = true }.testTag("recent_fix_picture")) {
                    RecentThumb(product.name, product.pictureFileName, fix.picture, 72.dp)
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 4.dp).size(28.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(15.dp)) }
                    }
                    DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                        DropdownMenuItem(
                            text = { Text("Take photo") },
                            leadingIcon = { Icon(Icons.Default.PhotoCamera, contentDescription = null) },
                            onClick = { choosing = false; takePhoto() },
                        )
                        DropdownMenuItem(
                            text = { Text("Choose picture") },
                            leadingIcon = { Icon(Icons.Default.Image, contentDescription = null) },
                            onClick = { choosing = false; choosePhoto() },
                        )
                    }
                }
                Column {
                    Text(product.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(RecentlyAdded.origin(product), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            OutlinedTextField(
                value = fix.name,
                onValueChange = { v -> onEdit { it.copy(name = v.take(120)) } },
                label = { Text("Item name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("recent_fix_name"),
            )
            OutlinedTextField(
                value = fix.brand,
                onValueChange = { v -> onEdit { it.copy(brand = v.take(80)) } },
                label = { Text("Brand") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("recent_fix_brand"),
            )
            Choice(
                label = "Product group",
                options = listOf<Pair<Int?, String>>(null to "Ungrouped") + groups.mapNotNull { g -> g.id.toIntOrNull()?.let { it to g.name } },
                value = fix.productGroupId,
                onPick = { id -> onEdit { it.copy(productGroupId = id) } },
                tag = "recent_fix_group",
            )
            Choice(
                label = "Default location",
                options = locations.mapNotNull { l -> l.id.toIntOrNull()?.let { it to l.name } },
                value = fix.locationId,
                onPick = { id -> onEdit { it.copy(locationId = id) } },
                tag = "recent_fix_location",
            )
            if (onShareOff != null) {
                OutlinedButton(onClick = onShareOff, modifier = Modifier.fillMaxWidth().testTag("recent_fix_off")) {
                    Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Share with Open Food Facts")
                }
            }
            Text("Saving takes it off the list.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).testTag("recent_fix_cancel")) { Text("Cancel") }
                Button(onClick = onSave, modifier = Modifier.weight(1f).testTag("recent_fix_save")) { Text("Save") }
            }
        }
    }
}

/** A field that picks one of [options] (id to name) from a dropdown. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Choice(label: String, options: List<Pair<Int?, String>>, value: Int?, onPick: (Int?) -> Unit, tag: String) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
        OutlinedTextField(
            value = options.firstOrNull { it.first == value }?.second ?: "",
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable).testTag(tag),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (id, name) ->
                DropdownMenuItem(text = { Text(name) }, onClick = { open = false; onPick(id) })
            }
        }
    }
}
