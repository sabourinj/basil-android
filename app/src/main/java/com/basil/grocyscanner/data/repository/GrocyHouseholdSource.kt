package com.basil.grocyscanner.data.repository

import com.basil.grocyscanner.data.local.SettingsDataStore
import com.basil.grocyscanner.data.remote.ChoreMapper
import com.basil.grocyscanner.data.remote.GrocyApi
import com.basil.grocyscanner.data.remote.GrocyChoreExecuteRequest
import com.basil.grocyscanner.data.remote.GrocyChoreLogDto
import com.basil.grocyscanner.data.remote.GrocyClientFactory
import com.basil.grocyscanner.data.remote.GrocyFeatures
import com.basil.grocyscanner.data.remote.GrocyHttpException
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocyMealPlanRecipeRequest
import com.basil.grocyscanner.data.remote.GrocyProductDto
import com.basil.grocyscanner.data.remote.GrocyQuantityUnitDto
import com.basil.grocyscanner.data.remote.GrocyReply
import com.basil.grocyscanner.data.remote.GrocyUnitConversionDto
import com.basil.grocyscanner.data.remote.GrocyUserDto
import com.basil.grocyscanner.data.remote.RecipeMapper
import com.basil.grocyscanner.domain.model.Chore
import com.basil.grocyscanner.domain.model.ChoreLogEntry
import com.basil.grocyscanner.domain.model.ChoreSchedule
import com.basil.grocyscanner.domain.model.Recipe
import com.basil.grocyscanner.domain.model.RecipeIngredients
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime

/** The chores as Chores shows them, with what it needs to group them and pick out yours. */
data class ChoresSnapshot(
    val chores: List<Chore>,
    // Grocy's chores_due_soon_days user setting
    val soonDays: Int,
    // The user the API key belongs to, for My turn
    val myUserId: Int?,
)

/**
 * Grocy's recipes and chores: what Recipes and Chores, under More, read and do. Each call
 * reads the server and API key Basil is set up with.
 */
class GrocyHouseholdSource(private val settingsStore: SettingsDataStore) {

    // Products, units and conversions name recipe ingredients; read with the recipes
    private var products: List<GrocyProductDto> = emptyList()
    private var units: List<GrocyQuantityUnitDto> = emptyList()
    private var conversions: List<GrocyUnitConversionDto> = emptyList()
    // Null until read; an empty list when Grocy won't list users (it needs user admin)
    private var users: List<GrocyUserDto>? = null
    private var myUserId: Int? = null

    suspend fun features(): Result<GrocyFeatures> = call { api -> GrocyFeatures.from(api.getSystemConfig()) }

    suspend fun recipes(): Result<List<Recipe>> = call { api ->
        coroutineScope {
            val recipes = async { api.getRecipes() }
            // Coverage is a nicety: a Grocy that can't work it out still lists its recipes
            val fulfillment = async { runCatchingIo { api.getRecipesFulfillment() } ?: emptyList() }
            val products = async { api.getProducts() }
            val units = async { api.getQuantityUnits() }
            val conversions = async { runCatchingIo { api.getUnitConversions() } ?: emptyList() }
            this@GrocyHouseholdSource.products = products.await()
            this@GrocyHouseholdSource.units = units.await()
            this@GrocyHouseholdSource.conversions = conversions.await()
            RecipeMapper.toRecipes(recipes.await(), fulfillment.await(), settingsStore.getCurrentSettings().grocyServerUrl)
        }
    }

    suspend fun ingredients(recipeId: Int): Result<RecipeIngredients> = call { api ->
        RecipeMapper.toIngredients(api.getRecipeIngredients(recipeId), products, units, conversions)
    }

    suspend fun setServings(recipeId: Int, servings: Double): Result<Unit> = call { api ->
        api.updateObject("recipes", recipeId, JsonObject(mapOf("desired_servings" to kotlinx.serialization.json.JsonPrimitive(servings)))).orThrow()
        Unit
    }

    suspend fun cook(recipeId: Int): Result<Unit> = call { api -> api.consumeRecipe(recipeId).orThrow(); Unit }

    suspend fun addMissingToShoppingList(recipeId: Int): Result<Unit> = call { api ->
        api.addRecipeMissingToShoppingList(recipeId).orThrow()
        Unit
    }

    suspend fun planRecipe(recipeId: Int, day: LocalDate, sectionId: Int?, servings: Double): Result<Unit> = call { api ->
        api.createMealPlanRecipe(
            GrocyMealPlanRecipeRequest(day = day.toString(), recipeId = recipeId, recipeServings = servings, sectionId = sectionId),
        ).orThrow()
        Unit
    }

    suspend fun chores(): Result<ChoresSnapshot> = call { api ->
        coroutineScope {
            val current = async { api.getChores() }
            val definitions = async { api.getChoreDefinitions() }
            val soonDays = async {
                runCatchingIo { api.getUserSetting(CHORES_DUE_SOON_SETTING)?.trim()?.toDoubleOrNull()?.toInt() } ?: DEFAULT_SOON_DAYS
            }
            if (users == null) {
                users = runCatchingIo { api.getUsers() } ?: emptyList()
                myUserId = runCatchingIo { currentUserId(api.getCurrentUser().orThrow()) }
            }
            ChoresSnapshot(
                chores = ChoreMapper.toChores(current.await(), definitions.await(), users.orEmpty()),
                soonDays = soonDays.await(),
                myUserId = myUserId,
            )
        }
    }

    suspend fun choreLog(choreId: Int): Result<List<ChoreLogEntry>> = call { api ->
        ChoreMapper.toLog(api.getChoreLog(choreId), users.orEmpty())
    }

    /** Marks [choreId] done (or skipped) now or at [at]; gives the log row's id, to undo it. */
    suspend fun executeChore(choreId: Int, at: LocalDateTime?, skipped: Boolean): Result<Int?> = call { api ->
        val reply = api.executeChore(
            choreId,
            GrocyChoreExecuteRequest(trackedTime = at?.let(ChoreSchedule::formatTime), skipped = skipped),
        ).orThrow()
        runCatching { reply.decode<GrocyChoreLogDto>().id.takeIf { it > 0 } }.getOrNull()
    }

    suspend fun undoChore(logId: Int): Result<Unit> = call { api -> api.undoChoreExecution(logId).orThrow(); Unit }

    /** Forgets what was read for another server or user. */
    fun reset() {
        products = emptyList()
        units = emptyList()
        conversions = emptyList()
        users = null
        myUserId = null
    }

    // --- plumbing ---

    private suspend fun <T> call(block: suspend (GrocyApi) -> T): Result<T> = try {
        val settings = settingsStore.getCurrentSettings()
        check(settings.isGrocyConfigured) { "The server URL and API key are not set up." }
        val api = GrocyClientFactory.create(settings.grocyServerUrl, settings.grocyApiKey)
        Result.success(withContext(Dispatchers.IO) { block(api) })
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(IllegalStateException(messageOf(e), e))
    }

    private suspend fun <T> runCatchingIo(block: suspend () -> T): T? = try {
        block()
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        null
    }

    companion object {
        private const val CHORES_DUE_SOON_SETTING = "chores_due_soon_days"
        private const val DEFAULT_SOON_DAYS = 5

        /** The id in Grocy's /user answer: an object, or a one-item list on some versions. */
        internal fun currentUserId(reply: GrocyReply): Int? {
            val parsed = GrocyJson.parseToJsonElement(reply.text)
            val user = (if (parsed is JsonArray) parsed.firstOrNull() else parsed) as? JsonObject ?: return null
            return user["id"]?.jsonPrimitive?.let { it.intOrNull ?: it.content.toIntOrNull() }
        }

        /** What went wrong, in words: Grocy's own message when it gave one. */
        fun messageOf(e: Throwable): String = when (e) {
            is GrocyHttpException -> GrocyClientFactory.extractErrorMessage(e.body)
                ?: "The server said no (HTTP ${e.code})"
            is IOException -> "Couldn't reach the server (${e.localizedMessage ?: "network error"})"
            else -> e.localizedMessage ?: "Something went wrong"
        }
    }
}
