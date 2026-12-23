package com.basil.grocyscanner

import android.content.SharedPreferences
import com.basil.grocyscanner.ui.theme.ThemeChoice
import org.junit.Assert.assertEquals
import org.junit.Test

/** The Theme setting, kept on the device as Basil Web keeps basil.theme: System unless set. */
class ThemeChoiceTest {

    @Test
    fun systemUntilChosen() {
        assertEquals(ThemeChoice.SYSTEM, ThemeChoice.load(ThemePrefs(null)))
        assertEquals(ThemeChoice.SYSTEM, ThemeChoice.load(ThemePrefs("sepia")))
    }

    @Test
    fun readsWhatWasSaved() {
        ThemeChoice.entries.forEach { assertEquals(it, ThemeChoice.load(ThemePrefs(it.prefValue))) }
    }

    @Test
    fun offersWhatWebOffers() {
        assertEquals(listOf("System", "Light", "Dark"), ThemeChoice.entries.map { it.label })
        assertEquals("Light or dark, as this device is set", ThemeChoice.SYSTEM.description)
    }
}

/** Just enough SharedPreferences for the theme. */
private class ThemePrefs(private val theme: String?) : SharedPreferences {
    override fun getAll(): MutableMap<String, *> = mutableMapOf<String, Any>()
    override fun getString(key: String, defValue: String?) = if (key == ThemeChoice.PREF_KEY) theme ?: defValue else defValue
    override fun getStringSet(key: String, defValues: MutableSet<String>?) = defValues
    override fun getInt(key: String, defValue: Int) = defValue
    override fun getLong(key: String, defValue: Long) = defValue
    override fun getFloat(key: String, defValue: Float) = defValue
    override fun getBoolean(key: String, defValue: Boolean) = defValue
    override fun contains(key: String) = key == ThemeChoice.PREF_KEY && theme != null
    override fun edit(): SharedPreferences.Editor = throw UnsupportedOperationException()
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
}
