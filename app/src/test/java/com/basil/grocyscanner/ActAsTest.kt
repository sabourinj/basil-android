package com.basil.grocyscanner

import android.content.SharedPreferences
import com.basil.grocyscanner.data.GeminiAccess
import com.basil.grocyscanner.data.remote.ActAs
import com.basil.grocyscanner.data.remote.BasilAdminMeDto
import com.basil.grocyscanner.data.remote.BasilPublicUserDto
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocySystemInfoDto
import com.basil.grocyscanner.data.remote.GrocyUserDto
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActAsTest {

    private val prefs = EditablePrefs()
    private val adminKey = "admin-key-0001"

    @After
    fun tearDown() = ActAs.stop(prefs)

    @Test
    fun `nothing is sent until an admin starts acting, and nothing after they stop`() {
        assertFalse(ActAs.acting)
        assertNull(ActAs.headerFor(adminKey))

        ActAs.start(prefs, adminKey, userId = 7, name = "Robin Example", by = "Alex Admin")
        assertTrue(ActAs.acting)
        assertEquals("7", ActAs.headerFor(adminKey))
        assertEquals("7", ActAs.headerFor("  $adminKey "))

        ActAs.stop(prefs)
        assertFalse(ActAs.acting)
        assertNull(ActAs.headerFor(adminKey))
        assertTrue(prefs.values.isEmpty())
    }

    @Test
    fun `acting belongs to the key it started on`() {
        ActAs.start(prefs, adminKey, userId = 7, name = "Robin Example", by = "Alex Admin")
        assertNull("another key's requests are its own user's", ActAs.headerFor("someone-elses-key"))
        assertNull(ActAs.headerFor(""))
        assertNull(ActAs.headerFor(null))
    }

    @Test
    fun `it lasts until stopped, across restarts, without keeping the key`() {
        ActAs.start(prefs, adminKey, userId = 7, name = "Robin Example", by = "Alex Admin")
        assertFalse("only a hash of the key is kept", prefs.values.values.any { it == adminKey })

        ActAs.stop(EditablePrefs())
        ActAs.load(prefs)
        assertEquals(ActAs.Session(7, ActAs.keyId(adminKey), "Robin Example", "Alex Admin"), ActAs.session.value)
        assertEquals("7", ActAs.headerFor(adminKey))

        ActAs.load(EditablePrefs())
        assertNull(ActAs.session.value)
    }

    @Test
    fun `caches are kept apart for each user acted as`() {
        val mine = ActAs.account(adminKey)
        assertEquals("unchanged while not acting", ActAs.keyId(adminKey), mine)
        ActAs.start(prefs, adminKey, userId = 7, name = "Robin Example", by = "Alex Admin")
        val robin = ActAs.account(adminKey)
        ActAs.start(prefs, adminKey, userId = 8, name = "Sam Example", by = "Alex Admin")
        val sam = ActAs.account(adminKey)
        assertNotEquals(mine, robin)
        assertNotEquals(robin, sam)
        ActAs.stop(prefs)
        assertEquals(mine, ActAs.account(adminKey))
    }

    @Test
    fun `the banner takes the names the server gives`() {
        ActAs.start(prefs, adminKey, userId = 7, name = "robin", by = "")
        ActAs.rename(prefs, "Robin Example", "Alex Admin")
        assertEquals("Robin Example", ActAs.session.value?.name)
        assertEquals("Alex Admin", ActAs.session.value?.by)
        assertEquals("Alex Admin", ActAs.read(prefs)?.by)
    }

    @Test
    fun `offered as on Basil Web - to an admin, or to stop`() {
        assertTrue(ActAs.offered(feature = true, isAdmin = true, actingBy = null))
        assertTrue("the user acted as is no admin, but the one acting can stop", ActAs.offered(true, false, "Alex Admin"))
        assertFalse(ActAs.offered(feature = true, isAdmin = false, actingBy = null))
        assertFalse("an older server", ActAs.offered(feature = false, isAdmin = true, actingBy = null))
    }

    @Test
    fun `everyone but yourself, named as Basil Web lists them`() {
        val users = listOf(
            GrocyUserDto(id = 1, username = "alex", displayName = "Alex Admin"),
            GrocyUserDto(id = 7, username = "robin", displayName = "Robin Example"),
            GrocyUserDto(id = 8, username = "sam", displayName = ""),
            GrocyUserDto(id = 9, username = "kim", displayName = "kim"),
        )
        assertEquals(
            listOf(
                ActAs.Choice(7, "Robin Example", "robin"),
                ActAs.Choice(8, "sam", null),
                ActAs.Choice(9, "kim", null),
            ),
            ActAs.choices(users, myId = 1),
        )
    }

    @Test
    fun `refused when the server won't, not when it can't be reached`() {
        assertFalse("it answered with someone acting", ActAs.refused(httpCode = null, actingBy = true))
        assertTrue("it answered as the admin: the header went unheard", ActAs.refused(httpCode = null, actingBy = false))
        assertTrue("no longer an admin", ActAs.refused(httpCode = 403, actingBy = false))
        assertTrue("the user is gone", ActAs.refused(httpCode = 400, actingBy = false))
        assertFalse("a server error is no answer", ActAs.refused(httpCode = 502, actingBy = false))
    }

    @Test
    fun `the server's answers - act_as, acting_by, names`() {
        val info = GrocyJson.decodeFromString<GrocySystemInfoDto>(
            """{"grocy_version":{"Version":"4.0"},"server":{"name":"basil-server","features":["gemini","act_as"]}}""",
        )
        assertTrue(info.actAs)
        assertFalse(GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"grocy_version":{"Version":"4.2"}}""").actAs)

        val me = GrocyJson.decodeFromString<BasilAdminMeDto>(
            """{"is_admin":false,"user":{"id":7,"username":"robin","first_name":"Robin","last_name":"Example","display_name":null},
               "acting_by":{"id":1,"username":"alex","display_name":null}}""",
        )
        assertEquals("as /api/users names them", "Robin Example", ActAs.nameOf(me.user!!))
        assertEquals("Robin", ActAs.nameOf(BasilPublicUserDto(id = 7, username = "robin", firstName = "Robin")))
        assertEquals("alex", ActAs.nameOf(me.actingBy!!))
        assertEquals("", ActAs.nameOf(BasilPublicUserDto(id = 3)))
    }

    @Test
    fun `Gemini through Basil Server goes as the user acted as`() {
        val server = GeminiAccess.Server("https://basil.example.org", adminKey)
        assertEquals(listOf("GROCY-API-KEY" to adminKey), server.headers)
        ActAs.start(prefs, adminKey, userId = 7, name = "Robin Example", by = "Alex Admin")
        assertEquals(listOf("GROCY-API-KEY" to adminKey, ActAs.HEADER to "7"), server.headers)
        assertEquals("a device's own key isn't the server's", 1, GeminiAccess.OwnKey("own").headers.size)
    }
}

/** SharedPreferences in memory, with an editor. */
private class EditablePrefs : SharedPreferences {
    val values = mutableMapOf<String, Any?>()
    override fun getAll(): MutableMap<String, *> = values
    override fun getString(key: String, defValue: String?) = values[key] as? String ?: defValue
    override fun getStringSet(key: String, defValues: MutableSet<String>?) = defValues
    override fun getInt(key: String, defValue: Int) = values[key] as? Int ?: defValue
    override fun getLong(key: String, defValue: Long) = values[key] as? Long ?: defValue
    override fun getFloat(key: String, defValue: Float) = values[key] as? Float ?: defValue
    override fun getBoolean(key: String, defValue: Boolean) = values[key] as? Boolean ?: defValue
    override fun contains(key: String) = key in values
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val changes = mutableMapOf<String, Any?>()
        private val removed = mutableSetOf<String>()
        override fun putString(key: String, value: String?) = apply { changes[key] = value }
        override fun putStringSet(key: String, values: MutableSet<String>?) = apply { changes[key] = values }
        override fun putInt(key: String, value: Int) = apply { changes[key] = value }
        override fun putLong(key: String, value: Long) = apply { changes[key] = value }
        override fun putFloat(key: String, value: Float) = apply { changes[key] = value }
        override fun putBoolean(key: String, value: Boolean) = apply { changes[key] = value }
        override fun remove(key: String) = apply { removed += key }
        override fun clear() = apply { removed += values.keys }
        override fun commit(): Boolean { apply(); return true }
        override fun apply() {
            removed.forEach { values.remove(it) }
            values.putAll(changes)
        }
    }
}
