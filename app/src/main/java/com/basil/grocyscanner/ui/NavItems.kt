package com.basil.grocyscanner.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.basil.grocyscanner.data.NavOrder
import com.basil.grocyscanner.ui.more.MorePage
import kotlinx.coroutines.withTimeoutOrNull

/**
 * One place in the menu: a tab (Scan, Stock, Plan, Shop) or one of More's pages (Recipes, Chores, a
 * custom entity). [id] is Basil Web's, so one order serves both (NavOrder).
 */
data class NavItem(
    val id: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tab: BasilTab,
    val page: MorePage? = null,
    val entityId: Int? = null,
)

/** Basil Web's id for each tab. */
fun BasilTab.navId(): String? = when (this) {
    BasilTab.SCAN -> "scan"
    BasilTab.INVENTORY -> "stock"
    BasilTab.PLAN -> "plan"
    BasilTab.RESTOCK -> "shop"
    else -> null
}

fun recipesItem() = NavItem("recipes", "Recipes", Icons.AutoMirrored.Filled.MenuBook, Icons.AutoMirrored.Outlined.MenuBook, BasilTab.MORE, MorePage.RECIPES)
fun choresItem() = NavItem("chores", "Chores", Icons.Filled.Home, Icons.Outlined.Home, BasilTab.MORE, MorePage.CHORES)
fun entityItem(id: Int, label: String) =
    NavItem("entity/$id", label, Icons.AutoMirrored.Filled.Notes, Icons.AutoMirrored.Outlined.Notes, BasilTab.MORE, MorePage.ENTITY, id)

/**
 * Calls [action] when the element is held, without taking its taps: a tab still opens on a tap, and
 * a hold doesn't open it as well.
 */
fun Modifier.onHold(action: () -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val up = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            waitForUpOrCancellation(PointerEventPass.Initial)
        }
        if (up == null) {
            action()
            // The rest of this press is the hold's, not a tap on the tab
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
        }
    }
}

/**
 * Arrange the menu: drag a row by its handle. The first [NavOrder.BAR] are the tab bar's; the rest
 * are on More. Each row's home icon makes it the screen Basil opens on ([startId]); the chosen one's
 * icon again clears it. Save hands back the order and the start screen (null for the default).
 */
@Composable
fun ArrangeMenuDialog(
    items: List<NavItem>,
    followsYou: Boolean,
    startId: String?,
    onSave: (order: List<String>, start: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var order by remember { mutableStateOf(items) }
    var start by remember { mutableStateOf(startId) }
    var dragging by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val rowHeight = 52.dp
    val rowPx = with(LocalDensity.current) { rowHeight.toPx() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Arrange the menu") },
        text = {
            // Scrolls under Save and Cancel, which the dialog keeps in sight
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Drag to reorder. The first ${NavOrder.BAR} are in the tab bar; the rest are on More. " +
                        "Tap a home to open Basil there." +
                        if (followsYou) " Both follow you to every device." else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                order.forEachIndexed { index, item ->
                    if (index == NavOrder.BAR) {
                        HorizontalDivider()
                        Text(
                            "ON MORE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                        )
                    }
                    key(item.id) {
                        val moving = dragging == item.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(rowHeight)
                                .zIndex(if (moving) 1f else 0f)
                                .graphicsLayer { translationY = if (moving) offset else 0f }
                                .testTag("arrange_${item.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Icon(
                                Icons.Filled.DragIndicator,
                                contentDescription = "Move ${item.label}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(28.dp)
                                    .pointerInput(item.id) {
                                        detectDragGestures(
                                            onDragStart = { dragging = item.id; offset = 0f },
                                            onDragEnd = { dragging = null; offset = 0f },
                                            onDragCancel = { dragging = null; offset = 0f },
                                        ) { change, amount ->
                                            change.consume()
                                            offset += amount.y
                                            // Past a neighbour's middle, swap with it
                                            while (true) {
                                                val i = order.indexOfFirst { it.id == item.id }
                                                if (offset > rowPx / 2 && i < order.lastIndex) {
                                                    order = order.toMutableList().apply { add(i + 1, removeAt(i)) }
                                                    offset -= rowPx
                                                } else if (offset < -rowPx / 2 && i > 0) {
                                                    order = order.toMutableList().apply { add(i - 1, removeAt(i)) }
                                                    offset += rowPx
                                                } else break
                                            }
                                        }
                                    },
                            )
                            Icon(item.unselectedIcon, contentDescription = null)
                            Text(item.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            val isStart = start == item.id
                            IconButton(
                                onClick = { start = if (isStart) null else item.id },
                                modifier = Modifier.testTag("arrange_start_${item.id}"),
                            ) {
                                Icon(
                                    if (isStart) Icons.Filled.Home else Icons.Outlined.Home,
                                    contentDescription = if (isStart) "Basil opens on ${item.label}; tap for the default" else "Open Basil on ${item.label}",
                                    tint = if (isStart) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(order.map { it.id }, start) }, modifier = Modifier.testTag("arrange_save")) { Text("Save") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onSave(emptyList(), start) }) { Text("Default") }
                Spacer(Modifier.width(4.dp))
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
