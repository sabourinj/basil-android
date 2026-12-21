package com.basil.grocyscanner.ui

import android.content.Context
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.basil.grocyscanner.data.NavOrder
import kotlin.math.roundToInt

/** A short buzz from the phone itself, for a hold that changes mode (not just a tap's tick). */
@Composable
fun rememberBuzz(): () -> Unit {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val vibrator = remember {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
            ?.defaultVibrator?.takeIf { it.hasVibrator() }
    }
    return remember(vibrator) {
        {
            if (vibrator != null) vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
            else haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
}

/** Rocks back and forth, as icons do while they can be moved. [seed] keeps neighbours out of step. */
@Composable
private fun Modifier.jiggle(seed: Int): Modifier {
    val transition = rememberInfiniteTransition(label = "jiggle")
    val angle by transition.animateFloat(
        initialValue = -2.5f,
        targetValue = 2.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 120 + (seed % 3) * 18, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
            initialStartOffset = StartOffset((seed * 53) % 120),
        ),
        label = "jiggle",
    )
    return graphicsLayer { rotationZ = angle }
}

/** Where a dragged icon would land: on another icon (they swap), or on the tray's empty space. */
private sealed interface Drop {
    data class On(val id: String) : Drop
    data object Tray : Drop
}

/**
 * The tab bar while it's being arranged (held a tab): its icons shake, and the rest of the menu (More's
 * items) waits in a tray just above it. Drag an icon onto another to swap them, between the bar and the
 * tray or within either; drop a bar icon on the tray's empty space to send it to the end of More. The
 * bar keeps [NavOrder.BAR] icons, so one dragged out lets the tray's first in.
 *
 * Tap an icon to make it the screen Basil opens on ([startId], marked with a small home); tap it
 * again for the default. [items] is the whole menu in order; [onChange] hands back the new order,
 * [onStart] the start screen. Done (or Back) ends it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NavEditBar(
    items: List<NavItem>,
    defaults: List<NavItem>,
    onChange: (List<NavItem>) -> Unit,
    startId: String?,
    onStart: (String?) -> Unit,
    onDone: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val bar = items.take(NavOrder.BAR)
    val tray = items.drop(NavOrder.BAR)
    val bounds = remember { mutableStateMapOf<String, Rect>() }
    var trayBounds by remember { mutableStateOf(Rect.Zero) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var dragging by remember { mutableStateOf<String?>(null) }
    var pointer by remember { mutableStateOf(Offset.Zero) }
    var drop by remember { mutableStateOf<Drop?>(null) }
    val current by rememberUpdatedState(items)
    val currentStart by rememberUpdatedState(startId)

    fun dropAt(point: Offset, id: String): Drop? {
        val shown = current.map { it.id }.toSet()
        val on = bounds.entries.firstOrNull { (other, rect) -> other != id && other in shown && rect.contains(point) }?.key
        return when {
            on != null -> Drop.On(on)
            trayBounds.contains(point) && current.indexOfFirst { it.id == id } < NavOrder.BAR -> Drop.Tray
            else -> null
        }
    }

    fun finish(id: String) {
        val list = current.toMutableList()
        val from = list.indexOfFirst { it.id == id }
        when (val target = drop) {
            is Drop.On -> {
                val to = list.indexOfFirst { it.id == target.id }
                if (from >= 0 && to >= 0) {
                    list[from] = list[to].also { list[to] = list[from] }
                    onChange(list)
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            }
            Drop.Tray -> if (from >= 0) {
                list.add(list.removeAt(from))
                onChange(list)
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            null -> Unit
        }
        dragging = null
        drop = null
    }

    @Composable
    fun Movable(item: NavItem, seed: Int, inBar: Boolean) {
        val moving = dragging == item.id
        val targeted = (drop as? Drop.On)?.id == item.id
        val isStart = startId == item.id
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .onGloballyPositioned { bounds[item.id] = it.boundsInWindow() }
                .pointerInput(item.id) {
                    detectTapGestures {
                        onStart(if (currentStart == item.id) null else item.id)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                }
                .pointerInput(item.id) {
                    detectDragGestures(
                        onDragStart = { at ->
                            dragging = item.id
                            pointer = (bounds[item.id]?.topLeft ?: Offset.Zero) + at
                            drop = null
                        },
                        onDragEnd = { finish(item.id) },
                        onDragCancel = { dragging = null; drop = null },
                    ) { change, amount ->
                        change.consume()
                        pointer += amount
                        val next = dropAt(pointer, item.id)
                        if (next != drop) {
                            if (next != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            drop = next
                        }
                    }
                }
                .graphicsLayer { alpha = if (moving) 0.25f else 1f }
                .then(if (moving) Modifier else Modifier.jiggle(seed))
                .testTag("nav_edit_${item.id}")
                .semantics {
                    contentDescription = item.label + (if (isStart) ", Basil opens here" else "") +
                        ". Drag onto another to swap; tap to open Basil here."
                },
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 56.dp, height = 32.dp)
                    .background(
                        if (targeted) MaterialTheme.colorScheme.primaryContainer
                        else if (inBar) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHighest,
                        RoundedCornerShape(16.dp),
                    ),
            ) {
                Icon(item.unselectedIcon, contentDescription = null)
                if (isStart) {
                    // Basil opens here
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 6.dp, y = (-6).dp)
                            .size(18.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape)
                            .testTag("nav_edit_start_${item.id}"),
                    ) {
                        Icon(Icons.Filled.Home, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(12.dp))
                    }
                }
            }
            Text(
                item.label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp).widthIn(max = 80.dp),
            )
        }
    }

    Box(modifier = Modifier.onGloballyPositioned { origin = it.positionInWindow() }.testTag("nav_edit")) {
        Column {
            // The tray: the rest of the menu, waiting to be dragged in
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Arrange the bar", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = { onChange(defaults) }, modifier = Modifier.testTag("nav_edit_reset")) { Text("Reset") }
                        FilledTonalButton(onClick = onDone, modifier = Modifier.testTag("nav_edit_done")) { Text("Done") }
                    }
                    Text(
                        (if (tray.isEmpty()) "Drag an icon onto another to swap them. "
                        else "Drag an icon onto another to swap them; these are on More. ") +
                            "Tap one to open Basil there.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            .height(if (tray.isEmpty()) 40.dp else androidx.compose.ui.unit.Dp.Unspecified)
                            .background(
                                if (drop == Drop.Tray) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                else androidx.compose.ui.graphics.Color.Transparent,
                                RoundedCornerShape(12.dp),
                            )
                            .onGloballyPositioned { trayBounds = it.boundsInWindow() }
                            .testTag("nav_edit_tray"),
                    ) {
                        // Keyed, so each icon's position (for the drop) moves with it, not with its slot
                        tray.forEachIndexed { i, item -> key(item.id) { Movable(item, NavOrder.BAR + i, inBar = false) } }
                    }
                }
            }
            // The bar itself, laid out as the real one
            Surface(color = NavigationBarDefaults.containerColor, tonalElevation = NavigationBarDefaults.Elevation) {
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(NavigationBarDefaults.windowInsets)
                        .height(80.dp),
                ) {
                    bar.forEachIndexed { i, item -> key(item.id) { Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Movable(item, i, inBar = true) } } }
                }
            }
        }
        // The icon under the finger
        val held = dragging?.let { id -> items.firstOrNull { it.id == id } }
        if (held != null) {
            val half = with(LocalDensity.current) { 28.dp.toPx() }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .zIndex(2f)
                    .offset { IntOffset((pointer.x - origin.x - half).roundToInt(), (pointer.y - origin.y - half).roundToInt()) }
                    .size(56.dp)
                    .graphicsLayer { scaleX = 1.15f; scaleY = 1.15f }
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            ) {
                Icon(held.selectedIcon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    }
}
