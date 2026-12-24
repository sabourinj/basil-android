package com.basil.grocyscanner.domain.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Base64
import java.util.Locale

/** One of Grocy's custom entities: a list of your own, like a library, and the fields its items have. */
data class UserEntity(
    val id: Int,
    val name: String,
    val caption: String?,
    val description: String?,
    // In Grocy's order
    val fields: List<UserField>,
    // Grocy's show_in_sidebar_menu: in Grocy's and Basil Web's side menu (it's always under More)
    val showInMenu: Boolean = false,
    // Basil Server only (item_labels): new items are numbered PREFIX-0001 on, the next being codeNext;
    // no prefix, no numbering
    val codePrefix: String? = null,
    val codeNext: Int = 1,
    // Basil Server only (codes_on_cards, migration 9018): whether its cards show the items' codes;
    // null where the server has no such setting, and they show
    val codesOnCards: Boolean? = null,
    // Basil Server only (dashboards, migration 9028): Dashboards shows it
    val onDashboard: Boolean = false,
    // Basil Server's print_labels: false when its items don't print labels; null where the server has no such setting
    val printLabels: Boolean? = null,
    // Grocy's icon_css_class: a Font Awesome class, which ListIcons reads as one of Basil's icons
    val iconClass: String? = null,
) {
    val label: String get() = caption?.trim()?.takeIf { it.isNotEmpty() } ?: name

    /** An item's code as its card shows it: none when the list keeps codes off its cards. */
    fun cardCode(item: EntityItem): String? = item.code?.takeIf { codesOnCards != false }

    /** Whether its items offer Print label: unless the list turned them off. */
    val printsLabels: Boolean get() = printLabels != false

    /** The userfield entity its items' values belong to. */
    val fieldEntity: String get() = "userentity-$name"
}

/** One field of a custom entity, a Grocy userfield. */
data class UserField(
    val name: String,
    val caption: String?,
    // Grocy's type: text-single-line, number-decimal, date, checkbox, preset-list, image...
    val type: String,
    val required: Boolean = false,
    val defaultValue: String? = null,
    // A preset list's options
    val options: List<String> = emptyList(),
    // Grocy's id for the field, and where it sorts among the entity's
    val id: Int = 0,
    val sortNumber: Int = 0,
    // Basil Server only: a scan button fills it, and its code is looked up to fill the others
    val scanBarcode: Boolean = false,
    val lookup: FieldLookupSetting? = null,
    // Basil Server only (item_labels): it prints on the item's label
    val onLabel: Boolean = false,
    // Grocy's show_as_column_in_tables: its value shows on the list's cards. Off, it shows only on the
    // item itself, and search still finds it. The item's title shows whatever this says.
    val onCards: Boolean = true,
    // Basil Server only (field_log): a Log field, its value the total of what was logged
    val log: FieldLogSetting? = null,
    // A People field's choices: the household's people (Basil Server's /users, without service accounts)
    val people: List<Person> = emptyList(),
) {
    val label: String get() = caption?.trim()?.takeIf { it.isNotEmpty() } ?: name

    /** Picked from choices: a list's, or the people. */
    val picks: Boolean get() = type == PRESET || type == CHECKLIST || type == PEOPLE

    /** Several may be picked: a checklist's options, or people. */
    val picksMany: Boolean get() = type == CHECKLIST || type == PEOPLE

    /** Its choices, each a value as saved and how it reads: a list's options, or the people by id. */
    val choices: List<Pair<String, String>>
        get() = if (type == PEOPLE) people.map { it.id.toString() to it.name } else options.map { it to it }

    /** How one saved value reads: a person's name (Someone when they're not among the people), or itself. */
    fun choiceLabel(value: String): String =
        if (type == PEOPLE) people.firstOrNull { it.id.toString() == value }?.name ?: "Someone" else value

    companion object {
        const val TEXT = "text-single-line"
        const val LONG_TEXT = "text-multi-line"
        const val WHOLE_NUMBER = "number-integral"
        const val NUMBER = "number-decimal"
        const val MONEY = "number-currency"
        const val DATE = "date"
        const val DATETIME = "datetime"
        const val CHECKBOX = "checkbox"
        const val PRESET = "preset-list"
        const val CHECKLIST = "preset-checklist"
        const val LINK = "link"
        const val LINK_WITH_TITLE = "link-with-title"
        const val IMAGE = "image"
        const val FILE = "file"
        // Basil Server only (user_fields): the ids of one or more of the household's users, "1,3"
        const val PEOPLE = "user"

        // Not Grocy's: a Log field's kind in its dialog, saved as a number field with a log setting
        const val LOG = "basil-log"

        /** A preset list's options from Grocy's config: one per line. */
        fun optionsOf(config: String?): List<String> =
            config.orEmpty().split(Regex("\\r\\n|\\r|\\n")).map { it.trim() }.filter { it.isNotEmpty() }
    }
}

/** One of the household's people, as a People field offers them. */
data class Person(val id: Int, val name: String)

/**
 * One item of a custom entity (a Grocy userobject) and its values by field name, as text. [code]
 * is its label's code on Basil Server (item_labels): a sticker's, or its entity's next number.
 */
data class EntityItem(val id: Int, val values: Map<String, String>, val code: String? = null)

/** A link-with-title value: Grocy keeps it as {"title": ..., "link": ...}. */
data class TitledLink(val title: String, val link: String)

object EntityValues {

    /** How a value reads on a card: a checkbox reads as its field's name when ticked; pictures don't read. */
    fun shown(field: UserField, value: String?, locale: Locale = Locale.getDefault()): String {
        val v = value?.trim().orEmpty()
        if (v.isEmpty()) return ""
        field.log?.let { log -> return FieldLogs.amount(v.toDoubleOrNull() ?: 0.0, log.unit, locale) }
        return when (field.type) {
            UserField.CHECKBOX -> if (truthy(v)) field.label else ""
            // Whole numbers are often years or counts: 1964, not 1,964
            UserField.WHOLE_NUMBER -> v.toDoubleOrNull()?.toLong()?.toString() ?: v
            UserField.NUMBER -> v.toDoubleOrNull()?.let { NumberFormat.getNumberInstance(locale).format(it) } ?: v
            UserField.MONEY -> v.toDoubleOrNull()?.let { NumberFormat.getCurrencyInstance(locale).format(it) } ?: v
            UserField.DATE -> parseDate(v)?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)) ?: v
            UserField.DATETIME -> parseDateTime(v)?.format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale)) ?: v
            UserField.CHECKLIST -> v.split(',').filter { it.isNotBlank() }.joinToString(", ")
            UserField.PEOPLE -> checklistOf(v).joinToString(", ") { field.choiceLabel(it) }
            UserField.LINK_WITH_TITLE -> parseLink(v).let { it.title.ifEmpty { it.link } }
            UserField.FILE -> fileName(v)
            UserField.IMAGE -> ""
            else -> stripHtml(v)
        }
    }

    /** An item's name: its first text (or preset) field with something in it, else any field that reads. */
    fun titleOf(entity: UserEntity, item: EntityItem, locale: Locale = Locale.getDefault()): String {
        val fields = entity.fields
        val text = fields.firstOrNull { (it.type == UserField.TEXT || it.type == UserField.PRESET) && !item.values[it.name].isNullOrBlank() }
        // A log's total ("57 minutes") names nothing
        val any = text ?: fields.firstOrNull { it.type != UserField.IMAGE && it.type != UserField.CHECKBOX && it.log == null && shown(it, item.values[it.name], locale).isNotEmpty() }
        return any?.let { shown(it, item.values[it.name], locale) } ?: "${entity.label} #${item.id}"
    }

    /** What a card shows under the title: up to [limit] other values that read as words, from fields shown on cards. */
    fun metaOf(entity: UserEntity, item: EntityItem, title: String, limit: Int = 3, locale: Locale = Locale.getDefault()): List<String> =
        entity.fields
            .filter { it.onCards && it.type !in setOf(UserField.IMAGE, UserField.CHECKBOX, UserField.LONG_TEXT) }
            .map { shown(it, item.values[it.name], locale) }
            .filter { it.isNotEmpty() && it != title }
            .take(limit)

    /** The checkboxes ticked on an item that show on cards, by their names. */
    fun ticksOf(entity: UserEntity, item: EntityItem): List<String> =
        entity.fields.filter { it.onCards && it.type == UserField.CHECKBOX && truthy(item.values[it.name]) }.map { it.label }

    /** The first picture an item has in a field shown on cards: its value. */
    fun pictureOf(entity: UserEntity, item: EntityItem): String? =
        entity.fields.firstOrNull { it.onCards && it.type == UserField.IMAGE && !item.values[it.name].isNullOrBlank() }?.let { item.values[it.name] }

    /** The item's own picture: its entity's first picture field, shown at the top of its sheet rather than among the fields. */
    fun pictureField(entity: UserEntity): UserField? = entity.fields.firstOrNull { it.type == UserField.IMAGE }

    /**
     * The items to show, by title (numbers in order), keeping those with every word of [query]
     * somewhere in their title, values or label code, or with [query] as a code (EntityScan): an
     * ISBN typed bare finds the book kept with hyphens.
     */
    fun search(entity: UserEntity, items: List<EntityItem>, query: String, locale: Locale = Locale.getDefault()): List<EntityItem> {
        val words = query.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        return items
            .map { it to titleOf(entity, it, locale) }
            .filter { (item, title) ->
                if (words.isEmpty()) return@filter true
                if (words.size == 1 && EntityScan.isMatch(entity, item, query)) return@filter true
                val hay = (listOf(title, item.code.orEmpty()) + entity.fields.map { shown(it, item.values[it.name], locale) }).joinToString(" ").lowercase()
                words.all { it in hay }
            }
            .sortedWith { a, b -> naturalCompare(a.second, b.second) }
            .map { it.first }
    }

    /** A new item's values: each field's default, with "now" as today for dates. */
    fun defaults(entity: UserEntity, now: LocalDateTime): Map<String, String> = entity.fields.associate { field ->
        val d = field.defaultValue?.trim().orEmpty()
        field.name to when {
            field.type == UserField.DATE && d.equals("now", ignoreCase = true) -> now.toLocalDate().toString()
            field.type == UserField.DATETIME && d.equals("now", ignoreCase = true) -> formatDateTime(now)
            else -> d
        }
    }

    /** The first required field left empty; a checkbox is never empty. */
    fun missingRequired(entity: UserEntity, values: Map<String, String>): UserField? =
        entity.fields.firstOrNull { it.required && it.type != UserField.CHECKBOX && values[it.name].isNullOrBlank() }

    fun truthy(value: String?): Boolean = when (value?.trim()?.lowercase()) {
        null, "", "0", "false", "no", "off" -> false
        else -> true
    }

    /** One option of a checklist value ticked or not; the options keep the order they're ticked in. */
    fun toggleChecklist(value: String, option: String): String {
        val on = value.split(',').filter { it.isNotBlank() }
        return (if (option in on) on - option else on + option).joinToString(",")
    }

    fun checklistOf(value: String?): Set<String> = value.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    /**
     * Whether one of [entity]'s people fields names [userId] on [item] ("1,3" names users 1 and 3):
     * what Basil Server's Mine level lets that user change. No people field, or no user, names nobody.
     */
    fun namesUser(entity: UserEntity, item: EntityItem, userId: Int?): Boolean {
        val me = userId?.toString() ?: return false
        return entity.fields.any { it.type == UserField.PEOPLE && me in checklistOf(item.values[it.name]) }
    }

    /** What a pick-from-a-list field has chosen, in the choices' order ("Fiction, Signed", "Ana, Ben"), or null for none. */
    fun pickedSummary(field: UserField, value: String?): String? {
        val on = if (field.picksMany) checklistOf(value) else setOfNotNull(value?.takeIf { it.isNotBlank() })
        val offered = field.choices.map { it.first }
        val chosen = field.choices.filter { it.first in on }.map { it.second } + on.filter { it !in offered }.map { field.choiceLabel(it) }
        return chosen.takeIf { it.isNotEmpty() }?.joinToString(", ")
    }

    fun parseLink(value: String?): TitledLink {
        val v = value?.trim().orEmpty()
        if (v.isEmpty()) return TitledLink("", "")
        val obj = runCatching { Json.parseToJsonElement(v) as? JsonObject }.getOrNull() ?: return TitledLink("", v)
        fun field(name: String) = (obj[name] as? JsonPrimitive)?.contentOrNull.orEmpty()
        return TitledLink(field("title"), field("link"))
    }

    /** A link-with-title value, or nothing when both are empty. */
    fun linkValue(title: String, link: String): String {
        val t = title.trim()
        val l = link.trim()
        if (t.isEmpty() && l.isEmpty()) return ""
        return JsonObject(mapOf("title" to JsonPrimitive(t), "link" to JsonPrimitive(l))).toString()
    }

    /** A file field's original name: Grocy keeps "<base64 stored name>_<base64 original name>". */
    fun fileName(value: String): String {
        val parts = value.split('_')
        return runCatching { String(Base64.getDecoder().decode(parts.getOrElse(1) { parts[0] }), Charsets.UTF_8) }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: "File"
    }

    fun parseDate(value: String?): LocalDate? = value?.trim()?.takeIf { it.length >= 10 }?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }

    fun parseDateTime(value: String?): LocalDateTime? {
        val v = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching { LocalDateTime.parse(v.replace(' ', 'T')) }.getOrNull()
            ?: parseDate(v)?.atStartOfDay()
    }

    /** Grocy's datetime format. */
    fun formatDateTime(at: LocalDateTime): String = at.withNano(0).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))

    /** A JSON value as an item's text: numbers without a needless ".0", booleans as 1 or 0. */
    fun textOf(value: Any?): String = when (value) {
        null -> ""
        is Boolean -> if (value) "1" else "0"
        is Double -> if (value % 1.0 == 0.0 && kotlin.math.abs(value) < 1e15) value.toLong().toString() else value.toString()
        is Float -> textOf(value.toDouble())
        else -> value.toString()
    }

    private fun stripHtml(v: String): String = ShoppingListNote.htmlToPlainText(v).replace('\n', ' ').trim()

    // "Book 2" before "Book 10", ignoring case
    internal fun naturalCompare(a: String, b: String): Int {
        val chunk = Regex("\\d+|\\D+")
        val pa = chunk.findAll(a.lowercase()).map { it.value }.toList()
        val pb = chunk.findAll(b.lowercase()).map { it.value }.toList()
        for (i in 0 until minOf(pa.size, pb.size)) {
            val nx = pa[i].toBigIntegerOrNull()
            val ny = pb[i].toBigIntegerOrNull()
            val c = if (nx != null && ny != null) nx.compareTo(ny) else pa[i].compareTo(pb[i])
            if (c != 0) return c
        }
        return pa.size.compareTo(pb.size)
    }
}

/**
 * How an entity's items are laid out, as in Basil Web: compact rows, cards, or picture-first
 * tiles like covers on a shelf. Each entity remembers its own on this device.
 */
enum class EntityView(val label: String) {
    LIST("List"),
    GRID("Grid"),
    TILES("Tiles"),
    ;

    companion object {
        // Basil Web's default too
        val DEFAULT = GRID

        fun fromName(name: String?): EntityView? = entries.firstOrNull { it.name.equals(name?.trim(), ignoreCase = true) }

        /** The views chosen, kept as "3=LIST,7=TILES"; anything that doesn't read is skipped. */
        fun decode(saved: String?): Map<Int, EntityView> = saved.orEmpty()
            .split(',')
            .mapNotNull { pair ->
                val (id, view) = pair.split('=', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
                val entityId = id.trim().toIntOrNull() ?: return@mapNotNull null
                fromName(view)?.let { entityId to it }
            }
            .toMap()

        fun encode(views: Map<Int, EntityView>): String =
            views.entries.sortedBy { it.key }.joinToString(",") { "${it.key}=${it.value.name}" }

        /** [entityId]'s view: the one last chosen for it, else the default. */
        fun of(views: Map<Int, EntityView>, entityId: Int): EntityView = views[entityId] ?: DEFAULT

        /**
         * How many columns [view] has across [widthDp] of room, as Basil Web lays them out: tiles
         * at least 140dp wide (170dp from 700dp up), cards in two columns from 700dp up, rows in one.
         */
        fun columns(view: EntityView, widthDp: Int, gapDp: Int = 12): Int = when (view) {
            LIST -> 1
            GRID -> if (widthDp >= 700) 2 else 1
            TILES -> {
                val min = if (widthDp >= 700) 170 else 140
                ((widthDp + gapDp) / (min + gapDp)).coerceAtLeast(1)
            }
        }

        /** A tile's colour without a picture, from its title: the same hue Basil Web picks. */
        fun hueOf(title: String): Int {
            var h = 0
            // As the web's for...of: one step per code point, adding its first UTF-16 unit
            title.codePoints().forEach { cp ->
                val unit = if (Character.isSupplementaryCodePoint(cp)) Character.highSurrogate(cp).code else cp
                h = (h * 31 + unit) % 360
            }
            return h
        }
    }
}
