package com.basil.grocyscanner.ui.components

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.R
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val PREFS = "basil_alerts"

/** Whether the card [dismissKey] names was swiped away on this device. */
@Composable
fun rememberAlertsCardDismissed(dismissKey: String): androidx.compose.runtime.MutableState<Boolean> {
    val context = LocalContext.current
    return remember(dismissKey) {
        mutableStateOf(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(dismissKey, false))
    }
}

/**
 * One line on what Basil can alert you about, with Enable tucked on the right: Shop's and Chores'.
 * Swiped away to the left, it stays away on this device ([dismissKey] says which card, read with
 * [rememberAlertsCardDismissed], so the list leaves out its slot too); alerts can still be turned on
 * in Settings. [onDismissed] hides it.
 */
@Composable
fun EnableAlertsCard(
    text: String,
    onEnable: () -> Unit,
    testTag: String,
    dismissKey: String,
    onDismissed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    var width by remember { mutableIntStateOf(0) }
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { width = it.width }
            .offset { IntOffset(offset.value.roundToInt(), 0) }
            .graphicsLayer { alpha = 1f - (-offset.value / width.coerceAtLeast(1)).coerceIn(0f, 1f) * 0.8f }
            .draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { delta ->
                    // Only to the left; a little give to the right
                    scope.launch { offset.snapTo((offset.value + delta).coerceAtMost(24f)) }
                },
                onDragStopped = { velocity ->
                    scope.launch {
                        if (offset.value < -width / 3f || velocity < -1500f) {
                            offset.animateTo(-width.toFloat() * 1.1f, tween(180))
                            prefs.edit().putBoolean(dismissKey, true).apply()
                            onDismissed()
                        } else {
                            offset.animateTo(0f, spring())
                        }
                    }
                },
            )
            .testTag("${testTag}_card"),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = onEnable,
                contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier.height(40.dp).testTag(testTag),
            ) {
                Text(stringResource(R.string.enable_notifications))
            }
        }
    }
}
