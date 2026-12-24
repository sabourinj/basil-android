package com.basil.grocyscanner.domain.model

/** What the plan's Add sheet offers as it's searched: recipes, and products with what's in stock first. */
object PlanAddChoices {

    /**
     * Products for [query], one per product however many locations it's in. With nothing typed,
     * every product, in stock first and then A-Z; typed, the Stock search's matches in its order,
     * in stock first.
     */
    fun products(stock: List<InventoryItem>, query: String, limit: Int = 60): List<StockGroup> {
        val groups = if (query.isBlank()) {
            StockGroup.of(stock).sortedBy { it.primary.name.lowercase() }
        } else {
            StockGroup.suggest(stock, query, limit = Int.MAX_VALUE)
        }
        // A stable sort: the order within in-stock and out-of-stock stays
        return groups.sortedBy { it.isOutOfStock }.take(limit)
    }

    /** Recipes whose name holds [query]: the requested ones first, most wanted first ([requests]' order), then A-Z. */
    fun recipes(recipes: List<Recipe>, query: String, requests: List<RecipeRequest> = emptyList()): List<Recipe> {
        val q = query.trim()
        val rank = requests.withIndex().associate { (i, r) -> r.recipeId to i }
        return recipes
            .filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) }
            .sortedWith(compareBy<Recipe> { rank[it.id] ?: Int.MAX_VALUE }.thenBy { it.name.lowercase() })
    }

    /** One step of the amount stepper: by 1 from 1 up, by a quarter below that, never under [min]. */
    fun step(amount: Double, up: Boolean, min: Double): Double {
        val by = if (up) (if (amount < 1.0) 0.25 else 1.0) else (if (amount <= 1.0) 0.25 else 1.0)
        val next = if (up) amount + by else amount - by
        return (Math.round(next * 100) / 100.0).coerceAtLeast(min)
    }
}
