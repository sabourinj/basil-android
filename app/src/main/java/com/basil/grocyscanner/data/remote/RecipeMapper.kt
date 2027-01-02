package com.basil.grocyscanner.data.remote

import com.basil.grocyscanner.domain.model.AmountCheck
import com.basil.grocyscanner.domain.model.Recipe
import com.basil.grocyscanner.domain.model.RecipeIngredient
import com.basil.grocyscanner.domain.model.RecipeIngredients
import com.basil.grocyscanner.domain.model.RecipeReadiness
import com.basil.grocyscanner.domain.model.ShoppingListNote

/** Turns Grocy's recipes, their fulfillment and resolved ingredients into what Recipes shows. */
object RecipeMapper {

    /** Grocy's recipes people write: not the meal plan's day and week helpers. */
    fun toRecipes(
        recipes: List<GrocyRecipeDto>,
        fulfillment: List<GrocyRecipeFulfillmentDto>,
        serverUrl: String,
    ): List<Recipe> {
        val fulfillmentById = fulfillment.associateBy { it.recipeId }
        return recipes
            .filter { it.type.isNullOrBlank() || it.type.equals("normal", ignoreCase = true) }
            .map { dto ->
                val f = fulfillmentById[dto.id]
                val base = dto.baseServings?.takeIf { it > 0 } ?: 1.0
                Recipe(
                    id = dto.id,
                    name = dto.name?.trim()?.takeIf { it.isNotEmpty() } ?: "Recipe #${dto.id}",
                    pictureUrl = GrocyMapper.buildRecipePictureUrl(serverUrl, dto.pictureFileName),
                    baseServings = base,
                    servings = dto.desiredServings?.takeIf { it > 0 } ?: base,
                    instructions = ShoppingListNote.htmlToPlainText(dto.description.orEmpty()),
                    readiness = readinessOf(f),
                    missingCount = f?.takeIf { it.hasIngredients }?.missingProductsCount,
                    costs = f?.costs?.takeIf { it > 0 },
                    dueScore = f?.dueScore ?: 0.0,
                    description = dto.description.orEmpty(),
                )
            }
    }

    fun readinessOf(f: GrocyRecipeFulfillmentDto?): RecipeReadiness = when {
        f == null || !f.hasIngredients -> RecipeReadiness.UNKNOWN
        f.needFulfilled == 1 -> RecipeReadiness.READY
        f.needFulfilledWithShoppingList == 1 -> RecipeReadiness.ON_LIST
        else -> RecipeReadiness.MISSING
    }

    /**
     * A recipe's ingredients. Grocy gives amounts in the product's stock unit; they show in
     * the recipe's own unit through [conversions], as Grocy's resolved unit conversions give them.
     */
    fun toIngredients(
        rows: List<GrocyRecipeIngredientDto>,
        products: List<GrocyProductDto>,
        units: List<GrocyQuantityUnitDto>,
        conversions: List<GrocyUnitConversionDto>,
        // Basil Server's amount checks, by ingredient row
        checks: Map<Int, AmountCheck> = emptyMap(),
        // Rows that only check one unit is in stock (recipes_pos' only_check_single_unit_in_stock), where read
        singleUnit: Set<Int> = emptySet(),
    ): RecipeIngredients {
        val productsById = products.associateBy { it.id }
        val unitsById = units.associateBy { it.id }
        fun amountText(amount: Double, quId: Int?): String =
            listOf(MealPlanMapper.formatAmount(round(amount)), unitName(unitsById, quId, amount)).filter { it.isNotEmpty() }.joinToString(" ")

        val ingredients = rows.map { row ->
            val product = row.productId?.let(productsById::get)
            val stockUnit = product?.quIdStock ?: row.quId
            val shown = (row.recipeAmount ?: 0.0) * factor(row.productId, stockUnit, row.quId, conversions)
            val inStock = row.needFulfilled == 1
            val missing = row.missingAmount ?: 0.0
            val listed = row.amountOnShoppingList ?: 0.0
            val status = if (inStock) {
                "${MealPlanMapper.formatAmount(round(row.stockAmount ?: 0.0))} in stock"
            } else {
                listOfNotNull(
                    "${amountText(missing, stockUnit)} missing",
                    if (listed > 0) "${MealPlanMapper.formatAmount(round(listed))} on the list" else null,
                ).joinToString(" · ")
            }
            RecipeIngredient(
                id = row.id,
                productId = row.productId,
                name = product?.name?.takeIf { it.isNotBlank() }
                    ?: row.productName?.takeIf { it.isNotBlank() }
                    ?: "Product #${row.productId}",
                amount = row.variableAmount?.trim()?.takeIf { it.isNotEmpty() } ?: amountText(shown, row.quId),
                note = row.note?.trim()?.takeIf { it.isNotEmpty() },
                group = row.ingredientGroup?.trim()?.takeIf { it.isNotEmpty() },
                inStock = inStock,
                onList = !inStock && row.needFulfilledWithShoppingList == 1,
                status = status,
                check = checks[row.id],
                singleUnit = row.id in singleUnit,
            )
        }
        return RecipeIngredients.of(ingredients)
    }

    /** Basil Server's amount checks as they're asked, by ingredient row: worded as Basil Web words them. */
    fun toChecks(checks: List<BasilAmountCheckDto>, units: List<GrocyQuantityUnitDto>): Map<Int, AmountCheck> {
        val unitsById = units.associateBy { it.id }
        return checks.associate { c ->
            val n = MealPlanMapper.formatAmount(c.amount)
            val was = listOf(n, unitName(unitsById, c.quId, c.amount)).filter { it.isNotEmpty() }.joinToString(" ")
            val check = if (c.kind == "piece") {
                AmountCheck(
                    recipePosId = c.recipePosId,
                    ask = "Did you mean $n ${unitName(unitsById, c.fixQuId, c.amount)}? It reads as $was, and servings multiply it.",
                    fix = "Use ${unitName(unitsById, c.fixQuId, 2.0)}",
                    keep = "Keep $was",
                )
            } else {
                AmountCheck(
                    recipePosId = c.recipePosId,
                    ask = "Is $was right? Servings multiply it. If it's a count of what's inside, just check some is in stock.",
                    fix = "Just check it's in stock",
                    keep = "Keep $was",
                )
            }
            c.recipePosId to check
        }
    }

    private fun unitName(unitsById: Map<Int, GrocyQuantityUnitDto>, quId: Int?, amount: Double): String {
        val unit = quId?.let(unitsById::get) ?: return ""
        return if (amount == 1.0) unit.name else unit.namePlural?.takeIf { it.isNotBlank() } ?: unit.name
    }

    /** How many of [toQu] make one of the product's [stockQu]; 1 when it's the same or unknown. */
    internal fun factor(productId: Int?, stockQu: Int?, toQu: Int?, conversions: List<GrocyUnitConversionDto>): Double {
        if (productId == null || stockQu == null || toQu == null || stockQu == toQu) return 1.0
        return conversions
            .firstOrNull { it.productId == productId && it.fromQuId == stockQu && it.toQuId == toQu }
            ?.factor
            ?.takeIf { it > 0 }
            ?: 1.0
    }

    // Conversions leave amounts like 0.33333; two places are plenty for cooking
    private fun round(value: Double): Double = Math.round(value * 100) / 100.0
}
