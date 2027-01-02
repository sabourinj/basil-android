package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.EntityMapper
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocySystemInfoDto
import com.basil.grocyscanner.data.remote.GrocyUserEntityDto
import com.basil.grocyscanner.data.remote.GrocyUserfieldDto
import com.basil.grocyscanner.domain.model.FieldCodes
import com.basil.grocyscanner.domain.model.FieldDraft
import com.basil.grocyscanner.domain.model.FieldLookup
import com.basil.grocyscanner.domain.model.FieldLookupSetting
import com.basil.grocyscanner.domain.model.LookupAttribute
import com.basil.grocyscanner.domain.model.LookupResult
import com.basil.grocyscanner.domain.model.FieldLookupSource
import com.basil.grocyscanner.domain.model.UserField
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldLookupTest {

    private val books = FieldLookupSource(
        id = "books",
        name = "Books",
        code = "ISBN",
        attributes = listOf(
            LookupAttribute("title", "Title"),
            LookupAttribute("subtitle", "Subtitle"),
            LookupAttribute("authors", "Authors"),
            LookupAttribute("publisher", "Publisher"),
            LookupAttribute("year", "Year", LookupAttribute.NUMBER),
            LookupAttribute("pages", "Pages", LookupAttribute.NUMBER),
            LookupAttribute("cover", "Cover", LookupAttribute.IMAGE),
        ),
    )

    private val fields = listOf(
        UserField("isbn", "ISBN", UserField.TEXT, scanBarcode = true),
        UserField("title", "Title", UserField.TEXT),
        UserField("author", "Author", UserField.TEXT),
        UserField("published", "Year", UserField.WHOLE_NUMBER),
        UserField("photo", "Cover", UserField.IMAGE),
        UserField("read", "Read", UserField.CHECKBOX),
        UserField("shelf", "Shelf", UserField.PRESET, options = listOf("Fiction", "Reference")),
    )

    private val setting = FieldLookupSetting("books", mapOf("title" to "title", "authors" to "author", "year" to "published", "cover" to "photo"))

    private val found = LookupResult(
        source = "books",
        code = "9780306406157",
        foundIn = "Open Library",
        values = mapOf("title" to "Dune", "authors" to "Frank Herbert", "year" to "1965", "cover" to "https://covers.openlibrary.org/b/id/1-L.jpg", "pages" to ""),
    )

    // ------------------------------------------------------------------ codes

    @Test
    fun `ISBNs are checked by their check digit, with hyphens and an X allowed`() {
        assertEquals("9780306406157", FieldCodes.isbn("978-0-306-40615-7"))
        assertNull(FieldCodes.isbn("978-0-306-40615-8"))
        assertEquals("080442957X", FieldCodes.isbn("0-8044-2957-x"))
        assertEquals("0306406152", FieldCodes.isbn("0306406152"))
        assertNull(FieldCodes.isbn("0306406153"))
        assertNull(FieldCodes.isbn("12345"))
        // Only 978 and 979 are books
        assertNull(FieldCodes.isbn("4006381333931"))
    }

    @Test
    fun `VINs are 17 letters and digits without I, O or Q`() {
        assertEquals("1HGCM82633A004352", FieldCodes.vin("1hgcm82633a004352"))
        assertNull(FieldCodes.vin("1HGCM82633A00435"))
        assertNull(FieldCodes.vin("1HGCM82633A00435O"))
    }

    @Test
    fun `DOIs lose their doi_org address or doi prefix`() {
        assertEquals("10.1000/xyz123", FieldCodes.doi("https://doi.org/10.1000/xyz123"))
        assertEquals("10.1000/xyz123", FieldCodes.doi("doi: 10.1000/xyz123"))
        assertEquals("10.1038/nphys1170", FieldCodes.doi("10.1038/nphys1170"))
        assertNull(FieldCodes.doi("11.1000/xyz"))
    }

    @Test
    fun `barcodes are 6 to 14 digits, with the GS1 check digit known`() {
        assertEquals("4006381333931", FieldCodes.clean("music", "4006381333931"))
        assertNull(FieldCodes.clean("products", "12345"))
        assertNull(FieldCodes.clean("products", "12345abc"))
        assertTrue(FieldCodes.eanCheck("4006381333931"))
        assertTrue(FieldCodes.eanCheck("036000291452"))
        assertFalse(FieldCodes.eanCheck("4006381333932"))
    }

    @Test
    fun `a typed code is looked up once it's finished and can't grow`() {
        assertTrue(FieldCodes.isComplete("books", "9780306406157"))
        // An ISBN-10 that starts 978 may be an ISBN-13 being typed
        assertFalse(FieldCodes.isComplete("books", "9780306406"))
        assertTrue(FieldCodes.isComplete("books", "0306406152"))
        assertFalse(FieldCodes.isComplete("books", "978030640615"))
        assertTrue(FieldCodes.isComplete("vehicles", "1HGCM82633A004352"))
        assertTrue(FieldCodes.isComplete("music", "4006381333931"))
        // A UPC may be an EAN's start; a DOI has no set length: both wait for the field to be left
        assertFalse(FieldCodes.isComplete("music", "036000291452"))
        assertFalse(FieldCodes.isComplete("papers", "10.1000/xyz123"))
        // Movies: a disc's barcode is looked up at once, a typed title when the field is left
        assertTrue(FieldCodes.isComplete("movies", "0883929039159"))
        assertFalse(FieldCodes.isComplete("movies", "The Matrix"))
        assertEquals("The Matrix (1999)", FieldCodes.clean("movies", "  The Matrix (1999) "))
    }

    // ------------------------------------------------------------------ the field's setting

    @Test
    fun `a lookup reads as JSON text or an object, and anything else is none`() {
        val text = FieldLookupSetting.parse(JsonPrimitive("""{"source":"books","fill":{"title":"title","year":" "}}"""))
        assertEquals(FieldLookupSetting("books", mapOf("title" to "title")), text)
        val obj = FieldLookupSetting.parse(JsonObject(mapOf("source" to JsonPrimitive("music"))))
        assertEquals(FieldLookupSetting("music"), obj)
        assertNull(FieldLookupSetting.parse(null))
        assertNull(FieldLookupSetting.parse(JsonNull))
        assertNull(FieldLookupSetting.parse(JsonPrimitive("not json")))
        assertNull(FieldLookupSetting.parse(JsonPrimitive("""{"fill":{}}""")))
    }

    @Test
    fun `userfields from Basil Server carry their scan button and lookup`() {
        val dto = GrocyJson.decodeFromString<List<GrocyUserfieldDto>>(
            """[{"id":1,"name":"isbn","entity":"userentity-library","type":"text-single-line","scan_barcode":1,
                 "lookup":"{\"source\":\"books\",\"fill\":{\"title\":\"title\"}}"},
                {"id":2,"name":"title","entity":"userentity-library","type":"text-single-line","scan_barcode":0,"lookup":null},
                {"id":3,"name":"notes","entity":"userentity-library","type":"text-multi-line"}]""",
        )
        val entity = EntityMapper.toEntities(listOf(GrocyUserEntityDto(1, "library")), dto).single()
        val isbn = entity.fields.first { it.name == "isbn" }
        assertTrue(isbn.scanBarcode)
        assertEquals(FieldLookupSetting("books", mapOf("title" to "title")), isbn.lookup)
        // grocy sends neither
        entity.fields.filter { it.name != "isbn" }.forEach {
            assertFalse(it.scanBarcode)
            assertNull(it.lookup)
        }
    }

    @Test
    fun `field_scan and field_lookup come from the server's features`() {
        val basil = GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"server":{"features":["field_scan","field_lookup"]}}""")
        assertTrue(basil.fieldScan)
        assertTrue(basil.fieldLookup)
        val grocy = GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"grocy_version":{"Version":"4.5.0"}}""")
        assertFalse(grocy.fieldScan)
        assertFalse(grocy.fieldLookup)
    }

    @Test
    fun `scan and lookup are saved only to a server that has them, and off for a kind without codes`() {
        val draft = FieldDraft("ISBN", UserField.TEXT, scanBarcode = true, lookup = setting)
        val both = FieldLookup.saved(draft, scan = true, lookup = true)
        assertEquals(JsonPrimitive(1), both["scan_barcode"])
        val lookup = both["lookup"]!!.jsonObject
        assertEquals("books", lookup["source"]!!.jsonPrimitive.content)
        assertEquals("author", lookup["fill"]!!.jsonObject["authors"]!!.jsonPrimitive.content)
        assertTrue(FieldLookup.saved(draft, scan = false, lookup = false).isEmpty())
        val asDate = FieldLookup.saved(draft.copy(type = UserField.DATE), scan = true, lookup = true)
        assertEquals(JsonPrimitive(0), asDate["scan_barcode"])
        assertEquals(JsonNull, asDate["lookup"])
        assertEquals(JsonNull, FieldLookup.saved(draft.copy(lookup = null), scan = false, lookup = true)["lookup"])
    }

    @Test
    fun `a field that isn't scanned saves no lookup, unless the server has no scanning`() {
        val unscanned = FieldDraft("ISBN", UserField.TEXT, scanBarcode = false, lookup = setting)
        val saved = FieldLookup.saved(unscanned, scan = true, lookup = true)
        assertEquals(JsonPrimitive(0), saved["scan_barcode"])
        assertEquals(JsonNull, saved["lookup"])
        val noScanning = FieldLookup.saved(unscanned, scan = false, lookup = true)
        assertEquals("books", noScanning["lookup"]!!.jsonObject["source"]!!.jsonPrimitive.content)
    }

    @Test
    fun `an item's form puts scanned fields first, each group in its own order`() {
        val list = listOf(
            UserField("title", "Title", UserField.TEXT),
            UserField("isbn", "ISBN", UserField.TEXT, scanBarcode = true),
            UserField("notes", "Notes", UserField.LONG_TEXT, scanBarcode = true),
            UserField("year", "Year", UserField.WHOLE_NUMBER),
            UserField("upc", "UPC", UserField.TEXT, scanBarcode = true),
        )
        assertEquals(listOf("isbn", "upc", "title", "notes", "year"), FieldLookup.formOrder(list, canScan = true).map { it.name })
        assertEquals(list, FieldLookup.formOrder(list, canScan = false))
    }

    @Test
    fun `a field saved with a lookup but no scan opens with scan on`() {
        val field = UserField("isbn", "ISBN", UserField.TEXT, scanBarcode = false, lookup = setting)
        val draft = FieldDraft.of(field, canScan = true)
        assertTrue(draft.scanBarcode)
        assertEquals(setting, draft.lookup)
        assertFalse(FieldDraft.of(field, canScan = false).scanBarcode)
        assertFalse(FieldDraft.of(field.copy(lookup = null), canScan = true).scanBarcode)
    }

    @Test
    fun `a code goes in single-line text and number fields`() {
        assertTrue(FieldLookup.holdsCode(UserField.TEXT))
        assertTrue(FieldLookup.holdsCode(UserField.WHOLE_NUMBER))
        assertTrue(FieldLookup.holdsCode(UserField.NUMBER))
        assertFalse(FieldLookup.holdsCode(UserField.LONG_TEXT))
        assertFalse(FieldLookup.holdsCode(UserField.DATE))
    }

    // ------------------------------------------------------------------ which field each attribute fills

    @Test
    fun `fields are matched to attributes by name or caption, pictures only to pictures`() {
        val fill = FieldLookup.suggestFill(books, fields, codeField = "isbn")
        assertEquals(
            mapOf("title" to "title", "authors" to "author", "year" to "published", "cover" to "photo"),
            fill,
        )
        val cover = books.attributes.first { it.id == "cover" }
        assertEquals(listOf("photo"), FieldLookup.targets(cover, fields, "isbn").map { it.name })
        val title = books.attributes.first { it.id == "title" }
        val titleTargets = FieldLookup.targets(title, fields, "isbn").map { it.name }
        assertFalse("isbn" in titleTargets)
        assertFalse("photo" in titleTargets)
        assertFalse("read" in titleTargets)
    }

    @Test
    fun `one field is filled by one attribute`() {
        val two = listOf(UserField("code", "Code", UserField.TEXT), UserField("title", "Title", UserField.TEXT))
        val music = FieldLookupSource("music", "Music", "Barcode", attributes = listOf(LookupAttribute("title", "Album"), LookupAttribute("label", "Title")))
        assertEquals(mapOf("title" to "title"), FieldLookup.suggestFill(music, two, "code"))
    }

    // ------------------------------------------------------------------ filling an item

    @Test
    fun `a lookup fills empty fields and asks before replacing filled ones`() {
        val values = mapOf("isbn" to "9780306406157", "title" to "", "author" to "F. Herbert", "published" to "", "photo" to "")
        val merged = FieldLookup.merge(fields, setting, found, values)
        assertEquals(mapOf("title" to "Dune", "published" to "1965"), merged.fill)
        assertEquals(mapOf("author" to "Frank Herbert"), merged.replace)
        assertEquals(mapOf("photo" to "https://covers.openlibrary.org/b/id/1-L.jpg"), merged.pictures)
        assertTrue(merged.replacePictures.isEmpty())
        assertTrue(merged.asksFirst)
    }

    @Test
    fun `the same value already there isn't asked about, nor is a default left alone`() {
        val values = mapOf("title" to "Dune", "author" to "Unknown", "published" to "")
        val merged = FieldLookup.merge(fields, setting, found, values, baseline = mapOf("author" to "Unknown"))
        assertEquals(mapOf("author" to "Frank Herbert", "published" to "1965"), merged.fill)
        assertTrue(merged.replace.isEmpty())
    }

    @Test
    fun `a picture already there or chosen is asked about`() {
        val chosen = FieldLookup.merge(fields, setting, found, emptyMap(), pictures = setOf("photo"))
        assertEquals(mapOf("photo" to found.values["cover"]), chosen.replacePictures)
        val saved = FieldLookup.merge(fields, setting, found, mapOf("photo" to "YWJj_ZGVm"))
        assertEquals(mapOf("photo" to found.values["cover"]), saved.replacePictures)
        assertTrue(saved.pictures.isEmpty())
    }

    @Test
    fun `values that don't fit their field are left out`() {
        val odd = found.copy(values = mapOf("year" to "c. 1965?", "title" to "Dune\nMessiah", "cover" to "not a link"))
        val merged = FieldLookup.merge(fields, setting, odd, emptyMap())
        assertEquals(mapOf("published" to "1965", "title" to "Dune Messiah"), merged.fill)
        assertTrue(merged.pictures.isEmpty())
        val shelf = fields.first { it.name == "shelf" }
        assertEquals("Fiction", FieldLookup.fit(shelf, "fiction"))
        assertNull(FieldLookup.fit(shelf, "Poetry"))
        assertNull(FieldLookup.fit(fields.first { it.name == "published" }, "unknown"))
        assertEquals("1234.50", FieldLookup.fit(UserField("price", null, UserField.MONEY), "1,234.50"))
    }

    @Test
    fun `fields the setting names that are gone, and empty values, fill nothing`() {
        val stale = setting.copy(fill = setting.fill + ("pages" to "deleted_field"))
        val merged = FieldLookup.merge(fields, stale, found, emptyMap())
        assertFalse("deleted_field" in merged.fill)
        assertEquals(setOf("title", "author", "published"), merged.fill.keys)
    }
}
