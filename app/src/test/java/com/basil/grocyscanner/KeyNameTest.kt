package com.basil.grocyscanner

import com.basil.grocyscanner.data.KeyName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** The name a phone sends for its own API key after pairing. */
class KeyNameTest {

    @Test
    fun theUsersOwnNameWins() {
        assertEquals("Sam's Pixel", KeyName.deviceName("  Sam's Pixel ", "Google", "Pixel 8"))
    }

    @Test
    fun otherwiseMakerAndModel() {
        assertEquals("Google Pixel 8", KeyName.deviceName(null, "Google", "Pixel 8"))
        assertEquals("Samsung SM-S911U", KeyName.deviceName("", "samsung", "SM-S911U"))
        assertEquals("Zebra TC52", KeyName.deviceName(null, "Zebra", "Zebra TC52"))
        assertEquals("PDA", KeyName.deviceName(null, "", "PDA"))
        assertEquals("Phone", KeyName.deviceName(null, null, null))
    }

    @Test
    fun aNewKeyIsNamedAgain() {
        assertEquals("abcd", KeyName.marker("xyz123abcd"))
        assertNotEquals(KeyName.marker("aaaa1111"), KeyName.marker("aaaa2222"))
    }
}
