package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.DashboardDto
import com.basil.grocyscanner.data.remote.DashboardMapper
import com.basil.grocyscanner.data.remote.EntityMapper
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocySystemInfoDto
import com.basil.grocyscanner.data.remote.GrocyUserEntityDto
import com.basil.grocyscanner.domain.model.DashboardKind
import com.basil.grocyscanner.domain.model.DashboardKpi
import com.basil.grocyscanner.domain.model.DashboardRow
import com.basil.grocyscanner.domain.model.DashboardSeries
import com.basil.grocyscanner.domain.model.Dashboards
import com.basil.grocyscanner.domain.model.Direction
import com.basil.grocyscanner.domain.model.SeriesColour
import com.basil.grocyscanner.ui.more.DashboardUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** Basil Server's Dashboards (feature "dashboards"): figures over a period beside the period before. */
class DashboardsTest {

    // What Basil Server sends, cut down: stock, and a Reading list with a Minutes log
    private val reply = """
        {"days": 30, "from": "2026-11-23", "to": "2026-12-22", "previous_from": "2026-10-24", "previous_to": "2026-11-22",
         "bucket": "week", "currency": "USD", "something_new": 1,
         "buckets": [{"start": "2026-11-23", "end": "2026-11-29", "label": "Nov 23"}, {"start": "2026-11-30", "end": "2026-12-06", "label": "Nov 30"},
                     {"start": "2026-12-07", "end": "2026-12-13", "label": "Dec 7"}],
         "sections": [
           {"key": "stock", "title": "Stock", "entity_id": null,
            "kpis": [{"key": "spent", "label": "Spent", "kind": "money", "value": 53.3, "previous": 98.4, "better": "down", "unit": null, "detail": "11 purchases"},
                     {"key": "thrown_out", "label": "Thrown out", "kind": "percent", "value": null, "previous": null, "better": "down", "unit": null, "detail": "0 of 0 things finished"},
                     {"key": "bought", "label": "Bought", "kind": "count", "value": 11, "previous": 15, "better": null, "unit": null, "detail": null}],
            "charts": [{"key": "used_thrown", "title": "Used and thrown out", "type": "bars", "kind": "count", "unit": null, "rows": null,
                        "series": [{"label": "Used", "values": [1, 0, 2]}, {"label": "Thrown out", "values": [0, 1]}]},
                       {"key": "thrown_most", "title": "Thrown out most", "type": "breakdown", "kind": "count", "unit": null, "series": null,
                        "rows": [{"label": "Bread", "value": 2}, {"label": "Bananas", "value": 1}]}]},
           {"key": "entity:3", "title": "Reading", "entity_id": 3,
            "kpis": [{"key": "log:7", "label": "Minutes", "kind": "amount", "value": 270, "previous": 270, "better": "up", "unit": "minutes", "detail": "13 entries"}],
            "charts": []}
         ]}
    """.trimIndent()

    @Test
    fun `the server's figures read as they're named`() {
        val board = DashboardMapper.map(GrocyJson.decodeFromString<DashboardDto>(reply))
        assertEquals(30, board.days)
        assertEquals(listOf("Nov 23", "Nov 30", "Dec 7"), board.buckets.map { it.label })
        assertEquals(listOf("Stock", "Reading"), board.sections.map { it.title })
        assertNull(board.sections[0].entityId)
        assertEquals(3, board.sections[1].entityId)

        val spent = board.sections[0].kpis[0]
        assertEquals(DashboardKind.MONEY, spent.kind)
        assertEquals(Direction.DOWN, spent.better)
        assertEquals(98.4, spent.previous!!, 0.0)
        assertNull(board.sections[0].kpis[2].better)
        assertEquals("minutes", board.sections[1].kpis[0].unit)

        val bars = board.sections[0].charts[0]
        assertTrue(bars.bars)
        // A series short of the buckets is filled out with nothing
        assertEquals(listOf(0.0, 1.0, 0.0), bars.series[1].values)
        val breakdown = board.sections[0].charts[1]
        assertFalse(breakdown.bars)
        assertEquals(listOf("Bread", "Bananas"), breakdown.rows.map { it.label })
    }

    @Test
    fun `figures are written as money, shares, counts and amounts`() {
        val us = Locale.US
        assertEquals("$53.30", Dashboards.format(53.3, DashboardKind.MONEY, null, "USD", us))
        assertEquals("$1,250", Dashboards.format(1250.0, DashboardKind.MONEY, null, "USD", us))
        assertEquals("8.3%", Dashboards.format(8.3, DashboardKind.PERCENT, null, "USD", us))
        assertEquals("67%", Dashboards.format(66.7, DashboardKind.PERCENT, null, "USD", us))
        assertEquals("12", Dashboards.format(12.0, DashboardKind.COUNT, null, "USD", us))
        assertEquals("270 minutes", Dashboards.format(270.0, DashboardKind.AMOUNT, "minutes", "USD", us))
        assertEquals("—", Dashboards.format(null, DashboardKind.PERCENT, null, "USD", us))
    }

    @Test
    fun `an arrow says which way it went and whether that's better`() {
        val spent = DashboardKpi("spent", "Spent", DashboardKind.MONEY, 53.3, 98.4, better = Direction.DOWN)
        assertEquals(Direction.DOWN, Dashboards.trend(spent)!!.direction)
        assertEquals(true, Dashboards.trend(spent)!!.good)
        assertEquals(false, Dashboards.trend(spent.copy(value = 120.0))!!.good)
        // Neither way is better for some
        assertNull(Dashboards.trend(spent.copy(better = null))!!.good)
        assertEquals(Direction.SAME, Dashboards.trend(spent.copy(value = 98.4))!!.direction)
        assertNull(Dashboards.trend(spent.copy(previous = null)))

        assertEquals("Was $98.40 the 30 days before", Dashboards.was(spent, 30, "USD", Locale.US))
        assertEquals("Same as the year before", Dashboards.was(spent.copy(value = 98.4), 365, "USD", Locale.US))
        assertEquals("Nothing the week before", Dashboards.was(spent.copy(previous = null), 7, "USD", Locale.US))
    }

    @Test
    fun `charts colour Thrown out red and the rest in turn`() {
        val series = listOf(DashboardSeries("Used", emptyList()), DashboardSeries("Thrown out", emptyList()), DashboardSeries("Sam", emptyList()))
        assertEquals(listOf(SeriesColour.Palette(0), SeriesColour.ThrownOut, SeriesColour.Palette(1)), Dashboards.colours(series))
        assertEquals(1, Dashboards.labelEvery(5))
        assertEquals(2, Dashboards.labelEvery(13))
        val rows = listOf(DashboardRow("Bread", 4.0), DashboardRow("Rice", 1.0), DashboardRow("Salt", 0.0))
        assertEquals(1f, Dashboards.share(rows[0], rows))
        assertEquals(0.25f, Dashboards.share(rows[1], rows))
        assertEquals(0.02f, Dashboards.share(rows[2], rows))
    }

    @Test
    fun `figures show only for the period they're of`() {
        val board = DashboardMapper.map(GrocyJson.decodeFromString<DashboardDto>(reply))
        assertEquals(board, DashboardUiState(days = 30, board = board).shown)
        assertNull(DashboardUiState(days = 90, board = board).shown)
        assertEquals(listOf(7, 30, 90, 365), Dashboards.PERIODS.map { it.first })
    }

    @Test
    fun `a list's Show on Dashboards and the server's feature`() {
        val on = EntityMapper.toEntities(listOf(GrocyJson.decodeFromString<GrocyUserEntityDto>("""{"id": 3, "name": "reading", "show_on_dashboard": 1}""")), emptyList())
        assertTrue(on.single().onDashboard)
        val off = EntityMapper.toEntities(listOf(GrocyUserEntityDto(id = 4, name = "tools")), emptyList())
        assertFalse(off.single().onDashboard)
        assertTrue(GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"server": {"name": "basil-server", "features": ["dashboards"]}}""").dashboards)
        assertFalse(GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"grocy_version": {"Version": "4.2"}}""").dashboards)
    }
}
