package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.ActivityDto
import com.basil.grocyscanner.data.remote.GrocyFeatures
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocySystemInfoDto
import com.basil.grocyscanner.data.remote.activityQuery
import com.basil.grocyscanner.domain.model.Activity
import com.basil.grocyscanner.domain.model.ActivityDays
import com.basil.grocyscanner.domain.model.ActivityFilters
import com.basil.grocyscanner.domain.model.ActivityPerson
import com.basil.grocyscanner.domain.model.ActivityQuery
import com.basil.grocyscanner.domain.model.ActivityWhen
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
    fun `Module's ticks are kept, every one of them being all`() {
        val sources = listOf(ActivitySource("stock", "Stock"), ActivitySource("chores", "Chores"), ActivitySource("admin", "Admin"))
        assertEquals(listOf("stock"), Activity.modules(listOf("stock"), sources))
        assertEquals(listOf("chores", "stock"), Activity.modules(listOf("chores", "stock", "chores"), sources))
        assertEquals(emptyList<String>(), Activity.modules(listOf("stock", "chores", "admin"), sources))
        assertEquals(emptyList<String>(), Activity.modules(emptyList(), sources))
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
    fun `the query repeats each person and device, with none for no one and no device`() {
        assertEquals(emptyList<Pair<String, String>>(), activityQuery(ActivityQuery(), null))
        assertEquals(
            listOf(
                "sources" to "stock,chores",
                "user" to "2",
                "user" to "none",
                "via" to "Basil Web",
                "via" to "Basil Capture · Kitchen",
                "via_none" to "1",
                "since" to "2026-12-18",
                "until" to "2026-12-24",
                "q" to "milk",
                "before" to "2026-12-22 19:30:00|chores_log:5",
            ),
            activityQuery(
                ActivityQuery(
                    sources = listOf("stock", "chores"),
                    users = listOf("2", "none"),
                    vias = listOf("Basil Web", "none", "Basil Capture · Kitchen"),
                    since = LocalDate.of(2026, 12, 18),
                    until = LocalDate.of(2026, 12, 24),
                    words = "  milk ",
                ),
                "2026-12-22 19:30:00|chores_log:5",
            ),
        )
        // No device alone is via_none, with no via; blank words are left out
        assertEquals(listOf("via_none" to "1"), activityQuery(ActivityQuery(vias = listOf("none"), words = "  "), null))
        assertEquals(listOf("user" to "none", "before" to "x"), activityQuery(ActivityQuery(users = listOf("none")), "x"))
        // As the client sends it: spaces, the dot and a "+" in a key's name all encoded, each value its own
        val url = io.ktor.http.URLBuilder("https://basil.test/api/basil/activity").apply {
            activityQuery(ActivityQuery(users = listOf("2", "9"), vias = listOf("Basil Capture · Kitchen+1")), null).forEach { (k, v) -> parameters.append(k, v) }
        }.buildString()
        assertEquals("https://basil.test/api/basil/activity?user=2&user=9&via=Basil+Capture+%C2%B7+Kitchen%2B1", url.replace("%20", "+"))
    }

    @Test
    fun `When's days for each span`() {
        val today = LocalDate.of(2026, 12, 24)
        assertEquals(null to null, Activity.whenDays(null, today))
        assertEquals(today to today, Activity.whenDays(ActivityDays(ActivityWhen.TODAY), today))
        assertEquals(LocalDate.of(2026, 12, 18) to today, Activity.whenDays(ActivityDays(ActivityWhen.LAST_7), today))
        assertEquals(LocalDate.of(2026, 11, 25) to today, Activity.whenDays(ActivityDays(ActivityWhen.LAST_30), today))
        assertEquals(LocalDate.of(2026, 1, 1) to today, Activity.whenDays(ActivityDays(ActivityWhen.THIS_YEAR), today))
        val from = LocalDate.of(2026, 12, 1)
        assertEquals(from to null, Activity.whenDays(ActivityDays(ActivityWhen.RANGE, from), today))
        assertEquals(null to from, Activity.whenDays(ActivityDays(ActivityWhen.RANGE, to = from), today))
        // Between's days come in order; neither set is any time
        assertEquals(ActivityDays(ActivityWhen.RANGE, from, today), Activity.range(today, from))
        assertNull(Activity.range(null, null))
    }

    @Test
    fun `the query has who, device, days and words only where the server filters by them`() {
        val today = LocalDate.of(2026, 12, 24)
        val filters = ActivityFilters(users = listOf("2"), vias = listOf("none"), days = ActivityDays(ActivityWhen.TODAY))
        assertEquals(
            ActivityQuery(listOf("stock"), listOf("2"), listOf("none"), today, today, "milk"),
            Activity.query(listOf("stock"), filters, " milk ", more = true, today = today),
        )
        assertEquals(ActivityQuery(listOf("stock")), Activity.query(listOf("stock"), filters, "milk", more = false, today = today))
        assertTrue(Activity.filtering(emptyList(), filters, more = true))
        assertFalse(Activity.filtering(emptyList(), filters, more = false))
        assertTrue(Activity.filtering(listOf("stock"), ActivityFilters(), more = false))
        assertFalse(Activity.filtering(emptyList(), ActivityFilters(), more = true))
    }

    @Test
    fun `a set chip names two, then how many more`() {
        val people = listOf(ActivityPerson(2, "Sam"), ActivityPerson(1, "Alex"), ActivityPerson(9, "Kitchen tablet"))
        assertEquals("Who", Activity.chip("Who", Activity.whoText(emptyList(), people)))
        assertEquals("Who: Sam, No one", Activity.chip("Who", Activity.whoText(listOf("2", "none"), people)))
        assertEquals("Who: Alex, Sam +1", Activity.chip("Who", Activity.whoText(listOf("1", "2", "9"), people)))
        assertEquals("Device: No device", Activity.chip("Device", Activity.deviceText(listOf("none"), listOf("Basil Web"))))
        assertEquals("Device: Basil Web, Old phone", Activity.chip("Device", Activity.deviceText(listOf("Basil Web", "Old phone"), listOf("Basil Web"))))
        val sources = listOf(ActivitySource("stock", "Stock"), ActivitySource("chores", "Chores"))
        assertEquals("Module: Chores", Activity.chip("Module", Activity.moduleText(listOf("chores"), sources)))
        assertEquals("When: Last 7 days", Activity.chip("When", Activity.whenText(ActivityDays(ActivityWhen.LAST_7), Locale.US)))
        assertEquals("When", Activity.chip("When", Activity.whenText(null, Locale.US)))
        assertEquals("Dec 1, 2026 – Dec 24, 2026", Activity.whenText(ActivityDays(ActivityWhen.RANGE, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 24)), Locale.US))
        assertEquals("From Dec 1, 2026", Activity.whenText(ActivityDays(ActivityWhen.RANGE, LocalDate.of(2026, 12, 1)), Locale.US))
        assertEquals("Until Dec 1, 2026", Activity.whenText(ActivityDays(ActivityWhen.RANGE, to = LocalDate.of(2026, 12, 1)), Locale.US))
    }

    @Test
    fun `Who leaves out service accounts, the ones users leaves out`() {
        val dto = GrocyJson.decodeFromString<ActivityDto>(
            """{"items": [], "people": [{"id": 2, "name": "Sam"}, {"id": 1, "name": "Alex"}, {"id": 9, "name": "Kitchen tablet"}]}"""
        )
        val page = Activity.from(dto, household = setOf(1, 2))
        assertEquals(listOf(false, false, true), page.people.map { it.service })
        assertEquals(listOf("2" to "Sam", "1" to "Alex"), Activity.personChoices(emptyList(), page.people))
        // One picked before keeps its name, to be unticked
        assertEquals(listOf("2" to "Sam", "1" to "Alex", "9" to "Kitchen tablet"), Activity.personChoices(listOf("9"), page.people))
        assertEquals("Kitchen tablet", Activity.whoText(listOf("9"), page.people))
        // Without /users, everyone is offered
        assertEquals(3, Activity.personChoices(emptyList(), Activity.from(dto).people).size)
    }

    @Test
    fun `a value picked that the server no longer lists stays, to be unticked`() {
        val people = listOf(ActivityPerson(2, "Sam"))
        assertEquals(listOf("2" to "Sam"), Activity.personChoices(listOf("2", "none"), people))
        assertEquals(listOf("2" to "Sam", "7" to "Someone removed"), Activity.personChoices(listOf("7"), people))
        assertEquals(listOf("Basil Web" to "Basil Web", "Old phone" to "Old phone"), Activity.deviceChoices(listOf("none", "Old phone"), listOf("Basil Web")))
        val sources = listOf(ActivitySource("stock", "Stock"))
        assertEquals(listOf("stock" to "Stock", "recipes" to "recipes"), Activity.moduleChoices(listOf("recipes"), sources))
    }

    @Test
    fun `the filters are kept as Basil Web keeps them, and the first pickers carry over`() {
        val filters = ActivityFilters(listOf("2", "none"), listOf("Basil Web"), ActivityDays(ActivityWhen.RANGE, LocalDate.of(2026, 12, 1)))
        val saved = Activity.encodeFilters(filters)
        assertEquals("""{"users":["2","none"],"vias":["Basil Web"],"when":{"preset":"range","from":"2026-12-01"}}""", saved)
        assertEquals(filters, Activity.decodeFilters(saved))
        assertEquals(ActivityFilters(days = ActivityDays(ActivityWhen.LAST_30)), Activity.decodeFilters("""{"when":{"preset":"last30"}}"""))
        assertEquals("{}", Activity.encodeFilters(ActivityFilters()))
        // Nothing kept yet: the one person and device PR #149's pickers kept
        assertEquals(ActivityFilters(listOf("7"), listOf("Basil Web")), Activity.decodeFilters(null, 7, "Basil Web"))
        assertEquals(ActivityFilters(), Activity.decodeFilters(null))
        // Once kept, those are left behind; an unknown span is any time
        assertEquals(ActivityFilters(), Activity.decodeFilters("""{"when":{"preset":"decade"}}""", 7, "Basil Web"))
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
    fun `the new filters show on a server that has activity_filters_2`() {
        val info = GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"server": {"name": "basil-server", "features": ["activity", "activity_filters", "activity_filters_2"]}}""")
        assertTrue(info.activityFilters2)
        assertFalse(GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"server": {"name": "basil-server", "features": ["activity", "activity_filters"]}}""").activityFilters2)
        assertFalse(GrocyJson.decodeFromString<GrocySystemInfoDto>("""{}""").activityFilters2)
    }
}
