package com.basil.grocyscanner.ui.more

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.basil.grocyscanner.domain.model.Dashboard
import com.basil.grocyscanner.domain.model.DashboardChart
import com.basil.grocyscanner.domain.model.DashboardKind
import com.basil.grocyscanner.domain.model.DashboardKpi
import com.basil.grocyscanner.domain.model.DashboardSection
import com.basil.grocyscanner.domain.model.Dashboards
import com.basil.grocyscanner.domain.model.Direction
import com.basil.grocyscanner.domain.model.InsightTone
import com.basil.grocyscanner.domain.model.SeriesColour
import com.basil.grocyscanner.ui.theme.LocalBasilPalette

/**
 * Dashboards, as Basil Web's page shows them: a period to pick, then for stock and each custom entity
 * turned on for Dashboards, figures with an arrow against the period before, and charts. With more than
 * one, the heading picks which to show, one at a time.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    state: DashboardUiState,
    onDays: (Int) -> Unit,
    onRetry: () -> Unit,
    onSection: (String) -> Unit = {},
    onRefreshInsights: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val board = state.shown
    val sections = board?.sections.orEmpty()
    val picked = if (sections.size > 1) sections.firstOrNull { it.key == state.section } ?: sections.first() else null
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("dashboards"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // The heading is the name of the dashboard on screen, as Shop's is the list's; with more than one,
        // tapping it switches. The period sits on the right of the same row, or below it on a phone, where
        // the row is too narrow for both
        item(key = "head") {
            val named = picked ?: sections.singleOrNull()
            val heading: (@Composable () -> Unit)? = named?.let { n ->
                { if (picked != null) DashboardHeading(picked, sections, onSection) else Text(n.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth >= 600.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.weight(1f)) { heading?.invoke() }
                        PeriodPicker(state.days, onDays, Modifier.widthIn(max = 380.dp))
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        heading?.invoke()
                        PeriodPicker(state.days, onDays, Modifier.fillMaxWidth())
                    }
                }
            }
        }
        when {
            board == null && state.error != null -> item(key = "error") { MoreErrorCard(state.error, onRetry) }
            board == null -> item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            board.sections.isEmpty() -> item(key = "empty") {
                MoreEmpty(Icons.Default.BarChart, "Nothing to show yet", "Turn on Show on Dashboards in a custom entity's settings to see it here.")
            }
            else -> {
                (picked?.let { listOf(it) } ?: board.sections).forEach { section ->
                    // The heading names the one on screen, where there's one
                    if (picked == null && board.sections.size > 1) item(key = "label_${section.key}") {
                        Text(
                            section.title.uppercase(),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = LocalBasilPalette.current.accent,
                            modifier = Modifier.padding(start = 6.dp, top = 12.dp),
                        )
                    }
                    // Gemini's insights on the section on screen, above its figures
                    val insights = state.shownInsights
                    if (insights != null && section.key == state.shownSection) item(key = "insights_${section.key}") {
                        InsightsCard(insights, onRefreshInsights)
                    }
                    item(key = "kpis_${section.key}") {
                        // Two to a row on a phone, four on a wider screen. Rows that share out the width, not
                        // tiles of a width worked out ahead: rounded to pixels, two of those came out wider
                        // than the screen, so each went on a row of its own
                        BoxWithConstraints {
                            val columns = if (maxWidth > 600.dp) 4 else 2
                            val gap = 10.dp
                            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                                section.kpis.chunked(columns).forEach { row ->
                                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                                        row.forEach { KpiTile(it, board, Modifier.weight(1f).fillMaxHeight()) }
                                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                        }
                    }
                    items(section.charts, key = { "chart_${section.key}_${it.key}" }) { ChartCard(it, board) }
                }
                if (board.sections.none { it.entityId != null }) {
                    item(key = "hint") {
                        Text(
                            "To see a custom entity here too, turn on Show on Dashboards in its settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalBasilPalette.current.inkFaint,
                            modifier = Modifier.padding(6.dp),
                        )
                    }
                }
            }
        }
    }
}

/** The period to show: 7 days, 30 days, 90 days or Year. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeriodPicker(days: Int, onDays: (Int) -> Unit, modifier: Modifier = Modifier) {
    SingleChoiceSegmentedButtonRow(modifier = modifier.testTag("dashboards_period")) {
        Dashboards.PERIODS.forEachIndexed { i, (d, label) ->
            SegmentedButton(
                selected = d == days,
                onClick = { onDays(d) },
                shape = SegmentedButtonDefaults.itemShape(index = i, count = Dashboards.PERIODS.size),
                icon = {},
                modifier = Modifier.testTag("dashboards_days_$d"),
            ) { Text(label, maxLines = 1) }
        }
    }
}

/**
 * Dashboards' heading with more than one dashboard: the name of the one on screen and a small chevron, which
 * open the dashboards; picking one switches to it, as Shop's heading does lists.
 */
@Composable
private fun DashboardHeading(picked: DashboardSection, sections: List<DashboardSection>, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {  // the menu opens from the heading
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clearAndSetSemantics {
                    contentDescription = "Dashboard: ${picked.title}, switch dashboard"
                    role = Role.Button
                    onClick(label = "Switch dashboard") { open = true; true }
                }
                .clickable { open = true }
                .padding(start = 4.dp, end = 2.dp, top = 2.dp, bottom = 2.dp)
                .testTag("dashboards_board"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(picked.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 260.dp))
            Icon(Icons.Default.ExpandMore, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            sections.forEach { s ->
                DropdownMenuItem(
                    text = { Text(s.title) },
                    onClick = { open = false; onPick(s.key) },
                    modifier = Modifier.testTag("dashboards_board_${s.key}"),
                )
            }
        }
    }
}

@Composable
private fun DashCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
        modifier = modifier,
    ) { Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) { content() } }
}

@Composable
private fun KpiTile(kpi: DashboardKpi, board: Dashboard, modifier: Modifier = Modifier) {
    val palette = LocalBasilPalette.current
    val trend = Dashboards.trend(kpi)
    DashCard(modifier.testTag("dashboards_kpi_${kpi.key}")) {
        Text(kpi.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = palette.inkMuted)
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)) {
            Text(
                Dashboards.format(kpi.value, kpi.kind, null, board.currency),
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
            if (kpi.kind == DashboardKind.AMOUNT && kpi.unit != null && kpi.value != null) {
                Text(" ${kpi.unit}", style = MaterialTheme.typography.bodyMedium, color = palette.inkMuted, modifier = Modifier.padding(bottom = 3.dp))
            }
        }
        Row {
            if (trend != null && trend.direction != Direction.SAME) {
                val up = trend.direction == Direction.UP
                Text(
                    if (up) "▲ " else "▼ ",
                    style = MaterialTheme.typography.bodySmall,
                    color = when (trend.good) { true -> palette.accent; false -> palette.danger; null -> palette.inkMuted },
                    modifier = Modifier.semantics {
                        contentDescription = (if (up) "Up" else "Down") + when (trend.good) { true -> ", better"; false -> ", worse"; null -> "" }
                    },
                )
            }
            Text(Dashboards.was(kpi, board.days, board.currency), style = MaterialTheme.typography.bodySmall, color = palette.inkMuted)
        }
        kpi.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = palette.inkFaint, modifier = Modifier.padding(top = 2.dp)) }
    }
}

/** Insights, as Basil Web words it: a few lines Gemini wrote, each marked good, bad or neither. */
@Composable
private fun InsightsCard(state: DashboardInsightsState, onRefresh: () -> Unit) {
    val palette = LocalBasilPalette.current
    DashCard(Modifier.fillMaxWidth().testTag("dashboards_insights")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Insights", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(
                onClick = onRefresh,
                enabled = !state.isLoading,
                modifier = Modifier.size(36.dp).testTag("dashboards_insights_refresh"),
            ) { Icon(Icons.Default.Refresh, contentDescription = "Refresh insights", tint = palette.inkMuted) }
        }
        val lines = state.insights?.insights.orEmpty()
        when {
            state.isLoading && lines.isEmpty() -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(10.dp))
                Text("Reading the figures…", style = MaterialTheme.typography.bodyMedium, color = palette.inkMuted)
            }
            state.error != null -> Text(
                state.error,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.danger,
                modifier = Modifier.padding(vertical = 4.dp).testTag("dashboards_insights_error"),
            )
            else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                lines.forEach { line ->
                    Row {
                        // The colours a figure's arrow has for better and worse
                        val (mark, colour, said) = when (line.tone) {
                            InsightTone.GOOD -> Triple("▲", palette.accent, "Good")
                            InsightTone.BAD -> Triple("▼", palette.danger, "Bad")
                            InsightTone.NEUTRAL -> Triple("•", palette.inkMuted, "")
                        }
                        Text(
                            mark,
                            style = MaterialTheme.typography.bodySmall,
                            color = colour,
                            modifier = Modifier.width(18.dp).padding(top = 2.dp).semantics { if (said.isNotEmpty()) contentDescription = said },
                        )
                        Text(line.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        Text(
            "Written by Gemini",
            style = MaterialTheme.typography.labelSmall,
            color = palette.inkFaint,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
private fun ChartCard(chart: DashboardChart, board: Dashboard) {
    DashCard(Modifier.fillMaxWidth().testTag("dashboards_chart_${chart.key}")) {
        Text(chart.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp))
        if (chart.bars) Bars(chart, board) else Breakdown(chart, board)
    }
}

@Composable
private fun seriesColour(c: SeriesColour): Color {
    val p = LocalBasilPalette.current
    return when (c) {
        SeriesColour.ThrownOut -> p.danger
        is SeriesColour.Palette -> when (c.index) {
            0 -> p.accent
            1 -> p.inventory
            2 -> p.warnContent
            3 -> p.transfer
            4 -> if (p.isDark) Color(0xFF80CBC4) else Color(0xFF00796B)
            else -> p.inkFaint
        }
    }
}

@Composable
private fun Nothing() {
    Text(
        "Nothing in this period",
        style = MaterialTheme.typography.bodyMedium,
        color = LocalBasilPalette.current.inkFaint,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
    )
}

/** Stacked bars, one per bucket, the highest figure at the top left and a label under every few. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Bars(chart: DashboardChart, board: Dashboard) {
    val n = board.buckets.size
    val totals = Dashboards.totals(chart, n)
    val max = totals.maxOrNull() ?: 0.0
    if (max <= 0.0 || n == 0) return Nothing()
    val palette = LocalBasilPalette.current
    val colours = Dashboards.colours(chart.series).map { seriesColour(it) }
    val every = Dashboards.labelEvery(n)
    Text(Dashboards.format(max, chart.kind, chart.unit, board.currency), style = MaterialTheme.typography.labelSmall, color = palette.inkFaint)
    val description = board.buckets.mapIndexed { i, b ->
        b.label + ": " + chart.series.joinToString(", ") { s ->
            (if (chart.series.size > 1) "${s.label} " else "") + Dashboards.format(s.values[i], chart.kind, chart.unit, board.currency)
        }
    }.joinToString("; ")
    Canvas(Modifier.fillMaxWidth().height(110.dp).padding(top = 4.dp).semantics { contentDescription = "${chart.title}. $description" }) {
        val gap = if (n > 20) 1.dp.toPx() else 3.dp.toPx()
        val bw = (size.width - gap * (n - 1)) / n
        val radius = CornerRadius(minOf(3.dp.toPx(), bw / 3))
        for (i in 0 until n) {
            var y = size.height
            val x = i * (bw + gap)
            chart.series.forEachIndexed { j, s ->
                val v = s.values[i]
                if (v <= 0.0) return@forEachIndexed
                val h = maxOf((v / max * size.height).toFloat(), 1f)
                y -= h
                drawRoundRect(colours[j], topLeft = Offset(x, y), size = Size(bw, h), cornerRadius = radius)
            }
        }
        drawLine(palette.inkFaint.copy(alpha = 0.4f), Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        board.buckets.forEachIndexed { i, b ->
            Text(
                if (i % every == 0) b.label else "",
                style = MaterialTheme.typography.labelSmall,
                fontSize = 9.sp,
                color = palette.inkFaint,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
        }
    }
    if (chart.series.size > 1) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 8.dp)) {
            chart.series.forEachIndexed { j, s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(colours[j]))
                    Spacer(Modifier.width(6.dp))
                    Text(s.label, style = MaterialTheme.typography.bodySmall, color = palette.inkMuted)
                }
            }
        }
    }
}

/** Rows, biggest first, each with a bar as long as its share of the biggest. */
@Composable
private fun Breakdown(chart: DashboardChart, board: Dashboard) {
    if (chart.rows.isEmpty()) return Nothing()
    val palette = LocalBasilPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        chart.rows.forEach { row ->
            Column {
                Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                    Text(row.label, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(Dashboards.format(row.value, chart.kind, chart.unit, board.currency), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                }
                Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(palette.sunken)) {
                    Box(Modifier.fillMaxWidth(Dashboards.share(row, chart.rows)).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(palette.accent))
                }
            }
        }
    }
}
