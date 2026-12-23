package com.basil.grocyscanner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

/**
 * Under the header on every screen while an admin acts as someone else, as Basil Web's bar:
 * "Acting as Pat", with Stop. Basil Web's yellow and ink, the same in light and dark.
 */
@Composable
fun ActingBar(name: String, onStop: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(ActingYellow)
            .padding(start = 16.dp, end = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag("acting_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            Icons.Default.SwapHoriz,
            contentDescription = null,
            tint = ActingInk,
            modifier = Modifier.size(20.dp),
        )
        Text(
            buildAnnotatedString {
                append("Acting as ")
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(name.ifBlank { "another user" }) }
            },
            style = MaterialTheme.typography.bodyMedium,
            color = ActingInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        // A pill a shade darker than the bar, as on Basil Web
        TextButton(
            onClick = onStop,
            colors = ButtonDefaults.textButtonColors(containerColor = Color.Black.copy(alpha = 0.12f), contentColor = ActingInk),
            modifier = Modifier.padding(vertical = 6.dp).testTag("acting_bar_stop"),
        ) {
            Text("Stop", fontWeight = FontWeight.Bold)
        }
    }
}

// Basil Web's .acting-bar
private val ActingYellow = Color(0xFFFFD59A)
private val ActingInk = Color(0xFF3A2A10)
