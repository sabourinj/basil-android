package com.basil.grocyscanner.ui.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.domain.model.StockHistory
import com.basil.grocyscanner.domain.model.StockHistoryLine
import com.basil.grocyscanner.viewmodel.ScannerViewModel.StockHistoryState

/**
 * A product's stock History (sabourinj/Basil#20), as Basil Web's: what was added, used, thrown out, opened, moved
 * or corrected, newest first, with who and when, and Undo on each line that stands while [canUndo].
 * [locationName] names a location by id.
 */
@Composable
fun StockHistoryDialog(
    state: StockHistoryState,
    canUndo: Boolean,
    locationName: (Int?) -> String?,
    onUndo: (StockHistoryLine) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("stock_history"),
        title = { Text(state.productName) },
        text = {
            Column {
                state.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 8.dp))
                }
                when {
                    state.loading -> Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    state.lines.isEmpty() -> Text("Nothing booked yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> LazyColumn(Modifier.heightIn(max = 420.dp)) {
                        items(state.lines, key = { it.id }) { line ->
                            if (line != state.lines.first()) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                            HistoryRow(state, line, canUndo, locationName, onUndo)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun HistoryRow(
    state: StockHistoryState,
    line: StockHistoryLine,
    canUndo: Boolean,
    locationName: (Int?) -> String?,
    onUndo: (StockHistoryLine) -> Unit,
) {
    val (what, detail) = StockHistory.words(
        line,
        unit = { n -> state.unit?.let { (one, many) -> if (n == 1.0 || many.isNullOrBlank()) one else many } },
        location = locationName,
    )
    val faded = if (line.undone) 0.6f else 1f
    val meta = listOfNotNull(StockHistory.whenText(line.at), line.userId?.let(state.users::get)).filter { it.isNotBlank() }.joinToString(" · ")
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("stock_history_${line.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    if (detail.isBlank()) what else "$what · $detail",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = faded),
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (line.undone) {
                    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurfaceVariant) {
                        Text("Undone", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                    }
                }
            }
            if (meta.isNotEmpty()) {
                Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f * faded))
            }
        }
        if (canUndo && !line.undone) {
            if (state.undoing == line.id) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            } else {
                IconButton(onClick = { onUndo(line) }, enabled = state.undoing == null, modifier = Modifier.testTag("stock_history_undo_${line.id}")) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo $what")
                }
            }
        }
    }
}
