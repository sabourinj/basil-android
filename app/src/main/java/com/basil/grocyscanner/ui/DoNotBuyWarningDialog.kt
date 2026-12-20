package com.basil.grocyscanner.ui

import com.basil.grocyscanner.ui.components.PinnedFooterDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * The one Do Not Buy warning, for a scan on the Scan tab and a +1 on Inventory alike.
 * It slides up like the quantity and date prompts, edged in the warning colour:
 * Cancel is the easy way out, going ahead is in the warning colour.
 */
@Composable
fun DoNotBuyWarningDialog(
    productName: String,
    message: String = "$productName is marked Do Not Buy. Purchase it anyway?",
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    val warning = MaterialTheme.colorScheme.error
    PromptDialog(
        onDismissRequest = onCancel,
        padding = 20.dp,
        highlight = warning,
        top = {
            Icon(
                Icons.Default.WarningAmber,
                contentDescription = null,
                tint = warning,
                modifier = Modifier.size(48.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Do Not Buy",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        },
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Cancel takes what it needs and Purchase anyway the rest, growing taller to
                // wrap its words where even that's too narrow (a small PDA screen)
                OutlinedButton(
                    colors = PinnedFooterDefaults.outlinedButtonColors(),
                    onClick = onCancel,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Cancel") }
                Button(
                    onClick = onConfirm,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = warning,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) { Text("Purchase anyway", textAlign = TextAlign.Center) }
            }
        },
    )
}
