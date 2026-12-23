package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.GrocyFeatures
import com.basil.grocyscanner.ui.BasilTab
import com.basil.grocyscanner.ui.shows
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Basil Server's per-user module levels: None hides, View can't change, Edit uses, Manage sets up. */
class ModuleAccessTest {

    @Test
    fun grocyAllowsEverything() {
        val features = GrocyFeatures()
        assertTrue(features.can("stock", "manage"))
        assertTrue(BasilTab.entries.all { features.shows(it) })
    }

    @Test
    fun levelsHideAndLimit() {
        val features = GrocyFeatures().withModules(
            mapOf("stock" to "view", "chores" to "none", "recipes" to "manage", "entity:3" to "view"),
        )
        // Stock at View: the Stock tab, but not Scan (it adds and consumes)
        assertTrue(features.shows(BasilTab.INVENTORY))
        assertFalse(features.shows(BasilTab.SCAN))
        assertFalse(features.can("stock", "edit"))
        // None hides the module
        assertFalse(features.chores)
        assertTrue(features.recipes)
        // A module the server didn't list is Edit, the default
        assertTrue(features.shows(BasilTab.RESTOCK))
        assertTrue(features.can("shopping_list", "edit"))
        assertFalse(features.can("shopping_list", "manage"))
        assertFalse(features.canEntity(3, "edit"))
        assertTrue(features.canEntity(4, "edit"))
    }

    @Test
    fun dashboardsFollowTheirLevel() {
        val on = GrocyFeatures(dashboards = true)
        // An older server lists no level: Edit, the default
        assertTrue(on.withModules(mapOf("stock" to "edit")).dashboardsPage)
        assertTrue(on.withModules(mapOf("dashboards" to "view")).dashboardsPage)
        // None hides the page, but a custom entity's Show on Dashboards still has the server's feature
        val none = on.withModules(mapOf("dashboards" to "none"))
        assertFalse(none.dashboardsPage)
        assertTrue(none.dashboards)
        // A server without Dashboards has no page, whatever the level
        assertFalse(GrocyFeatures().withModules(mapOf("dashboards" to "manage")).dashboardsPage)
    }

    @Test
    fun aServerFlagStaysOff() {
        val features = GrocyFeatures(recipes = false).withModules(mapOf("recipes" to "manage"))
        assertFalse(features.recipes)
    }
}
