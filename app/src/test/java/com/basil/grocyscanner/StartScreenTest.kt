package com.basil.grocyscanner

import com.basil.grocyscanner.data.StartScreen
import com.basil.grocyscanner.data.remote.BasilStartDto
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocySystemInfoDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The menu item Basil opens on (Basil Server's /api/basil/me/start). */
class StartScreenTest {
    private val items = listOf("scan", "stock", "plan", "shop", "recipes", "chores", "entity/3")
    private fun choose(saved: String?, shown: List<String> = items, canOpen: (String) -> Boolean = { true }, scanOnly: Boolean = false) =
        StartScreen.choose(saved, shown, { it }, canOpen, scanOnly)

    @Test
    fun opensTheSavedItem() {
        assertEquals("stock", choose("stock"))
        assertEquals("entity/3", choose("entity/3"))
    }

    @Test
    fun nothingSavedIsTheDefault() {
        assertNull(choose(null))
        assertNull(choose(""))
    }

    @Test
    fun aDeletedEntityOrAModuleTurnedOffIsTheDefault() {
        assertNull(choose("entity/9"))
        assertNull(choose("chores", shown = items - "chores"))
    }

    @Test
    fun anItemTheUserCantOpenIsTheDefault() {
        assertNull(choose("entity/3", canOpen = { it != "entity/3" }))
        assertEquals("stock", choose("stock", canOpen = { it != "entity/3" }))
    }

    @Test
    fun aScanOnlyUserAlwaysStartsOnScan() {
        assertNull(choose("stock", scanOnly = true))
    }

    @Test
    fun readsTheServersAnswer() {
        assertEquals("entity/3", GrocyJson.decodeFromString<BasilStartDto>("""{"screen":"entity/3"}""").screen)
        assertNull(GrocyJson.decodeFromString<BasilStartDto>("""{"screen":null}""").screen)
    }

    @Test
    fun onlyBasilServerAdvertisesIt() {
        val basil = GrocyJson.decodeFromString<GrocySystemInfoDto>(
            """{"server":{"name":"Basil Server","features":["nav_order","start_screen"]}}""",
        )
        assertTrue(basil.startScreen)
        assertFalse(GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"grocy_version":{"Version":"4.5.0"}}""").startScreen)
    }
}
