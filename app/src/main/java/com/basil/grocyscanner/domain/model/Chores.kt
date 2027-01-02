package com.basil.grocyscanner.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** One of Grocy's chores: what it is, how often, when it was last done and is next due, and whose turn. */
data class Chore(
    val id: Int,
    val name: String,
    // Plain text
    val description: String,
    // "Every week on Mon, Thu"
    val schedule: String,
    val lastTracked: LocalDateTime?,
    // Null for a chore with no schedule
    val nextDue: LocalDateTime?,
    // Grocy keeps only the day it's done, not the time
    val dateOnly: Boolean,
    val assigneeId: Int?,
    val assigneeName: String?,
    // The first "• item" line of the description and how many more, e.g. "Smoke alarm +2"
    val listed: String?,
    // A product comes out of stock each time it's done
    val consumesProduct: Boolean = false,
    // Who takes turns at it (Grocy's assignment_config); empty when nobody is assigned
    val rotation: List<Int> = emptyList(),
    // Basil Server: a pause that hasn't ended (from null: from now); [paused] while it's on today.
    // What falls in it is due after it, and [nextDue] already says so.
    val pausedFrom: LocalDate? = null,
    val pausedUntil: LocalDate? = null,
    val paused: Boolean = false,
    // Grocy's reschedule, for the next time only: due on another day, or someone else's turn
    val rescheduled: Boolean = false,
    val reassigned: Boolean = false,
    // Done (or skipped) offline, and not sent yet: the server works out when it's next due
    val waiting: Boolean = false,
)

/** Someone chores can be assigned to. */
data class ChorePerson(val id: Int, val name: String)

/**
 * One card of Chores' By person view: [person]'s chores, or with [person] null the shared ones
 * nobody is assigned to. [rows] are those late, due today or due soon, soonest first.
 */
data class ChorePersonGroup(
    val person: ChorePerson?,
    val me: Boolean,
    val rows: List<Pair<Chore, ChoreDue>>,
    // Their chores not due soon enough to list
    val notYet: Int,
) {
    val shared: Boolean get() = person == null
    val late: Int get() = rows.count { it.second.group == ChoreGroup.OVERDUE }
    // Late or due today
    val dueNow: Int get() = rows.count { it.second.group == ChoreGroup.OVERDUE || it.second.group == ChoreGroup.TODAY }
}

/** Where a chore stands, as Chores groups them. */
/**
 * How Chores shows: by due date, a card per person, or just the chores that are the signed-in user's
 * turn (by due date). Kept as two settings, as Basil Server keeps them: chores_view (By due date or By
 * person) and chores_mine, which wins. Anything else saved is By due date.
 */
enum class ChoresView(val label: String) {
    DUE("By due date"),
    PERSON("By person"),
    MINE("Mine");

    companion object {
        fun of(byPerson: Boolean, mine: Boolean): ChoresView = when {
            mine -> MINE
            byPerson -> PERSON
            else -> DUE
        }
    }
}

enum class ChoreGroup(val label: String) {
    OVERDUE("Overdue"),
    TODAY("Today"),
    SOON("Due soon"),
    LATER("Later"),
    WHENEVER("Whenever"),
}

data class ChoreDue(val group: ChoreGroup, val label: String) {
    val overdue: Boolean get() = group == ChoreGroup.OVERDUE
}

/** One time a chore was done or skipped. */
data class ChoreLogEntry(
    val id: Int,
    val at: LocalDateTime,
    val skipped: Boolean,
    val doneBy: String?,
    // Grocy's done_by_user_id: Mine undoes only what its user did
    val doneById: Int? = null,
)

/**
 * What this user may do with chores. [track] (Edit and up, or Mine) checks them off and undoes;
 * with [onlyMine] (Basil Server's Mine level) only a chore whose turn is [myUserId]'s, never
 * skipped, and only an execution they did themselves is undone. Changing a chore needs Manage,
 * which is asked separately.
 */
data class ChoreRights(val track: Boolean = true, val onlyMine: Boolean = false, val myUserId: Int? = null) {
    /** Done now, or done on another day. */
    fun canDone(chore: Chore): Boolean = track && (!onlyMine || (myUserId != null && chore.assigneeId == myUserId))

    val canSkip: Boolean get() = track && !onlyMine

    fun canUndo(entry: ChoreLogEntry): Boolean = track && (!onlyMine || (myUserId != null && entry.doneById == myUserId))
}

object ChoreSchedule {
    // Grocy's "never" for a chore with no schedule
    private const val NEVER_YEAR = 2999

    private val DAYS = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")

    /** Grocy's "yyyy-MM-dd HH:mm:ss" (or just the day); null for none or Grocy's never. */
    fun parseTime(text: String?): LocalDateTime? {
        val clean = text?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val parsed = runCatching { LocalDateTime.parse(clean.replace(' ', 'T')) }.getOrNull()
            ?: runCatching { LocalDate.parse(clean.take(10)).atStartOfDay() }.getOrNull()
            ?: return null
        return parsed.takeIf { it.year < NEVER_YEAR }
    }

    /** "Paused until Jan 4", or a pause still to come, "Pausing Dec 24 to Jan 4"; null for none. */
    fun pauseText(chore: Chore, locale: Locale = Locale.getDefault()): String? {
        val until = chore.pausedUntil ?: return null
        val day = DateTimeFormatter.ofPattern("MMM d", locale)
        val from = chore.pausedFrom
        return if (chore.paused || from == null) "Paused until ${until.format(day)}" else "Pausing ${from.format(day)} to ${until.format(day)}"
    }

    /**
     * A reschedule while it lasts: "Moved to Thu, Dec 31", "Sam's turn" or both; null for none. [mine]:
     * the turn is this user's. Doing or skipping it ends the reschedule.
     */
    fun onceText(chore: Chore, mine: Boolean, locale: Locale = Locale.getDefault()): String? {
        val moved = chore.nextDue?.takeIf { chore.rescheduled }?.let { "Moved to " + it.format(DateTimeFormatter.ofPattern("EEE, MMM d", locale)) }
        val who = chore.assigneeName?.takeIf { chore.reassigned }?.let { if (mine) "Your turn" else "$it\u2019s turn" }
        return listOfNotNull(moved, who).joinToString(" \u00b7 ").takeIf { it.isNotEmpty() }
    }

    /** Grocy's format for a tracked time. */
    fun formatTime(time: LocalDateTime): String = time.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))

    /** When [chore] is next due, as words, and which group it's in. */
    fun dueOf(chore: Chore, now: LocalDateTime, soonDays: Int, locale: Locale = Locale.getDefault()): ChoreDue {
        if (chore.waiting) return ChoreDue(ChoreGroup.WHENEVER, "Done · sends when you're back online")
        val at = chore.nextDue ?: return ChoreDue(ChoreGroup.WHENEVER, "No schedule")
        val days = ChronoUnit.DAYS.between(now.toLocalDate(), at.toLocalDate())
        val dateOnly = chore.dateOnly || at.toLocalTime() == LocalTime.MIDNIGHT
        val time = timeText(at, locale)
        return when {
            days < 0 -> ChoreDue(ChoreGroup.OVERDUE, if (days == -1L) "Due yesterday" else "${-days} days overdue")
            days == 0L -> when {
                !dateOnly && at.isBefore(now) -> ChoreDue(ChoreGroup.OVERDUE, "Overdue since $time")
                dateOnly -> ChoreDue(ChoreGroup.TODAY, "Due today")
                else -> ChoreDue(ChoreGroup.TODAY, "Due today at $time")
            }
            else -> {
                val day = when {
                    days == 1L -> "Due tomorrow"
                    days < 7 -> "Due " + at.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
                    else -> "Due " + at.format(DateTimeFormatter.ofPattern("MMM d", locale))
                }
                ChoreDue(if (days <= soonDays) ChoreGroup.SOON else ChoreGroup.LATER, if (dateOnly) day else "$day at $time")
            }
        }
    }

    /**
     * The chores in their groups, in order: the soonest due first in each, then by name. With
     * [onlyUserId], just the chores whose turn is theirs.
     */
    fun grouped(
        chores: List<Chore>,
        now: LocalDateTime,
        soonDays: Int,
        onlyUserId: Int? = null,
        locale: Locale = Locale.getDefault(),
    ): List<Pair<ChoreGroup, List<Pair<Chore, ChoreDue>>>> {
        val shown = chores
            .filter { onlyUserId == null || it.assigneeId == onlyUserId }
            .map { it to dueOf(it, now, soonDays, locale) }
            .sortedWith(
                compareBy<Pair<Chore, ChoreDue>>(
                    { it.second.group.ordinal },
                    { it.first.nextDue ?: LocalDateTime.MAX },
                    { it.first.name.lowercase() },
                ),
            )
        return ChoreGroup.entries.mapNotNull { group ->
            shown.filter { it.second.group == group }.takeIf { it.isNotEmpty() }?.let { group to it }
        }
    }

    /**
     * Chores' By person view, like Basil Web's: everyone who takes turns at something, in
     * [people]'s order (then anyone known only by a chore's assignee name), each with what's late,
     * due today and due soon. The shared chores nobody is assigned to come last, as a group with
     * no person.
     */
    fun byPerson(
        chores: List<Chore>,
        people: List<ChorePerson>,
        now: LocalDateTime,
        soonDays: Int,
        myUserId: Int?,
        locale: Locale = Locale.getDefault(),
    ): List<ChorePersonGroup> {
        val ids = chores.flatMap { listOfNotNull(it.assigneeId) + it.rotation }.toSet()
        val shown = people.filter { it.id in ids }.toMutableList()
        // Without Grocy's user list (it needs user admin), the names that come with each chore
        for (c in chores) {
            val id = c.assigneeId ?: continue
            val name = c.assigneeName ?: continue
            if (shown.none { it.id == id }) shown += ChorePerson(id, name)
        }
        fun group(person: ChorePerson?, theirs: List<Chore>): ChorePersonGroup {
            val rows = theirs.map { it to dueOf(it, now, soonDays, locale) }
                .filter { it.second.group == ChoreGroup.OVERDUE || it.second.group == ChoreGroup.TODAY || it.second.group == ChoreGroup.SOON }
                .sortedWith(
                    compareBy<Pair<Chore, ChoreDue>>(
                        { it.second.group.ordinal },
                        { it.first.nextDue ?: LocalDateTime.MAX },
                        { it.first.name.lowercase() },
                    ),
                )
            return ChorePersonGroup(person, person != null && person.id == myUserId, rows, theirs.size - rows.size)
        }
        val groups = shown.map { p -> group(p, chores.filter { it.assigneeId == p.id }) }
        val anyone = chores.filter { it.assigneeId == null }
        return if (anyone.isEmpty()) groups else groups + group(null, anyone)
    }

    /** A chore's due date in a word or two, for By person's rows: "Late", "Today", "9:00 AM", "Tomorrow", "Sat". */
    fun shortDue(chore: Chore, due: ChoreDue, now: LocalDateTime, locale: Locale = Locale.getDefault()): String {
        val at = chore.nextDue ?: return due.label
        val days = ChronoUnit.DAYS.between(now.toLocalDate(), at.toLocalDate())
        val dateOnly = chore.dateOnly || at.toLocalTime() == LocalTime.MIDNIGHT
        return when {
            due.group == ChoreGroup.OVERDUE -> "Late"
            days == 0L -> if (dateOnly) "Today" else timeText(at, locale)
            days == 1L -> "Tomorrow"
            days < 7 -> at.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
            else -> at.format(DateTimeFormatter.ofPattern("MMM d", locale))
        }
    }

    /** Overdue and due today: what the More tab's badge counts. */
    fun dueNowCount(chores: List<Chore>, now: LocalDateTime, soonDays: Int): Int =
        chores.count { dueOf(it, now, soonDays).group.let { g -> g == ChoreGroup.OVERDUE || g == ChoreGroup.TODAY } }

    /** How often, in words: "Every 2 weeks on Mon, Thu", "As often as it's usually done". */
    fun scheduleText(
        periodType: String?,
        interval: Int?,
        periodConfig: String?,
        periodDays: Int?,
        locale: Locale = Locale.getDefault(),
    ): String {
        val n = interval?.takeIf { it > 0 } ?: 1
        fun every(one: String, many: String) = if (n == 1) "Every $one" else "Every $n $many"
        return when (periodType?.lowercase()) {
            "hourly" -> every("hour", "hours")
            "daily" -> every("day", "days")
            "weekly" -> {
                val on = periodConfig.orEmpty().split(',').map { it.trim().lowercase() }.filter { it in DAYS }
                    .map { DayOfWeek.of(DAYS.indexOf(it) + 1).getDisplayName(TextStyle.SHORT, locale) }
                every("week", "weeks") + if (on.isNotEmpty()) " on " + on.joinToString(", ") else ""
            }
            "monthly" -> every("month", "months") + (periodDays?.takeIf { it > 0 }?.let { " on the ${ordinal(it)}" } ?: "")
            "yearly" -> every("year", "years")
            "adaptive" -> "As often as it's usually done"
            else -> "No schedule"
        }
    }

    fun ordinal(n: Int): String {
        val v = n % 100
        val suffix = if (v in 11..13) "th" else when (n % 10) {
            1 -> "st"
            2 -> "nd"
            3 -> "rd"
            else -> "th"
        }
        return "$n$suffix"
    }

    /** When it was last done: "Done today", "Done 3 days ago", "Never done". */
    fun agoText(last: LocalDateTime?, today: LocalDate, locale: Locale = Locale.getDefault()): String {
        if (last == null) return "Never done"
        val days = ChronoUnit.DAYS.between(last.toLocalDate(), today)
        return when {
            days <= 0 -> "Done today"
            days == 1L -> "Done yesterday"
            days < 30 -> "Done $days days ago"
            else -> "Done " + last.format(DateTimeFormatter.ofPattern("MMM d, yyyy", locale))
        }
    }

    /**
     * The first "• item" line of a chore's description and how many more, e.g. "Smoke alarm +2"
     * (an automation can keep such a list up to date, like which batteries to replace).
     */
    fun listedText(description: String): String? {
        val items = description.lines().map { it.trim() }.filter { it.startsWith("•") }
            .map { it.removePrefix("•").trim() }.filter { it.isNotEmpty() }
        if (items.isEmpty()) return null
        return items.first() + if (items.size > 1) " +${items.size - 1}" else ""
    }

    /**
     * The time to record for a chore done on [day]: now when it's today, else the start of
     * that day when Grocy keeps only the day, else noon.
     */
    fun trackedTimeFor(day: LocalDate, now: LocalDateTime, dateOnly: Boolean): LocalDateTime = when {
        day == now.toLocalDate() -> now.withNano(0)
        dateOnly -> day.atStartOfDay()
        else -> day.atTime(12, 0)
    }

    fun timeText(at: LocalDateTime, locale: Locale = Locale.getDefault()): String =
        at.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))
}
