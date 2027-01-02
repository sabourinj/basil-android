package com.basil.grocyscanner.domain.model

/**
 * What deleting a product takes with it besides its stock (the server's cascade_product_removal):
 * its lines in recipes (by recipe name), its purchases in the history, its meal plan entries and
 * its shopping list items. As on web and iOS.
 * [stock] is what's in stock, as "2 gallons", when it was read just before (Activity's To review) and
 * there's some: the warning then starts "Milk has 2 gallons in stock."
 */
data class DeleteImpact(
    val recipes: List<String> = emptyList(),
    val purchases: Int = 0,
    val mealPlan: Int = 0,
    val shopping: Int = 0,
    val stock: String? = null,
) {
    /** "This removes the product and all its stock. It also comes out of 2 recipes (Chili, Tacos), ..." */
    fun warning(name: String? = null): String {
        val has = if (stock != null) "${name ?: "It"} has $stock in stock. " else ""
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
        return "${has}This removes the product and all its stock.$also It can't be undone."
    }

    companion object {
        /** The warning when what goes with it couldn't be read. */
        val BASIC = DeleteImpact().warning()

        private fun plural(n: Int, word: String) = "$n $word${if (n == 1) "" else "s"}"

        /** What's in stock as the warning says it, "2 gallons" or "1 gallon"; null when there's none. */
        fun stockText(amount: Double, unit: String?, unitPlural: String?): String? {
            if (amount <= 0.0) return null
            val number = if (amount % 1.0 == 0.0) amount.toLong().toString()
                else String.format(java.util.Locale.US, "%.2f", amount).trimEnd('0').trimEnd('.')
            val word = if (amount == 1.0) unit else unitPlural?.takeIf { it.isNotBlank() } ?: unit
            return listOfNotNull(number, word?.takeIf { it.isNotBlank() }).joinToString(" ")
        }
    }
}
