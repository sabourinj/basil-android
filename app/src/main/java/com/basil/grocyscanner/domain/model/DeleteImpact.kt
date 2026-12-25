package com.basil.grocyscanner.domain.model

/**
 * What deleting a product takes with it besides its stock (the server's cascade_product_removal):
 * its lines in recipes (by recipe name), its purchases in the history, its meal plan entries and
 * its shopping list items. As on web and iOS.
 */
data class DeleteImpact(
    val recipes: List<String> = emptyList(),
    val purchases: Int = 0,
    val mealPlan: Int = 0,
    val shopping: Int = 0,
) {
    /** "This removes the product and all its stock. It also comes out of 2 recipes (Chili, Tacos), ..." */
    fun warning(): String {
        val names = recipes.take(3).joinToString(", ") + if (recipes.size > 3) " and ${recipes.size - 3} more" else ""
        val parts = listOfNotNull(
            if (recipes.isNotEmpty()) "comes out of ${plural(recipes.size, "recipe")} ($names)" else null,
            when {
                purchases == 1 -> "takes its purchase out of your history"
                purchases > 1 -> "takes its $purchases purchases out of your history"
                else -> null
            },
            if (mealPlan > 0) "comes off the meal plan" else null,
            if (shopping > 0) "comes off the shopping list" else null,
        )
        val also = when (parts.size) {
            0 -> ""
            1 -> " It also ${parts[0]}."
            else -> " It also ${parts.dropLast(1).joinToString(", ")} and ${parts.last()}."
        }
        return "This removes the product and all its stock.$also It can't be undone."
    }

    companion object {
        /** The warning when what goes with it couldn't be read. */
        val BASIC = DeleteImpact().warning()

        private fun plural(n: Int, word: String) = "$n $word${if (n == 1) "" else "s"}"
    }
}
