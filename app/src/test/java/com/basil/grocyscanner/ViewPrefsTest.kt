package com.basil.grocyscanner

import com.basil.grocyscanner.data.BasilViewsDto
import com.basil.grocyscanner.data.LocalViews
import com.basil.grocyscanner.data.ViewPrefs
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocySystemInfoDto
import com.basil.grocyscanner.domain.model.EntityView
import com.basil.grocyscanner.domain.model.StockSort
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** How the user's views map to Basil Server's /api/basil/me/views, and when this device uploads its own. */
class ViewPrefsTest {
    private val empty = JsonObject(emptyMap())

    @Test
    fun stockSortMapsToLowerCaseNames() {
        assertEquals("smart", ViewPrefs.sortToServer(StockSort.SMART))
        assertEquals("purchased", ViewPrefs.sortToServer(StockSort.PURCHASED))
        StockSort.entries.forEach { assertEquals(it, ViewPrefs.sortFromServer(ViewPrefs.sortToServer(it))) }
        assertNull(ViewPrefs.sortFromServer(null))
        assertNull(ViewPrefs.sortFromServer("newest"))
    }

    @Test
    fun choresViewIsWhenOrPerson() {
        // The device keeps "due"; the server, like Basil Web, says "when"
        assertEquals("when", ViewPrefs.choresViewToServer(false))
        assertEquals("person", ViewPrefs.choresViewToServer(true))
        assertEquals(false, ViewPrefs.choresViewFromServer("when"))
        assertEquals(true, ViewPrefs.choresViewFromServer("person"))
        assertNull(ViewPrefs.choresViewFromServer("due"))
        assertNull(ViewPrefs.choresViewFromServer(null))
    }

    @Test
    fun readsTheServersObject() {
        val dto = GrocyJson.decodeFromString<BasilViewsDto>(
            """{"stock_sort":"due","chores_view":"person","chores_mine":true,"entities":{"3":"grid","7":"tiles","x":"list","9":"cards"}}""",
        )
        assertEquals(
            LocalViews(StockSort.DUE, choresByPerson = true, choresMine = true, entities = mapOf(3 to EntityView.GRID, 7 to EntityView.TILES)),
            ViewPrefs.fromServer(dto),
        )
        val defaults = GrocyJson.decodeFromString<BasilViewsDto>("""{"stock_sort":null,"chores_view":null,"chores_mine":false,"entities":{}}""")
        assertTrue(ViewPrefs.isEmpty(defaults))
        assertEquals(LocalViews(choresMine = false), ViewPrefs.fromServer(defaults))
    }

    @Test
    fun patchesNameOnlyWhatChanged() {
        assertEquals("""{"stock_sort":"name"}""", ViewPrefs.stockSortPatch(StockSort.NAME).toString())
        assertEquals("""{"chores_view":"when"}""", ViewPrefs.choresViewPatch(false).toString())
        assertEquals("""{"chores_mine":true}""", ViewPrefs.choresMinePatch(true).toString())
        assertEquals("""{"entities":{"4":"tiles"}}""", ViewPrefs.entityViewPatch(4, EntityView.TILES).toString())
        assertEquals("""{"entities":{"4":null}}""", ViewPrefs.entityViewPatch(4, null).toString())
    }

    @Test
    fun patchesMergeLikeTheServerTakesThem() {
        var pending = empty
        pending = ViewPrefs.merge(pending, ViewPrefs.stockSortPatch(StockSort.DUE))
        pending = ViewPrefs.merge(pending, ViewPrefs.entityViewPatch(3, EntityView.GRID))
        pending = ViewPrefs.merge(pending, ViewPrefs.stockSortPatch(StockSort.NAME))
        pending = ViewPrefs.merge(pending, ViewPrefs.entityViewPatch(5, EntityView.LIST))
        pending = ViewPrefs.merge(pending, ViewPrefs.entityViewPatch(3, null))
        assertEquals(JsonPrimitive("name"), pending["stock_sort"])
        val entities = pending["entities"]!!.jsonObject
        assertEquals(JsonNull, entities["3"])
        assertEquals(JsonPrimitive("list"), entities["5"])
    }

    @Test
    fun firstSyncUploadsWhatThisDeviceChose() {
        val local = LocalViews(StockSort.PURCHASED, choresByPerson = false, choresMine = true, entities = mapOf(2 to EntityView.TILES))
        val body = ViewPrefs.plan(BasilViewsDto(), local, empty)!!
        assertEquals(
            """{"stock_sort":"purchased","chores_view":"when","chores_mine":true,"entities":{"2":"tiles"}}""",
            body.toString(),
        )
        // Only what was chosen: a sort alone sends just the sort
        assertEquals("""{"stock_sort":"due"}""", ViewPrefs.plan(BasilViewsDto(), LocalViews(StockSort.DUE), empty).toString())
    }

    @Test
    fun firstSyncWithNothingChosenUploadsNothing() {
        assertNull(ViewPrefs.plan(BasilViewsDto(), LocalViews(), empty))
        // My turn off is the default, so it isn't a choice worth keeping
        assertFalse(ViewPrefs.hasLocal(LocalViews(choresMine = false)))
        assertNull(ViewPrefs.plan(BasilViewsDto(), LocalViews(choresMine = false), empty))
    }

    @Test
    fun aServerWithViewsWinsOverThisDevice() {
        val server = BasilViewsDto(stockSort = "name")
        assertNull(ViewPrefs.plan(server, LocalViews(StockSort.DUE, entities = mapOf(1 to EntityView.GRID)), empty))
        assertNull(ViewPrefs.plan(BasilViewsDto(choresMine = true), LocalViews(StockSort.DUE), empty))
        assertNull(ViewPrefs.plan(BasilViewsDto(entities = mapOf("1" to "grid")), LocalViews(StockSort.DUE), empty))
    }

    @Test
    fun changesMadeOfflineGoUpFirst() {
        val pending = ViewPrefs.choresMinePatch(true)
        assertEquals(pending, ViewPrefs.plan(BasilViewsDto(stockSort = "name"), LocalViews(StockSort.NAME, choresMine = true), pending))
    }

    @Test
    fun theFeatureIsListedInSystemInfo() {
        val info = GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"server":{"name":"Basil Server","features":["view_prefs"]}}""")
        assertTrue(info.viewPrefs)
        assertFalse(GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"grocy_version":{"Version":"4.5.0"}}""").viewPrefs)
    }
}
