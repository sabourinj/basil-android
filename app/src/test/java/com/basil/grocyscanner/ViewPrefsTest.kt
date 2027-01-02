package com.basil.grocyscanner

import com.basil.grocyscanner.data.BasilViewsDto
import com.basil.grocyscanner.data.LocalViews
import com.basil.grocyscanner.data.ViewPrefs
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocySystemInfoDto
import com.basil.grocyscanner.domain.model.ChoresView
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
    fun daysToShowFollowTheUserWhereTheServerKeepsThem() {
        val older = GrocyJson.decodeFromString<BasilViewsDto>("""{"stock_sort":"due","chores_view":null,"chores_mine":false,"entities":{}}""")
        val unset = GrocyJson.decodeFromString<BasilViewsDto>("""{"stock_sort":"due","chores_view":null,"chores_mine":false,"plan_days":null,"entities":{}}""")
        val five = GrocyJson.decodeFromString<BasilViewsDto>("""{"stock_sort":null,"chores_view":null,"chores_mine":false,"plan_days":5,"entities":{}}""")
        // A server that leaves plan_days out doesn't keep it; one that sends null keeps it, with none set
        assertFalse(ViewPrefs.keepsPlanDays(older))
        assertTrue(ViewPrefs.keepsPlanDays(unset))
        assertNull(ViewPrefs.fromServer(older).planDays)
        assertNull(ViewPrefs.fromServer(unset).planDays)
        assertEquals(5, ViewPrefs.fromServer(five).planDays)
        assertFalse(ViewPrefs.isEmpty(five))
        assertEquals("""{"plan_days":7}""", ViewPrefs.planDaysPatch(7).toString())

        val sevenHere = LocalViews(stockSort = StockSort.DUE, planDays = 7)
        // The server's first days come from this device, once; with pending changes, those win
        assertEquals("""{"plan_days":7}""", ViewPrefs.plan(unset, sevenHere, empty).toString())
        assertEquals(
            """{"plan_days":1,"stock_sort":"name"}""",
            ViewPrefs.plan(unset, sevenHere, JsonObject(mapOf("plan_days" to JsonPrimitive(1), "stock_sort" to JsonPrimitive("name")))).toString(),
        )
        // Not to a server that doesn't keep them, nor over the server's own
        assertNull(ViewPrefs.plan(older, sevenHere, empty))
        assertNull(ViewPrefs.plan(five, sevenHere, empty))
        assertNull(ViewPrefs.plan(unset, LocalViews(stockSort = StockSort.DUE), empty))
        // A server with nothing set takes everything, the days too
        val blank = GrocyJson.decodeFromString<BasilViewsDto>("""{"stock_sort":null,"chores_view":null,"chores_mine":false,"plan_days":null,"entities":{}}""")
        assertEquals(7, ViewPrefs.plan(blank, sevenHere, empty)!!["plan_days"]!!.let { (it as JsonPrimitive).content.toInt() })
    }

    @Test
    fun stockViewFollowsTheUserWhereTheServerKeepsIt() {
        val older = GrocyJson.decodeFromString<BasilViewsDto>("""{"stock_sort":"due","chores_view":null,"chores_mine":false,"plan_days":null,"entities":{}}""")
        val unset = GrocyJson.decodeFromString<BasilViewsDto>("""{"stock_sort":"due","stock_view":null,"chores_view":null,"chores_mine":false,"plan_days":null,"entities":{}}""")
        val tiles = GrocyJson.decodeFromString<BasilViewsDto>("""{"stock_sort":null,"stock_view":"tiles","chores_view":null,"chores_mine":false,"plan_days":null,"entities":{}}""")
        // A server that leaves stock_view out (before 0.8.43) doesn't keep it; null is kept, as the default
        assertFalse(ViewPrefs.keepsStockView(older))
        assertTrue(ViewPrefs.keepsStockView(unset))
        assertNull(ViewPrefs.fromServer(older).stockView)
        assertNull(ViewPrefs.fromServer(unset).stockView)
        assertEquals(EntityView.TILES, ViewPrefs.fromServer(tiles).stockView)
        assertFalse(ViewPrefs.isEmpty(tiles))
        // The same three names as a custom list's, both ways; anything else is the default
        EntityView.entries.forEach { view ->
            assertEquals("""{"stock_view":"${view.name.lowercase()}"}""", ViewPrefs.stockViewPatch(view).toString())
            assertEquals(view, ViewPrefs.stockViewFromServer(view.name.lowercase()))
        }
        assertNull(ViewPrefs.stockViewFromServer("shelf"))
        assertNull(ViewPrefs.stockViewFromServer(null))
        assertNull(ViewPrefs.stockViewFromServer(ViewPrefs.VIEW_NOT_KEPT))

        val listHere = LocalViews(stockSort = StockSort.DUE, stockView = EntityView.LIST)
        // The server's first view comes from this device, once; with pending changes, those win
        assertEquals("""{"stock_view":"list"}""", ViewPrefs.plan(unset, listHere, empty).toString())
        assertEquals("""{"stock_view":"grid"}""", ViewPrefs.plan(unset, listHere, ViewPrefs.stockViewPatch(EntityView.GRID)).toString())
        // Not to a server that doesn't keep it, nor over the server's own
        assertNull(ViewPrefs.plan(older, listHere, empty))
        assertNull(ViewPrefs.plan(tiles, listHere, empty))
        // A server with nothing set takes everything, the view too
        val blank = GrocyJson.decodeFromString<BasilViewsDto>("""{"stock_sort":null,"stock_view":null,"chores_view":null,"chores_mine":false,"plan_days":null,"entities":{}}""")
        assertEquals("""{"stock_sort":"due","stock_view":"list"}""", ViewPrefs.plan(blank, listHere, empty).toString())
        assertTrue(ViewPrefs.hasLocal(LocalViews(stockView = EntityView.GRID)))
    }

    @Test
    fun choresHasThreeViewsMineWinning() {
        assertEquals(ChoresView.DUE, ChoresView.of(byPerson = false, mine = false))
        assertEquals(ChoresView.PERSON, ChoresView.of(byPerson = true, mine = false))
        // A saved My turn, in either old view, is Mine now
        assertEquals(ChoresView.MINE, ChoresView.of(byPerson = false, mine = true))
        assertEquals(ChoresView.MINE, ChoresView.of(byPerson = true, mine = true))
        // A view the server doesn't know falls back to By due date
        assertEquals(ChoresView.DUE, ChoresView.of(byPerson = ViewPrefs.choresViewFromServer("mine") ?: false, mine = false))
        assertEquals(listOf("By due date", "By person", "Mine"), ChoresView.entries.map { it.label })
    }

    @Test
    fun choresViewPatchTurnsMineOffForTheOtherTwo() {
        assertEquals("""{"chores_view":"when","chores_mine":false}""", ViewPrefs.choresViewPatch(ChoresView.DUE).toString())
        assertEquals("""{"chores_view":"person","chores_mine":false}""", ViewPrefs.choresViewPatch(ChoresView.PERSON).toString())
        assertEquals("""{"chores_mine":true}""", ViewPrefs.choresViewPatch(ChoresView.MINE).toString())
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
