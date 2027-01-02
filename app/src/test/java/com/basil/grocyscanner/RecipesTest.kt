package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.BasilAmountCheckDto
import com.basil.grocyscanner.data.remote.BasilAmountChecksDto
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocyProductDto
import com.basil.grocyscanner.data.remote.GrocyQuantityUnitDto
import com.basil.grocyscanner.data.remote.GrocyRecipeDto
import com.basil.grocyscanner.data.remote.GrocyRecipeFulfillmentDto
import com.basil.grocyscanner.data.remote.GrocyRecipeIngredientDto
import com.basil.grocyscanner.data.remote.GrocyUnitConversionDto
import com.basil.grocyscanner.data.remote.RecipeMapper
import com.basil.grocyscanner.domain.model.Recipe
import com.basil.grocyscanner.domain.model.RecipeFilter
import com.basil.grocyscanner.domain.model.RecipeList
import com.basil.grocyscanner.domain.model.RecipeReadiness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipesTest {

    private val server = "https://grocy.example"

    @Test
    fun `only normal recipes show, with their readiness and servings`() {
        val recipes = RecipeMapper.toRecipes(
            recipes = listOf(
                GrocyRecipeDto(id = 1, name = "Tacos", baseServings = 4.0, desiredServings = 2.0, description = "<p>Warm the shells</p><p>Fill</p>", type = "normal"),
                GrocyRecipeDto(id = 2, name = "Soup", type = null),
                GrocyRecipeDto(id = 3, name = "Chili"),
                // The meal plan's own helper recipes
                GrocyRecipeDto(id = -1, name = "2026-12-07", type = "mealplan-day"),
                GrocyRecipeDto(id = -2, name = "2026-49", type = "mealplan-week"),
            ),
            fulfillment = listOf(
                GrocyRecipeFulfillmentDto(recipeId = 1, needFulfilled = 1, costs = 6.5, dueScore = 3.0),
                GrocyRecipeFulfillmentDto(recipeId = 2, needFulfilled = 0, needFulfilledWithShoppingList = 1, missingProductsCount = 1),
                GrocyRecipeFulfillmentDto(recipeId = 3, needFulfilled = 0, needFulfilledWithShoppingList = 0, missingProductsCount = 3),
            ),
            serverUrl = server,
        )
        assertEquals(listOf(1, 2, 3), recipes.map { it.id })
        val tacos = recipes[0]
        assertEquals(RecipeReadiness.READY, tacos.readiness)
        assertEquals(4.0, tacos.baseServings, 0.0)
        assertEquals(2.0, tacos.servings, 0.0)
        assertEquals("Warm the shells\nFill", tacos.instructions)
        assertEquals(6.5, tacos.costs!!, 0.0)
        assertEquals(RecipeReadiness.ON_LIST, recipes[1].readiness)
        // No servings given: one
        assertEquals(1.0, recipes[1].servings, 0.0)
        assertEquals(RecipeReadiness.MISSING, recipes[2].readiness)
        assertEquals(3, recipes[2].missingCount)
    }

    @Test
    fun `a recipe Grocy gave no fulfillment for is unknown`() {
        val recipes = RecipeMapper.toRecipes(listOf(GrocyRecipeDto(id = 9, name = "")), emptyList(), server)
        assertEquals(RecipeReadiness.UNKNOWN, recipes.single().readiness)
        assertEquals("Recipe #9", recipes.single().name)
    }

    @Test
    fun `fulfillment reads Grocy's numbers sent as strings`() {
        val json = """[{"recipe_id":"4","need_fulfilled":"1","need_fulfilled_with_shopping_list":"1","missing_products_count":"0","costs":"2.5","due_score":"7"}]"""
        val dto = GrocyJson.decodeFromString<List<GrocyRecipeFulfillmentDto>>(json).single()
        assertEquals(4, dto.recipeId)
        assertEquals(RecipeReadiness.READY, RecipeMapper.readinessOf(dto))
        assertEquals(7.0, dto.dueScore!!, 0.0)
    }

    @Test
    fun `a recipe with no ingredients isn't ready or missing anything`() {
        val json = """[{"recipe_id":5,"need_fulfilled":1,"need_fulfilled_with_shopping_list":1,"missing_products_count":0,"product_names_comma_separated":null},
            {"recipe_id":6,"need_fulfilled":1,"missing_products_count":0,"product_names_comma_separated":"Eggs,Milk"},
            {"recipe_id":7,"need_fulfilled":1,"missing_products_count":0}]"""
        val rows = GrocyJson.decodeFromString<List<GrocyRecipeFulfillmentDto>>(json)
        val recipes = RecipeMapper.toRecipes((5..7).map { GrocyRecipeDto(id = it, name = "R$it") }, rows, server)
        assertEquals(RecipeReadiness.UNKNOWN, recipes[0].readiness)
        assertNull(recipes[0].missingCount)
        assertEquals(RecipeReadiness.READY, recipes[1].readiness)
        // From a cache or server that doesn't send the names: as before
        assertEquals(RecipeReadiness.READY, recipes[2].readiness)
        assertEquals(0, RecipeList.count(recipes, RecipeFilter.MISSING))
        assertEquals(2, RecipeList.count(recipes, RecipeFilter.READY))
    }

    private fun recipe(id: Int, name: String, readiness: RecipeReadiness, dueScore: Double = 0.0, instructions: String = "") = Recipe(
        id = id, name = name, pictureUrl = null, baseServings = 1.0, servings = 1.0, instructions = instructions,
        readiness = readiness, missingCount = null, costs = null, dueScore = dueScore,
    )

    @Test
    fun `Requested lists only requested recipes, most wanted first, and says who`() {
        val list = listOf(recipe(1, "Bread", RecipeReadiness.READY), recipe(2, "Tacos", RecipeReadiness.MISSING), recipe(3, "Soup", RecipeReadiness.READY))
        val asked = listOf(
            com.basil.grocyscanner.domain.model.RecipeRequest(2, 3, true, listOf("Ava", "Sam")),
            com.basil.grocyscanner.domain.model.RecipeRequest(3, 1, false, listOf("Ava")),
        )
        assertEquals(listOf(2, 3), RecipeList.filter(list, RecipeFilter.REQUESTED, "", requests = asked).map { it.id })
        assertEquals(2, RecipeList.count(list, RecipeFilter.REQUESTED, asked))
        assertEquals(listOf(3), RecipeList.filter(list, RecipeFilter.REQUESTED, "soup", requests = asked).map { it.id })
        assertEquals("Ava, Sam and you", asked[0].who)
        assertEquals("Ava", asked[1].who)
        assertEquals("you", com.basil.grocyscanner.domain.model.RecipeRequest(1, 1, true, emptyList()).who)
        assertEquals("3 requests", asked[0].label)
        assertEquals("1 request", asked[1].label)
    }

    @Test
    fun `What can I make offers recipes stock covers, due soon first, at most six`() {
        val list = listOf(recipe(1, "Bread", RecipeReadiness.MISSING), recipe(2, "Toast", RecipeReadiness.UNKNOWN)) +
            (3..9).map { recipe(it, "R$it", RecipeReadiness.READY, dueScore = if (it == 8) 2.0 else 0.0) }
        val picked = com.basil.grocyscanner.domain.model.Cookable.of(list, { id -> -id.toDouble() })
        assertEquals(listOf(8, 9, 7, 6, 5, 4), picked.map { it.id })
        assertEquals("Uses things due soon", com.basil.grocyscanner.domain.model.Cookable.note(picked[0]))
        assertEquals("All in stock", com.basil.grocyscanner.domain.model.Cookable.note(picked[1]))
    }

    @Test
    fun `What can I make starts with the requested recipes, most wanted first, in stock or not, as on Basil Web`() {
        val list = listOf(recipe(1, "Bread", RecipeReadiness.MISSING), recipe(2, "Toast", RecipeReadiness.UNKNOWN)) +
            (3..9).map { recipe(it, "R$it", RecipeReadiness.READY) }
        val requests = listOf(
            com.basil.grocyscanner.domain.model.RecipeRequest(1, 2, mine = true, by = listOf("Sam")),
            com.basil.grocyscanner.domain.model.RecipeRequest(5, 1, mine = false, by = listOf("Ava")),
            com.basil.grocyscanner.domain.model.RecipeRequest(99, 1, mine = false, by = listOf("Ava")),  // not a recipe here
        )
        val picked = com.basil.grocyscanner.domain.model.Cookable.of(list, { id -> -id.toDouble() }, requests)
        // Requested first (5 isn't offered twice), then ready ones, six in all
        assertEquals(listOf(1, 5, 9, 8, 7, 6), picked.map { it.id })
        assertEquals("Requested by Sam and you", com.basil.grocyscanner.domain.model.Cookable.note(picked[0], requests[0]))
        // More requests than room: every requested one still shows
        val many = (3..9).map { com.basil.grocyscanner.domain.model.RecipeRequest(it, 1, mine = false, by = listOf("Ava")) }
        assertEquals((3..9).toList(), com.basil.grocyscanner.domain.model.Cookable.of(list, { 0.0 }, many).map { it.id })
    }

    @Test
    fun `ready recipes come first, then what uses things due soonest, then by name`() {
        val list = listOf(
            recipe(1, "Bread", RecipeReadiness.MISSING),
            recipe(2, "apple pie", RecipeReadiness.MISSING),
            recipe(3, "Curry", RecipeReadiness.MISSING, dueScore = 5.0),
            recipe(4, "Omelette", RecipeReadiness.READY),
        )
        assertEquals(listOf(4, 3, 2, 1), RecipeList.filter(list, RecipeFilter.ALL, "").map { it.id })
        assertEquals(listOf(4), RecipeList.filter(list, RecipeFilter.READY, "").map { it.id })
        assertEquals(3, RecipeList.count(list, RecipeFilter.MISSING))
    }

    @Test
    fun `search finds every word in the name, instructions or opened ingredients`() {
        val list = listOf(
            recipe(1, "Pancakes", RecipeReadiness.READY, instructions = "Whisk and fry"),
            recipe(2, "Fried rice", RecipeReadiness.MISSING),
        )
        assertEquals(listOf(1), RecipeList.filter(list, RecipeFilter.ALL, "whisk").map { it.id })
        assertEquals(listOf(1, 2), RecipeList.filter(list, RecipeFilter.ALL, "fr").map { it.id })
        assertEquals(emptyList<Int>(), RecipeList.filter(list, RecipeFilter.ALL, "rice eggs").map { it.id })
        val names = mapOf(2 to listOf("Eggs", "Rice"))
        assertEquals(listOf(2), RecipeList.filter(list, RecipeFilter.ALL, "rice eggs", names).map { it.id })
    }

    @Test
    fun `servings read as words`() {
        assertEquals("1 serving", RecipeList.servingsText(1.0))
        assertEquals("4 servings", RecipeList.servingsText(4.0))
        assertEquals("1.5 servings", RecipeList.servingsText(1.5))
    }

    @Test
    fun `ingredients show in the recipe's unit, grouped, with what stock has`() {
        val products = listOf(
            GrocyProductDto(id = 1, name = "Flour", quIdStock = 10),
            GrocyProductDto(id = 2, name = "Milk", quIdStock = 20),
            GrocyProductDto(id = 3, name = "Salt", quIdStock = 10),
        )
        val units = listOf(
            GrocyQuantityUnitDto(id = 10, name = "gram", namePlural = "grams"),
            GrocyQuantityUnitDto(id = 11, name = "cup", namePlural = "cups"),
            GrocyQuantityUnitDto(id = 20, name = "liter", namePlural = "liters"),
        )
        // 1 g of flour is 1/120 cup
        val conversions = listOf(GrocyUnitConversionDto(productId = 1, fromQuId = 10, toQuId = 11, factor = 1.0 / 120))
        val rows = listOf(
            GrocyRecipeIngredientDto(id = 1, productId = 1, recipeAmount = 240.0, quId = 11, stockAmount = 1000.0, needFulfilled = 1, ingredientGroup = "Batter"),
            GrocyRecipeIngredientDto(
                id = 2, productId = 2, recipeAmount = 1.0, quId = 20, stockAmount = 0.5, needFulfilled = 0,
                needFulfilledWithShoppingList = 1, missingAmount = 0.5, amountOnShoppingList = 1.0, note = "whole",
            ),
            GrocyRecipeIngredientDto(id = 3, productId = 3, recipeAmount = 0.0, quId = 10, variableAmount = "a pinch", needFulfilled = 0, missingAmount = 1.0),
        )
        val ingredients = RecipeMapper.toIngredients(rows, products, units, conversions)
        // Ungrouped first, then the groups by name
        assertEquals(listOf(null, "Batter"), ingredients.groups.map { it.first })
        val flour = ingredients.all.first { it.name == "Flour" }
        assertEquals("2 cups", flour.amount)
        assertTrue(flour.inStock)
        assertEquals("1000 in stock", flour.status)
        val milk = ingredients.all.first { it.name == "Milk" }
        assertEquals("1 liter", milk.amount)
        assertFalse(milk.inStock)
        assertTrue(milk.onList)
        assertEquals("0.5 liters missing · 1 on the list", milk.status)
        assertEquals("whole", milk.note)
        val salt = ingredients.all.first { it.name == "Salt" }
        assertEquals("a pinch", salt.amount)
        assertFalse(salt.onList)
        assertEquals("1 gram missing", salt.status)
        // Only the salt is neither in stock nor on the list
        assertEquals(1, ingredients.shortCount)
    }

    @Test
    fun `a unit with no conversion shows as it is`() {
        assertEquals(1.0, RecipeMapper.factor(1, 10, 11, emptyList()), 0.0)
        assertEquals(1.0, RecipeMapper.factor(1, 10, 10, emptyList()), 0.0)
        assertEquals(1.0, RecipeMapper.factor(null, 10, 11, emptyList()), 0.0)
    }

    @Test
    fun `an ingredient whose product is gone uses Grocy's name for it`() {
        val ingredients = RecipeMapper.toIngredients(
            listOf(GrocyRecipeIngredientDto(id = 5, productId = 99, productName = "Saffron", recipeAmount = 1.0, needFulfilled = 1)),
            emptyList(), emptyList(), emptyList(),
        )
        assertEquals("Saffron", ingredients.all.single().name)
        assertNull(ingredients.groups.single().first)
    }

    @Test
    fun `amount checks are asked as Basil Web asks them, under their ingredient`() {
        val units = listOf(
            GrocyQuantityUnitDto(id = 1, name = "Piece", namePlural = "Pieces"),
            GrocyQuantityUnitDto(id = 2, name = "Pack", namePlural = "Packs"),
            GrocyQuantityUnitDto(id = 3, name = "Bag", namePlural = "Bags"),
        )
        val dto = GrocyJson.decodeFromString<BasilAmountChecksDto>(
            """{"checks": [{"recipe_pos_id": 7, "recipe_id": 1, "product_id": 4, "kind": "piece", "amount": 2, "qu_id": 2, "fix_qu_id": 1, "fix_amount": 0.1667},
                {"recipe_pos_id": 8, "recipe_id": 1, "product_id": 5, "kind": "bulk", "amount": 6, "qu_id": 3, "fix_qu_id": null, "fix_amount": null}]}""",
        )
        val checks = RecipeMapper.toChecks(dto.checks, units)
        val eggs = checks.getValue(7)
        assertEquals("Did you mean 2 Pieces? It reads as 2 Packs, and servings multiply it.", eggs.ask)
        assertEquals("Use Pieces", eggs.fix)
        assertEquals("Keep 2 Packs", eggs.keep)
        val nuggets = checks.getValue(8)
        assertEquals("Is 6 Bags right? Servings multiply it. If it's a count of what's inside, just check some is in stock.", nuggets.ask)
        assertEquals("Just check it's in stock", nuggets.fix)
        assertEquals("Keep 6 Bags", nuggets.keep)
        assertEquals("Keep 1 Pack", RecipeMapper.toChecks(listOf(BasilAmountCheckDto(recipePosId = 9, recipeId = 1, kind = "piece", amount = 1.0, quId = 2, fixQuId = 1)), units).getValue(9).keep)

        val ingredients = RecipeMapper.toIngredients(
            listOf(
                GrocyRecipeIngredientDto(id = 7, productId = 4, productName = "Eggs", recipeAmount = 8.0, quId = 2),
                GrocyRecipeIngredientDto(id = 10, productId = 6, productName = "Flour", recipeAmount = 1.0, quId = 2),
            ),
            emptyList(), units, emptyList(), checks,
        )
        assertEquals(eggs, ingredients.all.first { it.id == 7 }.check)
        assertNull(ingredients.all.first { it.id == 10 }.check)
    }

    @Test
    fun `the plan's day reads as Basil Web says it`() {
        val today = java.time.LocalDate.of(2027, 1, 1)
        val en = java.util.Locale.US
        fun text(days: Long, section: String? = null) =
            RecipeList.planText(com.basil.grocyscanner.domain.model.PlannedRecipe(today.plusDays(days)), today, section, en)
        assertEquals("today", text(0))
        assertEquals("tomorrow dinner", text(1, "Dinner"))
        assertEquals("Sunday", text(2, ""))
        assertEquals("Thursday", text(6))
        assertEquals("Fri, Jan 8", text(7, "Dinner"))
    }
}
