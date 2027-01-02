package com.basil.grocyscanner.domain.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** One thing a lookup source knows about a code: a book's title, an album's cover. */
data class LookupAttribute(val id: String, val name: String, val type: String = TEXT) {
    val isImage: Boolean get() = type == IMAGE

    companion object {
        const val TEXT = "text"
        const val NUMBER = "number"
        const val IMAGE = "image"
    }
}

/** A public database Basil Server can look a code up in (GET /api/basil/lookup): books by ISBN, cars by VIN. */
data class FieldLookupSource(
    val id: String,
    val name: String,
    // What the code is called: ISBN, VIN, DOI, Barcode
    val code: String,
    val hint: String = "",
    val attributes: List<LookupAttribute> = emptyList(),
)

/**
 * A field's lookup (Basil Server's userfields.lookup): which [source] its code is looked up in,
 * and which of the entity's fields each of the source's attributes fills, by attribute id.
 */
data class FieldLookupSetting(val source: String, val fill: Map<String, String> = emptyMap()) {

    fun toJson(): JsonObject = JsonObject(
        mapOf(
            "source" to JsonPrimitive(source),
            "fill" to JsonObject(fill.filterValues { it.isNotBlank() }.mapValues { JsonPrimitive(it.value) }),
        ),
    )

    companion object {
        /** The setting as the server sends it: JSON text, the object itself, or null. Anything else is none. */
        fun parse(value: JsonElement?): FieldLookupSetting? {
            val obj = when (value) {
                is JsonObject -> value
                is JsonPrimitive -> value.contentOrNull?.takeIf { it.isNotBlank() }
                    ?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() }
                else -> null
            } ?: return null
            val source = (obj["source"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val fill = (obj["fill"] as? JsonObject).orEmpty()
                .mapNotNull { (k, v) -> (v as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }?.let { k to it } }
                .toMap()
            return FieldLookupSetting(source, fill)
        }
    }
}

/** What a lookup found (GET /api/basil/lookup/{source}/{code}): each attribute's value, '' when unknown. */
data class LookupResult(
    val source: String,
    val code: String,
    // The database that knew it: "Open Library"
    val foundIn: String,
    val values: Map<String, String>,
    // What the database asks to be shown with its data: TMDB's notice for a movie it found; '' for most
    val attribution: String = "",
)

/**
 * What a lookup puts in an item: [fill] goes straight into empty fields, [replace] would change
 * what's already there (so it's asked first), each as field name to new value. Pictures are
 * addresses to download, apart from the text.
 */
data class LookupFill(
    val fill: Map<String, String> = emptyMap(),
    val replace: Map<String, String> = emptyMap(),
    val pictures: Map<String, String> = emptyMap(),
    val replacePictures: Map<String, String> = emptyMap(),
) {
    val asksFirst: Boolean get() = replace.isNotEmpty() || replacePictures.isNotEmpty()
}

/** The codes a field can be looked up by, checked as Basil Server checks them. */
object FieldCodes {

    /** The code ready to look up in [source] (spaces and hyphens gone, X upper case), or null if it isn't one. */
    fun clean(source: String, code: String): String? = when (source) {
        "books" -> isbn(code)
        "vehicles" -> vin(code)
        "papers" -> doi(code)
        "music", "products" -> barcode(code)
        // A source this app doesn't know: the server decides
        else -> code.trim().takeIf { it.isNotEmpty() }
    }

    /**
     * Whether a code typed so far is finished, so it's looked up without waiting for the field
     * to lose focus: a valid code that can't grow into a longer one. An ISBN-10 starting 978 may
     * be the start of an ISBN-13, a 12-digit UPC of an EAN, and a DOI has no set length; those
     * wait.
     */
    fun isComplete(source: String, code: String): Boolean {
        val clean = clean(source, code) ?: return false
        return when (source) {
            "books" -> clean.length == 13 || !(clean.startsWith("978") || clean.startsWith("979"))
            "vehicles" -> true
            "music", "products" -> clean.length >= 13 && eanCheck(clean)
            // Movies take a barcode or a typed title: a title waits for the field to be left
            "movies" -> barcode(clean)?.let { it.length >= 13 && eanCheck(it) } == true
            else -> false
        }
    }

    private val SEPARATORS = Regex("[\\s-]")

    fun isbn(code: String): String? {
        val c = code.replace(SEPARATORS, "").uppercase()
        if (Regex("[0-9]{9}[0-9X]").matches(c)) {
            val total = c.withIndex().sumOf { (i, ch) -> (10 - i) * (if (ch == 'X') 10 else ch.digitToInt()) }
            return c.takeIf { total % 11 == 0 }
        }
        if (Regex("97[89][0-9]{10}").matches(c)) {
            val total = c.withIndex().sumOf { (i, ch) -> ch.digitToInt() * (if (i % 2 == 0) 1 else 3) }
            return c.takeIf { total % 10 == 0 }
        }
        return null
    }

    /** 17 letters and digits without I, O or Q; the check digit is North America's alone, so it isn't checked. */
    fun vin(code: String): String? = code.replace(SEPARATORS, "").uppercase().takeIf { Regex("[A-HJ-NPR-Z0-9]{17}").matches(it) }

    fun doi(code: String): String? {
        val c = code.trim().replace(Regex("^(https?://)?(dx\\.)?doi\\.org/|^doi:\\s*", RegexOption.IGNORE_CASE), "")
        return c.takeIf { Regex("10\\.[0-9]{4,9}/\\S+").matches(it) }
    }

    /** 6 to 14 digits, as the server's barcode catalogs take them. */
    fun barcode(code: String): String? = code.replace(SEPARATORS, "").takeIf { Regex("[0-9]{6,14}").matches(it) }

    /** The GS1 check digit of an EAN-8, UPC-A, EAN-13 or GTIN-14. */
    fun eanCheck(digits: String): Boolean {
        if (digits.length < 8 || digits.any { !it.isDigit() }) return false
        val body = digits.dropLast(1).reversed()
        val sum = body.withIndex().sumOf { (i, ch) -> ch.digitToInt() * (if (i % 2 == 0) 3 else 1) }
        return (10 - sum % 10) % 10 == digits.last().digitToInt()
    }
}

/** Scanning a code into a custom field and filling the item's other fields from a lookup. */
object FieldLookup {

    /** Kinds a code goes in: single-line text and numbers. */
    private val CODE_KINDS = setOf(UserField.TEXT, UserField.WHOLE_NUMBER, UserField.NUMBER)

    private val NUMBER_KINDS = setOf(UserField.WHOLE_NUMBER, UserField.NUMBER, UserField.MONEY)

    // Where words can go
    private val TEXT_KINDS = setOf(UserField.TEXT, UserField.LONG_TEXT, UserField.PRESET, UserField.LINK) + NUMBER_KINDS

    private val PICTURE_KINDS = setOf(UserField.IMAGE, UserField.FILE)

    /** Whether a field of [type] can scan a barcode or be looked up. */
    fun holdsCode(type: String): Boolean = type in CODE_KINDS

    fun isNumber(type: String): Boolean = type in NUMBER_KINDS

    /** The fields [attribute] can fill: pictures and files for an image, the others for words, never the code's own. */
    fun targets(attribute: LookupAttribute, fields: List<UserField>, codeField: String?): List<UserField> =
        fields.filter { it.name != codeField && (if (attribute.isImage) it.type in PICTURE_KINDS else it.type in TEXT_KINDS) }

    /**
     * Which field each of [source]'s attributes fills at first: one whose name or caption reads as
     * the attribute's name or id ("Author" for Authors too), each field filled by one attribute.
     */
    fun suggestFill(source: FieldLookupSource, fields: List<UserField>, codeField: String?): Map<String, String> {
        val taken = mutableSetOf<String>()
        val fill = linkedMapOf<String, String>()
        for (attribute in source.attributes) {
            val keys = setOf(key(attribute.name), key(attribute.id))
            val match = targets(attribute, fields, codeField).firstOrNull { f ->
                f.name !in taken && (key(f.name) in keys || key(f.label) in keys)
            } ?: continue
            taken += match.name
            fill[attribute.id] = match.name
        }
        return fill
    }

    // "Authors", "author" and "AUTHOR " all read as author
    private fun key(text: String): String = EntitySetup.slug(text).removeSuffix("s")

    /**
     * What [result] puts in an item whose values are now [values] ([pictures]: fields with a new
     * picture waiting). A field counts as filled by the user when it has something other than
     * its [baseline] (a new item's defaults); the lookup fills the rest, and what it would
     * change in a filled one is put in [LookupFill.replace] to ask about. Values that don't fit
     * their field (a word for a number, a choice not on the list) are left out.
     */
    fun merge(
        fields: List<UserField>,
        setting: FieldLookupSetting,
        result: LookupResult,
        values: Map<String, String>,
        baseline: Map<String, String> = emptyMap(),
        pictures: Set<String> = emptySet(),
    ): LookupFill {
        val fill = linkedMapOf<String, String>()
        val replace = linkedMapOf<String, String>()
        val pics = linkedMapOf<String, String>()
        val replacePics = linkedMapOf<String, String>()
        for ((attribute, fieldName) in setting.fill) {
            val field = fields.firstOrNull { it.name == fieldName } ?: continue
            val raw = result.values[attribute]?.trim().orEmpty()
            if (raw.isEmpty()) continue
            val current = values[field.name].orEmpty()
            val filled = field.name in pictures || current.isNotBlank() && current.trim() != baseline[field.name].orEmpty().trim()
            if (field.type in PICTURE_KINDS) {
                if (!raw.startsWith("http://") && !raw.startsWith("https://")) continue
                if (filled) replacePics[field.name] = raw else pics[field.name] = raw
                continue
            }
            val value = fit(field, raw) ?: continue
            when {
                !filled -> fill[field.name] = value
                current.trim() != value -> replace[field.name] = value
            }
        }
        return LookupFill(fill, replace, pics, replacePics)
    }

    /**
     * A field's scan and lookup as saved, for the server's userfields row: only what the server
     * has ([scan], [lookup]), and off for a kind that holds no code. Where the server has scanning,
     * a lookup needs it: a field that isn't scanned saves no lookup.
     */
    fun saved(draft: FieldDraft, scan: Boolean, lookup: Boolean): Map<String, JsonElement> = buildMap {
        if (scan) put("scan_barcode", JsonPrimitive(if (draft.holdsCode && draft.scanBarcode) 1 else 0))
        if (lookup) {
            val setting = draft.lookup?.takeIf { draft.holdsCode && (!scan || draft.scanBarcode) }
            put("lookup", setting?.toJson() ?: kotlinx.serialization.json.JsonNull)
        }
    }

    /**
     * [fields] in an item's add and edit form: those a barcode is scanned into first (where the
     * server has scanning, [canScan]), so it's easy to scan straight away, then the rest, each in
     * the entity's own order.
     */
    fun formOrder(fields: List<UserField>, canScan: Boolean): List<UserField> {
        if (!canScan) return fields
        val (scanned, rest) = fields.partition { it.scanBarcode && holdsCode(it.type) }
        return scanned + rest
    }

    /** [raw] as [field] holds it, or null when it doesn't fit there. */
    fun fit(field: UserField, raw: String): String? = when (field.type) {
        UserField.WHOLE_NUMBER -> Regex("-?[0-9]+").find(raw.replace(",", ""))?.value
        UserField.NUMBER, UserField.MONEY -> Regex("-?[0-9]+(\\.[0-9]+)?").find(raw.replace(",", ""))?.value
        UserField.PRESET -> field.options.firstOrNull { it.equals(raw, ignoreCase = true) }
        UserField.TEXT -> raw.replace(Regex("\\s*\\n\\s*"), " ")
        else -> raw
    }
}
