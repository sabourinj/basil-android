package com.basil.grocyscanner.ui.more

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.basil.grocyscanner.data.remote.OffSentDto
import com.basil.grocyscanner.domain.model.OffBarcode
import com.basil.grocyscanner.domain.model.OffPreview
import com.basil.grocyscanner.domain.model.OffSend
import com.basil.grocyscanner.domain.model.OffShare
import com.basil.grocyscanner.domain.model.RecentProduct
import com.basil.grocyscanner.ui.components.rememberBasilMessage
import com.basil.grocyscanner.ui.scan.rememberProductPhotoCapture
import com.basil.grocyscanner.work.ProductPictureWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What Share with Open Food Facts asks Basil Server (feature "off_contribute"). */
interface OffShareActions {
    suspend fun preview(productId: Int): Result<OffPreview>
    suspend fun send(productId: Int, send: OffSend): Result<OffSentDto>
    suspend fun decline(productId: Int, barcode: String): Result<Unit>
    // The product's own picture, as the server has it, to start the front photo from
    suspend fun picture(fileName: String): Result<ByteArray>
}

/**
 * Share with Open Food Facts, from To review's fix card, as Basil Web has it: what OFF has for the barcode
 * and what it lacks, the missing fields as printed on the package (started from Basil's), a front photo taken
 * now (required) and the ingredients and nutrition photos OFF lacks, and the person's word that they took the
 * photos and read the details off the package. The front photo starts as the product's own picture, when it
 * has one big enough for OFF, and can be retaken. Not this one stops the offer. Neither marks it looked over.
 * [onDone] gets what to tell the person, or null for nothing (Cancel).
 */
@Composable
fun OffShareDialog(product: RecentProduct, actions: OffShareActions, onDone: (message: String?, declined: Boolean) -> Unit) {
    val scope = rememberCoroutineScope()
    val showMessage = rememberBasilMessage()
    val uri = LocalUriHandler.current
    var preview by remember { mutableStateOf<OffPreview?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var barcode by remember { mutableStateOf<OffBarcode?>(null) }
    var fields by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var photos by remember { mutableStateOf<Map<String, ByteArray>>(emptyMap()) }
    var confirmed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    // Which tile the camera is taking
    var target by remember { mutableStateOf("front") }
    // The front photo is the product's picture, not one taken now
    var frontIsPicture by remember { mutableStateOf(false) }

    fun choose(p: OffPreview, b: OffBarcode) {
        barcode = b
        fields = OffShare.startFields(p, b)
    }
    LaunchedEffect(product.id) {
        actions.preview(product.id)
            .onSuccess { p -> preview = p; OffShare.first(p)?.let { choose(p, it) } }
            .onFailure { e -> error = e.message ?: "Couldn't ask Open Food Facts" }
    }
    LaunchedEffect(product.pictureFileName) {
        val name = product.pictureFileName ?: return@LaunchedEffect
        val jpeg = actions.picture(name).getOrNull()?.let { bytes ->
            withContext(Dispatchers.Default) { ProductPictureWorker.shrink(bytes, 1600) }
        }?.takeIf { jpegSize(it).let { (w, h) -> OffShare.fitsOff(w, h) } }
        // A photo taken meanwhile stays
        if (jpeg != null && "front" !in photos) {
            photos = photos + ("front" to jpeg)
            frontIsPicture = true
        }
    }
    val takePhoto = rememberProductPhotoCapture(productId = product.id, productName = product.name, announce = false, onPhotoTaken = { path ->
        val slot = target
        scope.launch {
            val jpeg = withContext(Dispatchers.IO) {
                val file = java.io.File(path)
                runCatching { ProductPictureWorker.shrink(file.readBytes(), 1600) }.getOrNull().also { file.delete() }
            }
            if (jpeg != null) {
                photos = photos + (slot to jpeg)
                if (slot == "front") frontIsPicture = false
            } else showMessage("Couldn't read that photo", true)
        }
    })

    val b = barcode
    val send = b?.let { OffSend(it.barcode, fields, photos, confirmed) }
    val canSend = b != null && !busy && b.reachable && !OffShare.complete(b) && OffShare.ready(b, send!!)
    val open = b != null && b.reachable && !OffShare.complete(b)

    AlertDialog(
        onDismissRequest = { if (!busy) onDone(null, false) },
        title = { Text("Share with Open Food Facts") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).testTag("off_share"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val p = preview
                when {
                    error != null -> Text(error!!)
                    p == null -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    p.barcodes.isEmpty() -> Text("${product.name} has no barcode Open Food Facts could know. Only products with a barcode from the package can be shared.")
                    b != null -> {
                        if (p.barcodes.size > 1) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                p.barcodes.forEach { x ->
                                    FilterChip(selected = x.barcode == b.barcode, onClick = { choose(p, x) }, label = { Text(x.barcode) })
                                }
                            }
                        }
                        when {
                            !b.reachable -> Text("Open Food Facts couldn't be asked about ${b.barcode}: ${b.error ?: "no answer"}. Try again later.")
                            else -> Text(OffShare.intro(b))
                        }
                        if (open) {
                            OffShare.history(b)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            if (b.missingFields.isNotEmpty()) {
                                Text("As printed on the package", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                OffShare.FIELDS.filter { it.first in b.missingFields }.forEach { (id, label) ->
                                    OutlinedTextField(
                                        value = fields[id].orEmpty(),
                                        onValueChange = { v -> fields = fields + (id to v.take(200)) },
                                        label = { Text(label) },
                                        placeholder = if (id == "quantity") ({ Text("With its unit, e.g. 500 g") }) else null,
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("off_field_$id"),
                                    )
                                }
                            }
                            Text(
                                "Photos of the package, taken now" + if ("front" in b.missingImages) "" else ". Open Food Facts keeps its own front photo",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OffShare.photosShown(b).forEach { (id, label) ->
                                    PhotoTile(
                                        label = label + if (id == "front") " *" else "",
                                        photo = photos[id],
                                        modifier = Modifier.weight(1f).testTag("off_photo_$id"),
                                        onClick = { target = id; takePhoto() },
                                    )
                                }
                            }
                            if (frontIsPicture) {
                                Text(OffShare.PICTURE_NOTE, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("I took these photos and read these details off the package.", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "They're shared under Open Food Facts' open licences. Terms",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.clickable { uri.openUri(OffShare.TERMS) },
                                    )
                                }
                                Switch(checked = confirmed, onCheckedChange = { confirmed = it }, modifier = Modifier.testTag("off_confirm"))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (open) {
                Button(
                    enabled = canSend,
                    onClick = {
                        busy = true
                        scope.launch {
                            actions.send(product.id, send!!)
                                .onSuccess { r -> onDone(OffShare.sentText(product.name, r), false) }
                                .onFailure { e -> busy = false; showMessage(e.message ?: "Couldn't send it", true) }
                        }
                    },
                    modifier = Modifier.testTag("off_send"),
                ) { if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Send") }
            } else {
                TextButton(onClick = { onDone(null, false) }) { Text("Close") }
            }
        },
        dismissButton = if (open) {
            {
                Row {
                    TextButton(
                        enabled = !busy,
                        onClick = {
                            busy = true
                            scope.launch {
                                actions.decline(product.id, b!!.barcode)
                                    .onSuccess { onDone("${product.name} won't be offered to Open Food Facts again", true) }
                                    .onFailure { e -> busy = false; showMessage(e.message ?: "Couldn't save that", true) }
                            }
                        },
                        modifier = Modifier.testTag("off_decline"),
                    ) { Text("Not this one") }
                    TextButton(enabled = !busy, onClick = { onDone(null, false) }) { Text("Cancel") }
                }
            }
        } else null,
    )
}

/** A JPEG's width and height, read without decoding it. */
private fun jpegSize(bytes: ByteArray): Pair<Int, Int> {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    return bounds.outWidth to bounds.outHeight
}

/** A photo to take: the camera icon and its label, or the photo once taken (tap again to retake). */
@Composable
private fun PhotoTile(label: String, photo: ByteArray?, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.5.dp, if (photo != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = modifier.aspectRatio(1f).heightIn(min = 72.dp).clip(shape).clickable(onClickLabel = if (photo != null) "Retake" else "Take photo") { onClick() },
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (photo != null) {
                AsyncImage(model = photo, contentDescription = label, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            } else {
                Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.padding(bottom = 18.dp))
            }
            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp)) {
                Text(label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp))
            }
        }
    }
}
