package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.EntityMapper
import com.basil.grocyscanner.data.remote.GrocyFeatures
import com.basil.grocyscanner.data.remote.GrocyUserEntityDto
import com.basil.grocyscanner.data.remote.GrocyUserfieldDto
import com.basil.grocyscanner.domain.model.EntitySetup
import com.basil.grocyscanner.domain.model.FieldDraft
import com.basil.grocyscanner.domain.model.FieldProblem
import com.basil.grocyscanner.domain.model.UserField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EntitySetupTest {

    @Test
    fun `a short name is the name typed, as Basil Web makes it`() {
        assertEquals("warranties", EntitySetup.slug("Warranties"))
        assertEquals("paint_colours", EntitySetup.slug("  Paint   colours "))
        assertEquals("cafe_wines", EntitySetup.slug("Café Wines!"))
        assertEquals("kids_books", EntitySetup.slug("Kid's books"))
        assertEquals("a_b", EntitySetup.slug("a - b"))
        // No-break and other Unicode spaces count as spaces, as in JavaScript
        assertEquals("house_plants", EntitySetup.slug("House\u00A0plants\u3000"))
        // What has no Latin letters to keep comes out empty
        assertEquals("", EntitySetup.slug("植物"))
        assertEquals("", EntitySetup.slug("!!!"))
        assertEquals(40, EntitySetup.slug("x".repeat(60)).length)
        // Compatibility forms fold: ﬁ is fi, ² is 2
        assertEquals("fig2", EntitySetup.slug("ﬁg²"))
    }

    @Test
    fun `a new entity's name is kept apart from the others`() {
        assertEquals("plants", EntitySetup.entityName("Plants", emptyList()))
        assertEquals("plants_2", EntitySetup.entityName("Plants", listOf("plants")))
        assertEquals("plants_3", EntitySetup.entityName("Plants!", listOf("plants", "plants_2")))
        // Nothing to make a name from, and names that would start with a digit
        assertEquals("list", EntitySetup.entityName("植物", emptyList()))
        assertEquals("list_2", EntitySetup.entityName("???", listOf("list")))
        assertEquals("list_2024_trips", EntitySetup.entityName("2024 trips", emptyList()))
        assertEquals("list_2024_trips_2", EntitySetup.entityName("2024 trips", listOf("list_2024_trips")))
    }

    @Test
    fun `a new field's name is kept apart from the entity's other fields`() {
        assertEquals("expires", EntitySetup.fieldName("Expires", emptyList()))
        assertEquals("expires_2", EntitySetup.fieldName("Expires", listOf("expires")))
        assertEquals("field", EntitySetup.fieldName("—", emptyList()))
        assertEquals("field_2", EntitySetup.fieldName("", listOf("field")))
        assertEquals("f_1st_owner", EntitySetup.fieldName("1st owner", emptyList()))
    }

    private fun field(id: Int, sort: Int, name: String = "f$id") = UserField(name, null, UserField.TEXT, id = id, sortNumber = sort)

    @Test
    fun `a new field goes after the last`() {
        assertEquals(10, EntitySetup.nextSortNumber(emptyList()))
        assertEquals(40, EntitySetup.nextSortNumber(listOf(field(1, 30), field(2, 5))))
    }

    @Test
    fun `moving a field renumbers only those whose number changes`() {
        val fields = listOf(field(1, 10), field(2, 20), field(3, 30))
        assertEquals(mapOf(2 to 10, 1 to 20), EntitySetup.move(fields, 2, -1))
        assertEquals(mapOf(3 to 20, 2 to 30), EntitySetup.move(fields, 2, 1))
        // Grocy's own numbers (0, 1, 1) become 10, 20, 30 for every field
        val grocys = listOf(field(1, 0), field(2, 1), field(3, 1))
        assertEquals(mapOf(1 to 20, 2 to 10, 3 to 30), EntitySetup.move(grocys, 2, -1))
        // The first can't go up, the last down, and an unknown field nowhere
        assertTrue(EntitySetup.move(fields, 1, -1).isEmpty())
        assertTrue(EntitySetup.move(fields, 3, 1).isEmpty())
        assertTrue(EntitySetup.move(fields, 9, 1).isEmpty())
    }

    @Test
    fun `a field needs a name, and a list needs a choice`() {
        assertEquals("Give it a name.", FieldDraft("  ").problem())
        assertEquals("Add at least one choice.", FieldDraft("Colour", UserField.PRESET, "\n  \n").problem())
        assertEquals("Add at least one choice.", FieldDraft("Tags", UserField.CHECKLIST).problem())
        assertNull(FieldDraft("Colour", UserField.PRESET, " Red \r\nBlue\n").problem())
        assertNull(FieldDraft("Expires", UserField.DATE).problem())
    }

    @Test
    fun `a field's name problems show on its name box, and another field's name is taken`() {
        val others = listOf(UserField("store", "Store", UserField.TEXT), UserField("serial_no", null, UserField.TEXT))
        assertEquals(FieldProblem("Give it a name.", onName = true), FieldDraft(" ").check(others, "Warranties"))
        assertEquals(FieldProblem("Warranties already has a field called store.", onName = true), FieldDraft(" store ").check(others, "Warranties"))
        assertEquals(true, FieldDraft("Serial_No").check(others)?.onName)
        assertEquals(FieldProblem("Add at least one choice."), FieldDraft("Colour", UserField.PRESET).check(others))
        assertNull(FieldDraft("Price", UserField.MONEY).check(others))
    }

    @Test
    fun `only a list keeps its choices, one a line and trimmed`() {
        assertEquals("Red\nBlue", FieldDraft("Colour", UserField.PRESET, " Red \r\n\nBlue\n").config())
        assertNull(FieldDraft("Notes", UserField.LONG_TEXT, "left over").config())
    }

    @Test
    fun `a field opens as it is saved`() {
        val draft = FieldDraft.of(UserField("colour", "Colour", UserField.PRESET, required = true, options = listOf("Red", "Blue")))
        assertEquals(FieldDraft("Colour", UserField.PRESET, "Red\nBlue", required = true), draft)
        assertEquals(FieldDraft(""), FieldDraft.of(null))
        assertTrue(FieldDraft("").onCards)
        assertFalse(FieldDraft.of(UserField("isbn", "ISBN", UserField.TEXT, onCards = false)).onCards)
        assertEquals("One from a list: Red, Blue", EntitySetup.describe(UserField("c", null, UserField.PRESET, options = listOf("Red", "Blue"))))
        assertEquals("Date", EntitySetup.describe(UserField("d", null, UserField.DATE)))
        assertEquals("custom-type", EntitySetup.kindLabel("custom-type"))
    }

    @Test
    fun `entities keep their side menu and their fields' ids and order`() {
        val entities = EntityMapper.toEntities(
            listOf(GrocyUserEntityDto(id = 4, name = "plants", caption = "Plants", showInSidebarMenu = 1), GrocyUserEntityDto(id = 5, name = "wines")),
            listOf(
                GrocyUserfieldDto(id = 12, name = "water", entity = "userentity-plants", sortNumber = 20),
                GrocyUserfieldDto(id = 11, name = "name", entity = "userentity-plants", sortNumber = 10),
            ),
        )
        val plants = entities.first { it.name == "plants" }
        assertTrue(plants.showInMenu)
        assertFalse(entities.first { it.name == "wines" }.showInMenu)
        assertEquals(listOf(11 to 10, 12 to 20), plants.fields.map { it.id to it.sortNumber })
    }

    @Test
    fun `only an admin adds an entity on Basil Server, anyone does on grocy`() {
        assertTrue(GrocyFeatures().canAddEntity)
        assertFalse(GrocyFeatures(modules = mapOf("entity:4" to "manage"), admin = false).canAddEntity)
        assertTrue(GrocyFeatures(modules = emptyMap(), admin = true).canAddEntity)
    }
}
