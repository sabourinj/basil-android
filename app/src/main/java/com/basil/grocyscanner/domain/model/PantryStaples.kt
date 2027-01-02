package com.basil.grocyscanner.domain.model

/**
 * The household's pantry staples (sabourinj/Basil#85): what meal ideas and recipe import treat as always at
 * hand, so Gemini doesn't plan around them and an imported recipe leaves them out. Basil Server keeps one list
 * for every app (/api/basil/pantry-staples) with [choices], common items to tick; on grocy it's [Staples.DEFAULT].
 */
data class PantryStaples(
    val staples: List<String> = Staples.DEFAULT,
    val choices: List<String> = emptyList(),
    // Whether anyone has saved it; until then it's the default
    val saved: Boolean = false,
)

object Staples {
    /** What every app used before the household had its own list, and still does on grocy. */
    val DEFAULT = listOf("salt", "pepper", "cooking oil", "water")

    /** "salt, pepper, cooking oil and water", for a prompt. */
    fun words(list: List<String>): String = when (list.size) {
        0 -> "nothing (none are listed)"
        1 -> list.single()
        else -> list.dropLast(1).joinToString(", ") + " and " + list.last()
    }

    /** A name as the server keeps it: trimmed, lower case, single spaces. */
    fun clean(name: String): String = name.trim().lowercase().replace(Regex("\\s+"), " ")

    /** The chips: the common items, then the household's own. */
    fun shown(s: PantryStaples): List<String> = s.choices + s.staples.filter { it !in s.choices }

    /** [list] with [name] ticked or unticked. */
    fun toggle(list: List<String>, name: String): List<String> = if (name in list) list - name else list + name

    /** [list] with a new name of the household's own at the end, or unchanged when it's blank or there already. */
    fun add(list: List<String>, name: String): List<String> = clean(name).let { if (it.isEmpty() || it in list) list else list + it }
}
