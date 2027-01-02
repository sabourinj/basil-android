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
    // Only checks one unit is in stock, and reads as [amount] says ("6 chicken nuggets"); known with recipe_text_ingredients
    val singleUnit: Boolean = false,
) {
    /** The words its count can read with, as chips: "chicken", "nuggets", "chicken nuggets"; none when it isn't such a count. */
    val countChips: List<String> get() = if (singleUnit) CountLabel.chips(amount) else emptyList()
}

/** A recipe's ingredients, grouped as the recipe groups them: ungrouped first, then by name. */
data class RecipeIngredients(
    val groups: List<Pair<String?, List<RecipeIngredient>>>,
    // Ingredients linked to no product (Basil Server's recipe_text_ingredients), shown after the rest, with no stock status
    val text: List<TextIngredient> = emptyList(),
) {
    val all: List<RecipeIngredient> get() = groups.flatMap { it.second }

    /** Nothing to list: no ingredient, linked or not. */
    val isEmpty: Boolean get() = all.isEmpty() && text.isEmpty()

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

/**
 * People who asked for a recipe to be made (Basil Server's requests): [count] of them, [by] everyone but
 * this user, by name, and [mine] whether this user did. They stay until it's marked done on the meal plan.
 */
data class RecipeRequest(val recipeId: Int, val count: Int, val mine: Boolean, val by: List<String>) {
    /** "Ava", "Ava and Sam", "Ava, Sam and you". */
    val who: String
        get() {
            val names = by + if (mine) listOf("you") else emptyList()
            return if (names.size > 1) names.dropLast(1).joinToString() + " and " + names.last() else names.firstOrNull().orEmpty()
        }

    val label: String get() = if (count == 1) "1 request" else "$count requests"
}

/** A recipe's first time on the meal plan from today on, not yet marked done: its On plan chip. */
data class PlannedRecipe(val day: java.time.LocalDate, val sectionId: Int? = null)

enum class RecipeFilter(val label: String) {
    ALL("All"),
    // With Basil Server's requests: the recipes people asked for, most wanted first
    REQUESTED("Requested"),
    READY("Ready to cook"),
    MISSING("Missing some"),
}

object RecipeList {
    /**
     * The recipes to show: those passing [filter] with every word of [query] in the name,
     * instructions or (for recipes opened so far) [ingredientNames]. Ready ones first, then
     * those using what's due soonest, then by name; Requested lists the most wanted first, as
     * [requests] (the server's order) has them.
     */
    fun filter(
        recipes: List<Recipe>,
        filter: RecipeFilter,
        query: String,
        ingredientNames: Map<Int, List<String>> = emptyMap(),
        requests: List<RecipeRequest> = emptyList(),
    ): List<Recipe> {
        val words = query.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        val rank = requests.withIndex().associate { (i, q) -> q.recipeId to i }
        return recipes
            .filter { recipe ->
                val ready = recipe.readiness == RecipeReadiness.READY
                when (filter) {
                    RecipeFilter.ALL -> true
                    RecipeFilter.REQUESTED -> recipe.id in rank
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
                if (filter == RecipeFilter.REQUESTED) compareBy { rank[it.id] ?: Int.MAX_VALUE }
                else compareBy<Recipe>({ it.readiness != RecipeReadiness.READY }, { -it.dueScore }, { it.name.lowercase() }),
            )
    }

    fun count(recipes: List<Recipe>, filter: RecipeFilter, requests: List<RecipeRequest> = emptyList()): Int =
        filter(recipes, filter, "", requests = requests).size

    /**
     * When [planned] is, as the recipe's sheet says it: "today", "tomorrow" or a weekday within the week, with
     * [sectionName] ("tomorrow dinner"); a day further out by its date ("Sat, Jan 16").
     */
    fun planText(planned: PlannedRecipe, today: java.time.LocalDate, sectionName: String? = null, locale: java.util.Locale = java.util.Locale.getDefault()): String {
        val days = java.time.temporal.ChronoUnit.DAYS.between(today, planned.day)
        val day = when {
            days == 0L -> "today"
            days == 1L -> "tomorrow"
            days in 2..6 -> planned.day.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, locale)
            else -> return java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d", locale).format(planned.day)
        }
        return listOfNotNull(day, sectionName?.takeIf { it.isNotBlank() }?.lowercase()).joinToString(" ")
    }

    fun servingsText(servings: Double): String {
        val n = if (servings % 1.0 == 0.0) servings.toLong().toString() else servings.toString()
        return if (servings == 1.0) "$n serving" else "$n servings"
    }
}

/** What can I make? on Plan: recipes people asked for, then recipes stock covers, as on Basil Web. */
object Cookable {
    /**
     * The recipes people requested first, most wanted first ([requests]' order), whether or not they're all
     * in stock; then, up to [limit] in all, recipes with everything in stock: ones using things due soon
     * first, the rest in [shuffle]'s order (a number per recipe id, kept while the app is open, so the row
     * doesn't jump).
     */
    fun of(recipes: List<Recipe>, shuffle: (Int) -> Double, requests: List<RecipeRequest> = emptyList(), limit: Int = 6): List<Recipe> {
        val byId = recipes.associateBy { it.id }
        val requested = requests.mapNotNull { byId[it.recipeId] }
        val asked = requested.map { it.id }.toSet()
        val ready = recipes.filter { it.readiness == RecipeReadiness.READY && it.id !in asked }
            .sortedWith(compareByDescending<Recipe> { it.dueScore > 0 }.thenBy { shuffle(it.id) })
        return (requested + ready).take(maxOf(limit, requested.size))
    }

    /** What a tile says under the recipe's name: who asked for it, or why it's there. */
    fun note(recipe: Recipe, request: RecipeRequest? = null): String = when {
        request != null -> "Requested by ${request.who}"
        recipe.dueScore > 0 -> "Uses things due soon"
        else -> "All in stock"
    }
}
