package com.basil.grocyscanner.domain.model

import java.text.Normalizer
import java.util.Locale

/** A field's kind, as Grocy names it and as Basil Web words it. */
data class FieldKind(val type: String, val label: String)

/** What stops a field being saved, to show in its dialog: on the name box when [onName]. */
data class FieldProblem(val text: String, val onName: Boolean = false)

/** A field as typed in its dialog, before it's saved. */
data class FieldDraft(
    val caption: String,
    val type: String = UserField.TEXT,
    // A list's choices, one a line
    val options: String = "",
    val required: Boolean = false,
    // Basil Server only (features field_scan and field_lookup)
    val scanBarcode: Boolean = false,
    val lookup: FieldLookupSetting? = null,
    // Basil Server only (item_labels): it prints on the item's label
    val onLabel: Boolean = false,
    // It shows on the list's cards (Grocy's show_as_column_in_tables)
    val onCards: Boolean = true,
    // Basil Server only (field_log): a Log's unit and step, while its kind is UserField.LOG
    val unit: String = "",
    val step: String = "1",
) {
    val isLog: Boolean get() = type == UserField.LOG

    /** The step as a number; null when it isn't one above 0. */
    val stepValue: Double? get() = step.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }

    /** Grocy's type to save: a Log is a whole number field when its step is whole, else a number. */
    val savedType: String get() = if (!isLog) type else if (stepValue?.let { it % 1.0 == 0.0 } != false) UserField.WHOLE_NUMBER else UserField.NUMBER

    /** The log setting to save, or null for a field that isn't one. */
    val logSetting: FieldLogSetting? get() = if (isLog) FieldLogSetting(unit.trim().take(24), stepValue ?: 1.0) else null

    /** Whether its kind holds a code, so it may scan one and look it up. */
    val holdsCode: Boolean get() = FieldLookup.holdsCode(type)

    /** Whether its kind can print on a label: pictures and files can't. */
    val canBeOnLabel: Boolean get() = ItemLabels.canBeOnLabel(type)

    val isList: Boolean get() = type.startsWith("preset")

    val choices: List<String> get() = UserField.optionsOf(options)

    /** What stops it being saved, as the message to show; null when it can be. */
    fun problem(): String? = check()?.text

    /**
     * What stops it being saved, among the entity's [others] fields (not this one) in [listName]:
     * no name, a name another field has, or a list without choices. Null when it can be.
     */
    fun check(others: List<UserField> = emptyList(), listName: String = "This list"): FieldProblem? = when {
        caption.isBlank() -> FieldProblem("Give it a name.", onName = true)
        others.any { it.label.equals(caption.trim(), ignoreCase = true) } ->
            FieldProblem("$listName already has a field called ${caption.trim()}.", onName = true)
        isList && choices.isEmpty() -> FieldProblem("Add at least one choice.")
        isLog && stepValue == null -> FieldProblem("Each tap must add more than 0.")
        else -> null
    }

    /** Grocy's config: a list's choices, one a line; nothing for other kinds. */
    fun config(): String? = if (isList) choices.joinToString("\n") else null

    companion object {
        /**
         * [field] as its dialog starts. A lookup goes with scanning, so where the server has scanning
         * ([canScan]) a field saved with a lookup but no scan opens with scan on, its lookup kept.
         */
        fun of(field: UserField?, canScan: Boolean = false): FieldDraft = field?.let {
            FieldDraft(
                it.label, if (it.log != null) UserField.LOG else it.type, it.options.joinToString("\n"), it.required,
                it.scanBarcode || (canScan && it.lookup != null), it.lookup, it.onLabel, it.onCards,
                unit = it.log?.unit.orEmpty(),
                step = it.log?.step?.let { s -> if (s % 1.0 == 0.0) s.toLong().toString() else s.toString() } ?: "1",
            )
        } ?: FieldDraft("")
    }
}

/**
 * Making and changing custom entities and their fields, as Basil Web's Custom entities page
 * does: short names from the name typed, and the fields' order as sort numbers.
 */
object EntitySetup {

    /** The kinds a field can be, in Basil Web's order. */
    val KINDS = listOf(
        FieldKind(UserField.TEXT, "Text"),
        FieldKind(UserField.LONG_TEXT, "Long text"),
        FieldKind(UserField.WHOLE_NUMBER, "Whole number"),
        FieldKind(UserField.NUMBER, "Number"),
        FieldKind(UserField.MONEY, "Money"),
        FieldKind(UserField.DATE, "Date"),
        FieldKind(UserField.DATETIME, "Date and time"),
        FieldKind(UserField.CHECKBOX, "Yes or no"),
        FieldKind(UserField.PRESET, "One from a list"),
        FieldKind(UserField.CHECKLIST, "Several from a list"),
        FieldKind(UserField.LINK, "Link"),
        FieldKind(UserField.LINK_WITH_TITLE, "Link with a title"),
        FieldKind(UserField.IMAGE, "Picture"),
        FieldKind(UserField.FILE, "File"),
    )

    /** Basil Server's People (user_fields), offered after the others where the server has it. */
    val PEOPLE_KIND = FieldKind(UserField.PEOPLE, "People")

    /** Basil Server's Log (field_log), offered after the others where the server has it. */
    val LOG_KIND = FieldKind(UserField.LOG, "Log")

    fun kindLabel(type: String): String = when (type) {
        UserField.LOG -> LOG_KIND.label
        UserField.PEOPLE -> PEOPLE_KIND.label
        else -> KINDS.firstOrNull { it.type == type }?.label ?: type
    }

    /**
     * What the field dialog says of changing [from] into [to] a People field, or out of one: which
     * names already there match people ([kept] items keep someone; [unmatched] names match no one).
     */
    fun peopleHint(from: String?, to: String, kept: Int? = null, unmatched: List<String> = emptyList()): String? {
        if (from == null || from == to) return null
        if (from == UserField.PEOPLE) return "Each item keeps its people's names, as text."
        if (to != UserField.PEOPLE) return null
        if (kept == null) return "Pick one or more of the household's people. Names already here are matched to them…"
        val n = unmatched.size
        val missed = when {
            n == 0 -> ""
            n > 3 -> " ${unmatched.take(3).joinToString(", ")} and ${n - 3} more match no one, and are cleared."
            else -> " ${unmatched.joinToString(", ")} ${if (n == 1) "matches" else "match"} no one, and ${if (n == 1) "is" else "are"} cleared."
        }
        return "Names already here are matched to people by first name or username: $kept ${if (kept == 1) "item keeps" else "items keep"} someone.$missed"
    }

    // JavaScript's \s: Java's own leaves out Unicode spaces like the no-break space
    private const val SPACE = "\\s\\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF"
    private val NOT_WORD_OR_SPACE = Regex("[^A-Za-z0-9_$SPACE]")
    private val SPACES = Regex("[$SPACE]+")
    private val NOT_NAME = Regex("[^a-z0-9_]")

    /**
     * A short name from what was typed, as Basil Web makes it: lower case, accents dropped, other
     * marks removed, spaces as underscores, at most 40 characters. "Café Wines!" is cafe_wines.
     */
    fun slug(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFKD)
        return decomposed
            .replace(NOT_WORD_OR_SPACE, "")
            .trim { SPACES.matches(it.toString()) }
            .replace(SPACES, "_")
            .replace(NOT_NAME, "")
            .take(40)
    }

    /** A new entity's name: its slug, "list" when that's empty, and not starting with a digit. */
    fun entityName(caption: String, taken: Collection<String>): String = unique(named(slug(caption), "list"), taken)

    /** A new field's name, kept apart from the entity's other fields. */
    fun fieldName(caption: String, taken: Collection<String>): String = unique(named(slug(caption), "field", digitPrefix = "f"), taken)

    private fun named(slug: String, empty: String, digitPrefix: String = empty): String = when {
        slug.isEmpty() -> empty
        slug.first().isDigit() -> "${digitPrefix}_$slug"
        else -> slug
    }

    // As Basil Web: the name, else name_2, name_3...
    private fun unique(name: String, taken: Collection<String>): String {
        if (name !in taken) return name
        var i = 2
        while ("${name}_$i" in taken) i++
        return "${name}_$i"
    }

    /** Where a new field goes: 10 after the last. */
    fun nextSortNumber(fields: List<UserField>): Int = (fields.maxOfOrNull { it.sortNumber } ?: 0) + 10

    /**
     * The sort numbers that change when field [fieldId] moves [by] places (-1 up, 1 down): every
     * field numbered 10, 20, 30... in the new order, with only those that differ returned, as
     * field id to its new number. Nothing when it can't move that way.
     */
    fun move(fields: List<UserField>, fieldId: Int, by: Int): Map<Int, Int> {
        val i = fields.indexOfFirst { it.id == fieldId }
        val j = i + by
        if (i < 0 || j !in fields.indices) return emptyMap()
        val order = fields.toMutableList().apply { add(j, removeAt(i)) }
        return order.withIndex()
            .filter { (k, f) -> f.sortNumber != (k + 1) * 10 }
            .associate { (k, f) -> f.id to (k + 1) * 10 }
    }

    /** What a field reads as in the entity's list: its kind. A list's choices aren't spelled out: a long one
     *  (every series in a library) would bury the other fields. */
    fun describe(field: UserField): String = kindLabel(field.type)
}
