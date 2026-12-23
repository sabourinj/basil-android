package com.basil.grocyscanner.domain.model

/** How ready a recipe is to cook from stock. */
enum class RecipeReadiness {
    // Everything is in stock
    READY,
    // What's missing is on the shopping list
    ON_LIST,
    MISSING,
    // Grocy couldn't say, or the recipe has no ingredients yet
    UNKNOWN,
}

/** One of Grocy's recipes, with what stock has for it at its desired servings. */
data class Recipe(
    val id: Int,
    val name: String,
    val pictureUrl: String?,
    // What the recipe is written for
    val baseServings: Double,
    // What it's cooked for: ingredients, cooking and missing ones are scaled to this
    val servings: Double,
    // Plain text
    val instructions: String,
    val readiness: RecipeReadiness,
    // How many ingredients stock can't cover; null when unknown
    val missingCount: Int?,
    // At last prices, for [servings]
    val costs: Double?,
    // Higher when ingredients are due soon
    val dueScore: Double,
    // Grocy's description, as HTML: the instructions, which the steps are read from on Grocy
    val description: String = "",
    // An ingredient's amount looks like the wrong unit (Basil Server's amount check)
    val checkAmounts: Boolean = false,
)

/**
 * Basil Server's question about an ingredient whose amount looks like the wrong unit: 2 eggs kept as
 * 2 packs, or 6 bags of nuggets, which servings then multiply. Worded as on Basil Web.
 */
data class AmountCheck(
    val recipePosId: Int,
    val ask: String,
    // The fix's button: "Use Pieces", or "Just check it's in stock"
    val fix: String,
    // "Keep 2 Packs"
    val keep: String,
)

/** One ingredient of a recipe as it shows: how much, and whether stock covers it. */
data class RecipeIngredient(
    val id: Int,
    val productId: Int?,
    val name: String,
    // "2 cups", or the recipe's own words for it ("a pinch")
    val amount: String,
    val note: String?,
    // "Sauce", or null for the recipe's ungrouped ones
    val group: String?,
    val inStock: Boolean,
    // Not in stock, but enough is on the shopping list
    val onList: Boolean,
    // "3 in stock", or "200 g missing · 100 on the list"
    val status: String,
    // Its amount looks like the wrong unit
    val check: AmountCheck? = null,
)

/** A recipe's ingredients, grouped as the recipe groups them: ungrouped first, then by name. */
data class RecipeIngredients(val groups: List<Pair<String?, List<RecipeIngredient>>>) {
    val all: List<RecipeIngredient> get() = groups.flatMap { it.second }

    /** Ingredients neither in stock nor on the shopping list: what Missing to list would add. */
    val shortCount: Int get() = all.count { !it.inStock && !it.onList }

    companion object {
        fun of(ingredients: List<RecipeIngredient>): RecipeIngredients = RecipeIngredients(
            ingredients
                .groupBy { it.group?.trim()?.takeIf { g -> g.isNotEmpty() } }
                .entries
                .sortedWith(compareBy<Map.Entry<String?, List<RecipeIngredient>>>({ it.key != null }, { it.key?.lowercase() }))
                .map { it.key to it.value },
        )
    }
}

enum class RecipeFilter(val label: String) {
    ALL("All"),
    READY("Ready to cook"),
    MISSING("Missing some"),
}

object RecipeList {
    /**
     * The recipes to show: those passing [filter] with every word of [query] in the name,
     * instructions or (for recipes opened so far) [ingredientNames]. Ready ones first, then
     * those using what's due soonest, then by name.
     */
    fun filter(
        recipes: List<Recipe>,
        filter: RecipeFilter,
        query: String,
        ingredientNames: Map<Int, List<String>> = emptyMap(),
    ): List<Recipe> {
        val words = query.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        return recipes
            .filter { recipe ->
                val ready = recipe.readiness == RecipeReadiness.READY
                when (filter) {
                    RecipeFilter.ALL -> true
                    RecipeFilter.READY -> ready
                    // A recipe with no ingredients is neither
                    RecipeFilter.MISSING -> recipe.readiness == RecipeReadiness.ON_LIST || recipe.readiness == RecipeReadiness.MISSING
                }
            }
            .filter { recipe ->
                if (words.isEmpty()) return@filter true
                val hay = (listOf(recipe.name, recipe.instructions) + ingredientNames[recipe.id].orEmpty())
                    .joinToString(" ")
                    .lowercase()
                words.all { it in hay }
            }
            .sortedWith(
                compareBy<Recipe>({ it.readiness != RecipeReadiness.READY }, { -it.dueScore }, { it.name.lowercase() }),
            )
    }

    fun count(recipes: List<Recipe>, filter: RecipeFilter): Int = filter(recipes, filter, "").size

    fun servingsText(servings: Double): String {
        val n = if (servings % 1.0 == 0.0) servings.toLong().toString() else servings.toString()
        return if (servings == 1.0) "$n serving" else "$n servings"
    }
}

/** What can I make? on Plan: recipes stock covers, as on Basil Web. */
object Cookable {
    /**
     * Up to [limit] recipes with everything in stock: ones using things due soon first, the rest in
     * [shuffle]'s order (a number per recipe id, kept while the app is open, so the row doesn't jump).
     */
    fun of(recipes: List<Recipe>, shuffle: (Int) -> Double, limit: Int = 6): List<Recipe> =
        recipes.filter { it.readiness == RecipeReadiness.READY }
            .sortedWith(compareByDescending<Recipe> { it.dueScore > 0 }.thenBy { shuffle(it.id) })
            .take(limit)

    /** What a tile says under the recipe's name. */
    fun note(recipe: Recipe): String = if (recipe.dueScore > 0) "Uses things due soon" else "All in stock"
}
