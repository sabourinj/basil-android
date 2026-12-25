package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.ActivityDto
import com.basil.grocyscanner.data.remote.GrocyFeatures
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocySystemInfoDto
import com.basil.grocyscanner.domain.model.Activity
import com.basil.grocyscanner.domain.model.ActivitySource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

/** Basil Server's Activity (feature "activity", 0.8.32): what's happened across the household. */
class ActivityTest {

    // What Basil Server sends: a stock add by Sam on a Capture, a new product still waiting, an undone chore from before origins
    private val json = """
        {"sources": [{"id": "products", "label": "New products"}, {"id": "stock", "label": "Stock"},
                     {"id": "chores", "label": "Chores"}, {"id": "entity:3", "label": "Reading"}],
         "items": [
           {"id": "stock_log:812", "source": "stock", "at": "2026-12-24 09:05:00", "text": "Added Whole Milk",
            "detail": "1 Gallon · Fridge", "user_id": 2, "user_name": "Sam", "via": "Basil Capture · Kitchen", "undone": false,
            "product_id": 7},
           {"id": "product:27", "source": "products", "at": "2026-12-24 08:00:00", "text": "Created Ritz Crackers",
            "detail": "Nabisco · Snacks", "user_id": 2, "user_name": "Sam", "via": "Basil Web", "undone": false,
            "needs_review": true, "product_id": 27},
           {"id": "chores_log:5", "source": "chores", "at": "2026-12-22 19:30:00", "text": "Did Take out the trash",
            "detail": null, "user_id": null, "user_name": null, "via": null, "undone": true}
         ],
         "next": "2026-12-22 19:30:00|chores_log:5", "waiting": 4}
    """.trimIndent()

    private val page = Activity.from(GrocyJson.decodeFromString<ActivityDto>(json))
    private val today = LocalDate.of(2026, 12, 24)

    @Test
    fun `reads the server's page`() {
        assertEquals(listOf("products", "stock", "chores", "entity:3"), page.sources.map { it.id })
        assertEquals("2026-12-22 19:30:00|chores_log:5", page.next)
        assertEquals(4, page.waiting)
        val (milk, ritz, trash) = page.items
        assertEquals("Added Whole Milk", milk.text)
        assertEquals("1 Gallon · Fridge", milk.detail)
        assertFalse(milk.needsReview)
        assertTrue(ritz.needsReview)
        assertEquals(27, ritz.productId)
        assertTrue(trash.undone)
        assertNull(trash.detail)
        assertNull(trash.userName)
    }

    @Test
    fun `grouped under days, each entry saying when, who and how`() {
        val days = Activity.days(page.items, today, Locale.US)
        assertEquals(listOf("Today", "Tue, Dec 22"), days.map { it.first })
        assertEquals(2, days[0].second.size)
        assertEquals("Yesterday", Activity.dayText(page.items[0].at!!.minusDays(1), today, Locale.US))
        assertEquals("Mon, Dec 22, 2025", Activity.dayText(page.items[0].at!!.minusYears(1).minusDays(2), today, Locale.US))
        assertEquals("9:05 AM · Sam · Basil Capture · Kitchen", Activity.meta(page.items[0], Locale.US).replace('\u202F', ' '))
        assertEquals("7:30 PM", Activity.meta(page.items[2], Locale.US).replace('\u202F', ' '))
    }

    @Test
    fun `the chips pick sources, every one of them being All`() {
        val sources = listOf(ActivitySource("stock", "Stock"), ActivitySource("chores", "Chores"), ActivitySource("admin", "Admin"))
        assertEquals(listOf("stock"), Activity.toggle(emptyList(), "stock", sources, reviewing = false))
        assertEquals(listOf("stock", "chores"), Activity.toggle(listOf("stock"), "chores", sources, reviewing = false))
        assertEquals(listOf("stock"), Activity.toggle(listOf("stock", "chores"), "chores", sources, reviewing = false))
        assertEquals(emptyList<String>(), Activity.toggle(listOf("stock", "chores"), "admin", sources, reviewing = false))
        assertEquals(emptyList<String>(), Activity.toggle(listOf("stock"), null, sources, reviewing = false))
        // From To review a source opens on its own
        assertEquals(listOf("admin"), Activity.toggle(listOf("stock", "chores"), "admin", sources, reviewing = true))
        // One kept from before that this user can no longer see drops out
        assertEquals(listOf("stock"), Activity.picked(listOf("stock", "recipes"), sources))
    }

    @Test
    fun `New products gets no chip, and a saved pick of it is dropped`() {
        val sources = listOf(ActivitySource("products", "New products"), ActivitySource("stock", "Stock"))
        assertEquals(listOf("stock"), Activity.chipSources(sources).map { it.id })
        assertEquals(listOf("stock"), Activity.saved(listOf("products", "stock")))
        assertEquals(emptyList<String>(), Activity.saved(listOf("products")))
    }

    @Test
    fun `More's subtitle and the To review chip`() {
        assertEquals("1 new product to review", Activity.subtitle(1))
        assertEquals("3 new products to review", Activity.subtitle(3))
        assertEquals("What’s happened across the household", Activity.subtitle(0))
        assertEquals("To review (3)", Activity.reviewLabel(3))
        assertEquals("To review", Activity.reviewLabel(0))
    }

    @Test
    fun `the page is for anyone who manages something, on a server that has it`() {
        val info = GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"server": {"name": "basil-server", "features": ["activity", "product_review"]}}""")
        assertTrue(info.activity)
        val chores = GrocyFeatures(activity = true, productReview = true, admin = false, modules = mapOf("stock" to "edit", "chores" to "manage"))
        assertTrue(chores.activityFeed)
        assertFalse(chores.recentPage)
        assertTrue(chores.activityPage)
        val edits = GrocyFeatures(activity = true, productReview = true, admin = false, modules = mapOf("stock" to "edit", "chores" to "edit"))
        assertFalse(edits.activityPage)
        assertTrue(GrocyFeatures(activity = true, admin = true, modules = mapOf("stock" to "view")).activityFeed)
        // Before 0.8.32: To review alone, for whoever manages Stock
        val older = GrocyFeatures(productReview = true, admin = false, modules = mapOf("stock" to "manage"))
        assertFalse(older.activityFeed)
        assertTrue(older.activityPage)
    }
}
