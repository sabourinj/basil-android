package com.basil.grocyscanner.data.repository

import com.basil.grocyscanner.data.remote.GrocyApi
import com.basil.grocyscanner.domain.model.DeleteImpact
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * What deleting [productId] takes with it besides its stock, for Delete's warning (Edit product's and
 * Activity's To review's). A table this key can't read counts as nothing.
 */
internal suspend fun readDeleteImpact(api: GrocyApi, productId: Int): DeleteImpact = coroutineScope {
    suspend fun rows(entity: String, vararg filters: String) =
        try { api.objectRows(entity, filters.toList()) } catch (ce: CancellationException) { throw ce } catch (e: Exception) { emptyList() }
    fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
    val pos = async { rows("recipes_pos", "product_id=$productId") }
    val recipes = async { rows("recipes", "type=normal") }
    val purchases = async { rows("stock_log", "product_id=$productId", "transaction_type=purchase", "undone=0") }
    val plan = async { rows("meal_plan", "product_id=$productId", "type=product") }
    val shop = async { rows("shopping_list", "product_id=$productId") }
    val used = pos.await().mapNotNull { it.text("recipe_id") }.toSet()
    DeleteImpact(
        recipes = recipes.await().filter { it.text("id") in used }.mapNotNull { it.text("name") }.sortedBy { it.lowercase() },
        purchases = purchases.await().size,
        mealPlan = plan.await().size,
        shopping = shop.await().size,
    )
}
