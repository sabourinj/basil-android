package com.basil.grocyscanner.domain.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/**
 * A Log field (Basil Server's field_log, migration 9024): a number that adds up what was logged,
 * each entry with who, when and how much, like minutes read or a tool used. [unit] is what an
 * entry counts ("minutes"), [step] how much one tap logs.
 */
data class FieldLogSetting(val unit: String, val step: Double) {
    /** A log of whole numbers is a whole number field. */
    val whole: Boolean get() = step % 1.0 == 0.0

    companion object {
        /** The setting as the server sends it: JSON text, the object itself, or null. Anything else is none. */
        fun parse(value: JsonElement?): FieldLogSetting? {
            val obj = when (value) {
                is JsonObject -> value
                is JsonPrimitive -> value.contentOrNull?.takeIf { it.isNotBlank() }
                    ?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() }
                else -> null
            } ?: return null
            val step = (obj["step"] as? JsonPrimitive)?.doubleOrNull?.takeIf { it > 0 } ?: 1.0
            return FieldLogSetting((obj["unit"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty(), step)
        }
    }
}

data class LogPerson(val id: Int, val name: String)

/** One entry: who ([userId], null for what a number held before it became a log), how much, and when. */
data class LogEntry(
    val id: Int,
    val fieldId: Int,
    val objectId: Int,
    val userId: Int?,
    val amount: Double,
    // YYYY-MM-DD HH:MM:SS, the server's time
    val at: String,
    val note: String? = null,
)

/**
 * An entity's log: its people, the entries (newest first), and [me], the signed-in user. [manage] says whether
 * they manage the list (Basil Server 0.8.11): only then do they log for, and delete entries of, anyone else.
 * An older server doesn't say, so it's taken as yes, as before.
 */
data class FieldLogData(val people: List<LogPerson>, val entries: List<LogEntry>, val me: Int?, val manage: Boolean = true) {
    /** Whether [entry] can be deleted by the signed-in user: any, when they manage the list; else only their own. */
    fun owns(entry: LogEntry): Boolean = manage || (me != null && entry.userId == me)
}

enum class LogPeriod(val label: String) { WEEK("This week"), MONTH("This month"), YEAR("This year"), ALL("All time") }

object FieldLogs {

    /** "20 minutes", "1.5 hours", "3": a number as the locale writes it, and the field's unit. */
    fun amount(n: Double, unit: String, locale: Locale = Locale.getDefault()): String {
        val number = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 2 }.format(n)
        return if (unit.isBlank()) number else "$number $unit"
    }

    /** The Log button's words, as on Basil Web: what a tap logs ("Log 20 minutes"), or just Log with no amount. */
    fun buttonLabel(amount: String, unit: String, locale: Locale = Locale.getDefault()): String {
        val n = amount.trim().replace(',', '.').toDoubleOrNull()
        return if (n == null || n == 0.0) "Log" else "Log ${amount(n, unit, locale)}"
    }

    /** The day a [period] starts on ("" for all time), as the server writes dates, so entries compare as text. */
    fun since(period: LogPeriod, today: LocalDate = LocalDate.now()): String = when (period) {
        LogPeriod.WEEK -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString()
        LogPeriod.MONTH -> today.withDayOfMonth(1).toString()
        LogPeriod.YEAR -> today.withDayOfYear(1).toString()
        LogPeriod.ALL -> ""
    }

    fun personName(data: FieldLogData, id: Int?): String =
        if (id == null) "Before the log" else data.people.firstOrNull { it.id == id }?.name ?: "Someone"

    /**
     * Who a tap logs for: [saved] (the last picked on this field) if still a person, else the signed-in user, else the
     * first. Someone who doesn't manage the list always logs for themselves.
     */
    fun who(data: FieldLogData, saved: Int?): Int? {
        if (!data.manage) return data.me
        val ids = data.people.map { it.id }
        return saved?.takeIf { it in ids } ?: data.me?.takeIf { it in ids } ?: ids.firstOrNull()
    }

    /** The entries on one field since [from] ("" for all), leaving out [withoutStart] the total a number held before. */
    fun entries(data: FieldLogData, fieldId: Int, from: String = "", withoutStart: Boolean = false): List<LogEntry> =
        data.entries.filter { it.fieldId == fieldId && (from.isEmpty() || it.at >= from) && !(withoutStart && it.userId == null) }

    /** The entries added up by [key] (a person, an item), largest first. */
    fun <K> totals(entries: List<LogEntry>, key: (LogEntry) -> K): List<Pair<K, Double>> =
        entries.groupBy(key).map { (k, list) -> k to list.sumOf { it.amount } }.sortedByDescending { it.second }
}
