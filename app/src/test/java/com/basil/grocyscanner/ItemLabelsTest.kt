package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.EntityMapper
import com.basil.grocyscanner.data.remote.GrocyFeatures
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocySystemInfoDto
import com.basil.grocyscanner.data.remote.GrocyUserEntityDto
import com.basil.grocyscanner.data.remote.GrocyUserfieldDto
import com.basil.grocyscanner.domain.model.EntityItem
import com.basil.grocyscanner.domain.model.EntityNumbering
import com.basil.grocyscanner.domain.model.EntityValues
import com.basil.grocyscanner.domain.model.FieldDraft
import com.basil.grocyscanner.domain.model.ItemCodeChange
import com.basil.grocyscanner.domain.model.ItemLabels
import com.basil.grocyscanner.domain.model.UserEntity
import com.basil.grocyscanner.domain.model.UserField
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Item labels for custom entities (Basil Server's item_labels): codes, numbering and what's sent. */
class ItemLabelsTest {

    private fun json(text: String) = GrocyJson.parseToJsonElement(text)

    private val library = UserEntity(
        id = 3,
        name = "library",
        caption = "Library",
        description = null,
        fields = listOf(UserField("title", "Title", UserField.TEXT)),
        codePrefix = "BK",
        codeNext = 12,
    )

    @Test
    fun `the feature is Basil Server's, and grocy has none`() {
        val basil = GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"server":{"features":["field_scan","item_labels"]}}""")
        assertTrue(basil.itemLabels)
        val older = GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"server":{"features":["field_scan"]}}""")
        assertFalse(older.itemLabels)
        val grocy = GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"grocy_version":{"Version":"4.5.0"}}""")
        assertFalse(grocy.itemLabels)
        // Off until the server says so
        assertFalse(GrocyFeatures().itemLabels)
    }

    @Test
    fun `hiding codes on cards is a feature of its own`() {
        val both = GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"server":{"features":["item_labels","codes_on_cards"]}}""")
        assertTrue(both.codesOnCards)
        val labelsOnly = GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"server":{"features":["item_labels"]}}""")
        assertFalse(labelsOnly.codesOnCards)
        assertFalse(GrocyFeatures().codesOnCards)
    }

    @Test
    fun `Print label follows grocy's label printer flag`() {
        fun features(text: String) = GrocyFeatures.from(json(text) as JsonObject)
        assertTrue(features("""{"FEATURE_FLAG_LABEL_PRINTER": true}""").labelPrinter)
        assertFalse(features("""{"FEATURE_FLAG_LABEL_PRINTER": false}""").labelPrinter)
        assertFalse(features("""{"FEATURE_FLAG_LABEL_PRINTER": "0"}""").labelPrinter)
    }

    @Test
    fun `an entity's numbering and a field's Print on label are read`() {
        val entities = GrocyJson.decodeFromString<List<GrocyUserEntityDto>>(
            """[{"id": 3, "name": "library", "caption": "Library", "code_prefix": "BK", "code_next": "12"},
                {"id": 4, "name": "plants", "code_prefix": "", "code_next": null}]""",
        )
        val fields = GrocyJson.decodeFromString<List<GrocyUserfieldDto>>(
            """[{"id": 1, "name": "title", "entity": "userentity-library", "type": "text-single-line", "on_label": 1},
                {"id": 2, "name": "author", "entity": "userentity-library", "type": "text-single-line", "on_label": "0"}]""",
        )
        val (lib, plants) = EntityMapper.toEntities(entities, fields)
        assertEquals("BK", lib.codePrefix)
        assertEquals(12, lib.codeNext)
        assertEquals(mapOf("title" to true, "author" to false), lib.fields.associate { it.name to it.onLabel })
        // An empty prefix numbers nothing; the next number starts at 1
        assertNull(plants.codePrefix)
        assertEquals(1, plants.codeNext)
    }

    @Test
    fun `grocy's entities and fields read without numbering`() {
        val entities = GrocyJson.decodeFromString<List<GrocyUserEntityDto>>("""[{"id": 3, "name": "library"}]""")
        val fields = GrocyJson.decodeFromString<List<GrocyUserfieldDto>>("""[{"id": 1, "name": "title", "entity": "userentity-library"}]""")
        val lib = EntityMapper.toEntities(entities, fields).single()
        assertNull(lib.codePrefix)
        assertFalse(lib.fields.single().onLabel)
    }

    @Test
    fun `items carry their basil_code`() {
        val items = EntityMapper.toItems(
            json(
                """[{"id": 7, "userentity_id": 3, "basil_code": "BK-0007", "userfields": {"title": "Dune"}},
                    {"id": 8, "userentity_id": 3, "basil_code": null, "userfields": {"title": "Emma"}},
                    {"id": 9, "userentity_id": 3, "basil_code": "  ", "userfields": {}},
                    {"id": 10, "userentity_id": 3}]""",
            ) as JsonArray,
        )
        assertEquals(listOf("BK-0007", null, null, null), items.map { it.code })
        assertEquals("Dune", items[0].values["title"])
    }

    @Test
    fun `an item is found by its code with its entity`() {
        val found = EntityMapper.toFoundItem(
            json(
                """{"entity": {"id": 3, "name": "library", "caption": "Library"},
                    "object": {"id": 7, "userentity_id": 3, "basil_code": "BK-0007", "userfields": {"title": "Dune"}}}""",
            ) as JsonObject,
        )
        assertNotNull(found)
        found!!
        assertEquals(3, found.entityId)
        assertEquals("Library", found.entityLabel)
        assertEquals(EntityItem(7, mapOf("title" to "Dune"), "BK-0007"), found.item)
        // Without a caption, its name
        val named = EntityMapper.toFoundItem(json("""{"entity": {"id": "4", "name": "plants", "caption": null}, "object": {"id": 1}}""") as JsonObject)
        assertEquals(4, named?.entityId)
        assertEquals("plants", named?.entityLabel)
        // Something else isn't an item
        assertNull(EntityMapper.toFoundItem(json("""{"error_message": "No item has the code X"}""") as JsonObject))
        assertNull(EntityMapper.toFoundItem(json("""{"entity": {"id": 3}}""") as JsonObject))
    }

    @Test
    fun `a printed label says its code`() {
        val sent = json("""{"product": "Dune", "grocycode": "BK-0012", "code_text": "BK-0012", "lines": ["Frank Herbert"], "entity": "Library"}""")
        assertEquals("BK-0012", EntityMapper.printedCode(sent as JsonObject))
        assertEquals("X1", EntityMapper.printedCode(json("""{"code_text": "X1"}""") as JsonObject))
        assertNull(EntityMapper.printedCode(json("""{"product": "Dune"}""") as JsonObject))
    }

    @Test
    fun `a prefix is cleaned as the server cleans it`() {
        assertEquals("BK", ItemLabels.cleanPrefix(" bk- "))
        assertEquals("", ItemLabels.cleanPrefix(" - "))
        assertNull(ItemLabels.prefixProblem(""))
        assertNull(ItemLabels.prefixProblem("bk-"))
        assertNull(ItemLabels.prefixProblem("ABCD1234"))
        assertNotNull(ItemLabels.prefixProblem("ABCDE12345"))
        assertNotNull(ItemLabels.prefixProblem("B K"))
        assertNotNull(ItemLabels.prefixProblem("BÜ"))
    }

    @Test
    fun `the next number is a whole number from 1`() {
        assertNull(ItemLabels.nextProblem("1"))
        assertNull(ItemLabels.nextProblem(" 42 "))
        assertNotNull(ItemLabels.nextProblem("0"))
        assertNotNull(ItemLabels.nextProblem(""))
        assertNotNull(ItemLabels.nextProblem("1.5"))
        assertNotNull(EntityNumbering("B K", "1").problem())
        assertNotNull(EntityNumbering("BK", "0").problem())
        assertNull(EntityNumbering("bk", "7").problem())
    }

    @Test
    fun `the hint shows how new items are numbered`() {
        assertEquals("New items are numbered BK-0001, BK-0002…", ItemLabels.numberingHint("bk", "1"))
        assertEquals("New items are numbered DVD-0041, DVD-0042…", ItemLabels.numberingHint("DVD-", "41"))
        assertEquals("New items are numbered BK-0001, BK-0002…", ItemLabels.numberingHint("BK", ""))
        assertTrue(ItemLabels.numberingHint("", "1").startsWith("Empty"))
        assertEquals("BK-12345", ItemLabels.formatCode("BK", 12345))
    }

    @Test
    fun `the entity saves its prefix, or null to stop numbering`() {
        assertEquals(
            mapOf("code_prefix" to JsonPrimitive("BK"), "code_next" to JsonPrimitive(5)),
            ItemLabels.entityFields("bk-", "5"),
        )
        assertEquals(mapOf("code_prefix" to JsonNull, "code_next" to JsonPrimitive(1)), ItemLabels.entityFields("", "1"))
        // A next number that doesn't read is left as it is
        assertEquals(mapOf("code_prefix" to JsonPrimitive("BK")), ItemLabels.entityFields("BK", ""))
    }

    @Test
    fun `codes show on cards unless the list turns them off`() {
        val entities = EntityMapper.toEntities(
            listOf(
                GrocyUserEntityDto(id = 1, name = "books", codesOnCards = 0),
                GrocyUserEntityDto(id = 2, name = "films", codesOnCards = 1),
                GrocyUserEntityDto(id = 3, name = "plants"),
            ),
            emptyList(),
        ).associateBy { it.name }
        val item = EntityItem(7, mapOf("title" to "Dune"), code = "BK-0007")
        assertEquals(false, entities.getValue("books").codesOnCards)
        assertNull(entities.getValue("books").cardCode(item))
        assertEquals("BK-0007", entities.getValue("films").cardCode(item))
        // A server without the setting: no switch, and codes show
        assertNull(entities.getValue("plants").codesOnCards)
        assertEquals("BK-0007", entities.getValue("plants").cardCode(item))
        // Read from JSON as Basil Server sends it
        val dto = GrocyJson.decodeFromString<GrocyUserEntityDto>("""{"id": 4, "name": "x", "codes_on_cards": "0"}""")
        assertEquals(0, dto.codesOnCards)
    }

    @Test
    fun `codes on cards is sent only when the server has it`() {
        assertEquals(JsonPrimitive(0), ItemLabels.entityFields("BK", "1", codesOnCards = false)["codes_on_cards"])
        assertEquals(JsonPrimitive(1), ItemLabels.entityFields("BK", "1", codesOnCards = true)["codes_on_cards"])
        assertFalse("codes_on_cards" in ItemLabels.entityFields("BK", "1"))
        assertNull(EntityNumbering("BK", "1", codesOnCards = false).problem())
    }

    @Test
    fun `Print on label is sent only to a server with item labels, and never for pictures`() {
        val title = FieldDraft("Title", UserField.TEXT, onLabel = true)
        assertEquals(mapOf("on_label" to JsonPrimitive(1)), ItemLabels.savedOnLabel(title, itemLabels = true))
        assertEquals(mapOf("on_label" to JsonPrimitive(0)), ItemLabels.savedOnLabel(title.copy(onLabel = false), itemLabels = true))
        assertEquals(mapOf("on_label" to JsonPrimitive(0)), ItemLabels.savedOnLabel(title.copy(type = UserField.IMAGE), itemLabels = true))
        assertEquals(emptyMap<String, Any>(), ItemLabels.savedOnLabel(title, itemLabels = false))
        assertFalse(FieldDraft("Cover", UserField.IMAGE).canBeOnLabel)
        assertFalse(FieldDraft("Receipt", UserField.FILE).canBeOnLabel)
        assertTrue(FieldDraft("Read", UserField.CHECKBOX).canBeOnLabel)
        // A field's draft keeps its tick
        assertTrue(FieldDraft.of(UserField("title", "Title", UserField.TEXT, onLabel = true)).onLabel)
    }

    @Test
    fun `a code change's body`() {
        assertEquals("""{"code":"LIB-42"}""", ItemLabels.codeBody(ItemCodeChange.Sticker(" LIB-42 ")).toString())
        assertEquals("{}", ItemLabels.codeBody(ItemCodeChange.Number).toString())
        assertEquals("""{"code":null}""", ItemLabels.codeBody(ItemCodeChange.Remove).toString())
    }

    @Test
    fun `a sticker's code is checked before asking the server`() {
        assertNull(ItemLabels.stickerProblem("LIB-42"))
        assertNull(ItemLabels.stickerProblem(" 9780441013593 "))
        assertNotNull(ItemLabels.stickerProblem("  "))
        assertNotNull(ItemLabels.stickerProblem("LIB 42"))
        assertNotNull(ItemLabels.stickerProblem("grcy:p:12"))
        assertNotNull(ItemLabels.stickerProblem("GRCY:B:1"))
        assertNotNull(ItemLabels.stickerProblem("x".repeat(65)))
        assertNotNull(ItemLabels.stickerProblem("café"))
    }

    @Test
    fun `an item takes a number only without a code, in an entity that numbers`() {
        assertTrue(ItemLabels.canNumber(library, EntityItem(1, emptyMap())))
        assertFalse(ItemLabels.canNumber(library, EntityItem(1, emptyMap(), "BK-0001")))
        assertFalse(ItemLabels.canNumber(library.copy(codePrefix = null), EntityItem(1, emptyMap())))
        assertFalse(ItemLabels.canNumber(library, null))
    }

    @Test
    fun `Scan asks for an item only with a code that could be one`() {
        assertTrue(ItemLabels.mayBeItemCode("BK-0007"))
        assertTrue(ItemLabels.mayBeItemCode("9780441013593"))
        assertFalse(ItemLabels.mayBeItemCode("grcy:p:12"))
        assertFalse(ItemLabels.mayBeItemCode("grcy:p:12:x"))
        assertFalse(ItemLabels.mayBeItemCode(""))
        assertFalse(ItemLabels.mayBeItemCode("two words"))
    }

    @Test
    fun `search finds an item by its code`() {
        val items = listOf(EntityItem(1, mapOf("title" to "Dune"), "BK-0007"), EntityItem(2, mapOf("title" to "Emma"), "BK-0008"))
        assertEquals(listOf(1), EntityValues.search(library, items, "bk-0007").map { it.id })
        assertEquals(listOf(1, 2), EntityValues.search(library, items, "bk").map { it.id })
    }

    @Test
    fun prefixIsFixedOnceALabelIsIssued() {
        val sticker = EntityItem(1, emptyMap(), "9780441013593")
        // Only a code numbered with its prefix counts; a sticker's doesn't
        assertFalse(ItemLabels.prefixIssued(library, listOf(sticker, EntityItem(2, emptyMap()))))
        assertTrue(ItemLabels.prefixIssued(library, listOf(sticker, EntityItem(3, emptyMap(), "bk-0001"))))
        assertFalse(ItemLabels.prefixIssued(library.copy(codePrefix = null), listOf(EntityItem(3, emptyMap(), "BK-0001"))))
        // Items not loaded: a next number past 1 says some were
        assertFalse(ItemLabels.prefixIssued(library.copy(codeNext = 1), null))
        assertTrue(ItemLabels.prefixIssued(library.copy(codeNext = 4), null))
    }
}
