package com.basil.grocyscanner.domain.model

import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import kotlin.math.abs

/**
 * Basil Server's Dashboards (feature "dashboards", GET /api/basil/dashboard): figures over a period,
 * each beside the period of the same length just before. The server names every figure and chart, so
 * this shows the same words as Basil Web's Dashboards page.
 */
data class Dashboard(
    val days: Int,
    val from: String,
    val to: String,
    val buckets: List<DashboardBucket>,
    val currency: String,
    // Stock, if this user can view it, then each custom entity on the dashboard they can view
    val sections: List<DashboardSection>,
)

/** A day, week or month of the period: what a chart writes under its bar ("Dec 15"). */
data class DashboardBucket(val start: String, val end: String, val label: String)

data class DashboardSection(
    val key: String,
    val title: String,
    // The custom entity; null for stock
    val entityId: Int?,
    val kpis: List<DashboardKpi>,
    val charts: List<DashboardChart>,
)

enum class DashboardKind { MONEY, PERCENT, COUNT, AMOUNT }

/** One figure: its value over the period and the period before; [better] says which way is good. */
data class DashboardKpi(
    val key: String,
    val label: String,
    val kind: DashboardKind,
    val value: Double?,
    val previous: Double?,
    val better: Direction? = null,
    val unit: String? = null,
    val detail: String? = null,
)

enum class Direction { UP, DOWN, SAME }

/** Bars over the period's buckets, stacked by [series]; or a breakdown's [rows], biggest first. */
data class DashboardChart(
    val key: String,
    val title: String,
    val bars: Boolean,
    val kind: DashboardKind,
    val unit: String? = null,
    val series: List<DashboardSeries> = emptyList(),
    val rows: List<DashboardRow> = emptyList(),
)

data class DashboardSeries(val label: String, val values: List<Double>)

data class DashboardRow(val label: String, val value: Double)

/**
 * Basil Server's Insights (feature "dashboard_insights", GET /api/basil/dashboard/insights): a few short
 * lines Gemini wrote about one section's figures, most important first.
 */
data class DashboardInsights(
    val section: String,
    val days: Int,
    val insights: List<DashboardInsight>,
    val model: String? = null,
    val generatedAt: String? = null,
    val cached: Boolean = false,
)

enum class InsightTone { GOOD, BAD, NEUTRAL }

data class DashboardInsight(val tone: InsightTone, val text: String)

/** Which way a figure went since the period before, and whether that's good (null: neither). */
data class DashboardTrend(val direction: Direction, val good: Boolean?)

/** A series' colour, as Basil Web picks it: Thrown out is always red; the rest take turns. */
sealed interface SeriesColour {
    data object ThrownOut : SeriesColour
    data class Palette(val index: Int) : SeriesColour
}

object Dashboards {
    /** The periods to pick from, as Basil Web has them. */
    val PERIODS = listOf(7 to "7 days", 30 to "30 days", 90 to "90 days", 365 to "Year")
    const val DEFAULT_DAYS = 30
    const val PALETTE_SIZE = 6

    fun kindOf(raw: String?): DashboardKind = when (raw) {
        "money" -> DashboardKind.MONEY
        "percent" -> DashboardKind.PERCENT
        "amount" -> DashboardKind.AMOUNT
        else -> DashboardKind.COUNT
    }

    /** The most insights a card shows, as the server sends no more. */
    const val MAX_INSIGHTS = 4

    fun toneOf(raw: String?): InsightTone = when (raw?.trim()?.lowercase()) {
        "good" -> InsightTone.GOOD
        "bad" -> InsightTone.BAD
        else -> InsightTone.NEUTRAL
    }

    /** Where a section's insights are kept in memory: one answer per section and period. */
    fun insightsKey(section: String, days: Int): String = "$section|$days"

    /**
     * The Insights card shows where the server offers it (it lists dashboard_insights only when it has a
     * Gemini key and this user is allowed AI) and Gemini AI is on in this app's settings, which already
     * takes in whether an admin allows AI for this user. Against grocy there's no such feature.
     */
    fun insightsShown(feature: Boolean, aiOn: Boolean): Boolean = feature && aiOn

    fun directionOf(raw: String?): Direction? = when (raw) {
        "up" -> Direction.UP
        "down" -> Direction.DOWN
        else -> null
    }

    /** A figure as a tile or chart writes it: "$53.30", "8%", "12", "270 minutes"; "—" for none. */
    fun format(value: Double?, kind: DashboardKind, unit: String?, currency: String, locale: Locale = Locale.getDefault()): String {
        if (value == null) return "—"
        return when (kind) {
            DashboardKind.MONEY -> NumberFormat.getCurrencyInstance(locale).apply {
                runCatching { this.currency = Currency.getInstance(currency) }
                maximumFractionDigits = if (abs(value) >= 100) 0 else 2
                minimumFractionDigits = if (abs(value) >= 100) 0 else 2
            }.format(value)
            DashboardKind.PERCENT -> number(value, if (value < 10) 1 else 0, locale) + "%"
            else -> number(value, 1, locale).let { if (kind == DashboardKind.AMOUNT && !unit.isNullOrBlank()) "$it $unit" else it }
        }
    }

    private fun number(value: Double, digits: Int, locale: Locale): String =
        NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = digits; minimumFractionDigits = 0 }.format(value)

    /** "the 30 days before", "the week before", "the year before". */
    fun before(days: Int): String = when (days) {
        365 -> "the year before"
        7 -> "the week before"
        else -> "the $days days before"
    }

    fun trend(kpi: DashboardKpi): DashboardTrend? {
        val now = kpi.value ?: return null
        val was = kpi.previous ?: return null
        val d = now - was
        if (abs(d) < 1e-9) return DashboardTrend(Direction.SAME, null)
        val dir = if (d > 0) Direction.UP else Direction.DOWN
        return DashboardTrend(dir, kpi.better?.let { it == dir })
    }

    /** The line under a figure: "Was $98.40 the 30 days before", "Same as …", or "Nothing …". */
    fun was(kpi: DashboardKpi, days: Int, currency: String, locale: Locale = Locale.getDefault()): String = when {
        kpi.previous == null -> "Nothing ${before(days)}"
        trend(kpi)?.direction == Direction.SAME -> "Same as ${before(days)}"
        else -> "Was ${format(kpi.previous, kpi.kind, kpi.unit, currency, locale)} ${before(days)}"
    }

    fun colours(series: List<DashboardSeries>): List<SeriesColour> {
        var i = 0
        return series.map { if (it.label == "Thrown out") SeriesColour.ThrownOut else SeriesColour.Palette(i++ % PALETTE_SIZE) }
    }

    /** Each bucket's stacked total. */
    fun totals(chart: DashboardChart, buckets: Int): List<Double> =
        (0 until buckets).map { i -> chart.series.sumOf { it.values.getOrNull(i) ?: 0.0 } }

    /** Under no more than about 7 bars a label: every this many. */
    fun labelEvery(buckets: Int): Int = maxOf(1, (buckets + 6) / 7)

    /** A breakdown row's bar, as a share of the biggest row: at least a sliver. */
    fun share(row: DashboardRow, rows: List<DashboardRow>): Float {
        val max = rows.maxOfOrNull { it.value }?.takeIf { it > 0 } ?: 1.0
        return (row.value / max).toFloat().coerceIn(0.02f, 1f)
    }
}
