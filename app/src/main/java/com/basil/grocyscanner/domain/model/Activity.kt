package com.basil.grocyscanner.domain.model

import com.basil.grocyscanner.data.remote.ActivityDto
import com.basil.grocyscanner.data.remote.ActivityItemDto
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** A source Activity can show: products, stock, shopping, recipes, meal_plan, chores, entity:{id}, admin. */
data class ActivitySource(val id: String, val label: String)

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

/** A page of Activity: the sources this user may see, newest first, the cursor for older ones and To review's count. */
data class ActivityPage(
    val sources: List<ActivitySource>,
    val items: List<ActivityEntry>,
    val next: String?,
    val waiting: Int?,
)

/** Activity's words and rules, as Basil Web's activity.js has them. */
object Activity {

    fun from(dto: ActivityDto): ActivityPage = ActivityPage(
        sources = dto.sources.map { ActivitySource(it.id, it.label) },
        items = dto.items.map(::entry),
        next = dto.next?.takeIf { it.isNotBlank() },
        waiting = dto.waiting,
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

    /**
     * The sources picked once [id]'s chip is tapped (null for All). From To review a source opens on its own;
     * otherwise it's added or taken away. Picking every one is All.
     */
    fun toggle(picked: List<String>, id: String?, sources: List<ActivitySource>, reviewing: Boolean): List<String> {
        val chosen = when {
            id == null -> emptyList()
            reviewing -> listOf(id)
            id in picked -> picked - id
            else -> picked + id
        }
        return if (chosen.size == sources.size) emptyList() else chosen
    }

    /** Whether Undo shows on [entry]: a stock change that stands (sabourinj/Basil#20), for someone with Edit on Stock. */
    fun undoable(entry: ActivityEntry, canEditStock: Boolean): Boolean =
        canEditStock && entry.source == "stock" && !entry.undone && (entry.transactionId != null || entry.bookingId != null)

    /** The To review chip. */
    fun reviewLabel(count: Int): String = if (count > 0) "To review ($count)" else "To review"

    /** More's subtitle for the page. */
    fun subtitle(count: Int): String = when {
        count == 1 -> "1 new product to review"
        count > 1 -> "$count new products to review"
        else -> "What’s happened across the household"
    }
}
