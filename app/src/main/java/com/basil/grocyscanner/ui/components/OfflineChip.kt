package com.basil.grocyscanner.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.data.ConnectionState

/**
 * A small "Offline" pill for the header while the server can't be reached, or while what was
 * done offline is still being sent once it can. A tap says what still works; [pending] counts
 * the changes waiting to be sent.
 */
@Composable
fun OfflineChip(state: ConnectionState, pending: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val label = offlineChipLabel(state, pending)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, color.copy(alpha = 0.4f)),
        modifier = modifier
            .padding(end = 4.dp)
            .testTag("offline_chip")
            .semantics {
                contentDescription = when (state) {
                    ConnectionState.ONLINE -> "Sending $pending changes made offline"
                    ConnectionState.NO_NETWORK -> "Offline: no network"
                    else -> "Offline: can't reach the server"
                }
            },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Icon(if (state.isOnline) Icons.Outlined.CloudUpload else Icons.Outlined.CloudOff, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1)
        }
    }
}

/** The pill's words: "Offline", "Offline · 3 waiting", or "Sending 3" once back online. */
fun offlineChipLabel(state: ConnectionState, pending: Int): String = when {
    state.isOnline -> "Sending $pending"
    pending > 0 -> "Offline · $pending waiting"
    else -> "Offline"
}

/** What a tap on [OfflineChip] says. */
fun offlineExplanation(state: ConnectionState, pending: Int = 0): String {
    if (state.isOnline) return "Sending ${if (pending == 1) "1 change" else "$pending changes"} made offline"
    val why = if (state == ConnectionState.NO_NETWORK) "No network" else "Can't reach the server"
    val waiting = when (pending) {
        0 -> ""
        1 -> " 1 change is waiting."
        else -> " $pending changes are waiting."
    }
    return "$OFFLINE_MESSAGE_PREFIX$why. Scans, stock, the shopping list and the plan still work, " +
        "and are sent when you're back.$waiting"
}
