package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.EntityMapper
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocyUserEntityDto
import com.basil.grocyscanner.data.remote.GrocyUserfieldDto
import com.basil.grocyscanner.domain.model.EntityItem
import com.basil.grocyscanner.domain.model.EntityValues
import com.basil.grocyscanner.domain.model.UserEntity
import com.basil.grocyscanner.domain.model.UserField
import kotlinx.serialization.json.JsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.util.Base64
import java.util.Locale

class CustomEntitiesTest {

    private val locale = Locale.US

    private val library = UserEntity(
        id = 1,
        name = "library",
        caption = "Library",
        description = null,
        fields = listOf(
            UserField("cover", null, UserField.IMAGE),
            UserField("year", "Year", UserField.WHOLE_NUMBER),
            UserField("title", "Title", UserField.TEXT, required = true),
            UserField("author", "Author", UserField.TEXT),
            UserField("read", "Read", UserField.CHECKBOX),
            UserField("notes", "Notes", UserField.LONG_TEXT),
        ),
    )

    private fun book(id: Int, vararg values: Pair<String, String>) = EntityItem(id, values.toMap())

    @Test
    fun `entities get their own fields in Grocy's order, sorted by name`() {
        val entities = EntityMapper.toEntities(
            entities = listOf(
                GrocyUserEntityDto(id = 2, name = "plants", caption = "Plants"),
                GrocyUserEntityDto(id = 1, name = "library", caption = "Library", description = "Our books"),
            ),
            fields = listOf(
                GrocyUserfieldDto(id = 1, name = "author", entity = "userentity-library", caption = "Author", type = "text-single-line", sortNumber = 2),
                GrocyUserfieldDto(id = 2, name = "title", entity = "userentity-library", caption = "Title", type = "text-single-line", sortNumber = 1, inputRequired = 1),
                GrocyUserfieldDto(id = 3, name = "shelf", entity = "userentity-library", type = "preset-list", sortNumber = 3, config = "Hall\r\nLiving room\n"),
                // Another entity's, and a product's
                GrocyUserfieldDto(id = 4, name = "watered", entity = "userentity-plants", type = "date"),
                GrocyUserfieldDto(id = 5, name = "leftover", entity = "products", type = "checkbox"),
            ),
        )
        assertEquals(listOf("Library", "Plants"), entities.map { it.label })
        val lib = entities[0]
        assertEquals("userentity-library", lib.fieldEntity)
        assertEquals(listOf("title", "author", "shelf"), lib.fields.map { it.name })
        assertTrue(lib.fields[0].required)
        assertEquals(listOf("Hall", "Living room"), lib.fields[2].options)
        assertEquals("shelf", lib.fields[2].label)
        assertEquals(listOf("watered"), entities[1].fields.map { it.name })
    }

    @Test
    fun `items come with their values from Basil Server, or without from Grocy`() {
        val server = GrocyJson.decodeFromString<JsonArray>(
            """[{"id":3,"userentity_id":1,"userfields":{"title":"Dune","year":1965,"read":true,"notes":null}}]""",
        )
        assertTrue(EntityMapper.hasValues(server))
        val item = EntityMapper.toItems(server).single()
        assertEquals(3, item.id)
        assertEquals(mapOf("title" to "Dune", "year" to "1965", "read" to "1", "notes" to ""), item.values)

        val grocy = GrocyJson.decodeFromString<JsonArray>("""[{"id":"4","userentity_id":"1"}]""")
        assertFalse(EntityMapper.hasValues(grocy))
        assertEquals(EntityItem(4, emptyMap()), EntityMapper.toItems(grocy).single())
        assertEquals(mapOf("price" to "4.5", "n" to "2"), EntityMapper.valuesOf(mapOf("price" to 4.5, "n" to 2.0)))
    }

    @Test
    fun `an item's title is its first text field with something in it`() {
        assertEquals("Dune", EntityValues.titleOf(library, book(1, "year" to "1965", "title" to "Dune", "author" to "Herbert"), locale))
        assertEquals("Herbert", EntityValues.titleOf(library, book(2, "author" to "Herbert"), locale))
        assertEquals("1965", EntityValues.titleOf(library, book(3, "year" to "1965"), locale))
        assertEquals("Library #4", EntityValues.titleOf(library, book(4, "read" to "1"), locale))
    }

    @Test
    fun `a card's details leave out the title, pictures, ticks and long text`() {
        val item = book(1, "title" to "Dune", "author" to "Herbert", "year" to "1965", "read" to "1", "notes" to "Great", "cover" to "abc_def")
        assertEquals(listOf("1965", "Herbert"), EntityValues.metaOf(library, item, "Dune", locale = locale))
        assertEquals(listOf("Read"), EntityValues.ticksOf(library, item))
        assertEquals("abc_def", EntityValues.pictureOf(library, item))
    }

    @Test
    fun `fields off cards leave the card but not the title or search`() {
        val hidden = setOf("cover", "author", "read", "title")
        val lib = library.copy(fields = library.fields.map { it.copy(onCards = it.name !in hidden) })
        val item = book(1, "title" to "Dune", "author" to "Herbert", "year" to "1965", "read" to "1", "cover" to "abc_def")
        assertEquals("Dune", EntityValues.titleOf(lib, item, locale))
        assertEquals(listOf("1965"), EntityValues.metaOf(lib, item, "Dune", locale = locale))
        assertEquals(emptyList<String>(), EntityValues.ticksOf(lib, item))
        assertNull(EntityValues.pictureOf(lib, item))
        assertEquals(listOf(1), EntityValues.search(lib, listOf(item), "herbert", locale).map { it.id })
    }

    @Test
    fun `a field shows on cards unless Grocy's show_as_column_in_tables says no`() {
        val fields = GrocyJson.decodeFromString<List<GrocyUserfieldDto>>(
            """[{"id": 1, "name": "title", "entity": "userentity-library", "show_as_column_in_tables": 1},
                {"id": 2, "name": "isbn", "entity": "userentity-library", "show_as_column_in_tables": "0"},
                {"id": 3, "name": "shelf", "entity": "userentity-library", "show_as_column_in_tables": false},
                {"id": 4, "name": "author", "entity": "userentity-library", "show_as_column_in_tables": true},
                {"id": 5, "name": "notes", "entity": "userentity-library"}]""",
        )
        val lib = EntityMapper.toEntities(listOf(GrocyUserEntityDto(id = 1, name = "library")), fields).single()
        assertEquals(
            mapOf("title" to true, "isbn" to false, "shelf" to false, "author" to true, "notes" to true),
            lib.fields.associate { it.name to it.onCards },
        )
    }

    @Test
    fun `search finds every word, and items sort by title with numbers in order`() {
        val items = listOf(
            book(1, "title" to "Book 10", "author" to "Ann"),
            book(2, "title" to "book 2", "author" to "Bob"),
            book(3, "title" to "Atlas", "author" to "Ann Lee"),
        )
        assertEquals(listOf(3, 2, 1), EntityValues.search(library, items, "", locale).map { it.id })
        assertEquals(listOf(3, 1), EntityValues.search(library, items, "ann", locale).map { it.id })
        assertEquals(listOf(3), EntityValues.search(library, items, "lee ann", locale).map { it.id })
        assertEquals(emptyList<Int>(), EntityValues.search(library, items, "zebra", locale).map { it.id })
    }

    @Test
    fun `values read as words by their type`() {
        fun shown(type: String, v: String) = EntityValues.shown(UserField("f", "Signed", type), v, locale)
        assertEquals("1964", shown(UserField.WHOLE_NUMBER, "1964"))
        assertEquals("1,234.5", shown(UserField.NUMBER, "1234.5"))
        assertEquals("$4.50", shown(UserField.MONEY, "4.5"))
        assertEquals("Signed", shown(UserField.CHECKBOX, "1"))
        assertEquals("", shown(UserField.CHECKBOX, "0"))
        assertEquals("Dec 19, 2026", shown(UserField.DATE, "2026-12-19"))
        assertTrue(shown(UserField.DATETIME, "2026-12-19 18:30:00").startsWith("Dec 19, 2026"))
        assertEquals("a, b", shown(UserField.CHECKLIST, "a,b,"))
        assertEquals("Shop", shown(UserField.LINK_WITH_TITLE, """{"title":"Shop","link":"https://x"}"""))
        assertEquals("", shown(UserField.IMAGE, "abc"))
        assertEquals("Bold text", shown(UserField.TEXT, "<b>Bold</b> text"))
        val b64 = Base64.getEncoder()
        val file = b64.encodeToString("stored.pdf".toByteArray()) + "_" + b64.encodeToString("Manual.pdf".toByteArray())
        assertEquals("Manual.pdf", shown(UserField.FILE, file))
    }

    @Test
    fun `links with a title go to and from Grocy's JSON`() {
        val value = EntityValues.linkValue("My \"shop\"", "https://example.com/a")
        assertEquals("My \"shop\"", EntityValues.parseLink(value).title)
        assertEquals("https://example.com/a", EntityValues.parseLink(value).link)
        assertEquals("", EntityValues.linkValue(" ", ""))
        // A plain address saved before it had a title
        assertEquals("https://old", EntityValues.parseLink("https://old").link)
    }

    @Test
    fun `checklists tick and untick, and checkboxes read Grocy's ways of saying yes`() {
        assertEquals("a,c", EntityValues.toggleChecklist("a,b,c", "b"))
        assertEquals("a,b", EntityValues.toggleChecklist("a", "b"))
        assertEquals("b", EntityValues.toggleChecklist("", "b"))
        assertTrue(EntityValues.truthy("1"))
        assertTrue(EntityValues.truthy("true"))
        assertFalse(EntityValues.truthy("0"))
        assertFalse(EntityValues.truthy(null))
    }

    @Test
    fun `a pick field's summary lists what's chosen in the options' order`() {
        val pick = UserField(name = "genre", caption = "Genre", type = UserField.PRESET, options = listOf("Fiction", "History"))
        val tags = UserField(name = "tags", caption = "Tags", type = UserField.CHECKLIST, options = listOf("Signed", "Gift", "Favorite"))
        assertEquals("History", EntityValues.pickedSummary(pick, "History"))
        assertNull(EntityValues.pickedSummary(pick, ""))
        assertEquals("Signed, Favorite", EntityValues.pickedSummary(tags, "Favorite,Signed"))
        assertEquals("Gift, Old", EntityValues.pickedSummary(tags, "Old,Gift"))
        assertNull(EntityValues.pickedSummary(tags, null))
    }

    @Test
    fun `a new item starts from its fields' defaults, now as today`() {
        val entity = UserEntity(
            1, "log", null, null,
            listOf(
                UserField("day", null, UserField.DATE, defaultValue = "now"),
                UserField("at", null, UserField.DATETIME, defaultValue = "now"),
                UserField("kind", null, UserField.PRESET, defaultValue = "Hall"),
                UserField("note", null, UserField.TEXT),
            ),
        )
        val now = LocalDateTime.of(2026, 12, 19, 9, 5, 7, 99)
        assertEquals(
            mapOf("day" to "2026-12-19", "at" to "2026-12-19 09:05:07", "kind" to "Hall", "note" to ""),
            EntityValues.defaults(entity, now),
        )
        assertEquals("log", entity.label)
    }

    @Test
    fun `a required field left empty is found, but never a checkbox`() {
        assertEquals("title", EntityValues.missingRequired(library, mapOf("title" to " "))?.name)
        assertNull(EntityValues.missingRequired(library, mapOf("title" to "Dune")))
        val ticked = UserEntity(2, "x", null, null, listOf(UserField("ok", null, UserField.CHECKBOX, required = true)))
        assertNull(EntityValues.missingRequired(ticked, emptyMap()))
    }
}
