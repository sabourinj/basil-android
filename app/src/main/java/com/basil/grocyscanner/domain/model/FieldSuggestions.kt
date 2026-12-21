package com.basil.grocyscanner.domain.model

/** A value a text field already has in the list, and how many items use it. */
data class SuggestedValue(val value: String, val count: Int)

/** What a finished value is to the list: [snap] is the list's spelling of the same value, [maybe] one a letter or two away. */
data class ValueMatch(val snap: String? = null, val maybe: String? = null)

/**
 * Suggestions while typing in a custom list's text field. A field whose values repeat (an author, a
 * series) suggests the ones other items already use, so a list doesn't split into "Magic Tree House"
 * and "magic tree house ". A field whose values are nearly all different (a title, a serial number)
 * suggests nothing. Basil Web does the same (entities.js): keep the two in step.
 */
object FieldSuggestions {

    private val spaces = Regex("\\s+")
    fun tidy(value: String?): String = value.orEmpty().trim().replace(spaces, " ")
    private fun folded(value: String?): String = tidy(value).lowercase()

    /** The values [field] can suggest, most used first; null when it suggests nothing. [exceptId] is the item being edited. */
    fun pool(field: UserField, items: List<EntityItem>, exceptId: Int? = null): List<SuggestedValue>? {
        if (field.type != UserField.TEXT || field.scanBarcode || field.lookup != null) return null
        val counts = LinkedHashMap<String, Int>()
        var total = 0
        for (item in items) {
            if (exceptId != null && item.id == exceptId) continue
            val v = tidy(item.values[field.name])
            if (v.isEmpty()) continue
            total++
            counts[v] = (counts[v] ?: 0) + 1
        }
        if (total < 2 || counts.size > total * 0.8) return null
        // Most used first, so of two spellings the one the list mostly uses wins
        return counts.map { SuggestedValue(it.key, it.value) }
            .sortedWith(compareByDescending<SuggestedValue> { it.count }.thenBy { it.value.lowercase() })
    }

    /** Up to five values holding what's typed, those starting with it first; the most used when nothing is. */
    fun suggestions(pool: List<SuggestedValue>, typed: String): List<SuggestedValue> {
        val t = folded(typed)
        if (t.isEmpty()) return pool.take(5)
        return pool.filter { folded(it.value).let { v -> v.contains(t) && v != t } }
            .sortedByDescending { folded(it.value).startsWith(t) }
            .take(5)
    }

    /** The list's spelling of the same value, or one a letter or two away; null for a new value. */
    fun match(pool: List<SuggestedValue>, typed: String): ValueMatch? {
        val t = folded(typed)
        if (t.isEmpty()) return null
        pool.firstOrNull { folded(it.value) == t }?.let { return ValueMatch(snap = it.value) }
        if (t.length < 4) return null
        val max = if (t.length >= 10) 2 else 1
        var best: String? = null
        var bestDistance = max + 1
        for (p in pool) {
            val d = distance(t, folded(p.value), max)
            if (d < bestDistance) {
                best = p.value
                bestDistance = d
            }
        }
        return best?.let { ValueMatch(maybe = it) }
    }

    /** Edits from a to b (insert, delete, change, swap two letters), giving up past [max]. */
    fun distance(a: String, b: String, max: Int): Int {
        if (kotlin.math.abs(a.length - b.length) > max) return max + 1
        var prev2: IntArray? = null
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            var low = i
            for (j in 1..b.length) {
                var d = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
                if (prev2 != null && i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d = minOf(d, prev2[j - 2] + 1)
                cur[j] = d
                low = minOf(low, d)
            }
            if (low > max) return max + 1
            prev2 = prev
            prev = cur
        }
        return prev[b.length]
    }
}
