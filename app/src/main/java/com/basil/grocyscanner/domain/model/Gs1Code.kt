package com.basil.grocyscanner.domain.model

import java.net.URLDecoder
import java.time.LocalDate
import java.time.YearMonth

/**
 * What a GS1 2D code carries: a GS1 Digital Link QR code or a GS1 Data Matrix code, which are replacing UPCs on
 * packages. [gtin] is the product's GTIN in the form Basil stores barcodes: without the leading zeros of its 14
 * digits, down to UPC-A (12), EAN-13 or EAN-8. Dates are ISO strings. [due] is the expiry, else the best
 * before, else the sell by.
 */
data class Gs1Code(
    val gtin: String,
    val expiry: String? = null,
    val bestBefore: String? = null,
    val sellBy: String? = null,
    val produced: String? = null,
    val lot: String? = null,
    val serial: String? = null,
) {
    val due: String? get() = expiry ?: bestBefore ?: sellBy

    companion object {
        /*
         * Two kinds are read:
         *  - Digital Link: an http(s) address, on any domain (the brand's own too), whose path holds /01/ and
         *    the 14-digit GTIN: https://id.gs1.org/01/09506000134352/10/ABC?17=270131. The path may also hold
         *    /10/ (lot) and /21/ (serial), and the query 17 (expiry), 15 (best before), 16 (sell by) and 11
         *    (produced).
         *  - Element strings, as a Data Matrix holds them: ]d2 (or ]Q3, ]C1, ]e0) or a leading GS, then 01 and
         *    the GTIN, then more fields. Variable-length fields end at a GS (ASCII 29), or at the end of the
         *    text when a scanner drops it. Plain text starting 01 and 14 digits, and the bracketed
         *    (01)...(17)..., are read too.
         * The GTIN must pass its check digit. Anything else, such as a marketing QR code, isn't GS1: parse()
         * gives null, and the scan is treated as before (a URL is refused, never opened).
         *
         * The same reader is basil-server's services/gs1.py and basil-web's gs1.js. The hub's
         * contract/gs1_cases.json holds the cases all three must agree on; Gs1CodeTest reads a copy of it.
         */
        private const val GS = '\u001d'

        // Element strings' AIs whose length is fixed, by their first two digits: the AI and its data together
        // (GS1 General Specifications, the predefined length table). Every other field runs to a GS.
        private val FIXED = mapOf(
            "00" to 20, "01" to 16, "02" to 16, "03" to 16, "04" to 18, "11" to 8, "12" to 8, "13" to 8, "14" to 8,
            "15" to 8, "16" to 8, "17" to 8, "18" to 8, "19" to 8, "20" to 4, "31" to 10, "32" to 10, "33" to 10,
            "34" to 10, "35" to 10, "36" to 10, "41" to 16,
        )
        private val DATES = setOf("17", "15", "16", "11")
        private val TEXTS = setOf("10", "21")
        private val GTIN = Regex("[0-9]{14}")
        private val URL = Regex("^\\s*https?://", RegexOption.IGNORE_CASE)
        private val URL_PARTS = Regex("^https?://[^/?#]*([^?#]*)(?:\\?([^#]*))?", RegexOption.IGNORE_CASE)
        private val SYMBOLOGY = Regex("^\\](d2|Q3|C1|e0)")
        private val BRACKETED = Regex("\\((\\d{2,4})\\)([^(]*)")

        /** The GS1 code [code] is, or null for any other code. [today] sets the century of two-digit years. */
        fun parse(code: String?, today: LocalDate = LocalDate.now()): Gs1Code? {
            val text = code ?: return null
            val fields = (if (URL.containsMatchIn(text)) digitalLink(text) else elementString(text)) ?: return null
            val gtin = fields["01"]?.takeIf { GTIN.matches(it) && checkDigitOk(it) } ?: return null
            return Gs1Code(
                gtin = shortGtin(gtin),
                expiry = date(fields["17"], today),
                bestBefore = date(fields["15"], today),
                sellBy = date(fields["16"], today),
                produced = date(fields["11"], today),
                lot = fields["10"]?.ifEmpty { null },
                serial = fields["21"]?.ifEmpty { null },
            )
        }

        /** The barcode to look a scan up by: a GS1 code's GTIN, or the scan as it is. */
        fun barcodeOf(code: String): String = parse(code)?.gtin ?: code

        /**
         * Every form a stored barcode of [gtin] may take, [gtin] first: UPC-A 012345678905 is also stored as its
         * EAN-13 0012345678905, or as the 14-digit GTIN.
         */
        fun barcodeForms(gtin: String): List<String> {
            val g14 = gtin.padStart(14, '0')
            val forms = mutableListOf(gtin)
            for (i in 0..2) if (i == 0 || g14.startsWith("0".repeat(i))) forms += g14.drop(i)
            if (g14.startsWith("000000")) forms += g14.drop(6)
            return forms.distinct()
        }

        fun checkDigitOk(code: String): Boolean {
            val body = code.dropLast(1)
            val total = body.reversed().withIndex().sumOf { (i, c) -> (c - '0') * if (i % 2 == 0) 3 else 1 }
            return (10 - total % 10) % 10 == code.last() - '0'
        }

        /** 00000096385074 is 96385074, 00012345678905 is 012345678905 (UPC-A), 09506000134352 is 9506000134352. */
        fun shortGtin(g: String): String = when {
            g.startsWith("000000") -> g.drop(6)
            g.startsWith("00") -> g.drop(2)
            g.startsWith("0") -> g.drop(1)
            else -> g
        }

        // Percent-decoding only: a + in a Digital Link is a +
        private fun decode(s: String): String =
            try { URLDecoder.decode(s.replace("+", "%2B"), "UTF-8") } catch (e: IllegalArgumentException) { s }

        private fun digitalLink(code: String): Map<String, String>? {
            val m = URL_PARTS.find(code.trim()) ?: return null
            val parts = m.groupValues[1].split('/').map(::decode)
            val fields = mutableMapOf<String, String>()
            val start = parts.indices.firstOrNull { parts[it] == "01" && GTIN.matches(parts.getOrElse(it + 1) { "" }) } ?: return null
            var j = start
            while (j + 1 < parts.size) {
                fields.putIfAbsent(parts[j], parts[j + 1])
                j += 2
            }
            for (pair in m.groupValues[2].split('&')) {
                val key = pair.substringBefore('=')
                if (key in DATES) fields.putIfAbsent(key, decode(pair.substringAfter('=', "")))
            }
            return fields
        }

        private fun bracketed(text: String): Map<String, String>? {
            val fields = mutableMapOf<String, String>()
            var pos = 0
            for (m in BRACKETED.findAll(text)) {
                if (m.range.first != pos) return null
                fields.putIfAbsent(m.groupValues[1], m.groupValues[2])
                pos = m.range.last + 1
            }
            return if (pos == text.length) fields else null
        }

        private fun elementString(code: String): Map<String, String>? {
            var text = code.trim(' ', '\r', '\n', '\t')
            if (text.startsWith("(")) return bracketed(text)
            text = text.replace(SYMBOLOGY, "").trimStart(GS)
            if (!text.startsWith("01") || text.length < 16 || !GTIN.matches(text.substring(2, 16))) return null
            val fields = mutableMapOf<String, String>()
            var i = 0
            while (i < text.length) {
                if (text[i] == GS) { i++; continue }
                val ai = text.substring(i, minOf(i + 2, text.length))
                val length = FIXED[ai]
                if (length != null) {
                    fields.putIfAbsent(ai, text.substring(minOf(i + 2, text.length), minOf(i + length, text.length)))
                    i += length
                    continue
                }
                val end = text.indexOf(GS, i).let { if (it < 0) text.length else it }
                if (ai in TEXTS) fields.putIfAbsent(ai, text.substring(i + 2, end))
                i = end
            }
            return fields
        }

        /**
         * YYMMDD as an ISO date, or null: day 00 is the month's last day, and the century is the one that puts
         * the year within 49 years before or 50 after today (GS1's sliding window).
         */
        private fun date(value: String?, today: LocalDate): String? {
            if (value == null || !Regex("[0-9]{6}").matches(value)) return null
            val yy = value.substring(0, 2).toInt()
            val month = value.substring(2, 4).toInt()
            var day = value.substring(4).toInt()
            val diff = yy - today.year % 100
            val year = today.year / 100 * 100 + yy + when { diff >= 51 -> -100; diff <= -50 -> 100; else -> 0 }
            if (month !in 1..12) return null
            val last = YearMonth.of(year, month).lengthOfMonth()
            if (day == 0) day = last
            if (day > last) return null
            return LocalDate.of(year, month, day).toString()
        }
    }
}
