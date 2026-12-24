package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.GrocyApi
import com.basil.grocyscanner.data.remote.GrocyHttp.grocyDefaults
import com.basil.grocyscanner.data.remote.GrocyMealPlanEntryDto
import com.basil.grocyscanner.data.remote.GrocyMealPlanNoteRequest
import com.basil.grocyscanner.data.remote.GrocyMealPlanRecipeRequest
import com.basil.grocyscanner.data.remote.GrocyProductDto
import com.basil.grocyscanner.data.remote.GrocyQuantityUnitDto
import com.basil.grocyscanner.data.remote.MealPlanMapper
import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.ItemCategory
import com.basil.grocyscanner.domain.model.MealPlanAddition
import com.basil.grocyscanner.domain.model.MealPlanEntry
import com.basil.grocyscanner.domain.model.MealPlanKind
import com.basil.grocyscanner.domain.model.PlanAddChoices
import com.basil.grocyscanner.domain.model.ProductStock
import com.basil.grocyscanner.domain.model.Recipe
import com.basil.grocyscanner.domain.model.RecipeReadiness
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Adding a recipe, a product or a note to the meal plan, and how a planned product is judged against stock. */
class MealPlanAddTest {

    private val day = LocalDate.of(2026, 12, 21)

    // ---- what goes to Grocy

    private fun fakeGrocy(seen: MutableList<HttpRequestData>) = GrocyApi(
        "https://grocy.example.com/",
        "secret-key",
        HttpClient(MockEngine { req ->
            seen += req
            respond("""{"created_object_id":"41"}""", HttpStatusCode.OK, headersOf("Content-Type", "application/json"))
        }) { grocyDefaults() },
    )

    private fun HttpRequestData.bodyJson(): JsonObject =
        Json.parseToJsonElement(String((body as OutgoingContent.ByteArrayContent).bytes())).jsonObject

    private fun JsonObject.text(key: String) = this[key]?.jsonPrimitive?.content

    @Test
    fun `a product is planned linked to it, with its amount in its stock unit`() = runBlocking {
        val seen = mutableListOf<HttpRequestData>()
        fakeGrocy(seen).createMealPlanProduct(MealPlanMapper.productRequest(day, sectionId = 2, productId = 5, amount = 1.5, unitId = 3))
        val req = seen.single()
        assertEquals("POST", req.method.value)
        assertTrue(req.url.encodedPath.endsWith("/api/objects/meal_plan"))
        val body = req.bodyJson()
        assertEquals("product", body.text("type"))
        assertEquals("2026-12-21", body.text("day"))
        assertEquals(5, body.text("product_id")!!.toDouble().toInt())
        assertEquals(1.5, body.text("product_amount")!!.toDouble(), 0.0)
        assertEquals(3, body.text("product_qu_id")!!.toDouble().toInt())
        assertEquals(2, body.text("section_id")!!.toDouble().toInt())
    }

    @Test
    fun `a product without a known unit or meal leaves them out or empty`() = runBlocking {
        val seen = mutableListOf<HttpRequestData>()
        fakeGrocy(seen).createMealPlanProduct(MealPlanMapper.productRequest(day, sectionId = null, productId = 5, amount = 1.0, unitId = null))
        val body = seen.single().bodyJson()
        assertEquals("product", body.text("type"))
        assertTrue(body["product_qu_id"].let { it == null || it.toString() == "null" })
        assertTrue(body["section_id"].let { it == null || it.toString() == "null" })
    }

    @Test
    fun `a recipe is planned with its servings`() = runBlocking {
        val seen = mutableListOf<HttpRequestData>()
        fakeGrocy(seen).createMealPlanRecipe(GrocyMealPlanRecipeRequest(day = day.toString(), recipeId = 10, recipeServings = 3.0, sectionId = 1))
        val body = seen.single().bodyJson()
        assertEquals("recipe", body.text("type"))
        assertEquals(10, body.text("recipe_id")!!.toDouble().toInt())
        assertEquals(3.0, body.text("recipe_servings")!!.toDouble(), 0.0)
        assertEquals(1, body.text("section_id")!!.toDouble().toInt())
    }

    @Test
    fun `a note is planned as its text`() = runBlocking {
        val seen = mutableListOf<HttpRequestData>()
        fakeGrocy(seen).createMealPlanEntry(GrocyMealPlanNoteRequest(day = day.toString(), note = "Eat out", sectionId = 2))
        val body = seen.single().bodyJson()
        assertEquals("note", body.text("type"))
        assertEquals("Eat out", body.text("note"))
    }

    // ---- reading a planned product back

    private fun productEntry(amount: Double?, unitId: Int?) = MealPlanMapper.toWeek(
        start = day,
        entries = listOf(GrocyMealPlanEntryDto(id = 7, day = day.toString(), type = "product", productId = 5, productAmount = amount, productQuId = unitId)),
        sections = emptyList(),
        recipes = emptyList(),
        fulfillment = emptyList(),
        products = listOf(GrocyProductDto(id = 5, name = "Milk", quIdStock = 3, pictureFileName = "milk.jpg")),
        quantityUnits = listOf(GrocyQuantityUnitDto(id = 3, name = "Bottle", namePlural = "Bottles"), GrocyQuantityUnitDto(id = 4, name = "Glass", namePlural = "Glasses")),
        serverUrl = "https://grocy.example.com",
    ).days.first().sections.single().entries.single()

    @Test
    fun `a planned product keeps its id, picture and amount in the stock unit`() {
        val entry = productEntry(amount = 2.0, unitId = 3)
        assertEquals(MealPlanKind.PRODUCT, entry.kind)
        assertEquals(5, entry.productId)
        assertEquals(2.0, entry.stockNeeded!!, 0.0)
        assertEquals("2 Bottles", entry.detail)
        assertTrue(entry.imageUrl!!.contains("productpictures"))
    }

    @Test
    fun `a product planned in another unit isn't compared by amount`() {
        assertNull(productEntry(amount = 2.0, unitId = 4).stockNeeded)
        // No unit given: taken as the stock unit
        assertEquals(1.0, productEntry(amount = null, unitId = null).stockNeeded!!, 0.0)
    }

    // ---- in stock or not

    private fun stockRow(id: String, quantity: Int) = InventoryItem(
        id = id,
        name = "Milk",
        category = ItemCategory.entries.first(),
        quantity = quantity,
        unit = if (quantity == 1) "Bottle" else "Bottles",
        unitSingular = "Bottle",
        unitPlural = "Bottles",
        lowStockThreshold = 0,
    )

    private fun planned(needed: Double?, kind: MealPlanKind = MealPlanKind.PRODUCT) = MealPlanEntry(
        id = 1, kind = kind, title = "Milk", detail = null, imageUrl = null, missingCount = null, done = false,
        productId = 5, stockNeeded = needed,
    )

    @Test
    fun `enough in stock across locations reads In stock`() {
        val stock = listOf(stockRow("5", 1), stockRow("5@2", 1))
        assertEquals(ProductStock.Enough, planned(2.0).productStock(stock))
    }

    @Test
    fun `less than the meal takes reads Only, with what there is`() {
        assertEquals(ProductStock.Some(1, "Bottle"), planned(2.0).productStock(listOf(stockRow("5", 1))))
    }

    @Test
    fun `none left reads Out of stock`() {
        assertEquals(ProductStock.Out, planned(1.0).productStock(listOf(stockRow("5", 0))))
    }

    @Test
    fun `another unit only needs some in stock`() {
        assertEquals(ProductStock.Enough, planned(null).productStock(listOf(stockRow("5", 1))))
    }

    @Test
    fun `no stock row, or not a product, says nothing`() {
        assertNull(planned(1.0).productStock(listOf(stockRow("6", 3))))
        assertNull(planned(1.0, MealPlanKind.NOTE).productStock(listOf(stockRow("5", 3))))
    }

    // ---- the Add sheet's choices

    private fun product(id: String, name: String, quantity: Int) = stockRow(id, quantity).copy(name = name)

    @Test
    fun `products list in stock first, then A-Z, one per product`() {
        val stock = listOf(product("1", "Apples", 0), product("2", "Milk", 2), product("2@5", "Milk", 1), product("3", "Bread", 1))
        assertEquals(listOf("Bread", "Milk", "Apples"), PlanAddChoices.products(stock, "").map { it.primary.name })
    }

    @Test
    fun `a search keeps the Stock search's matches, in stock first`() {
        val stock = listOf(product("1", "Milk chocolate", 0), product("2", "Oat milk", 2), product("3", "Bread", 1))
        assertEquals(listOf("Oat milk", "Milk chocolate"), PlanAddChoices.products(stock, "milk").map { it.primary.name })
    }

    private fun recipe(id: Int, name: String) = Recipe(
        id = id, name = name, pictureUrl = null, baseServings = 2.0, servings = 2.0, instructions = "",
        readiness = RecipeReadiness.READY, missingCount = 0, costs = null, dueScore = 0.0,
    )

    @Test
    fun `recipes filter by name, A-Z`() {
        val list = listOf(recipe(1, "Tacos"), recipe(2, "chicken soup"), recipe(3, "Roast Chicken"))
        assertEquals(listOf("chicken soup", "Roast Chicken"), PlanAddChoices.recipes(list, "CHICK").map { it.name })
        assertEquals(3, PlanAddChoices.recipes(list, " ").size)
    }

    @Test
    fun `requested recipes come first in the Add sheet, most wanted first, as on Basil Web`() {
        val list = listOf(recipe(1, "Tacos"), recipe(2, "chicken soup"), recipe(3, "Roast Chicken"), recipe(4, "Apple pie"))
        val requests = listOf(
            com.basil.grocyscanner.domain.model.RecipeRequest(3, 3, mine = false, by = listOf("Sam")),
            com.basil.grocyscanner.domain.model.RecipeRequest(1, 1, mine = true, by = emptyList()),
        )
        assertEquals(listOf("Roast Chicken", "Tacos", "Apple pie", "chicken soup"), PlanAddChoices.recipes(list, "", requests).map { it.name })
        assertEquals(listOf("Roast Chicken", "chicken soup"), PlanAddChoices.recipes(list, "chick", requests).map { it.name })
    }

    @Test
    fun `the amount steps by one, and by quarters below one`() {
        assertEquals(2.0, PlanAddChoices.step(1.0, up = true, min = 0.25), 0.0)
        assertEquals(0.75, PlanAddChoices.step(1.0, up = false, min = 0.25), 0.0)
        assertEquals(0.25, PlanAddChoices.step(0.25, up = false, min = 0.25), 0.0)
        assertEquals(1.0, PlanAddChoices.step(0.75, up = true, min = 0.25), 0.0)
        assertEquals(1.0, PlanAddChoices.step(1.0, up = false, min = 1.0), 0.0)
    }

    @Test
    fun `a note's title is its trimmed text`() {
        assertEquals("Eat out", MealPlanAddition.Note("  Eat out ").title)
        assertFalse(MealPlanAddition.Product(5, 1.0, "Milk").title.isBlank())
    }
}
