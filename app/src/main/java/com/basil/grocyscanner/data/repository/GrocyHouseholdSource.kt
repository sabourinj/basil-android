package com.basil.grocyscanner.data.repository

import com.basil.grocyscanner.data.local.SettingsDataStore
import com.basil.grocyscanner.data.remote.ChoreMapper
import com.basil.grocyscanner.data.remote.DashboardMapper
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
import com.basil.grocyscanner.data.remote.GrocyUserObjectCreateRequest
import com.basil.grocyscanner.data.remote.EntityMapper
import com.basil.grocyscanner.domain.model.ChorePerson
import com.basil.grocyscanner.domain.model.RecipeRequest
import com.basil.grocyscanner.domain.model.EntityItem
import com.basil.grocyscanner.domain.model.EntitySetup
import com.basil.grocyscanner.domain.model.FieldDraft
import com.basil.grocyscanner.domain.model.FieldLookup
import com.basil.grocyscanner.domain.model.LookupAttribute
import com.basil.grocyscanner.domain.model.LookupResult
import com.basil.grocyscanner.domain.model.FieldLookupSource
import com.basil.grocyscanner.domain.model.EntityNumbering
import com.basil.grocyscanner.domain.model.FoundItem
import com.basil.grocyscanner.domain.model.ItemCodeChange
import com.basil.grocyscanner.domain.model.ItemLabels
import com.basil.grocyscanner.data.remote.LookupResultDto
import com.basil.grocyscanner.work.ProductPictureWorker
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.isSuccess
import com.basil.grocyscanner.domain.model.UserEntity
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import com.basil.grocyscanner.data.remote.RecipeMapper
import com.basil.grocyscanner.domain.model.Chore
import com.basil.grocyscanner.domain.model.ChoreLogEntry
import com.basil.grocyscanner.domain.model.ChoreSchedule
import com.basil.grocyscanner.domain.model.Recipe
import com.basil.grocyscanner.domain.model.RecipeIngredients
import com.basil.grocyscanner.domain.model.RecipeSteps
import com.basil.grocyscanner.domain.model.RecipeImport
import com.basil.grocyscanner.domain.model.TextIngredient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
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
    // Grocy's users, for By person; empty when Grocy won't list them (it needs user admin)
    val people: List<ChorePerson> = emptyList(),
)

/**
 * Grocy's recipes and chores: what Recipes and Chores, under More, read and do. Each call
 * reads the server and API key Basil is set up with.
 */
class GrocyHouseholdSource(
    private val settingsStore: SettingsDataStore,
    // The menu's flags and lists as last read, so Basil starts from them
    private val cache: GrocyCache = GrocyCache(null),
    // Changes made offline, which chores done offline join
    private val changes: PendingChangeQueue = PendingChangeQueue(null),
    // Has what's queued sent once there's a connection
    private val onChangesWaiting: () -> Unit = {},
) {
    // When the server last had each chore done, as it said: the base for one done offline
    @Volatile
    private var lastTrackedById: Map<Int, String?> = emptyMap()

    // Products, units and conversions name recipe ingredients; read with the recipes
    private var products: List<GrocyProductDto> = emptyList()
    private var units: List<GrocyQuantityUnitDto> = emptyList()
    private var conversions: List<GrocyUnitConversionDto> = emptyList()
    // Null until read, and again after a refusal (grocy wants user admin; Basil Server before 0.8.24
    // refused non-admins), so the next load asks again rather than keeping nobody
    private var users: List<GrocyUserDto>? = null
    private var myUserId: Int? = null

    suspend fun features(): Result<GrocyFeatures> = call { api ->
        val flags = GrocyFeatures.from(api.getSystemConfig())
        // Basil Server: this user's level for each module (grocy has none, and allows everything)
        val info = runCatchingIo { api.getSystemInfo() }
        val access = info?.moduleAccess == true
        // With access_mine the levels say Mine where a user has it (else it reads as View), and
        // what Mine may change is the signed-in user's, so their id is read too
        val mine = info?.accessMine == true
        val modules = if (access) runCatchingIo { api.getMyModules(mine = mine) } else null
        val me = if (mine) runCatchingIo { currentUserId(api.getCurrentUser().orThrow()) } else null
        // Who may add a custom entity: an admin there (not known means not)
        val admin = !access || runCatchingIo { api.getAdminMe() }?.isAdmin == true
        flags.withModules(modules).copy(
            admin = admin,
            fieldScan = info?.fieldScan == true,
            fieldLookup = info?.fieldLookup == true,
            attributions = info?.attributions == true,
            fieldLog = info?.fieldLog == true,
            userFields = info?.userFields == true,
            mealSuggest = info?.mealSuggest == true,
            labelSwitch = info?.labelSwitch == true,
            itemLabels = info?.itemLabels == true,
            codesOnCards = info?.codesOnCards == true,
            recipeSteps = info?.recipeSteps == true,
            recipeAmountChecks = info?.recipeAmountChecks == true,
            recipeRequests = info?.recipeRequests == true,
            recipeShare = info?.recipeShare == true,
            recipeTextIngredients = info?.recipeTextIngredients == true,
            pantryStaples = info?.pantryStaples == true,
            recipePdfPicture = info?.recipePdfPicture == true,
            dashboards = info?.dashboards == true,
            dashboardInsights = info?.dashboardInsights == true,
            chorePause = info?.chorePause == true,
            shoppingNoteDetails = info?.shoppingNoteDetails == true,
            productReview = info?.productReview == true,
            offContribute = info?.offContribute == true,
            activity = info?.activity == true,
            activityFilters = info?.activityFilters == true,
            activityFilters2 = info?.activityFilters2 == true,
            purchaseSettlesList = info?.purchaseSettlesList == true,
            basilServer = info?.server != null,
            actAs = info?.actAs == true,
            myUserId = me,
        ).also { features -> saveMenu { it.copy(features = features) } }
    }

    /** The flags and custom entities last read for this server and user; null parts weren't read yet. */
    suspend fun cachedMenu(): Pair<GrocyFeatures?, List<UserEntity>?> = withContext(Dispatchers.IO) {
        val settings = settingsStore.getCurrentSettings()
        if (!settings.isGrocyConfigured) return@withContext null to null
        val menu = cache.readMenu(settings.grocyServerUrl, accountOf(settings.grocyApiKey)) ?: return@withContext null to null
        val entities = menu.entities?.let { runCatching { EntityMapper.withPeople(EntityMapper.toEntities(it, menu.fields), EntityMapper.toPeople(menu.users)) }.getOrNull() }
        menu.features to entities
    }

    private suspend fun saveMenu(change: (MenuCacheBundle) -> MenuCacheBundle) {
        val settings = settingsStore.getCurrentSettings()
        withContext(Dispatchers.IO) { cache.updateMenu(settings.grocyServerUrl, accountOf(settings.grocyApiKey), change) }
    }

    // The API key stands for the user (only a hash of it is kept with the cache), or the one it acts as
    private fun accountOf(apiKey: String): String = com.basil.grocyscanner.data.remote.ActAs.account(apiKey)

    /** The recipes; with [checks] (Basil Server), each says whether an ingredient's amount needs a look. */
    suspend fun recipes(checks: Boolean = false): Result<List<Recipe>> = call { api ->
        coroutineScope {
            val recipes = async { api.getRecipes() }
            // Coverage is a nicety: a Grocy that can't work it out still lists its recipes
            val fulfillment = async { runCatchingIo { api.getRecipesFulfillment() } ?: emptyList() }
            val products = async { api.getProducts() }
            val units = async { api.getQuantityUnits() }
            val conversions = async { runCatchingIo { api.getUnitConversions() } ?: emptyList() }
            val flagged = async { if (checks) runCatchingIo { api.getAmountChecks().checks }.orEmpty().map { it.recipeId }.toSet() else emptySet() }
            this@GrocyHouseholdSource.products = products.await()
            this@GrocyHouseholdSource.units = units.await()
            this@GrocyHouseholdSource.conversions = conversions.await()
            val ids = flagged.await()
            RecipeMapper.toRecipes(recipes.await(), fulfillment.await(), settingsStore.getCurrentSettings().grocyServerUrl)
                .map { if (it.id in ids) it.copy(checkAmounts = true) else it }
        }
    }

    /**
     * A recipe's ingredients; with [checks], Basil Server's amount checks; with [text] (recipe_text_ingredients),
     * its ingredients linked to no product, and which rows only check one unit is in stock (for their count's word).
     */
    suspend fun ingredients(recipeId: Int, checks: Boolean = false, text: Boolean = false): Result<RecipeIngredients> = call { api ->
        coroutineScope {
            val rows = async { api.getRecipeIngredients(recipeId) }
            val found = async { if (checks) runCatchingIo { api.getAmountChecks(recipeId).checks }.orEmpty() else emptyList() }
            val loose = async { if (text) runCatchingIo { api.getTextIngredients(recipeId).ingredients }.orEmpty() else emptyList() }
            val single = async {
                if (!text) emptySet()
                else runCatchingIo { api.objectRows("recipes_pos", listOf("recipe_id=$recipeId")) }.orEmpty()
                    .filter { (it["only_check_single_unit_in_stock"] as? JsonPrimitive)?.contentOrNull?.trim() == "1" }
                    .mapNotNull { (it["id"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() }
                    .toSet()
            }
            RecipeMapper.toIngredients(rows.await(), products, units, conversions, RecipeMapper.toChecks(found.await(), units), single.await())
                .copy(text = loose.await().map { TextIngredient(it.name, it.amountText, it.note) }.filter { it.name.isNotBlank() })
        }
    }

    /** The household's products to link an ingredient to: active ones, generic ones marked, by name. */
    suspend fun productChoices(): Result<List<com.basil.grocyscanner.domain.model.ImportProduct>> = call { api ->
        products = api.getProducts()
        RecipeImport.products(products.map { RecipeImport.ProductRow(it.id, it.name, it.isActive, it.parentProductId, it.noOwnStock == 1, it.isFlagged(com.basil.grocyscanner.data.remote.ProductFlag.PARENT_PRODUCT)) })
    }

    /**
     * Links [recipeId]'s text-only [ingredient] to the product called [productName]: an ingredient row for it, one
     * of its stock unit that only checks some is in stock and reads as the recipe wrote it, then the list saved
     * without it ([rest]).
     */
    suspend fun linkTextIngredient(recipeId: Int, ingredient: TextIngredient, productName: String, rest: List<TextIngredient>): Result<Unit> = call { api ->
        if (products.none { it.name.equals(productName, ignoreCase = true) }) products = api.getProducts()
        val product = products.filter { it.name.equals(productName, ignoreCase = true) }.minByOrNull { if (it.active != 0) 0 else 1 }
            ?: throw IllegalStateException("There's no product called $productName.")
        val row = buildMap<String, kotlinx.serialization.json.JsonElement> {
            put("recipe_id", JsonPrimitive(recipeId))
            put("product_id", JsonPrimitive(product.id))
            put("amount", JsonPrimitive(1))
            product.quIdStock?.let { put("qu_id", JsonPrimitive(it)) }
            put("only_check_single_unit_in_stock", JsonPrimitive(1))
            put("variable_amount", JsonPrimitive(ingredient.linkedLabel))
            ingredient.note?.trim()?.takeIf { it.isNotEmpty() }?.let { put("note", JsonPrimitive(it)) }
        }
        api.createObject("recipes_pos", JsonObject(row)).orThrow()
        saveText(api, recipeId, rest)
    }

    /** The largest photo in [pdf] (or on its [page]) as [recipeId]'s picture (recipe_pdf_picture). */
    suspend fun pictureFromPdf(recipeId: Int, page: Int?, pdf: ByteArray): Result<Unit> = call { api ->
        api.recipePictureFromPdf(recipeId, page, pdf)
        Unit
    }

    /** The household's pantry staples (pantry_staples). */
    suspend fun pantryStaples(): Result<com.basil.grocyscanner.domain.model.PantryStaples> = call { api ->
        api.getPantryStaples().let { com.basil.grocyscanner.domain.model.PantryStaples(it.staples, it.choices, it.saved) }
    }

    suspend fun savePantryStaples(staples: List<String>): Result<com.basil.grocyscanner.domain.model.PantryStaples> = call { api ->
        api.putPantryStaples(staples).let { com.basil.grocyscanner.domain.model.PantryStaples(it.staples, it.choices, it.saved) }
    }

    /** Saves [recipeId]'s text-only ingredients as [list]: one removed, say. */
    suspend fun saveTextIngredients(recipeId: Int, list: List<TextIngredient>): Result<Unit> = call { api -> saveText(api, recipeId, list) }

    private suspend fun saveText(api: com.basil.grocyscanner.data.remote.GrocyApi, recipeId: Int, list: List<TextIngredient>) {
        api.putTextIngredients(recipeId, list.map { com.basil.grocyscanner.data.remote.BasilTextIngredientDto(it.name, it.amountText, it.note) })
    }

    /** The words an ingredient row's count reads with: its variable_amount, "6 nuggets". */
    suspend fun setCountLabel(recipePosId: Int, label: String): Result<Unit> = call { api ->
        api.updateObject("recipes_pos", recipePosId, JsonObject(mapOf("variable_amount" to JsonPrimitive(label)))).orThrow()
        Unit
    }

    /** Fixes an ingredient's amount as its check says, or keeps it as it is ([fix] false). */
    suspend fun settleAmountCheck(recipePosId: Int, fix: Boolean): Result<Unit> = call { api ->
        api.settleAmountCheck(recipePosId, if (fix) "fix" else "keep")
        Unit
    }

    /** Recipes on the meal plan from [today] on, with the first day each is on: Recipes' On plan chips. */
    suspend fun plannedRecipes(today: java.time.LocalDate): Result<Map<Int, com.basil.grocyscanner.domain.model.PlannedRecipe>> = call { api ->
        com.basil.grocyscanner.data.remote.MealPlanMapper.plannedRecipes(api.getMealPlan(com.basil.grocyscanner.data.remote.MealPlanMapper.upcomingFilters(today)), today)
    }

    /** Recipes people asked for, most wanted first (Basil Server's requests). */
    suspend fun recipeRequests(): Result<List<RecipeRequest>> = call { api ->
        api.getRecipeRequests().requests.map { RecipeRequest(it.recipeId, it.count, it.mine, it.by) }
    }

    /** Asks for a recipe ([on]), once, or takes the caller's request back. */
    suspend fun setRecipeRequest(recipeId: Int, on: Boolean): Result<RecipeRequest> = call { api ->
        api.setRecipeRequest(recipeId, on).let { RecipeRequest(it.recipeId, it.count, it.mine, it.by) }
    }

    /** [recipeId]'s public link, if it has one (Basil Server's recipe_share). */
    suspend fun recipeShare(recipeId: Int): Result<com.basil.grocyscanner.domain.model.RecipeShare> = call { api ->
        api.getRecipeShare(recipeId).toShare()
    }

    /** Shares [recipeId] as a public link ([on]), or stops sharing it: the link stops working for good. */
    suspend fun setRecipeShare(recipeId: Int, on: Boolean): Result<com.basil.grocyscanner.domain.model.RecipeShare> = call { api ->
        api.setRecipeShare(recipeId, on).toShare()
    }

    private fun com.basil.grocyscanner.data.remote.BasilRecipeShareDto.toShare() =
        com.basil.grocyscanner.domain.model.RecipeShare(shared, token, path, url)

    /** A new recipe called [name], with nothing in it yet, as Basil Web's Add recipe makes one; its id. */
    suspend fun createRecipe(name: String): Result<Int> = call { api ->
        val body = JsonObject(
            mapOf(
                "name" to kotlinx.serialization.json.JsonPrimitive(name),
                "base_servings" to kotlinx.serialization.json.JsonPrimitive(1),
                "desired_servings" to kotlinx.serialization.json.JsonPrimitive(1),
                "type" to kotlinx.serialization.json.JsonPrimitive("normal"),
            ),
        )
        val id = api.createObject("recipes", body).orThrow().decode<com.basil.grocyscanner.data.remote.GrocyCreatedObjectResponse>().createdObjectId
        requireNotNull(id?.takeIf { it > 0 }) { "The server didn't say which recipe it added" }
    }

    /** A recipe's steps: Basil Server's, or read from its description on Grocy. */
    suspend fun steps(recipe: Recipe, onServer: Boolean): Result<List<String>> = call { api ->
        if (onServer) runCatchingIo { api.getRecipeSteps(recipe.id).steps } ?: RecipeSteps.split(recipe.description)
        else RecipeSteps.split(recipe.description)
    }

    /** Saves a recipe's steps, and Grocy's description to match: by Basil Server, or as a numbered list. */
    suspend fun saveSteps(recipeId: Int, steps: List<String>, onServer: Boolean): Result<Unit> = call { api ->
        if (onServer) api.putRecipeSteps(recipeId, steps)
        else api.updateObject("recipes", recipeId, JsonObject(mapOf("description" to kotlinx.serialization.json.JsonPrimitive(RecipeSteps.render(steps))))).orThrow()
        Unit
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
                users = runCatchingIo { api.getUsers() }
                myUserId = runCatchingIo { currentUserId(api.getCurrentUser().orThrow()) }
            }
            val rows = current.await()
            lastTrackedById = rows.associate { it.choreId to it.lastTrackedTime }
            // Done offline and not sent yet: shown done, as the user left it
            val waiting = OfflineChanges.choresWaiting(changes.all(), settingsStore.getCurrentSettings().grocyServerUrl)
            ChoresSnapshot(
                chores = ChoreMapper.toChores(rows, definitions.await(), users.orEmpty())
                    .map { chore -> if (chore.id in waiting) chore.copy(waiting = true) else chore },
                soonDays = soonDays.await(),
                myUserId = myUserId,
                people = ChoreMapper.toPeople(users.orEmpty()),
            )
        }
    }

    /** Chores' view: the user's on Basil Server, else this device's. */
    fun choresView(): kotlinx.coroutines.flow.Flow<com.basil.grocyscanner.domain.model.ChoresView> =
        settingsStore.settingsFlow.map { it.choresView }.distinctUntilChanged()

    /** Grocy's chores_due_soon_days, kept on the server for every Basil app: how far ahead Chores shows what's coming up. */
    suspend fun setChoresSoonDays(days: Int): Result<Unit> = call { api ->
        api.setUserSetting(CHORES_DUE_SOON_SETTING, days.toString()).orThrow()
        Unit
    }

    suspend fun setChoresView(view: com.basil.grocyscanner.domain.model.ChoresView) = settingsStore.setChoresView(view)

    suspend fun choreLog(choreId: Int): Result<List<ChoreLogEntry>> = call { api ->
        ChoreMapper.toLog(api.getChoreLog(choreId), users.orEmpty())
    }

    /** Marks [choreId] done (or skipped) now or at [at]; gives the log row's id, to undo it. */
    suspend fun executeChore(choreId: Int, at: LocalDateTime?, skipped: Boolean, name: String = "a chore"): Result<Int?> {
        // Offline: kept, with the time it was done, and sent once the server's back (no undo till then)
        if (!com.basil.grocyscanner.data.Connectivity.isOnline) {
            val settings = settingsStore.getCurrentSettings()
            val change = PendingChange.ChoreDone(
                id = java.util.UUID.randomUUID().toString(),
                serverUrl = settings.grocyServerUrl,
                at = System.currentTimeMillis(),
                label = (if (skipped) "Skipping " else "Marking done ") + name,
                choreId = choreId,
                trackedTime = ChoreSchedule.formatTime(at ?: LocalDateTime.now()),
                skipped = skipped,
                baseLastTracked = lastTrackedById[choreId],
            )
            withContext(Dispatchers.IO) { changes.add(change) }
            onChangesWaiting()
            return Result.success(null)
        }
        return executeChoreNow(choreId, at, skipped)
    }

    private suspend fun executeChoreNow(choreId: Int, at: LocalDateTime?, skipped: Boolean): Result<Int?> = call { api ->
        val reply = api.executeChore(
            choreId,
            GrocyChoreExecuteRequest(trackedTime = at?.let(ChoreSchedule::formatTime), skipped = skipped),
        ).orThrow()
        runCatching { reply.decode<GrocyChoreLogDto>().id.takeIf { it > 0 } }.getOrNull()
    }

    suspend fun undoChore(logId: Int): Result<Unit> = call { api -> api.undoChoreExecution(logId).orThrow(); Unit }

    /** A stock change undone from Activity: its transaction, or the booking alone where grocy kept none. */
    suspend fun undoStock(transactionId: String?, bookingId: Int?): Result<Unit> = call { api ->
        when {
            !transactionId.isNullOrBlank() -> api.undoTransaction(transactionId).orThrow()
            bookingId != null -> api.undoBooking(bookingId).orThrow()
            else -> error("Nothing to undo")
        }
        Unit
    }

    /**
     * Pauses [choreId] from [from] (null: from now) through [until] (Basil Server's chore_pause); [until]
     * null takes the pause off.
     */
    suspend fun setChorePause(choreId: Int, from: LocalDate?, until: LocalDate?): Result<Unit> = call { api ->
        val body = buildJsonObject {
            put("paused_from", if (until == null || from == null) JsonNull else JsonPrimitive(from.toString()))
            put("paused_until", until?.let { JsonPrimitive(it.toString()) } ?: JsonNull)
        }
        api.updateObject("chores", choreId, body).orThrow()
        Unit
    }

    /**
     * Grocy's reschedule of [choreId], for the next time only: due at [at] and [userId]'s turn, each
     * left as it is when null. [backToUsual] takes a reschedule off instead.
     */
    suspend fun rescheduleChore(choreId: Int, at: LocalDateTime?, userId: Int?, backToUsual: Boolean = false): Result<Unit> = call { api ->
        val body = buildJsonObject {
            if (backToUsual) {
                put("rescheduled_date", JsonNull)
                put("rescheduled_next_execution_assigned_to_user_id", JsonNull)
            } else {
                at?.let { put("rescheduled_date", ChoreSchedule.formatTime(it)) }
                userId?.let { put("rescheduled_next_execution_assigned_to_user_id", it) }
            }
        }
        api.updateObject("chores", choreId, body).orThrow()
        // Whose turn it is next is worked out by Grocy after a change
        runCatchingIo { api.calculateChoreAssignments(choreId) }
        Unit
    }

    // ------------------------------------------------------------------ custom entities

    suspend fun entities(): Result<List<UserEntity>> = call { api ->
        coroutineScope {
            val entities = async { api.getUserEntities() }
            val fields = async { runCatchingIo { api.getUserfieldDefinitions(emptyList()) } ?: emptyList() }
            val read = entities.await()
            val readFields = fields.await()
            saveMenu { it.copy(entities = read, fields = readFields.filter { f -> f.entity.startsWith("userentity-") }) }
            val mapped = EntityMapper.toEntities(read, readFields)
            // A People field offers, and names, the household's people
            if (mapped.none { e -> e.fields.any { it.type == com.basil.grocyscanner.domain.model.UserField.PEOPLE } }) return@coroutineScope mapped
            val users = runCatchingIo { api.getUsers() } ?: emptyList()
            saveMenu { it.copy(users = users) }
            EntityMapper.withPeople(mapped, EntityMapper.toPeople(users))
        }
    }

    /** What changing a field into a People field would keep: items that keep someone, and names that match no one. */
    suspend fun peoplePreview(fieldId: Int): Result<com.basil.grocyscanner.data.remote.PeoplePreviewDto> = call { api -> api.getPeoplePreview(fieldId) }

    /**
     * [entity]'s items with their values. Basil Server sends the values with the list; from
     * Grocy each item's are one more request, a few at a time.
     */
    /** The server Basil is set up with, for the pictures' addresses. */
    suspend fun serverUrl(): String = settingsStore.getCurrentSettings().grocyServerUrl

    suspend fun entityItems(entity: UserEntity): Result<List<EntityItem>> = call { api ->
        val rows = api.getUserObjects(entity.id)
        val items = EntityMapper.toItems(rows)
        if (EntityMapper.hasValues(rows)) return@call items
        val gate = Semaphore(8)
        coroutineScope {
            items.map { item ->
                async {
                    gate.withPermit {
                        val values = runCatchingIo { api.getUserfields(entity.fieldEntity, item.id) }.orEmpty()
                        item.copy(values = EntityMapper.valuesOf(values))
                    }
                }
            }.awaitAll()
        }
    }

    /**
     * Saves an item's [values] (adding it when [itemId] is null), first putting [pictures], as
     * JPEG bytes by field name, in Grocy's files. Gives the item's id.
     */
    suspend fun saveEntityItem(
        entity: UserEntity,
        itemId: Int?,
        values: Map<String, String>,
        pictures: Map<String, ByteArray>,
    ): Result<Int> = call { api ->
        val all = values.toMutableMap()
        for ((field, bytes) in pictures) {
            all[field] = uploadUserfile(api, bytes, "jpg", "$field.jpg")
        }
        val id = itemId ?: requireNotNull(api.createUserObject(GrocyUserObjectCreateRequest(entity.id)).createdObjectId) {
            "The server didn't say which item it added"
        }
        api.setUserfields(entity.fieldEntity, id, all.filterKeys { name -> entity.fields.any { it.name == name } }).orThrow()
        id
    }

    suspend fun deleteEntityItem(itemId: Int): Result<Unit> = call { api -> api.deleteUserObject(itemId).orThrow(); Unit }

    // ------------------------------------------------------------------ the entities themselves

    /** Figures over the last [days] days (Basil Server's Dashboards). */
    suspend fun dashboard(days: Int): Result<com.basil.grocyscanner.domain.model.Dashboard> = call { api ->
        DashboardMapper.map(api.getDashboard(days))
    }

    /** Gemini's insights on dashboard [section] over [days] days; [refresh] for new ones (Basil Server). */
    suspend fun dashboardInsights(section: String, days: Int, refresh: Boolean = false): Result<com.basil.grocyscanner.domain.model.DashboardInsights> =
        call { api -> DashboardMapper.mapInsights(api.getDashboardInsights(section, days, refresh), section, days) }

    // ------------------------------------------------------------------ Activity

    /** A page of Activity, as [query] narrows it; [before] the last page's next. */
    suspend fun activity(
        query: com.basil.grocyscanner.domain.model.ActivityQuery,
        before: String? = null,
    ): Result<com.basil.grocyscanner.domain.model.ActivityPage> = call { api ->
        // The household's people, read again with the first page: /users leaves out service accounts
        if (before == null || activityHousehold == null) activityHousehold = runCatchingIo { api.getUsers().map { it.id }.toSet() }
        com.basil.grocyscanner.domain.model.Activity.from(api.getActivity(query, before), activityHousehold)
    }

    // Who /users listed with Activity's first page, for the pages after it
    @Volatile private var activityHousehold: Set<Int>? = null

    /** Activity's who, which device and when: this device's only, like its sources. */
    fun activityFilters(): kotlinx.coroutines.flow.Flow<com.basil.grocyscanner.domain.model.ActivityFilters> =
        settingsStore.settingsFlow.map { it.activityFilters }.distinctUntilChanged()

    suspend fun setActivityFilters(filters: com.basil.grocyscanner.domain.model.ActivityFilters) = settingsStore.setActivityFilters(filters)

    /** Activity's sources picked at the top: this device's only, as Basil Web keeps them in its browser. */
    fun activitySources(): kotlinx.coroutines.flow.Flow<List<String>> =
        settingsStore.settingsFlow.map { it.activitySources }.distinctUntilChanged()

    suspend fun setActivitySources(picked: List<String>) = settingsStore.setActivitySources(picked)

    // ------------------------------------------------------------------ To review

    /** The products waiting to be looked over, newest first, and how many (Basil Server's product_review). */
    suspend fun recentProducts(): Result<Pair<List<com.basil.grocyscanner.domain.model.RecentProduct>, Int>> = call { api ->
        val dto = api.getRecentProducts()
        dto.items.map(com.basil.grocyscanner.domain.model.RecentlyAdded::from) to dto.count
    }

    /** How many products are waiting to be looked over. */
    suspend fun recentCount(): Result<Int> = call { api -> api.getRecentProductsCount().count }

    /** Takes [ids] off To review for everyone; gives how many are still waiting. */
    suspend fun markReviewed(ids: List<Int>): Result<Int> = call { api -> api.markProductsReviewed(ids).count }

    /**
     * What deleting [productId] from To review takes with it, with what's in stock read now (someone may
     * have added some since it was made). Stock that can't be read counts as none.
     */
    suspend fun deleteImpact(productId: Int): Result<com.basil.grocyscanner.domain.model.DeleteImpact> = call { api ->
        val details = runCatchingIo { api.getProductDetails(productId) }
        val unit = details?.quantityUnitStock
        readDeleteImpact(api, productId).copy(
            stock = com.basil.grocyscanner.domain.model.DeleteImpact.stockText(details?.stockAmount ?: 0.0, unit?.name, unit?.namePlural),
        )
    }

    /** Deletes [productId] and all its stock (To review's Delete). */
    suspend fun deleteProduct(productId: Int): Result<Unit> = call { api -> api.deleteProduct(productId).orThrow(); Unit }

    // ------------------------------------------------------------------ Share with Open Food Facts

    /** What Open Food Facts has for [productId]'s barcodes, and what Basil would fill (Basil Server's off_contribute). */
    suspend fun offPreview(productId: Int): Result<com.basil.grocyscanner.domain.model.OffPreview> =
        call { api -> com.basil.grocyscanner.domain.model.OffShare.from(api.getOffPreview(productId)) }

    /** Sends [send] to Open Food Facts through the server; the photos are JPEGs. */
    suspend fun offSend(productId: Int, send: com.basil.grocyscanner.domain.model.OffSend): Result<com.basil.grocyscanner.data.remote.OffSentDto> =
        call { api -> api.sendToOff(productId, com.basil.grocyscanner.domain.model.OffShare.body(send)) }

    /** Not this one: Activity review stops offering [barcode]. */
    suspend fun offDecline(productId: Int, barcode: String): Result<Unit> = call { api -> api.declineOff(productId, barcode); Unit }

    /** A product's picture, at the size it was saved, from the server's productpictures files. */
    suspend fun productPicture(fileName: String): Result<ByteArray> = call { api -> api.productPicture(fileName) }

    /**
     * Saves a fix from To review: the product fields that changed ([changes], for PUT /objects/products)
     * and a new [picture] (a JPEG), then takes it off the list. Gives how many are still waiting.
     */
    suspend fun fixRecentProduct(productId: Int, changes: Map<String, Any?>, picture: ByteArray?): Result<Int> = call { api ->
        if (changes.isNotEmpty()) api.updateProductRaw(productId, com.basil.grocyscanner.data.remote.jsonFields(changes, keepNulls = true)).orThrow()
        if (picture != null) {
            val encoder = java.util.Base64.getEncoder()
            fun b64(text: String) = encoder.encodeToString(text.toByteArray(Charsets.UTF_8))
            // Grocy names files by their base64; one with "/" or "+" in it would break the URL
            var fileName: String
            do {
                fileName = "basil-" + java.util.UUID.randomUUID().toString().replace("-", "").take(12) + ".jpg"
            } while (b64(fileName).any { it == '/' || it == '+' })
            api.uploadFile("productpictures", b64(fileName), picture).orThrow()
            api.updateProductRaw(productId, com.basil.grocyscanner.data.remote.jsonFields(mapOf("picture_file_name" to fileName), keepNulls = false)).orThrow()
        }
        api.markProductsReviewed(listOf(productId)).count
    }

    /** A new custom entity, under its short [name], with icon_css_class [iconClass] if any; gives its id. */
    suspend fun addEntity(
        name: String,
        caption: String,
        description: String?,
        inMenu: Boolean,
        iconClass: String? = null,
        onDashboard: Boolean? = null,
    ): Result<Int> = call { api ->
        val body = entityBody(caption, description, inMenu, name, iconClass, onDashboard)
        requireNotNull(api.createUserEntity(body).createdObjectId) { "The server didn't say which entity it added" }
    }

    /**
     * An entity's name, description and place in the side menu; its short name never changes. With
     * [numbering] (Basil Server's item_labels), its code prefix and next number as typed too; with
     * [iconClass] (ListIcons.classToSave), its icon.
     */
    suspend fun updateEntity(
        id: Int,
        caption: String,
        description: String?,
        inMenu: Boolean,
        numbering: EntityNumbering? = null,
        iconClass: String? = null,
        onDashboard: Boolean? = null,
    ): Result<Unit> = call { api ->
        val body = entityBody(caption, description, inMenu, iconClass = iconClass, onDashboard = onDashboard)
        val labels = numbering?.let { ItemLabels.entityFields(it.prefix, it.next, it.codesOnCards, it.printLabels) }.orEmpty()
        api.updateUserEntity(id, JsonObject(body + labels)).orThrow()
        Unit
    }

    // ------------------------------------------------------------------ item labels (Basil Server)

    /** Gives an item a sticker's code, its entity's next number, or none; gives the code it has now. */
    suspend fun setItemCode(itemId: Int, change: ItemCodeChange): Result<String?> = call { api ->
        val reply = api.setItemCode(itemId, ItemLabels.codeBody(change)).orThrow()
        (GrocyJson.parseToJsonElement(reply.text) as? JsonObject)?.get("code")
            ?.let { it as? JsonPrimitive }?.takeUnless { it is JsonNull }?.content?.takeIf { it.isNotBlank() }
    }

    /** Prints an item's label (the server numbers it first if it has no code); gives the code it printed. */
    suspend fun printItemLabel(itemId: Int): Result<String?> = call { api ->
        val reply = api.printItemLabel(itemId).orThrow()
        runCatching { GrocyJson.parseToJsonElement(reply.text) as? JsonObject }.getOrNull()?.let(EntityMapper::printedCode)
    }

    /** The item whose label holds [code], with its entity; null when none does. */
    suspend fun itemByCode(code: String): Result<FoundItem?> = call { api -> findItemByCode(api, code) }

    /** An entity with its items and fields, as Basil Web deletes it: the items first, then the fields. */
    suspend fun deleteEntity(entity: UserEntity): Result<Unit> = call { api ->
        for (item in EntityMapper.toItems(api.getUserObjects(entity.id))) api.deleteUserObject(item.id).orThrow()
        for (field in entity.fields) runCatchingIo { api.deleteUserfield(field.id) }
        api.deleteUserEntity(entity.id).orThrow()
        Unit
    }

    /**
     * A new field at the end of [entity]'s, or a change to field [fieldId]. Scan a barcode and
     * the lookup are sent only to a server that has them ([features]): grocy would refuse them.
     */
    suspend fun saveField(entity: UserEntity, fieldId: Int?, draft: FieldDraft, features: GrocyFeatures = GrocyFeatures()): Result<Unit> = call { api ->
        val common = mapOf(
            "caption" to JsonPrimitive(draft.caption.trim()),
            "type" to JsonPrimitive(draft.savedType),
            "input_required" to JsonPrimitive(if (draft.required) 1 else 0),
            "show_as_column_in_tables" to JsonPrimitive(if (draft.onCards) 1 else 0),
            "config" to (draft.config()?.let { JsonPrimitive(it) } ?: JsonNull),
        ) + FieldLookup.saved(draft, features.fieldScan, features.fieldLookup) + ItemLabels.savedOnLabel(draft, features.itemLabels) +
            // Only Basil Server knows a log; null makes a Log a plain number again
            (if (!features.fieldLog) emptyMap() else mapOf("log" to (draft.logSetting?.let { JsonObject(mapOf("unit" to JsonPrimitive(it.unit), "step" to JsonPrimitive(it.step))) } ?: JsonNull)))
        if (fieldId != null) {
            api.updateUserfield(fieldId, JsonObject(common)).orThrow()
        } else {
            val name = EntitySetup.fieldName(draft.caption, entity.fields.map { it.name })
            api.createUserfieldRaw(
                JsonObject(
                    mapOf(
                        "entity" to JsonPrimitive(entity.fieldEntity),
                        "name" to JsonPrimitive(name),
                        "sort_number" to JsonPrimitive(EntitySetup.nextSortNumber(entity.fields)),
                    ) + common,
                ),
            ).orThrow()
        }
        Unit
    }

    /** The outside sources in use on Basil Server, to credit in Attributions. */
    suspend fun attributions(): Result<List<com.basil.grocyscanner.ui.Attribution>> = call { api ->
        api.getAttributions().attributions.filter { it.what.isNotBlank() }.map { a ->
            com.basil.grocyscanner.ui.Attribution(
                a.what, a.who, a.license, a.url.takeIf { it.startsWith("https://") }, com.basil.grocyscanner.ui.logoFor(a.id),
            )
        }
    }

    /** The databases a custom field's code can be looked up in (Basil Server). */
    suspend fun lookupSources(): Result<List<FieldLookupSource>> = call { api ->
        api.getLookupSources().sources.filter { it.id.isNotBlank() }.map { s ->
            FieldLookupSource(
                id = s.id,
                name = s.name.ifBlank { s.id },
                code = s.code.ifBlank { "Code" },
                hint = s.hint,
                attributes = s.attributes.filter { it.id.isNotBlank() }.map { LookupAttribute(it.id, it.name.ifBlank { it.id }, it.type) },
            )
        }
    }

    /** [code] looked up in [source]; a failure's message is the server's reason ("No match for ISBN ..."). */
    /** A custom entity's log, of [itemId] or of all its items (Basil Server's field_log). */
    suspend fun fieldLog(entityId: Int, itemId: Int?): Result<com.basil.grocyscanner.domain.model.FieldLogData> = call { api ->
        val dto = api.getFieldLog(entityId, itemId)
        com.basil.grocyscanner.domain.model.FieldLogData(
            people = dto.people.map { com.basil.grocyscanner.domain.model.LogPerson(it.id, it.name) },
            entries = dto.entries.map { it.toEntry() },
            me = dto.me,
            manage = dto.manage,
        )
    }

    /** Logs [amount] on an item's field for [userId]: the entry and the item's new total. */
    suspend fun addFieldLog(fieldId: Int, itemId: Int, userId: Int?, amount: Double): Result<Pair<com.basil.grocyscanner.domain.model.LogEntry, Double>> = call { api ->
        val r = api.addFieldLog(com.basil.grocyscanner.data.remote.FieldLogAddRequest(fieldId, itemId, userId, amount))
        r.entry.toEntry() to r.total
    }

    /** Deletes an entry: the item's new total. */
    suspend fun deleteFieldLog(entryId: Int): Result<Double> = call { api -> api.deleteFieldLog(entryId).total }

    private fun com.basil.grocyscanner.data.remote.FieldLogEntryDto.toEntry() =
        com.basil.grocyscanner.domain.model.LogEntry(id, fieldId, objectId.toIntOrNull() ?: 0, userId, amount, at, note)

    suspend fun lookUp(source: String, code: String): Result<LookupResult> = call { api ->
        val reply = api.lookUpCode(source, code)
        if (!reply.isSuccessful) {
            throw IllegalStateException(
                GrocyClientFactory.extractErrorMessage(reply.text) ?: when (reply.code) {
                    404 -> "No match for $code."
                    else -> "The lookup failed (HTTP ${reply.code})."
                },
            )
        }
        val dto = reply.decode<LookupResultDto>()
        LookupResult(dto.source.ifBlank { source }, dto.code.ifBlank { code }, dto.foundIn, dto.values.mapValues { it.value.orEmpty() },
            dto.attribution?.notice.orEmpty())
    }

    /** A picture a lookup found, from its own site, as a JPEG the way a picture is saved; null when it isn't one. */
    suspend fun downloadPicture(url: String): Result<ByteArray> = call { _ ->
        // Not the server's client: a picture may redirect to another site (the Cover Art Archive does)
        val response = ProductPictureWorker.downloads.get(url)
        if (!response.status.isSuccess()) throw IOException("HTTP ${response.status.value} fetching the picture")
        val bytes = response.bodyAsBytes()
        require(bytes.size <= 10 * 1024 * 1024) { "The picture is too big" }
        requireNotNull(ProductPictureWorker.shrink(bytes)) { "That isn't a picture" }
    }

    /** Deletes a field, and with it each item's value for it. */
    suspend fun deleteField(fieldId: Int): Result<Unit> = call { api -> api.deleteUserfield(fieldId).orThrow(); Unit }

    /** New sort numbers by field id, as [EntitySetup.move] works them out. */
    suspend fun sortFields(numbers: Map<Int, Int>): Result<Unit> = call { api ->
        for ((id, number) in numbers) api.updateUserfield(id, JsonObject(mapOf("sort_number" to JsonPrimitive(number)))).orThrow()
        Unit
    }

    // An icon class of null leaves the entity's icon as it is; "" takes it away. Show on Dashboards goes only
    // when given: to a server that has the setting
    private fun entityBody(
        caption: String,
        description: String?,
        inMenu: Boolean,
        name: String? = null,
        iconClass: String? = null,
        onDashboard: Boolean? = null,
    ) = JsonObject(
        listOfNotNull(
            name?.let { "name" to JsonPrimitive(it) },
            "caption" to JsonPrimitive(caption.trim()),
            "description" to (description?.trim()?.takeIf { it.isNotEmpty() }?.let { JsonPrimitive(it) } ?: JsonNull),
            "show_in_sidebar_menu" to JsonPrimitive(if (inMenu) 1 else 0),
            iconClass?.let { "icon_css_class" to JsonPrimitive(it) },
            onDashboard?.let { "show_on_dashboard" to JsonPrimitive(if (it) 1 else 0) },
        ).toMap(),
    )

    /**
     * [bytes] into Grocy's userfiles; gives the value an image userfield holds for it: the base64
     * stored name, an underscore, the base64 original name, as Grocy's own form saves it. The
     * stored name is picked so its base64 has no "/" or "+", which would break the file's URL.
     */
    private suspend fun uploadUserfile(api: GrocyApi, bytes: ByteArray, extension: String, originalName: String): String {
        val encoder = java.util.Base64.getEncoder()
        fun b64(text: String) = encoder.encodeToString(text.toByteArray(Charsets.UTF_8))
        var storedName: String
        do {
            storedName = "basil-" + java.util.UUID.randomUUID().toString().replace("-", "").take(12) + "." + extension
        } while (b64(storedName).any { it == '/' || it == '+' })
        api.uploadFile("userfiles", b64(storedName), bytes).orThrow()
        return b64(storedName) + "_" + b64(originalName)
    }

    /** Forgets the household's people, so a sync reads them again (someone added on the server). */
    fun forgetPeople() {
        users = null
    }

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
        /**
         * The item whose label holds [code] (Basil Server's item_labels), with its entity; null when
         * none does (404). Shared with the Scan screen, which tries it once no product has the code.
         */
        suspend fun findItemByCode(api: GrocyApi, code: String): FoundItem? {
            val reply = api.getItemByCode(code.trim())
            if (reply.code == 404) return null
            reply.orThrow()
            return (GrocyJson.parseToJsonElement(reply.text) as? JsonObject)?.let(EntityMapper::toFoundItem)
        }

        private const val CHORES_DUE_SOON_SETTING = "chores_due_soon_days"
        private const val DEFAULT_SOON_DAYS = 5

        /** The id in Grocy's /user answer: an object, or a one-item list on some versions. */
        internal fun currentUserId(reply: GrocyReply): Int? {
            val parsed = GrocyJson.parseToJsonElement(reply.text)
            val user = (if (parsed is JsonArray) parsed.firstOrNull() else parsed) as? JsonObject ?: return null
            return user["id"]?.jsonPrimitive?.let { it.intOrNull ?: it.content.toIntOrNull() }
        }

        /** What went wrong, in words: Grocy's own message when it gave one. */
        fun messageOf(e: Throwable): String = when {
            GrocyClientFactory.unreachable(e) -> GrocyClientFactory.UNREACHABLE
            else -> messageOfAnswer(e)
        }

        private fun messageOfAnswer(e: Throwable): String = when (e) {
            is GrocyHttpException -> GrocyClientFactory.extractErrorMessage(e.body)
                ?: "The server said no (HTTP ${e.code})"
            is IOException -> "Couldn't reach the server (${e.localizedMessage ?: "network error"})"
            else -> e.localizedMessage ?: "Something went wrong"
        }
    }
}
