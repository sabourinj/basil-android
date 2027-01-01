package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.ActivityDto
import com.basil.grocyscanner.data.remote.GrocyFeatures
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocySystemInfoDto
import com.basil.grocyscanner.data.remote.activityQuery
import com.basil.grocyscanner.domain.model.ActivityPerson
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

    // activity_filters: who and which device can be picked, and a school meal the menu sync added
    private val filtered = """
        {"sources": [{"id": "meal_plan", "label": "Meal plan"}],
         "items": [
           {"id": "meal_plan:40", "source": "meal_plan", "at": "2026-12-24 05:00:00", "text": "Added Pizza",
            "detail": "For Thu, Dec 24 · Lunch", "user_id": null, "user_name": null, "via": "School menus", "undone": false}
         ],
         "next": null,
         "people": [{"id": 2, "name": "Sam"}, {"id": 1, "name": "Alex"}, {"id": 9, "name": "Kitchen tablet"}],
         "devices": ["Basil Web", "Basil Capture · Kitchen", "School menus", ""]}
    """.trimIndent()

    @Test
    fun `reads who and which devices can be picked`() {
        val page = Activity.from(GrocyJson.decodeFromString<ActivityDto>(filtered))
        assertEquals(listOf(ActivityPerson(2, "Sam"), ActivityPerson(1, "Alex"), ActivityPerson(9, "Kitchen tablet")), page.people)
        assertEquals(listOf("Basil Web", "Basil Capture · Kitchen", "School menus"), page.devices)
        val meal = page.items.single()
        assertNull(meal.userName)
        assertEquals("5:00 AM · School menus", Activity.meta(meal, Locale.US).replace('\u202F', ' '))
        // An older server sends neither
        assertTrue(this.page.people.isEmpty())
        assertTrue(this.page.devices.isEmpty())
    }

    @Test
    fun `the query carries who and which device with the sources and the page`() {
        assertEquals(emptyList<Pair<String, String>>(), activityQuery(emptyList(), null))
        assertEquals(
            listOf("sources" to "stock,chores", "user" to "2", "via" to "Basil Capture · Kitchen", "before" to "2026-12-22 19:30:00|chores_log:5"),
            activityQuery(listOf("stock", "chores"), "2026-12-22 19:30:00|chores_log:5", user = 2, via = "Basil Capture · Kitchen"),
        )
        assertEquals(listOf("via" to "School menus"), activityQuery(emptyList(), null, via = "School menus"))
        assertEquals(listOf("user" to "9", "before" to "x"), activityQuery(emptyList(), "x", user = 9, via = " "))
        // As the client sends it: spaces, the dot and a "+" in a key's name all encoded
        val url = io.ktor.http.URLBuilder("https://basil.test/api/basil/activity").apply {
            activityQuery(emptyList(), null, via = "Basil Capture · Kitchen+1").forEach { (k, v) -> parameters.append(k, v) }
        }.buildString()
        assertEquals("https://basil.test/api/basil/activity?via=Basil+Capture+%C2%B7+Kitchen%2B1", url.replace("%20", "+"))
    }

    @Test
    fun `the pickers say Anyone and Any device, or the one picked`() {
        val people = listOf(ActivityPerson(2, "Sam"), ActivityPerson(1, "Alex"))
        assertEquals("Anyone", Activity.personLabel(null, people))
        assertEquals("Alex", Activity.personLabel(1, people))
        assertEquals("User 7", Activity.personLabel(7, people))
        assertEquals("Any device", Activity.deviceLabel(null))
        assertEquals("School menus", Activity.deviceLabel("School menus"))
        // One picked that the server no longer lists stays on offer, so it can be seen and cleared
        assertEquals(people, Activity.personChoices(1, people))
        assertEquals(people + ActivityPerson(7, "User 7"), Activity.personChoices(7, people))
        assertEquals(listOf("Basil Web"), Activity.deviceChoices(null, listOf("Basil Web")))
        assertEquals(listOf("Basil Web", "Old phone"), Activity.deviceChoices("Old phone", listOf("Basil Web")))
    }

    @Test
    fun `an empty page with older ones left is followed, not Nothing yet`() {
        val empty = Activity.from(GrocyJson.decodeFromString<ActivityDto>("""{"items": [], "next": "2026-11-01 08:00:00|stock_log:1"}"""))
        assertTrue(empty.items.isEmpty())
        assertEquals("2026-11-01 08:00:00|stock_log:1", empty.next)
        assertTrue(Activity.followOn(empty.items.isEmpty(), empty.next))
        assertFalse(Activity.followOn(true, null))
        assertFalse(Activity.followOn(false, "x"))
    }

    @Test
    fun `the pickers show on a server that filters by who and device`() {
        val info = GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"server": {"name": "basil-server", "features": ["activity", "activity_filters"]}}""")
        assertTrue(info.activityFilters)
        assertFalse(GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"server": {"name": "basil-server", "features": ["activity"]}}""").activityFilters)
        assertFalse(GrocyJson.decodeFromString<GrocySystemInfoDto>("""{}""").activityFilters)
    }
}
