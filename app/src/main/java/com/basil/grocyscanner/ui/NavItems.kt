package com.basil.grocyscanner.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.basil.grocyscanner.ui.more.ListIconVectors
import com.basil.grocyscanner.ui.more.MorePage
import kotlinx.coroutines.withTimeoutOrNull

/**
 * One place in the menu: a tab (Scan, Stock, Plan, Shop) or one of More's pages (Recipes, Chores, a
 * custom entity, Dashboards, Recently added). [id] is Basil Web's, so one order serves both (NavOrder).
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
fun dashboardsItem() = NavItem("dashboards", "Dashboards", Icons.Filled.BarChart, Icons.Outlined.BarChart, BasilTab.MORE, MorePage.DASHBOARDS)
fun recentItem() = NavItem("recent", "Recently added", Icons.Filled.NewReleases, Icons.Outlined.NewReleases, BasilTab.MORE, MorePage.RECENT)
fun entityItem(id: Int, label: String, iconClass: String? = null) =
    ListIconVectors.forClass(iconClass).let { NavItem("entity/$id", label, it.filled, it.outlined, BasilTab.MORE, MorePage.ENTITY, id) }

/**
 * Calls [action] when the element is held still, without taking its taps: a tab still opens on a
 * tap, and a hold doesn't open it as well. A finger that moves past the touch slop (a swipe up to
 * the system's gesture handle, say) or that the system takes back isn't a hold.
 */
fun Modifier.onHold(action: () -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val slop = viewConfiguration.touchSlop
        // Non-null when the press ends, is cancelled, or moves before it has been held long enough
        val notHeld = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull Unit
                if (!change.pressed || event.changes.size > 1) return@withTimeoutOrNull Unit
                if ((change.position - down.position).getDistance() > slop) return@withTimeoutOrNull Unit
            }
        }
        if (notHeld == null) {
            action()
            // The rest of this press is the hold's, not a tap on the tab
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
        }
    }
}
