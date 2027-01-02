package com.basil.grocyscanner.domain.model

/**
 * An ingredient written in a recipe but linked to no product (Basil Server's
 * /api/basil/recipes/{id}/text-ingredients, feature "recipe_text_ingredients"): what a recipe imported with
 * Gemini named that the household has no product for. No stock is checked for it. Linking it to a product is
 * adding an ingredient row for it and saving the list without it.
 */
data class TextIngredient(val name: String, val amountText: String? = null, val note: String? = null) {
    /** How it reads on the recipe: "2 cloves", or nothing when the recipe gives no amount. */
    val amount: String get() = amountText?.trim().orEmpty()

    /**
     * The ingredient row's variable_amount when it's linked to a product: its amount and name as the recipe
     * writes them ("2 cloves garlic"), or the name alone.
     */
    val linkedLabel: String get() = listOf(amount, name.trim()).filter { it.isNotEmpty() }.joinToString(" ").take(MAX_AMOUNT)

    companion object {
        // Basil Server's limit on an amount as written
        const val MAX_AMOUNT = 60
        const val NOT_LINKED = "Not linked to stock"
    }
}

/**
 * The word a count reads with. An ingredient that only checks one unit is in stock ("6 chicken nuggets" of a
 * product kept in bags) shows its amount as written; the editor offers each word of it, and the whole phrase, as
 * chips: "chicken", "nuggets", "chicken nuggets". Picking one makes it "6 nuggets". Stock is checked as before.
 */
object CountLabel {
    // A count first: "6", "1.5", "1/2", "1 1/2", "2-3", "½"
    private val COUNT = Regex("""^\s*((?:\d+(?:[.,]\d+)?(?:\s+\d+/\d+|/\d+)?|[½⅓⅔¼¾⅛])(?:\s*[-–]\s*\d+(?:[.,]\d+)?)?)\s+(.+?)\s*$""")
    private val WORD = Regex("""[\p{L}\p{N}'’-]+""")

    /** The count and the words after it, or null when [label] doesn't start with a number followed by words. */
    fun split(label: String?): Pair<String, List<String>>? {
        val m = COUNT.find(label ?: return null) ?: return null
        val words = WORD.findAll(m.groupValues[2]).map { it.value }.filter { w -> w.any(Char::isLetter) }.toList()
        return if (words.isEmpty()) null else m.groupValues[1] to words
    }

    /**
     * The chips for [label]: each word, then the whole phrase, once each. None when there's only one choice, or
     * the label isn't a count.
     */
    fun chips(label: String?): List<String> {
        val (_, words) = split(label) ?: return emptyList()
        val out = (words + words.joinToString(" ")).distinctBy { it.lowercase() }
        return if (out.size < 2) emptyList() else out
    }

    /** [label] read with [chip]: "6 nuggets". */
    fun apply(label: String, chip: String): String {
        val (count, _) = split(label) ?: return label
        return "$count ${chip.trim()}"
    }

    /** The chip [label] now reads with: the words after its count. */
    fun current(label: String?): String? = split(label)?.second?.joinToString(" ")
}
