package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.GrocyFeatures
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocySystemInfoDto
import com.basil.grocyscanner.data.remote.RecentProductsDto
import com.basil.grocyscanner.domain.model.RecentlyAdded
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

/** Basil Server's Recently added (feature "product_review"): new products waiting to be looked over. */
class RecentlyAddedTest {

    // What Basil Server sends: one made by Sam on a Capture, one from before the server kept who
    private val reply = """
        {"count": 2, "items": [
          {"id": 27, "name": "Ritz Crackers", "brand": "", "product_group_id": null, "location_id": 3,
           "picture_file_name": null, "active": true, "created": "2026-12-24 09:20:00",
           "created_by": 2, "created_by_name": "Sam", "created_via": "Basil Capture · Kitchen", "something_new": 1},
          {"id": 21, "name": "Olive Oil", "brand": "Colavita", "product_group_id": 5, "location_id": 2,
           "picture_file_name": "basil-1.jpg", "active": true, "created": "2026-12-18 18:05:00",
           "created_by": null, "created_by_name": null, "created_via": null}
        ]}
    """.trimIndent()

    private val products = GrocyJson.decodeFromString<RecentProductsDto>(reply).items.map(RecentlyAdded::from)
    private val today = LocalDate.of(2026, 12, 24)
    private val groups = mapOf(5 to "Pantry Staples")
    private val places = mapOf(2 to "Pantry", 3 to "Kitchen cupboard")

    @Test
    fun `reads what the server sends`() {
        val (ritz, oil) = products
        assertEquals(27, ritz.id)
        assertNull(ritz.brand)  // an empty brand is none
        assertEquals(LocalDateTime.of(2026, 12, 24, 9, 20), ritz.created)
        assertEquals("Sam", ritz.createdByName)
        assertEquals("basil-1.jpg", oil.pictureFileName)
        assertNull(oil.createdVia)
    }

    @Test
    fun `says what it is and where it came from, as Basil Web does`() {
        val (ritz, oil) = products
        assertEquals("No group · Kitchen cupboard", RecentlyAdded.details(ritz, groups::get, places::get))
        assertEquals("Colavita · Pantry Staples · Pantry", RecentlyAdded.details(oil, groups::get, places::get))
        val origin = RecentlyAdded.origin(ritz, today, Locale.US)
        assertTrue(origin, origin.startsWith("Today, 9:20"))
        assertTrue(origin, origin.endsWith(" · Sam · Basil Capture · Kitchen"))
        // Nobody's name on one from before: just when
        assertTrue(RecentlyAdded.origin(oil, today, Locale.US).startsWith("Dec 18, 6:05"))
    }

    @Test
    fun `days read today, yesterday, then the date, with the year when it isn't this one`() {
        fun day(at: LocalDateTime) = RecentlyAdded.whenText(at, today, Locale.US).substringBefore(",")
        assertEquals("Today", day(LocalDateTime.of(2026, 12, 24, 0, 1)))
        assertEquals("Yesterday", day(LocalDateTime.of(2026, 12, 23, 23, 59)))
        assertTrue(RecentlyAdded.whenText(LocalDateTime.of(2026, 12, 2, 8, 0), today, Locale.US).startsWith("Dec 2, "))
        assertTrue(RecentlyAdded.whenText(LocalDateTime.of(2025, 12, 31, 8, 0), today, Locale.US).startsWith("Dec 31, 2025, "))
        assertEquals("", RecentlyAdded.whenText(null, today, Locale.US))
    }

    @Test
    fun `a fix sends only what changed`() {
        val ritz = products[0]
        val fix = RecentlyAdded.startFix(ritz)
        assertEquals(emptyMap<String, Any?>(), RecentlyAdded.changes(ritz, fix))
        val fixed = fix.copy(name = " Crackers ", brand = "Ritz", productGroupId = 5)
        assertEquals(mapOf("name" to "Crackers", "brand" to "Ritz", "product_group_id" to 5), RecentlyAdded.changes(ritz, fixed))
        // Clearing the brand and the group sends them as none; a blank name isn't saved
        val oil = products[1]
        assertEquals(mapOf("brand" to null, "product_group_id" to null, "location_id" to 3),
            RecentlyAdded.changes(oil, RecentlyAdded.startFix(oil).copy(brand = " ", productGroupId = null, locationId = 3)))
        assertNull(RecentlyAdded.changes(ritz, fix.copy(name = "  ")))
    }

    @Test
    fun `toasts and More's subtitle`() {
        assertEquals("Ritz Crackers looks fine", RecentlyAdded.fineText(listOf(27), products))
        assertEquals("2 marked fine", RecentlyAdded.fineText(listOf(27, 21), products))
        assertEquals("3 to look over", RecentlyAdded.subtitle(3))
        assertEquals("New products to look over", RecentlyAdded.subtitle(0))
    }

    @Test
    fun `the page is for whoever may set up stock, on a server that has it`() {
        val info = GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"server": {"name": "basil-server", "features": ["product_review"]}}""")
        assertTrue(info.productReview)
        val on = GrocyFeatures(productReview = true)
        assertTrue(on.recentPage)  // grocy-style: no levels means everything allowed
        assertTrue(on.withModules(mapOf("stock" to "manage")).recentPage)
        assertFalse(on.withModules(mapOf("stock" to "edit")).recentPage)
        assertFalse(GrocyFeatures(productReview = false).recentPage)
    }
}
