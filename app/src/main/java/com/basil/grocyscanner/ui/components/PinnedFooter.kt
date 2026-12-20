package com.basil.grocyscanner.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The one way a sheet or dialog keeps its Save and Cancel in reach: pinned to the bottom, with
 * the content scrolling behind them, so nobody scrolls down to save (as Edit product does). The
 * bar itself is see-through, as on Basil Web: only the buttons cover what scrolls behind, so
 * give an outlined or text button [PinnedFooterDefaults]' solid colours. [PinnedFooterBox]
 * floats it over the scrolling content.
 */
@Composable
fun PinnedFooter(
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    // No background and nothing that takes touches: between the buttons, taps reach what's behind
    Column(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = horizontalPadding, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

/**
 * Scrolling [content] with a [PinnedFooter] of [footer] floating over its bottom edge. [content]
 * gets the footer's height, to leave below what it shows so its end scrolls clear of the buttons.
 */
@Composable
fun PinnedFooterBox(
    footer: (@Composable ColumnScope.() -> Unit)?,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 20.dp,
    content: @Composable (footerSpace: Dp) -> Unit,
) {
    SubcomposeLayout(modifier) { constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val bar = if (footer != null) {
            subcompose("footer") { PinnedFooter(horizontalPadding = horizontalPadding, content = footer) }.map { it.measure(loose) }
        } else {
            emptyList()
        }
        val barHeight = bar.maxOfOrNull { it.height } ?: 0
        val body = subcompose("content") { content(barHeight.toDp()) }.map { it.measure(loose) }
        val width = maxOf(constraints.minWidth, body.maxOfOrNull { it.width } ?: 0, bar.maxOfOrNull { it.width } ?: 0)
        val height = maxOf(body.maxOfOrNull { it.height } ?: 0, barHeight).coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            body.forEach { it.place(0, 0) }
            // Placed last, so it's drawn over the content
            bar.forEach { it.place(0, height - it.height) }
        }
    }
}

/** Colours for a footer's buttons, which float over the content with nothing behind them. */
object PinnedFooterDefaults {

    /** An outlined button (Cancel) filled solid, so it reads over whatever scrolls behind. */
    @Composable
    fun outlinedButtonColors(): ButtonColors = ButtonDefaults.outlinedButtonColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )

    /** A text button, filled the same way. */
    @Composable
    fun textButtonColors(): ButtonColors = ButtonDefaults.textButtonColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}
