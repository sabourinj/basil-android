package com.basil.grocyscanner.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.ScanAudit
import com.basil.grocyscanner.domain.model.ScanAuditResult
import com.basil.grocyscanner.domain.model.UnexpectedScan
import com.basil.grocyscanner.ui.ScanAuditUiState
import com.basil.grocyscanner.ui.ScanSounds
import com.basil.grocyscanner.viewmodel.ScanSound

/**
 * The scan audit: what's in stock is listed, and each barcode scanned ticks its row off.
 * A scan that isn't on the list can be bought in on the spot. Finishing reviews every row
 * never found, removed (after unticking anything that's there after all) like the swipe
 * audit's gone pile.
 */
@Composable
fun ScanAuditScreen(
    state: ScanAuditUiState,
    onFound: (itemId: String) -> Unit,
    onUnfind: (itemId: String) -> Unit,
    onAdd: (UnexpectedScan) -> Unit,
    onReview: (Boolean) -> Unit,
    onToggle: (itemId: String) -> Unit,
    onToggleAll: () -> Unit,
    onApply: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    // The camera, on a device that scans with it; null with a hardware scanner
    onCamera: (() -> Unit)? = null,
    soundEnabled: Boolean = true,
    vibrationEnabled: Boolean = true,
) {
    val session = state.session ?: return
    BackHandler(enabled = session.reviewing && state.outcome == null) { onReview(false) }

    // Every scan answers out loud, so the shelves can be worked without watching the screen
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val sounds = remember { ScanSounds(context.applicationContext) }
    DisposableEffect(Unit) { onDispose { sounds.release() } }
    LaunchedEffect(session.scans) {
        if (session.scans == 0) return@LaunchedEffect
        val last = session.last ?: return@LaunchedEffect
        if (vibrationEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (soundEnabled) {
            when (last) {
                is ScanAuditResult.Found -> sounds.play(ScanSound.PRINTED)
                is ScanAuditResult.AlreadyFound -> sounds.play(ScanSound.UNDONE)
                is ScanAuditResult.Unexpected -> sounds.play(ScanSound.ERROR)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            val outcome = state.outcome
            when {
                outcome != null -> DoneView(
                    icon = if (outcome.failed.isEmpty()) Icons.Default.CheckCircle else Icons.Default.Close,
                    title = if (outcome.removed == 1) "Removed 1 item from stock" else "Removed ${outcome.removed} items from stock",
                    body = if (outcome.failed.isEmpty()) {
                        "Your stock now matches the shelves. ${session.foundCount} found by scanning."
                    } else {
                        "These didn't go through: ${outcome.failed.joinToString()}. Check them in Stock."
                    },
                    onDone = onClose,
                )
                session.expected.isEmpty() && session.unexpected.isEmpty() -> DoneView(
                    icon = Icons.Default.Inventory2,
                    title = "Nothing to audit",
                    body = state.scope?.let { "Nothing is in stock in $it." } ?: "Nothing is in stock yet.",
                    onDone = onClose,
                )
                session.reviewing && session.remaining.isEmpty() -> DoneView(
                    icon = Icons.Default.CheckCircle,
                    title = "All ${session.expected.size} found",
                    body = "Every row was scanned, so stock already matches the shelves.",
                    onDone = onClose,
                )
                session.reviewing -> AuditReview(
                    intro = "You didn't scan these. Untick anything that's actually still there.",
                    items = session.remaining,
                    excluded = session.excluded,
                    isApplying = state.isApplying,
                    onToggle = onToggle,
                    backLabel = "Keep scanning",
                    onBack = { onReview(false) },
                    onApply = onApply,
                    onToggleAll = onToggleAll,
                )
                else -> ScanningView(
                    session = session,
                    auditScope = state.scope,
                    onFound = onFound,
                    onUnfind = onUnfind,
                    onAdd = onAdd,
                    onFinish = { onReview(true) },
                    onCamera = onCamera,
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.ScanningView(
    session: ScanAudit,
    auditScope: String?,
    onFound: (String) -> Unit,
    onUnfind: (String) -> Unit,
    onAdd: (UnexpectedScan) -> Unit,
    onFinish: () -> Unit,
    onCamera: (() -> Unit)?,
) {
    val remaining = session.remaining
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "${session.foundCount} of ${session.expected.size} found",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                auditScope ?: "All stock",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onCamera != null) {
            IconButton(onClick = onCamera, modifier = Modifier.testTag("scan_audit_camera")) {
                Icon(Icons.Default.PhotoCamera, contentDescription = "Scan with the camera")
            }
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    LinearProgressIndicator(
        progress = { session.foundCount.toFloat() / session.expected.size.coerceAtLeast(1) },
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(50)),
        drawStopIndicator = {},
    )
    Spacer(modifier = Modifier.height(12.dp))

    LastScan(session.last, onUnfind = onUnfind, onAdd = onAdd)

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 8.dp),
    ) {
        if (remaining.isNotEmpty()) {
            item(key = "h_left") { SectionHeader("To find · ${remaining.size}") }
            items(remaining, key = { "l_" + it.id }) { item ->
                ItemRow(
                    item = item,
                    tag = "scan_audit_left",
                    action = {
                        // A leftover or anything else without a barcode is ticked off by hand
                        IconButton(onClick = { onFound(item.id) }) {
                            Icon(Icons.Default.Check, contentDescription = "Found ${item.name}")
                        }
                    },
                )
            }
        } else if (session.expected.isNotEmpty()) {
            item(key = "h_all") { SectionHeader("Everything on the list is found") }
        }
        if (session.unexpected.isNotEmpty()) {
            item(key = "h_extra") { SectionHeader("Not on the list · ${session.unexpected.size}") }
            items(session.unexpected, key = { "u_" + it.barcode }) { scan ->
                UnexpectedRow(scan, onAdd = { onAdd(scan) })
            }
        }
        if (session.foundCount > 0) {
            item(key = "h_found") { SectionHeader("Found · ${session.foundCount}") }
            items(session.foundItems.asReversed(), key = { "f_" + it.id }) { item ->
                ItemRow(
                    item = item,
                    tag = "scan_audit_found",
                    dimmed = true,
                    action = {
                        IconButton(onClick = { onUnfind(item.id) }) {
                            Icon(Icons.Default.Replay, contentDescription = "Put ${item.name} back on the list")
                        }
                    },
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(8.dp))
    Button(
        onClick = onFinish,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .testTag("scan_audit_finish"),
    ) {
        Text(
            when {
                session.expected.isEmpty() -> "Done"
                remaining.isEmpty() -> "Finish"
                else -> "Finish · review ${remaining.size} not found"
            },
        )
    }
    Spacer(modifier = Modifier.height(4.dp))
}

/** The latest scan's answer, big enough to read from arm's length. */
@Composable
private fun LastScan(last: ScanAuditResult?, onUnfind: (String) -> Unit, onAdd: (UnexpectedScan) -> Unit) {
    val found = MaterialTheme.colorScheme.secondary
    val warn = MaterialTheme.colorScheme.tertiary
    val error = MaterialTheme.colorScheme.error
    when (last) {
        null -> Banner(
            icon = Icons.Default.QrCodeScanner,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            title = "Scan what's on the shelves",
            body = "Each one found comes off the list. Tap ✓ for anything without a barcode.",
        )
        is ScanAuditResult.Found -> Banner(
            icon = Icons.Default.CheckCircle,
            color = found,
            title = "Found ${last.item.name}",
            body = buildString {
                append(last.item.effectiveLocationName)
                if (last.left > 0) append(" · ${last.left} more of it elsewhere on the list")
            },
            tag = "scan_audit_last_found",
            action = { TextButton(onClick = { onUnfind(last.item.id) }) { Text("Undo") } },
        )
        is ScanAuditResult.AlreadyFound -> Banner(
            icon = Icons.Default.Check,
            color = warn,
            title = "Already found ${last.item.name}",
            body = "Every row of it on the list is ticked off.",
            tag = "scan_audit_last_already",
        )
        is ScanAuditResult.Unexpected -> Banner(
            icon = Icons.Default.HelpOutline,
            color = error,
            title = "Not on the list: ${last.scan.label}",
            body = when {
                last.scan.added -> "Sent to Scan to buy in."
                last.scan.productKey == null -> "Basil doesn't know this barcode yet."
                else -> "Stock doesn't have it here."
            },
            tag = "scan_audit_last_unexpected",
            action = if (last.scan.added) null else {
                { TextButton(onClick = { onAdd(last.scan) }, modifier = Modifier.testTag("scan_audit_add_last")) { Text("Add to stock") } }
            },
        )
    }
}

@Composable
private fun Banner(
    icon: ImageVector,
    color: Color,
    title: String,
    body: String,
    tag: String = "scan_audit_last",
    action: (@Composable () -> Unit)? = null,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 72.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(32.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            action?.invoke()
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp, start = 4.dp),
    )
}

@Composable
private fun ItemRow(item: InventoryItem, tag: String, dimmed: Boolean = false, action: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 56.dp)
                .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                val ink = if (dimmed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                Text(item.name, style = MaterialTheme.typography.titleMedium, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${item.effectiveLocationName} · ${item.quantity} ${item.unitFor(item.quantity)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            action()
        }
    }
}

@Composable
private fun UnexpectedRow(scan: UnexpectedScan, onAdd: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scan_audit_unexpected"),
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 56.dp)
                .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(scan.label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(
                        scan.barcode.takeIf { scan.name != null },
                        "scanned ${scan.count}×".takeIf { scan.count > 1 },
                        if (scan.productKey == null) "unknown barcode" else null,
                    ).joinToString(" · ").ifEmpty { "Not in stock here" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (scan.added) {
                Text("Sent to Scan", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
            } else {
                OutlinedButton(onClick = onAdd, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Icon(Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add")
                }
            }
        }
    }
}
