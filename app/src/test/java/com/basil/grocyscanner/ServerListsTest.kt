package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.BasilAdminMeDto
import com.basil.grocyscanner.data.remote.BasilApiKeyDto
import com.basil.grocyscanner.data.remote.GrocyFeatures
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocyQuantityUnitConversionDto
import com.basil.grocyscanner.domain.model.ApiKeyInfo
import com.basil.grocyscanner.domain.model.QuantityUnit
import com.basil.grocyscanner.domain.model.ServerLists
import com.basil.grocyscanner.domain.model.UnitConversion
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** Settings' quantity units, conversions and the Basil Server account rows, as Basil Web shows them. */
class ServerListsTest {

    private val lists = ServerLists(
        units = listOf(
            QuantityUnit(1, "Pack", "Packs"),
            QuantityUnit(2, "Can", "Cans"),
            QuantityUnit(3, "gram", ""),
        ),
        conversions = listOf(
            UnitConversion(10, null, 1, 2, 6.0),
            UnitConversion(11, 7, 2, 3, 400.0),
            UnitConversion(12, 8, 1, 3, 2.5),
        ),
    )

    @Test
    fun conversionsReadLikeBasilWeb() {
        assertEquals("1 Pack = 6 Cans", lists.conversionText(lists.conversions[0]))
        // A unit with no plural keeps its name
        assertEquals("1 Can = 400 gram", lists.conversionText(lists.conversions[1]))
        assertEquals("1 Can = 1 Can", lists.conversionText(UnitConversion(0, null, 2, 2, 1.0)))
        // A unit no longer on the server
        assertEquals("1 ? = 3 Cans", lists.conversionText(UnitConversion(0, null, 99, 2, 3.0)))
        assertEquals("2.5", ServerLists.formatAmount(2.5, Locale.US))
    }

    @Test
    fun onlySharedConversionsAreListed() {
        assertEquals(listOf(10), lists.sharedConversions.map { it.id })
        assertEquals(2, lists.productConversionCount)
    }

    @Test
    fun unitsSortByNameAndShowAPluralOnlyWhenDifferent() {
        assertEquals(listOf("Can", "gram", "Pack"), lists.sortedUnits.map { it.name })
        assertEquals("Plural: Cans", ServerLists.pluralLabel(QuantityUnit(2, "Can", "Cans")))
        assertNull(ServerLists.pluralLabel(QuantityUnit(4, "Salt", "Salt")))
        assertNull(ServerLists.pluralLabel(QuantityUnit(3, "gram", "")))
    }

    @Test
    fun aConversionNeedsTwoUnitsAndAnAmount() {
        assertNull(ServerLists.conversionProblem(1, 2, 6.0))
        assertEquals("Pick two different units.", ServerLists.conversionProblem(1, 1, 6.0))
        assertEquals("Give how many, above 0.", ServerLists.conversionProblem(1, 2, 0.0))
        assertEquals("Give how many, above 0.", ServerLists.conversionProblem(1, 2, null))
        assertEquals("Pick both units.", ServerLists.conversionProblem(null, 2, 6.0))
    }

    @Test
    fun adminPageIsAtThePublicAddressOrTheOneConnectedTo() {
        assertEquals("https://basil.example.org/", ServerLists.adminAddress("https://basil.example.org/", "http://192.168.1.20:9283"))
        assertEquals("http://192.168.1.20:9283/", ServerLists.adminAddress(null, "http://192.168.1.20:9283"))
        assertEquals("http://192.168.1.20:9283/", ServerLists.adminAddress("  ", "http://192.168.1.20:9283/api/"))
        assertNull(ServerLists.adminAddress(null, ""))
    }

    @Test
    fun yourKeysAreYourOrdinaryKeysWithThisDeviceMarked() {
        val keys = listOf(
            ApiKeyInfo(1, "Pixel 8", userId = 2, keyType = "default", lastUsed = "2026-03-14 09:30:00", preview = "****ab12"),
            ApiKeyInfo(2, null, userId = 2, keyType = "default", lastUsed = null, preview = "****cd34"),
            // Someone else's, which an admin's list has too
            ApiKeyInfo(3, "Kitchen tablet", userId = 5, keyType = "default", lastUsed = null, preview = "****ef56"),
            // Not an ordinary key
            ApiKeyInfo(4, "Capture", userId = 2, keyType = "device", lastUsed = null, preview = "****gh78"),
        )
        val mine = ServerLists.yourKeys(keys, userId = 2, deviceKeyEnding = "ab12")
        assertEquals(listOf(1, 2), mine.map { it.id })
        assertTrue(mine[0].thisDevice)
        assertFalse(mine[1].thisDevice)
        assertEquals("Untitled key", mine[1].name)
        assertFalse(ServerLists.yourKeys(keys, 2, null).any { it.thisDevice })
    }

    @Test
    fun lastUsedReadsAsADay() {
        assertEquals("last used never", ServerLists.lastUsedLabel(null))
        assertEquals("last used 3/14/26", ServerLists.lastUsedLabel("2026-03-14 09:30:00", Locale.US))
    }

    @Test
    fun basilServerRepliesDecode() {
        val me = GrocyJson.decodeFromString<BasilAdminMeDto>(
            """{"is_admin":true,"user":{"id":"2","username":"sam","display_name":"Sam"},"acting_by":null,"public_url":"https://basil.example.org","auth":"key"}""",
        )
        assertTrue(me.isAdmin)
        assertEquals(2, me.user?.id)
        assertEquals("https://basil.example.org", me.publicUrl)
        assertNull(me.actingBy)
        val key = GrocyJson.decodeFromString<List<BasilApiKeyDto>>(
            """[{"id":4,"description":"Pixel 8","user_id":2,"username":"sam","key_type":"default","expires":null,"last_used":null,"row_created_timestamp":null,"api_key_preview":"****ab12"}]""",
        ).single()
        assertEquals("****ab12", key.preview)
        val conversion = GrocyJson.decodeFromString<GrocyQuantityUnitConversionDto>(
            """{"id":"10","product_id":"","from_qu_id":"1","to_qu_id":"2","factor":"6.0"}""",
        )
        assertNull(conversion.productId)
        assertEquals(6.0, conversion.factor)
    }

    @Test
    fun shoppingListAndStoreFlagsFollowGrocy() {
        fun features(json: String) = GrocyFeatures.from(GrocyJson.decodeFromString<JsonObject>(json))
        val off = features("""{"FEATURE_FLAG_SHOPPINGLIST_MULTIPLE_LISTS":false,"FEATURE_FLAG_STOCK_PRICE_TRACKING":"0"}""")
        assertFalse(off.multipleLists)
        assertFalse(off.priceTracking)
        val on = features("""{}""")
        assertTrue(on.multipleLists)
        assertTrue(on.priceTracking)
    }
}
