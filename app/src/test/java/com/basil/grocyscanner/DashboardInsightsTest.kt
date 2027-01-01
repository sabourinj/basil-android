package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.DashboardDto
import com.basil.grocyscanner.data.remote.DashboardInsightsDto
import com.basil.grocyscanner.data.remote.DashboardMapper
import com.basil.grocyscanner.data.remote.GrocyClientFactory
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocySystemInfoDto
import com.basil.grocyscanner.domain.model.Dashboards
import com.basil.grocyscanner.domain.model.InsightTone
import com.basil.grocyscanner.ui.more.DashboardInsightsState
import com.basil.grocyscanner.ui.more.DashboardUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Basil Server's Insights on Dashboards (feature "dashboard_insights"): a few lines Gemini wrote about a section. */
class DashboardInsightsTest {

    private val reply = """
        {"section": "stock", "days": 30, "from": "2026-12-01", "to": "2026-12-30", "something_new": true,
         "insights": [{"tone": "good", "text": "You spent ${'$'}45 less than the 30 days before."},
                      {"tone": "bad", "text": "Bread was thrown out most."},
                      {"tone": "neutral", "text": "You bought about as often as before."},
                      {"tone": "GOOD", "text": "  Nothing expired this week.  "}],
         "model": "gemini-2.5-flash", "generated_at": "2026-12-30T10:00:00Z", "cached": true}
    """.trimIndent()

    @Test
    fun `the server's insights read with their tones, in order`() {
        val got = DashboardMapper.mapInsights(GrocyJson.decodeFromString<DashboardInsightsDto>(reply), "stock", 30)
        assertEquals("stock", got.section)
        assertEquals(30, got.days)
        assertEquals(listOf(InsightTone.GOOD, InsightTone.BAD, InsightTone.NEUTRAL, InsightTone.GOOD), got.insights.map { it.tone })
        assertEquals("Bread was thrown out most.", got.insights[1].text)
        assertEquals("Nothing expired this week.", got.insights[3].text)
        assertEquals("gemini-2.5-flash", got.model)
        assertEquals("2026-12-30T10:00:00Z", got.generatedAt)
        assertTrue(got.cached)
    }

    @Test
    fun `blank lines go, an unknown tone is neutral, and no more than four show`() {
        val dto = GrocyJson.decodeFromString<DashboardInsightsDto>(
            """{"insights": [{"tone": "great", "text": "One"}, {"tone": "bad", "text": "  "}, {"text": "Two"},
                {"tone": "good", "text": "Three"}, {"tone": "bad", "text": "Four"}, {"tone": "bad", "text": "Five"}]}""",
        )
        val got = DashboardMapper.mapInsights(dto, "entity:3", 7)
        assertEquals(listOf("One", "Two", "Three", "Four"), got.insights.map { it.text })
        assertEquals(InsightTone.NEUTRAL, got.insights[0].tone)
        assertEquals(InsightTone.NEUTRAL, got.insights[1].tone)
        // What the server left out, the request says
        assertEquals("entity:3", got.section)
        assertEquals(7, got.days)
        assertNull(got.model)
        assertFalse(got.cached)
    }

    @Test
    fun `an error says what the server said`() {
        // Gemini's failures come as 424, which isn't the server being unreachable (502-504), so its words show
        assertFalse(GrocyClientFactory.unreachableCode(424))
        assertEquals("Gemini took too long to answer.", GrocyClientFactory.extractErrorMessage("""{"error_message": "Gemini took too long to answer."}"""))
    }

    @Test
    fun `the feature is read from system info's server features`() {
        assertTrue(GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"server": {"name": "basil-server", "features": ["dashboards", "dashboard_insights"]}}""").dashboardInsights)
        assertFalse(GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"server": {"name": "basil-server", "features": ["dashboards"]}}""").dashboardInsights)
        assertFalse(GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"grocy_version": {"Version": "4.2"}}""").dashboardInsights)
    }

    @Test
    fun `the card shows only with the feature and AI on`() {
        assertTrue(Dashboards.insightsShown(feature = true, aiOn = true))
        assertFalse(Dashboards.insightsShown(feature = true, aiOn = false))
        assertFalse(Dashboards.insightsShown(feature = false, aiOn = true))
        assertFalse(Dashboards.insightsShown(feature = false, aiOn = false))
    }

    private val board = DashboardMapper.map(
        GrocyJson.decodeFromString<DashboardDto>(
            """{"days": 30, "sections": [{"key": "stock", "title": "Stock"}, {"key": "entity:3", "title": "Reading", "entity_id": 3}]}""",
        ),
    )

    @Test
    fun `insights are kept per section and period, for the section on screen`() {
        val off = DashboardUiState(board = board)
        assertNull(off.shownInsights)

        val on = off.copy(insightsOn = true)
        assertEquals("stock", on.shownSection)
        // Not asked for yet: loading
        assertTrue(on.shownInsights!!.isLoading)

        val reading = on.copy(
            section = "entity:3",
            insights = mapOf(Dashboards.insightsKey("entity:3", 30) to DashboardInsightsState(error = "Gemini said no")),
        )
        assertEquals("entity:3", reading.shownSection)
        assertEquals("Gemini said no", reading.shownInsights!!.error)
        // Another period's figures aren't shown, so neither are insights
        assertNull(reading.copy(days = 7).shownInsights)
        assertEquals("stock|30", Dashboards.insightsKey("stock", 30))
    }
}
