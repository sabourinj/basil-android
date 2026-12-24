package com.basil.grocyscanner.ui.more

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Badge
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import com.basil.grocyscanner.data.remote.GrocyFeatures

/** What More shows: its list of pages, or one of them. */
enum class MorePage { HUB, RECIPES, CHORES, ENTITY, DASHBOARDS, ACTIVITY }

/**
 * More: what isn't in the tab bar, in the menu's order (a tab moved past the first four too), as
 * Basil Web has it on a phone. Settings is the header's gear, not here.
 */
@Composable
fun MoreHub(
    items: List<com.basil.grocyscanner.ui.NavItem>,
    recipes: RecipesUiState,
    chores: ChoresUiState,
    // How many new products need a look, on Activity (Basil Server)
    recentCount: Int = 0,
    // Grocy's custom entities, for their descriptions
    entities: List<com.basil.grocyscanner.domain.model.UserEntity>,
    onOpenItem: (com.basil.grocyscanner.ui.NavItem) -> Unit,
    modifier: Modifier = Modifier,
    // Adds a custom entity; null when this user may not (Basil Server: admins only)
    onAddList: (() -> Unit)? = null,
    // An admin acting as someone else (Act as): who, and the way back, as Basil Web's More shows it
    acting: com.basil.grocyscanner.data.remote.ActAs.Session? = null,
    onStopActing: () -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        acting?.let { a ->
            val name = a.name.ifBlank { "this user" }
            MoreCard(
                icon = Icons.Default.Person,
                title = a.name.ifBlank { "User" },
                subtitle = if (a.by.isNotBlank()) "You are ${a.by}, acting as them" else "You're acting as them",
                onClick = null,
                testTag = "more_acting_user",
            )
            MoreCard(
                icon = Icons.Default.SwapHoriz,
                title = "Stop acting as $name",
                subtitle = if (a.by.isNotBlank()) "Back to ${a.by}" else "Back to yourself",
                onClick = onStopActing,
                testTag = "more_act_stop",
            )
        }
        items.forEach { item ->
            when {
                item.page == MorePage.RECIPES -> {
                    val ready = recipes.recipes.count { it.readiness == com.basil.grocyscanner.domain.model.RecipeReadiness.READY }
                    MoreCard(
                        icon = Icons.AutoMirrored.Filled.MenuBook,
                        title = "Recipes",
                        subtitle = if (recipes.loaded && ready > 0) "$ready ready to cook from stock" else "What you can cook from stock",
                        onClick = { onOpenItem(item) },
                        testTag = "more_recipes",
                    )
                }
                item.page == MorePage.CHORES -> {
                    val due = chores.dueNow()
                    MoreCard(
                        icon = Icons.Default.Home,
                        title = "Chores",
                        subtitle = if (due > 0) "$due due now" else "What needs doing, and whose turn",
                        badge = due,
                        onClick = { onOpenItem(item) },
                        testTag = "more_chores",
                    )
                }
                item.page == MorePage.ACTIVITY -> MoreCard(
                    icon = Icons.Default.History,
                    title = "Activity",
                    subtitle = com.basil.grocyscanner.domain.model.Activity.subtitle(recentCount),
                    badge = recentCount,
                    onClick = { onOpenItem(item) },
                    testTag = "more_activity",
                )
                item.page == MorePage.DASHBOARDS -> MoreCard(
                    icon = Icons.Default.BarChart,
                    title = "Dashboards",
                    subtitle = "Spending, waste and your lists over time",
                    onClick = { onOpenItem(item) },
                    testTag = "more_dashboards",
                )
                item.page == MorePage.ENTITY -> MoreCard(
                    icon = item.selectedIcon,
                    title = item.label,
                    subtitle = entities.firstOrNull { it.id == item.entityId }?.description ?: "Your own list",
                    onClick = { onOpenItem(item) },
                    testTag = "more_entity_${item.entityId}",
                )
                // A tab moved off the tab bar
                else -> MoreCard(
                    icon = item.selectedIcon,
                    title = item.label,
                    subtitle = when (item.id) {
                        "scan" -> "Add and use up by barcode"
                        "stock" -> "What you have"
                        "plan" -> "The meal plan"
                        else -> "The shopping list"
                    },
                    onClick = { onOpenItem(item) },
                    testTag = "more_${item.id}",
                )
            }
        }
        onAddList?.let { add ->
            MoreCard(
                icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                title = "Add a list",
                subtitle = "Your own list, like warranties or plants",
                onClick = add,
                testTag = "more_add_list",
            )
        }
    }
}

@Composable
private fun MoreCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    // Null for a card that only says something
    onClick: (() -> Unit)?,
    testTag: String,
    badge: Int = 0,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (badge > 0) Badge { Text(badge.toString()) }
            if (onClick != null) Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The way back to More's list, at the top of each of its pages. */
@Composable
internal fun BackToMore(onBack: () -> Unit) {
    TextButton(onClick = onBack, modifier = Modifier.testTag("more_back")) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
        Text("More", modifier = Modifier.padding(start = 6.dp))
    }
}

/** A small coloured label, like Plan's In stock and Missing. */
@Composable
internal fun Tag(text: String, container: Color, content: Color, icon: ImageVector? = null) {
    Surface(color = container, shape = RoundedCornerShape(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            icon?.let { Icon(it, contentDescription = null, tint = content, modifier = Modifier.size(12.dp).padding(end = 2.dp)) }
            Text(text, style = MaterialTheme.typography.labelSmall, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun MoreErrorCard(message: String, onRetry: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Default.CloudOff, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.weight(1f))
            TextButton(onClick = onRetry) { Text("Retry") }
        }
    }
}

@Composable
internal fun MoreEmpty(icon: ImageVector, title: String, body: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(40.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
