package com.basil.grocyscanner

import com.basil.grocyscanner.data.NavOrder
import com.basil.grocyscanner.data.remote.BasilNavDto
import com.basil.grocyscanner.data.remote.GrocyJson
import org.junit.Assert.assertEquals
import org.junit.Test

/** The menu's order, which each user sets (Basil Server's /api/basil/me/nav). */
class NavOrderTest {
    private val defaults = listOf("scan", "stock", "plan", "shop", "recipes", "chores", "entity/1")

    @Test
    fun theUsersOrderComesFirstAndTheRestKeepTheirs() {
        assertEquals(listOf("chores", "scan", "stock", "plan", "shop", "recipes", "entity/1"),
            NavOrder.arrange(defaults, listOf("chores", "scan")) { it })
    }

    @Test
    fun idsNotShownAreSkippedAndNewOnesComeLast() {
        val shown = listOf("scan", "stock", "shop", "chores", "entity/7")
        assertEquals(listOf("shop", "chores", "scan", "stock", "entity/7"),
            NavOrder.arrange(shown, listOf("plan", "shop", "entity/1", "chores", "scan", "stock")) { it })
    }

    @Test
    fun activityTakesRecentlyAddedsPlace() {
        assertEquals(listOf("activity", "scan", "stock"),
            NavOrder.arrange(listOf("scan", "stock", "activity"), listOf("recent", "scan")) { it })
    }

    @Test
    fun noOrderIsTheDefault() {
        assertEquals(defaults, NavOrder.arrange(defaults, emptyList()) { it })
    }

    @Test
    fun keptOnTheDeviceAndReadFromTheServer() {
        assertEquals(listOf("shop", "entity/3"), NavOrder.decode(NavOrder.encode(listOf("shop", "entity/3"))))
        assertEquals(emptyList<String>(), NavOrder.decode(null))
        assertEquals(BasilNavDto(listOf("shop", "scan")), GrocyJson.decodeFromString<BasilNavDto>("""{"items":["shop","scan"]}"""))
    }
}
