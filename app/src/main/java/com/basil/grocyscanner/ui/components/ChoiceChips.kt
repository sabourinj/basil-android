package com.basil.grocyscanner.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** One choice in [ChoiceChips]: what it picks, what it says, and an optional icon. */
data class ChoiceChip<T>(
    val value: T,
    val label: String,
    val icon: ImageVector? = null,
)

/**
 * Basil's way of choosing one option: the chips the Stock screen picks its product group
 * with, wrapping onto as many lines as they need.
 *
 * With [oneRow], they stay on one line that scrolls sideways off the screen's edges instead,
 * like Stock's filter row. [edge] is the screen padding the row reaches out through, so the
 * chips scroll to the edge but start lined up with the content.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChoiceChips(
    options: List<ChoiceChip<T>>,
    selected: T?,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "choice",
    oneRow: Boolean = false,
    edge: Dp = 16.dp,
) {
    val chips: @Composable () -> Unit = {
        options.forEachIndexed { index, option ->
            FilterChip(
                selected = option.value == selected,
                onClick = { onSelect(option.value) },
                label = { Text(option.label) },
                leadingIcon = option.icon?.let { icon ->
                    { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) }
                },
                modifier = Modifier.testTag("${testTagPrefix}_$index"),
            )
        }
    }
    if (oneRow) {
        // The chips' 8dp of touch padding above and below is trimmed from the layout, as on Stock
        Row(
            modifier = modifier
                .trimVertically(8.dp)
                .bleedHorizontally(edge)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = edge),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) { chips() }
    } else {
        FlowRow(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
    }
}
