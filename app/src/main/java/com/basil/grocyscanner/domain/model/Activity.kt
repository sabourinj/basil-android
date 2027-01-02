package com.basil.grocyscanner.domain.model

import com.basil.grocyscanner.data.remote.ActivityDto
import com.basil.grocyscanner.data.remote.ActivityItemDto
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** A source Activity can show: products, stock, shopping, recipes, meal_plan, chores, entity:{id}, admin. */
data class ActivitySource(val id: String, val label: String)

/**
 * Someone Activity names (activity_filters_2): a person, or a [service] account (a device or integration,
 * which /users leaves out) after them. Who offers only the people (sabourinj/Basil#33).
 */
data class ActivityPerson(val id: Int, val name: String, val service: Boolean = false)

/** When's spans (activity_filters_2); [key] is how Basil Web keeps it. */
enum class ActivityWhen(val key: String, val label: String) {
    TODAY("today", "Today"),
    LAST_7("last7", "Last 7 days"),
    LAST_30("last30", "Last 30 days"),
    THIS_YEAR("year", "This year"),
    RANGE("range", "Between…"),
}

/** When, as picked: a span, or for [ActivityWhen.RANGE] the days [from] to [to], either open. */
data class ActivityDays(val preset: ActivityWhen, val from: LocalDate? = null, val to: LocalDate? = null)

/**
 * Who, which device and when (activity_filters_2), as this device keeps them: [users] users.id as text and
 * [vias] device labels, each with [Activity.NONE] for entries with no one or no device; [days] null for any time.
 */
data class ActivityFilters(
    val users: List<String> = emptyList(),
    val vias: List<String> = emptyList(),
    val days: ActivityDays? = null,
) {
    val isEmpty: Boolean get() = users.isEmpty() && vias.isEmpty() && days == null
}

/** What a page of Activity is asked for: the server's sources, user, via, via_none, since, until and q. */
data class ActivityQuery(
    val sources: List<String> = emptyList(),
    val users: List<String> = emptyList(),
    val vias: List<String> = emptyList(),
    val since: LocalDate? = null,
    val until: LocalDate? = null,
    val words: String = "",
)

/** One thing that happened (Basil Server's /basil/activity), in the words the server gives it. */
data class ActivityEntry(
    val id: String,
    val source: String,
    val at: LocalDateTime?,
    val text: String,
    val detail: String?,
    val userName: String?,
    val via: String?,
    val undone: Boolean,
    // A new product still waiting on To review
    val needsReview: Boolean,
    val productId: Int?,
    // Stock only (Basil Server 0.8.45): the transaction Undo takes back
    val transactionId: String? = null,
) {
    /** The stock_log row a stock entry is named by ("stock_log:812"), for Undo where it has no transaction. */
    val bookingId: Int? get() = id.removePrefix("stock_log:").takeIf { it != id }?.toIntOrNull()
}

/**
 * A page of Activity: the sources this user may see, newest first, the cursor for older ones and To review's count,
 * and who and which devices it can be filtered by (activity_filters_2). With a filter a page can be short, or
 * empty, while [next] is still set: the server stops looking after so many entries.
 */
data class ActivityPage(
    val sources: List<ActivitySource>,
    val items: List<ActivityEntry>,
    val next: String?,
    val waiting: Int?,
    val people: List<ActivityPerson> = emptyList(),
    val devices: List<String> = emptyList(),
)

/** Activity's words and rules, as Basil Web's activity.js has them. */
object Activity {

    /**
     * [household] is who /users lists, the people: anyone else the page names is a service account. Null
     * when /users couldn't be read, and then everyone counts as a person.
     */
    fun from(dto: ActivityDto, household: Set<Int>? = null): ActivityPage = ActivityPage(
        sources = dto.sources.map { ActivitySource(it.id, it.label) },
        items = dto.items.map(::entry),
        next = dto.next?.takeIf { it.isNotBlank() },
        waiting = dto.waiting,
        people = dto.people.map { ActivityPerson(it.id, it.name.ifBlank { "User ${it.id}" }, household != null && it.id !in household) },
        devices = dto.devices.filter { it.isNotBlank() }.distinct(),
    )

    private fun entry(dto: ActivityItemDto) = ActivityEntry(
        id = dto.id,
        source = dto.source,
        at = runCatching { LocalDateTime.parse(dto.at.trim().replace(' ', 'T')) }.getOrNull(),
        text = dto.text,
        detail = dto.detail?.takeIf { it.isNotBlank() },
        userName = dto.userName?.takeIf { it.isNotBlank() },
        via = dto.via?.takeIf { it.isNotBlank() },
        undone = dto.undone,
        needsReview = dto.needsReview == true,
        productId = dto.productId,
        transactionId = dto.transactionId?.takeIf { it.isNotBlank() },
    )

    /** A day's heading: "Today", "Yesterday", "Mon, Dec 22", with the year once it isn't this one. */
    fun dayText(at: LocalDateTime?, today: LocalDate = LocalDate.now(), locale: Locale = Locale.getDefault()): String {
        at ?: return ""
        return when (ChronoUnit.DAYS.between(at.toLocalDate(), today)) {
            0L -> "Today"
            1L -> "Yesterday"
            else -> at.format(DateTimeFormatter.ofPattern(if (at.year == today.year) "EEE, MMM d" else "EEE, MMM d, yyyy", locale))
        }
    }

    /** An entry's last line: time · who · how they were connected. */
    fun meta(entry: ActivityEntry, locale: Locale = Locale.getDefault()): String =
        listOfNotNull(entry.at?.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)), entry.userName, entry.via)
            .filter { it.isNotBlank() }
            .joinToString(" · ")

    /** [items] under their days' headings, in order. */
    fun days(items: List<ActivityEntry>, today: LocalDate = LocalDate.now(), locale: Locale = Locale.getDefault()): List<Pair<String, List<ActivityEntry>>> {
        val days = mutableListOf<Pair<String, MutableList<ActivityEntry>>>()
        for (entry in items) {
            val day = dayText(entry.at, today, locale)
            if (days.lastOrNull()?.first != day) days += day to mutableListOf()
            days.last().second += entry
        }
        return days
    }

    /**
     * New products has no chip of its own: To review is where new products are looked at. Its entries
     * still show under All, and a pick of it saved before is dropped. As on web and iOS.
     */
    const val HIDDEN_SOURCE = "products"

    /** The sources that get a chip. */
    fun chipSources(sources: List<ActivitySource>): List<ActivitySource> = sources.filterNot { it.id == HIDDEN_SOURCE }

    /** The saved picks, less New products. */
    fun saved(chosen: List<String>): List<String> = chosen.filterNot { it == HIDDEN_SOURCE }

    /** The sources picked of the ones this user may see; none picked is all of them. */
    fun picked(saved: List<String>, sources: List<ActivitySource>): List<String> = saved.filter { id -> sources.any { it.id == id } }

    /** The modules ticked in Module's dialog, as kept: every one of them is the same as none. */
    fun modules(ticked: List<String>, sources: List<ActivitySource>): List<String> {
        val chosen = ticked.distinct()
        return if (chosen.size == moduleChoices(chosen, sources).size) emptyList() else chosen
    }

    /** Whether Undo shows on [entry]: a stock change that stands (sabourinj/Basil#20), for someone with Edit on Stock. */
    fun undoable(entry: ActivityEntry, canEditStock: Boolean): Boolean =
        canEditStock && entry.source == "stock" && !entry.undone && (entry.transactionId != null || entry.bookingId != null)

    // ---- Who, Device and When (activity_filters_2), as Basil Web's activity.js has them

    /** None: entries with no one, or with no device. */
    const val NONE = "none"

    /** The label None has in Who's and Device's dialogs and chips. */
    fun noneLabel(who: Boolean): String = if (who) "No one" else "No device"

    /** A set chip's words: "Who: Sam, No one", or just the chip's name while it's off. */
    fun chip(label: String, text: String): String = if (text.isEmpty()) label else "$label: $text"

    /** What's picked, as a chip reads it: two names, then "+N"; "" for none. */
    fun summary(names: List<String>): String =
        if (names.size > 2) names.take(2).joinToString(", ") + " +${names.size - 2}" else names.joinToString(", ")

    /** Module's choices (id to label): the sources, and any still picked that this user no longer sees. */
    fun moduleChoices(picked: List<String>, sources: List<ActivitySource>): List<Pair<String, String>> =
        sources.map { it.id to it.label }
            .let { offered -> offered + picked.filter { p -> offered.none { it.first == p } }.map { it to it } }

    /**
     * Who's choices (id to name), less None: the people, not service accounts, and any still picked that
     * isn't offered (a service account by its name, or someone the server no longer lists).
     */
    fun personChoices(users: List<String>, people: List<ActivityPerson>): List<Pair<String, String>> =
        people.filter { !it.service }.map { "${it.id}" to it.name }
            .let { offered ->
                offered + users.filter { u -> u != NONE && offered.none { it.first == u } }
                    .map { u -> u to (people.firstOrNull { "${it.id}" == u }?.name ?: "Someone removed") }
            }

    /** Device's choices (label to label), less None, in the same way. */
    fun deviceChoices(vias: List<String>, devices: List<String>): List<Pair<String, String>> =
        (devices + vias.filter { it != NONE && it !in devices }).map { it to it }

    // The names of what's picked, in the order picked
    private fun names(picked: List<String>, choices: List<Pair<String, String>>, none: String?): List<String> =
        picked.map { p -> if (none != null && p == NONE) none else choices.firstOrNull { it.first == p }?.second ?: p }

    fun moduleText(picked: List<String>, sources: List<ActivitySource>): String =
        summary(names(picked, moduleChoices(picked, sources), null))

    fun whoText(users: List<String>, people: List<ActivityPerson>): String =
        summary(names(users, personChoices(users, people), noneLabel(true)))

    fun deviceText(vias: List<String>, devices: List<String>): String =
        summary(names(vias, deviceChoices(vias, devices), noneLabel(false)))

    /** When's chip: the span's name, or the days between; "" for any time. */
    fun whenText(days: ActivityDays?, locale: Locale = Locale.getDefault()): String {
        days ?: return ""
        if (days.preset != ActivityWhen.RANGE) return days.preset.label
        val day = { d: LocalDate -> d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)) }
        return when {
            days.from != null && days.to != null -> "${day(days.from)} – ${day(days.to)}"
            days.from != null -> "From ${day(days.from)}"
            days.to != null -> "Until ${day(days.to)}"
            else -> ""
        }
    }

    /** Between's days, in order; null where neither end is set. */
    fun range(from: LocalDate?, to: LocalDate?): ActivityDays? = when {
        from == null && to == null -> null
        from != null && to != null && from > to -> ActivityDays(ActivityWhen.RANGE, to, from)
        else -> ActivityDays(ActivityWhen.RANGE, from, to)
    }

    /** When's first and last days (since and until); null is open. Last 7 days is today and the 6 before. */
    fun whenDays(days: ActivityDays?, today: LocalDate = LocalDate.now()): Pair<LocalDate?, LocalDate?> = when (days?.preset) {
        null -> null to null
        ActivityWhen.TODAY -> today to today
        ActivityWhen.LAST_7 -> today.minusDays(6) to today
        ActivityWhen.LAST_30 -> today.minusDays(29) to today
        ActivityWhen.THIS_YEAR -> today.withDayOfYear(1) to today
        ActivityWhen.RANGE -> days.from to days.to
    }

    /**
     * What to ask the server for: the sources picked and, where it has activity_filters_2 ([more]), who, which
     * device, which days and the search's words.
     */
    fun query(sources: List<String>, filters: ActivityFilters, words: String, more: Boolean, today: LocalDate = LocalDate.now()): ActivityQuery {
        if (!more) return ActivityQuery(sources = sources)
        val (since, until) = whenDays(filters.days, today)
        return ActivityQuery(sources, filters.users, filters.vias, since, until, words.trim())
    }

    /** Whether anything narrows the timeline, for Clear. */
    fun filtering(picked: List<String>, filters: ActivityFilters, more: Boolean): Boolean =
        picked.isNotEmpty() || (more && !filters.isEmpty)

    // ---- kept on the device, as Basil Web keeps them: {"users": [...], "vias": [...], "when": {"preset", "from", "to"}}

    fun encodeFilters(filters: ActivityFilters): String = buildJsonObject {
        if (filters.users.isNotEmpty()) put("users", JsonArray(filters.users.map(::JsonPrimitive)))
        if (filters.vias.isNotEmpty()) put("vias", JsonArray(filters.vias.map(::JsonPrimitive)))
        filters.days?.let { d ->
            put("when", buildJsonObject {
                put("preset", d.preset.key)
                d.from?.let { put("from", it.toString()) }
                d.to?.let { put("to", it.toString()) }
            })
        }
    }.toString()

    /**
     * What this device kept; where it has nothing yet, the one person and device Activity's first pickers kept
     * ([user], [via]) carry over.
     */
    fun decodeFilters(saved: String?, user: Int? = null, via: String? = null): ActivityFilters {
        val root = saved?.takeIf { it.isNotBlank() }?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() }
            ?: return ActivityFilters(listOfNotNull(user?.toString()), listOfNotNull(via?.takeIf { it.isNotBlank() }))
        val list = { key: String ->
            (root[key] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf { v -> v.isNotBlank() } }.distinct()
        }
        val day = { o: JsonObject, key: String -> (o[key] as? JsonPrimitive)?.contentOrNull?.let { runCatching { LocalDate.parse(it) }.getOrNull() } }
        val days = (root["when"] as? JsonObject)?.let { w ->
            when (val preset = ActivityWhen.entries.firstOrNull { it.key == (w["preset"] as? JsonPrimitive)?.contentOrNull }) {
                null -> null
                ActivityWhen.RANGE -> range(day(w, "from"), day(w, "to"))
                else -> ActivityDays(preset)
            }
        }
        return ActivityFilters(list("users"), list("vias"), days)
    }

    /**
     * Whether a page that came back [empty] with [next] still set should be followed on its own: once after a
     * (re)load, so a filter that matched nothing in the newest entries looks further back before saying so.
     */
    fun followOn(empty: Boolean, next: String?): Boolean = empty && next != null

    /** The To review chip. */
    fun reviewLabel(count: Int): String = if (count > 0) "To review ($count)" else "To review"

    /** More's subtitle for the page. */
    fun subtitle(count: Int): String = when {
        count == 1 -> "1 new product to review"
        count > 1 -> "$count new products to review"
        else -> "What’s happened across the household"
    }
}
