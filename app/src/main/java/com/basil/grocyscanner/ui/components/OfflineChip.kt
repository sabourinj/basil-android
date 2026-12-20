package com.basil.grocyscanner.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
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
 * A small "Offline" pill for the header while the server can't be reached. A tap says what
 * still works; [pendingTicks] counts shopping list ticks waiting to be sent.
 */
@Composable
fun OfflineChip(state: ConnectionState, pendingTicks: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val label = if (pendingTicks) "Offline · waiting" else "Offline"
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
            Icon(Icons.Outlined.CloudOff, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1)
        }
    }
}

/** What a tap on [OfflineChip] says. */
fun offlineExplanation(state: ConnectionState): String {
    val why = if (state == ConnectionState.NO_NETWORK) "No network" else "Can't reach the server"
    return "$OFFLINE_MESSAGE_PREFIX$why. Showing what Basil saved last; shopping list ticks are kept and sent when you're back"
}
