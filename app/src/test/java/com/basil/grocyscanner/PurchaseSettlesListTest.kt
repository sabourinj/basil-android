package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.GrocyFeatures
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocySystemInfoDto
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A purchase settles its shopping list item on Basil Server (purchase_settles_list, sabourinj/Basil#40). */
class PurchaseSettlesListTest {

    @Test
    fun `a server that settles the list says so, and grocy doesn't`() {
        val basil = GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"server": {"name": "basil-server", "features": ["activity", "purchase_settles_list"]}}""")
        assertTrue(basil.purchaseSettlesList)
        val older = GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"server": {"name": "basil-server", "features": ["activity"]}}""")
        assertFalse(older.purchaseSettlesList)
        assertFalse(GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"grocy_version": {"Version": "4.5.0"}}""").purchaseSettlesList)
        // Until the server says so, Scan leaves the list to the tab changes that read it
        assertFalse(GrocyFeatures().purchaseSettlesList)
    }
}
