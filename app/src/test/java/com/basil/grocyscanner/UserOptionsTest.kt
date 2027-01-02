package com.basil.grocyscanner

import android.content.SharedPreferences
import com.basil.grocyscanner.data.GeminiAccess
import com.basil.grocyscanner.data.remote.BasilMeDto
import com.basil.grocyscanner.data.remote.GrocyJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What an admin sets for a user on Basil Server (/api/basil/me): Scan only, and AI allowed. */
class UserOptionsTest {

    @Test
    fun readsTheServersAnswer() {
        assertEquals(BasilMeDto(scanOnly = true, aiAllowed = false),
            GrocyJson.decodeFromString<BasilMeDto>("""{"scan_only":true,"ai_allowed":false}"""))
        assertEquals(BasilMeDto(), GrocyJson.decodeFromString<BasilMeDto>("{}"))
    }

    @Test
    fun aiNotAllowedMeansNoKeyWorks() {
        val prefs = MemoryPrefs(mapOf(GeminiAccess.PREF_OWN_KEY to "AIzaOwnKey", GeminiAccess.PREF_ENABLED to true))
        assertTrue(GeminiAccess.resolve(prefs) is GeminiAccess.OwnKey)
        prefs.values[GeminiAccess.PREF_ALLOWED] = false
        assertNull(GeminiAccess.resolve(prefs))
        assertNull(GeminiAccess.available(prefs))
    }
}

/** On Basil Server the server's key wins; a key saved on the device only works on grocy. */
class GeminiServerFirstTest {
    private fun prefs(vararg extra: Pair<String, Any>) = MemoryPrefs(mapOf(
        GeminiAccess.PREF_OWN_KEY to "AIzaOwnKey", GeminiAccess.PREF_ENABLED to true,
        "API_URL" to "https://basil.example.com/api", "API_TOKEN" to "token", *extra,
    ))

    @Test
    fun onGrocyTheDevicesKeyIsUsed() {
        assertTrue(GeminiAccess.resolve(prefs()) is GeminiAccess.OwnKey)
    }

    @Test
    fun onBasilServerItsKeyWinsOverTheDevices() {
        val p = prefs(GeminiAccess.PREF_BASIL_SERVER to true, GeminiAccess.PREF_SERVER to true)
        assertTrue(GeminiAccess.resolve(p) is GeminiAccess.Server)
    }

    @Test
    fun onBasilServerWithoutAKeyTheDevicesIsNotUsed() {
        assertNull(GeminiAccess.resolve(prefs(GeminiAccess.PREF_BASIL_SERVER to true)))
    }
}

/** Just enough SharedPreferences for GeminiAccess. */
private class MemoryPrefs(initial: Map<String, Any>) : SharedPreferences {
    val values = initial.toMutableMap()
    override fun getAll(): MutableMap<String, *> = values
    override fun getString(key: String, defValue: String?) = values[key] as? String ?: defValue
    override fun getStringSet(key: String, defValues: MutableSet<String>?) = defValues
    override fun getInt(key: String, defValue: Int) = values[key] as? Int ?: defValue
    override fun getLong(key: String, defValue: Long) = values[key] as? Long ?: defValue
    override fun getFloat(key: String, defValue: Float) = values[key] as? Float ?: defValue
    override fun getBoolean(key: String, defValue: Boolean) = values[key] as? Boolean ?: defValue
    override fun contains(key: String) = key in values
    override fun edit(): SharedPreferences.Editor = throw UnsupportedOperationException()
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
}
