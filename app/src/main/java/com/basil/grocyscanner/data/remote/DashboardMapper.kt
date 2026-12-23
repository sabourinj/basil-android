package com.basil.grocyscanner.data.remote

import com.basil.grocyscanner.domain.model.Dashboard
import com.basil.grocyscanner.domain.model.DashboardBucket
import com.basil.grocyscanner.domain.model.DashboardChart
import com.basil.grocyscanner.domain.model.DashboardKpi
import com.basil.grocyscanner.domain.model.DashboardRow
import com.basil.grocyscanner.domain.model.DashboardSection
import com.basil.grocyscanner.domain.model.DashboardSeries
import com.basil.grocyscanner.domain.model.Dashboards

/** Basil Server's /api/basil/dashboard into what the Dashboards screen shows. */
object DashboardMapper {

    fun map(dto: DashboardDto): Dashboard {
        val buckets = dto.buckets.map { DashboardBucket(it.start, it.end, it.label) }
        return Dashboard(
            days = dto.days,
            from = dto.from,
            to = dto.to,
            buckets = buckets,
            currency = dto.currency.ifBlank { "USD" },
            sections = dto.sections.map { s ->
                DashboardSection(
                    key = s.key,
                    title = s.title,
                    entityId = s.entityId,
                    kpis = s.kpis.map { k ->
                        DashboardKpi(
                            key = k.key,
                            label = k.label,
                            kind = Dashboards.kindOf(k.kind),
                            value = k.value,
                            previous = k.previous,
                            better = Dashboards.directionOf(k.better),
                            unit = k.unit?.takeIf { it.isNotBlank() },
                            detail = k.detail?.takeIf { it.isNotBlank() },
                        )
                    },
                    charts = s.charts.map { c ->
                        DashboardChart(
                            key = c.key,
                            title = c.title,
                            bars = c.type != "breakdown",
                            kind = Dashboards.kindOf(c.kind),
                            unit = c.unit?.takeIf { it.isNotBlank() },
                            // One value per bucket, however many the server sent
                            series = c.series.orEmpty().map { x ->
                                DashboardSeries(x.label, List(buckets.size) { i -> x.values.getOrNull(i) ?: 0.0 })
                            },
                            rows = c.rows.orEmpty().map { DashboardRow(it.label, it.value) },
                        )
                    },
                )
            },
        )
    }
}
