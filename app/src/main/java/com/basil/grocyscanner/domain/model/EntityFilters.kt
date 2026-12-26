package com.basil.grocyscanner.domain.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** A filter on one field of a custom list, as Basil Web has them. */
sealed interface EntityFilter {
    /** A list's choices: items with any of them. */
    data class Choices(val values: Set<String>) : EntityFilter

    /** A yes-or-no field: items with it ticked ([yes]), or not. */
    data class YesNo(val yes: Boolean) : EntityFilter

    /** A date field: items with a date in [preset]'s span; for [DatePreset.RANGE], [from] to [to], either open. */
    data class Dates(val preset: DatePreset, val from: LocalDate? = null, val to: LocalDate? = null) : EntityFilter
}

/** The spans a date filter offers; [key] is how Basil Web keeps it. */
enum class DatePreset(val key: String, val label: String) {
    PAST("past", "Past"),
    LAST_30("last30", "Last 30 days"),
    NEXT_30("next30", "Next 30 days"),
    THIS_YEAR("year", "This year"),
    RANGE("range", "Between…"),
}

/**
 * Filtering a custom list's items by the fields that can filter: choices from a list, yes or no,
 * and dates. Filters on different fields all apply; within a list's choices, any of those picked.
 * They work on the items already read, so offline too. This device keeps them for each list.
 */
object EntityFilters {

    /** A list's None: items with nothing picked. No real choice is blank. Basil Web keeps it the same. */
    const val NONE = ""

    private val TYPES = setOf(UserField.PRESET, UserField.CHECKLIST, UserField.PEOPLE, UserField.CHECKBOX, UserField.DATE, UserField.DATETIME)

    /** Whether [field] can filter its list. */
    fun filterable(field: UserField): Boolean = field.type in TYPES

    /** Whether [filter] is one [field] takes, and filters anything. */
    fun fits(field: UserField, filter: EntityFilter): Boolean = when (filter) {
        is EntityFilter.Choices -> field.picks && filter.values.isNotEmpty()
        is EntityFilter.YesNo -> field.type == UserField.CHECKBOX
        is EntityFilter.Dates -> (field.type == UserField.DATE || field.type == UserField.DATETIME) &&
            (filter.preset != DatePreset.RANGE || filter.from != null || filter.to != null)
    }

    /** The filters set on fields [entity] still has, of a kind that still takes them. */
    fun active(entity: UserEntity, filters: Map<String, EntityFilter>): List<Pair<UserField, EntityFilter>> =
        entity.fields.mapNotNull { f -> filters[f.name]?.takeIf { filterable(f) && fits(f, it) }?.let { f to it } }

    /** The [items] that get past every active filter, in their order. */
    fun apply(entity: UserEntity, items: List<EntityItem>, filters: Map<String, EntityFilter>, today: LocalDate = LocalDate.now()): List<EntityItem> {
        val active = active(entity, filters)
        if (active.isEmpty()) return items
        return items.filter { item -> active.all { (f, filter) -> passes(filter, item.values[f.name], today) } }
    }

    /** Whether a field's [value] gets past [filter]. An item with no date doesn't get past a date filter. */
    fun passes(filter: EntityFilter, value: String?, today: LocalDate = LocalDate.now()): Boolean {
        val text = value?.trim().orEmpty()
        return when (filter) {
            is EntityFilter.Choices -> {
                val got = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                if (got.isEmpty()) NONE in filter.values else got.any { it in filter.values }
            }
            is EntityFilter.YesNo -> EntityValues.truthy(text) == filter.yes
            is EntityFilter.Dates -> {
                val day = EntityValues.parseDate(text) ?: return false
                val (from, to) = bounds(filter, today)
                (from == null || !day.isBefore(from)) && (to == null || !day.isAfter(to))
            }
        }
    }

    /** A date filter's first and last days; null is open. */
    fun bounds(filter: EntityFilter.Dates, today: LocalDate): Pair<LocalDate?, LocalDate?> = when (filter.preset) {
        DatePreset.PAST -> null to today.minusDays(1)
        DatePreset.LAST_30 -> today.minusDays(30) to today
        DatePreset.NEXT_30 -> today to today.plusDays(30)
        DatePreset.THIS_YEAR -> today.withDayOfYear(1) to today.withDayOfYear(today.lengthOfYear())
        DatePreset.RANGE -> {
            val (a, b) = filter.from to filter.to
            if (a != null && b != null && a.isAfter(b)) b to a else a to b
        }
    }

    /** What a filter reads as on its chip: "Costco, Amazon +1", "Yes", "Next 30 days", "From Jan 1, 2027". */
    fun summary(filter: EntityFilter, locale: Locale = Locale.getDefault(), field: UserField? = null): String = when (filter) {
        is EntityFilter.Choices -> filter.values.map { if (it == NONE) "None" else field?.choiceLabel(it) ?: it }.let { if (it.size > 2) it.take(2).joinToString(", ") + " +${it.size - 2}" else it.joinToString(", ") }
        is EntityFilter.YesNo -> if (filter.yes) "Yes" else "No"
        is EntityFilter.Dates -> if (filter.preset != DatePreset.RANGE) filter.preset.label else {
            val (from, to) = bounds(filter, LocalDate.now())
            val day = { d: LocalDate -> d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)) }
            when {
                from != null && to != null -> "${day(from)} – ${day(to)}"
                from != null -> "From ${day(from)}"
                else -> "Until ${day(to!!)}"
            }
        }
    }

    // ---- kept on the device, in the shape Basil Web keeps them: {"<entity id>": {"<field>": ...}},
    // a list's choices as an array, yes or no as "yes"/"no", dates as {"preset", "from", "to"}

    fun encode(all: Map<Int, Map<String, EntityFilter>>): String = JsonObject(
        all.filterValues { it.isNotEmpty() }.entries.sortedBy { it.key }.associate { (id, filters) ->
            id.toString() to JsonObject(filters.mapValues { (_, f) -> toJson(f) })
        },
    ).toString()

    fun decode(saved: String?): Map<Int, Map<String, EntityFilter>> {
        val root = saved?.takeIf { it.isNotBlank() }?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() } ?: return emptyMap()
        return root.entries.mapNotNull { (id, filters) ->
            val entityId = id.toIntOrNull() ?: return@mapNotNull null
            val read = (filters as? JsonObject)?.entries?.mapNotNull { (name, v) -> fromJson(v)?.let { name to it } }?.toMap().orEmpty()
            read.takeIf { it.isNotEmpty() }?.let { entityId to it }
        }.toMap()
    }

    private fun toJson(filter: EntityFilter): JsonElement = when (filter) {
        is EntityFilter.Choices -> JsonArray(filter.values.map { JsonPrimitive(it) })
        is EntityFilter.YesNo -> JsonPrimitive(if (filter.yes) "yes" else "no")
        is EntityFilter.Dates -> JsonObject(
            mapOf("preset" to JsonPrimitive(filter.preset.key)) +
                (filter.from?.let { mapOf("from" to JsonPrimitive(it.toString())) } ?: emptyMap()) +
                (filter.to?.let { mapOf("to" to JsonPrimitive(it.toString())) } ?: emptyMap()),
        )
    }

    private fun fromJson(v: JsonElement): EntityFilter? = when (v) {
        // A blank is None
        is JsonArray -> v.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim() }
            .toSet().takeIf { it.isNotEmpty() }?.let { EntityFilter.Choices(it) }
        is JsonPrimitive -> when (v.contentOrNull) {
            "yes" -> EntityFilter.YesNo(true)
            "no" -> EntityFilter.YesNo(false)
            else -> null
        }
        is JsonObject -> {
            val text = { k: String -> (v[k] as? JsonPrimitive)?.contentOrNull }
            DatePreset.entries.firstOrNull { it.key == text("preset") }?.let { preset ->
                EntityFilter.Dates(preset, EntityValues.parseDate(text("from")), EntityValues.parseDate(text("to")))
            }
        }
    }
}
