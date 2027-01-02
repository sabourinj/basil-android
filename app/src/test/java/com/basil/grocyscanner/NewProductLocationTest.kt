package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.NewProductLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// Where a new product goes when nothing chooses one (hub issue #80): the same rule as Basil Web and iOS
class NewProductLocationTest {

    // Listed by name, as the app lists them: Basement first, though it was added last
    private val locations = listOf(3 to "Basement", 1 to "Pantry", 2 to "Kitchen Fridge")

    @Test
    fun `the user's preset wins when it names a location`() {
        assertEquals(3, NewProductLocation.pick(locations, presetId = 3, produce = false))
        assertEquals(3, NewProductLocation.pick(locations, presetId = 3, produce = true))
    }

    @Test
    fun `a preset that's unset or names no location is ignored`() {
        assertEquals(1, NewProductLocation.pick(locations, presetId = -1, produce = false))
        assertEquals(1, NewProductLocation.pick(locations, presetId = 0, produce = false))
        assertEquals(1, NewProductLocation.pick(locations, presetId = 99, produce = false))
        assertEquals(1, NewProductLocation.pick(locations, presetId = null, produce = false))
    }

    @Test
    fun `produce goes to the first fridge by id, and only produce`() {
        val fridges = locations + (5 to "Garage refrigerator")
        assertEquals(2, NewProductLocation.pick(fridges, presetId = null, produce = true))
        assertEquals(5, NewProductLocation.pick(listOf(1 to "Pantry", 5 to "Garage REFRIGERATOR"), null, produce = true))
        assertEquals(1, NewProductLocation.pick(fridges, presetId = null, produce = false))
    }

    @Test
    fun `a location named Default comes before the first added`() {
        val withDefault = locations + (7 to "  default ")
        assertEquals(7, NewProductLocation.pick(withDefault, presetId = null, produce = false))
        // A fridge still wins for produce
        assertEquals(2, NewProductLocation.pick(withDefault, presetId = null, produce = true))
        // Only the whole name
        assertEquals(1, NewProductLocation.pick(locations + (8 to "Default shelf"), null, produce = false))
    }

    @Test
    fun `otherwise the lowest id, not the first by name`() {
        assertEquals(1, NewProductLocation.pick(locations, presetId = null, produce = false))
        assertEquals(4, NewProductLocation.pick(listOf(9 to "Attic", 4 to "Cellar"), null, produce = true))
    }

    @Test
    fun `no locations, no location`() {
        assertNull(NewProductLocation.pick(emptyList(), presetId = 3, produce = true))
    }

    @Test
    fun `the server's setting reads as an id or unset`() {
        assertEquals(5, NewProductLocation.parsePreset("5"))
        assertEquals(5, NewProductLocation.parsePreset(" 5.0 "))
        assertNull(NewProductLocation.parsePreset("-1"))
        assertNull(NewProductLocation.parsePreset(""))
        assertNull(NewProductLocation.parsePreset(null))
        assertNull(NewProductLocation.parsePreset("none"))
    }
}
