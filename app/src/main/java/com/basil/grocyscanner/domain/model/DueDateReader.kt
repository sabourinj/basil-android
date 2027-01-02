package com.basil.grocyscanner.domain.model

import java.text.DateFormatSymbols
import java.text.Normalizer
import java.time.LocalDate
import java.time.YearMonth
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale

/**
 * Picks a product's due date out of the text read off its package (on-device text recognition),
 * so the date prompt can offer it instead of the user typing it.
 *
 * It reads numeric dates (03/15/27, 15.03.2027, 2027-03-15), month names (15 MAR 27, MAR 15 2027,
 * in English and the phone's language), the two-letter month codes of US and Canadian packaging
 * (JA15 27, 27 MR 15), and month-and-year dates (EXP 03/2027, the last day of that month).
 * A date right after a label (BEST BY, USE BY, EXP...) wins over one with no label, and one after
 * a packing label (PACKED, MFG...) or a lot number loses. Then a future date wins over a past one.
 * Day and month in either order (03/04/27) follow the phone's region: month first in the US.
 * Dates more than a year past or more than [MAX_YEARS_AHEAD] years ahead are taken as misreads.
 *
 * Pure Kotlin, with no Android in it, so GS1 Digital Link's dates (#46) can use it too.
 */
object DueDateReader {
    /** A due date found in the text. [labelled]: printed after a due-date label, so more certain. */
    data class Found(val date: LocalDate, val labelled: Boolean)

    /** How far ahead a due date can be before it's taken as a misread. */
    const val MAX_YEARS_AHEAD = 10L

    /** How far back: an item past its date is still worth reading, one years past is a misread. */
    const val MAX_YEARS_PAST = 1L

    /** The due date in [text], or null when none is clear. [today] decides what's past and future. */
    fun find(text: String, locale: Locale = Locale.getDefault(), today: LocalDate = LocalDate.now()): Found? {
        val normal = normalize(text)
        val candidates = candidates(normal, locale).filter { plausible(it.date, today) }
        if (candidates.isEmpty()) return null
        val labels = labels(normal)
        val scored = candidates.map { c ->
            val label = labels.lastOrNull { it.end <= c.start && c.start - it.end <= LABEL_REACH && !candidates.any { o -> o.end <= c.start && o.start >= it.end } }
            val kind = label?.kind
            var score = c.bonus
            when (kind) {
                LabelKind.DUE -> score += 100
                LabelKind.OTHER -> score -= 100
                null -> {}
            }
            if (!c.date.isBefore(today)) score += 10
            Scored(c, score, kind == LabelKind.DUE)
        }.filter { it.labelled || !it.candidate.needsLabel }
        // Ties: the later date, as a package's packing date comes before its due date
        val best = scored.maxWithOrNull(compareBy<Scored> { it.score }.thenBy { it.candidate.date }) ?: return null
        // A date only next to a packing label or lot number isn't the due date
        if (best.score < 0) return null
        return Found(best.candidate.date, best.labelled)
    }

    /** Whether [date] could be a due date printed on a package today, rather than a misread. */
    fun plausible(date: LocalDate, today: LocalDate = LocalDate.now()): Boolean =
        !date.isBefore(today.minusYears(MAX_YEARS_PAST)) && !date.isAfter(today.plusYears(MAX_YEARS_AHEAD))

    // --- The text ---

    private const val LABEL_REACH = 24

    // Upper case, without accents (MEILLEUR AVANT, AVR.), and with the letters text recognition
    // often reads in place of digits (2O27, 0l/15) turned back into digits
    internal fun normalize(text: String): String {
        val plain = Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        val digits = plain
            .replace(Regex("(?<=\\d)[Oo](?=\\d)|(?<=\\d)[Oo](?=[/.\\-])|(?<=[/.\\-])[Oo](?=\\d)"), "0")
            .replace(Regex("(?<=\\d)[Il|](?=\\d)|(?<=\\d)[Il|](?=[/.\\-])|(?<=[/.\\-])[Il|](?=\\d)"), "1")
            // At the start of a number: O3/15, l1/15
            .replace(Regex("(?<![A-Za-z0-9])[Oo](?=\\d[\\d/.\\-])"), "0")
            .replace(Regex("(?<![A-Za-z0-9])[Il|](?=\\d[\\d/.\\-])"), "1")
        return digits.uppercase(Locale.ROOT)
    }

    private enum class LabelKind { DUE, OTHER }

    private data class Label(val end: Int, val kind: LabelKind)

    private val DUE_LABELS = listOf(
        "BEST BEFORE END", "BEST BEFORE", "BEST IF USED BEFORE", "BEST IF USED BY", "BEST WHEN USED BY", "BEST BY",
        "USE BEFORE", "USE BY", "USE OR FREEZE BY", "ENJOY BY", "FRESHEST BY", "SELL BY", "DISPLAY UNTIL",
        "EXPIRATION DATE", "EXPIRATION", "EXPIRY DATE", "EXPIRY", "EXPIRES ON", "EXPIRES", "EXPIRE", "EXP DATE", "EXP",
        "BBE", "BB", "BBD", "MEILLEUR AVANT", "A CONSOMMER DE PREFERENCE AVANT", "A CONSOMMER AVANT", "DLC", "DLUO",
        "MINDESTENS HALTBAR BIS", "MHD", "VERBRAUCHEN BIS", "CONSUMIR ANTES DE", "CADUCIDAD", "CONSUMIRSI ENTRO", "SCAD",
        "TEN MINSTE HOUDBAAR TOT", "THT",
    )
    private val OTHER_LABELS = listOf(
        "PACKED ON", "PACKED", "PACK DATE", "PKD", "PK", "MFG DATE", "MFG", "MFD", "MANUFACTURED", "PRODUCED", "PROD",
        "PRODUCTION DATE", "MADE ON", "DATE OF MANUFACTURE", "LOT NO", "LOT", "BATCH", "EMBALLE LE", "ROASTED ON", "ROASTED",
    )

    private val LABEL_REGEX: Regex = run {
        val all = (DUE_LABELS + OTHER_LABELS).sortedByDescending { it.length }
        val words = all.joinToString("|") { Regex.escape(it).replace(" ", "\\E\\s*\\Q") }
        Regex("(?<![A-Z])(?:$words)(?![A-Z])\\s*[:.#]?")
    }

    private fun labels(text: String): List<Label> = LABEL_REGEX.findAll(text).map { m ->
        val word = m.value.trimEnd(':', '.', '#', ' ', '\n', '\t').replace(Regex("\\s+"), " ")
        Label(m.range.last + 1, if (word in OTHER_LABELS) LabelKind.OTHER else LabelKind.DUE)
    }.toList()

    // --- The dates ---

    // needsLabel: too ambiguous to take without a due-date label before it (03/27, MAR 27)
    private data class Candidate(val date: LocalDate, val start: Int, val end: Int, val bonus: Int, val needsLabel: Boolean = false)

    private data class Scored(val candidate: Candidate, val score: Int, val labelled: Boolean)

    private const val SEP = "[/.\\-]"
    private const val NO_DIGIT_BEFORE = "(?<!\\d)"
    private const val NO_DIGIT_AFTER = "(?!\\d)"

    // 2027-03-15, 2027/3/15, 2027 03 15
    private val ISO = Regex("$NO_DIGIT_BEFORE(20\\d{2})([/.\\- ])(\\d{1,2})\\2(\\d{1,2})$NO_DIGIT_AFTER")
    // 03/15/27, 15.03.2027: the same separator twice
    private val NUMERIC = Regex("$NO_DIGIT_BEFORE(\\d{1,2})($SEP)(\\d{1,2})\\2(\\d{4}|\\d{2})$NO_DIGIT_AFTER")
    // 03/2027, 03/27: month and year
    private val MONTH_YEAR = Regex("$NO_DIGIT_BEFORE(\\d{1,2})$SEP(\\d{4}|\\d{2})$NO_DIGIT_AFTER(?!$SEP\\d)")
    // 2027/03: year and month
    private val YEAR_MONTH = Regex("$NO_DIGIT_BEFORE(20\\d{2})$SEP(\\d{1,2})$NO_DIGIT_AFTER(?!$SEP\\d)")

    // US and Canadian (bilingual) two-letter month codes
    private val MONTH_CODES = mapOf(
        "JA" to 1, "FE" to 2, "FL" to 2, "MR" to 3, "AP" to 4, "AL" to 4, "MY" to 5, "MA" to 5, "JN" to 6, "JL" to 7,
        "AU" to 8, "SE" to 9, "OC" to 10, "NO" to 11, "NV" to 11, "DE" to 12, "DC" to 12,
    )

    private fun monthNames(locale: Locale): Map<String, Int> {
        val names = HashMap<String, Int>()
        fun add(symbols: DateFormatSymbols) {
            symbols.months.forEachIndexed { i, n -> clean(n)?.let { names.putIfAbsent(it, i + 1) } }
            symbols.shortMonths.forEachIndexed { i, n -> clean(n)?.let { names.putIfAbsent(it, i + 1) } }
        }
        add(DateFormatSymbols.getInstance(Locale.ENGLISH))
        names["SEPT"] = 9
        add(DateFormatSymbols.getInstance(locale))
        return names
    }

    private fun clean(name: String): String? = normalize(name).trim().trimEnd('.').takeIf { it.length >= 3 }

    private fun alternation(names: Collection<String>) =
        names.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }

    private fun candidates(text: String, locale: Locale): List<Candidate> {
        val out = mutableListOf<Candidate>()
        fun add(start: Int, end: Int, year: String, month: Int, day: Int?, bonus: Int, needsLabel: Boolean = false) {
            val y = year.toInt().let { if (year.length == 2) 2000 + it else it }
            val date = runCatching {
                if (day == null) YearMonth.of(y, month).atEndOfMonth() else LocalDate.of(y, month, day)
            }.getOrNull() ?: return
            // A full date is surer than a month; a four-digit year than two
            val precision = (if (day != null) 3 else 1) + (if (year.length == 4) 1 else 0)
            out += Candidate(date, start, end, bonus + precision, needsLabel)
        }
        // Inside another match: a month and year that's part of a full date
        fun covered(range: IntRange) = out.any { range.first >= it.start && range.last < it.end }

        for (m in ISO.findAll(text)) {
            val (y, _, mo, d) = m.destructured
            add(m.range.first, m.range.last + 1, y, mo.toInt(), d.toInt(), 0)
        }
        val monthFirst = monthFirst(locale)
        for (m in NUMERIC.findAll(text)) {
            if (covered(m.range)) continue
            val (a, _, b, y) = m.destructured
            val first = a.toInt()
            val second = b.toInt()
            val start = m.range.first
            val end = m.range.last + 1
            when {
                first > 12 -> add(start, end, y, second, first, 0)
                second > 12 -> add(start, end, y, first, second, 0)
                // Either way round: the region's order first, the other in case it's an import
                monthFirst -> {
                    add(start, end, y, first, second, 2)
                    if (first != second) add(start, end, y, second, first, 0)
                }
                else -> {
                    add(start, end, y, second, first, 2)
                    if (first != second) add(start, end, y, first, second, 0)
                }
            }
        }
        for (m in YEAR_MONTH.findAll(text)) {
            if (covered(m.range)) continue
            val (y, mo) = m.destructured
            add(m.range.first, m.range.last + 1, y, mo.toInt(), null, 0)
        }
        for (m in MONTH_YEAR.findAll(text)) {
            if (covered(m.range)) continue
            val (mo, y) = m.destructured
            // 12/24 with no label could be anything (a price, a size): a two-digit year needs a label
            add(m.range.first, m.range.last + 1, y, mo.toInt(), null, 0, needsLabel = y.length == 2)
        }

        val names = monthNames(locale)
        val month = alternation(names.keys)
        val code = alternation(MONTH_CODES.keys)
        val nameOrCode = "(?<![A-Z])($month|$code)\\.?(?![A-Z])"
        fun monthOf(word: String) = names[word] ?: MONTH_CODES[word]
        val isCode = { word: String -> word !in names && word in MONTH_CODES }

        // MAR 15 2027, MAR 15, 27, JA15 27, JA1527
        val monthDayYear = Regex("$nameOrCode\\s*$SEP?\\s*(\\d{1,2})(?:ST|ND|RD|TH)?([\\s,/.\\-]*)(\\d{4}|\\d{2})$NO_DIGIT_AFTER")
        for (m in monthDayYear.findAll(text)) {
            val (word, day, gap, year) = m.destructured
            // MAR2027 is March 2027, not March 20 of '27
            if (gap.isEmpty() && (day + year).matches(Regex("20\\d{2}"))) continue
            add(m.range.first, m.range.last + 1, year, monthOf(word) ?: continue, day.toInt(), if (isCode(word)) -1 else 0)
        }
        // 15 MAR 27, 15MAR2027, 15-Mar-27
        val dayMonthYear = Regex("$NO_DIGIT_BEFORE(\\d{1,2})\\s*$SEP?\\s*$nameOrCode\\s*[\\s,/.\\-]?\\s*(\\d{4}|\\d{2})$NO_DIGIT_AFTER")
        for (m in dayMonthYear.findAll(text)) {
            val (day, word, year) = m.destructured
            add(m.range.first, m.range.last + 1, year, monthOf(word) ?: continue, day.toInt(), if (isCode(word)) -1 else 0)
            // Canadian packaging: 27 MR 15 is year, month, day
            if (isCode(word)) add(m.range.first, m.range.last + 1, day.padStart(2, '0'), monthOf(word)!!, year.toIntOrNull()?.takeIf { year.length == 2 } ?: continue, 0)
        }
        // 2027 MR 15, 2027 MAR 15
        val yearMonthDay = Regex("$NO_DIGIT_BEFORE(20\\d{2})\\s*$SEP?\\s*$nameOrCode\\s*$SEP?\\s*(\\d{1,2})$NO_DIGIT_AFTER")
        for (m in yearMonthDay.findAll(text)) {
            val (year, word, day) = m.destructured
            add(m.range.first, m.range.last + 1, year, monthOf(word) ?: continue, day.toInt(), 0)
        }
        // MAR 2027, MAR/27: month and year, when no full date covers it
        val monthYear = Regex("$nameOrCode\\s*[\\s,/.\\-]?\\s*(\\d{4}|\\d{2})$NO_DIGIT_AFTER(?!\\s*[/.\\-]?\\s*\\d)")
        for (m in monthYear.findAll(text)) {
            if (covered(m.range) || out.any { m.range.first < it.end && m.range.last + 1 > it.start }) continue
            val (word, year) = m.destructured
            // MAR 27 could be March 27th: a two-digit year needs a label, as for 03/27
            add(m.range.first, m.range.last + 1, year, monthOf(word) ?: continue, null, 0, needsLabel = year.length == 2)
        }
        return out
    }

    // Whether the region writes a short date month first (the US) rather than day first
    internal fun monthFirst(locale: Locale): Boolean {
        val pattern = runCatching {
            DateTimeFormatterBuilder.getLocalizedDateTimePattern(FormatStyle.SHORT, null, IsoChronology.INSTANCE, locale)
        }.getOrNull() ?: return locale.country == "US"
        val m = pattern.indexOf('M')
        val d = pattern.indexOf('d')
        return if (m < 0 || d < 0) locale.country == "US" else m < d
    }
}
