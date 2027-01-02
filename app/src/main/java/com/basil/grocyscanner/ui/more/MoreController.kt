package com.basil.grocyscanner.ui.more

import kotlinx.coroutines.async
import com.basil.grocyscanner.domain.model.RecipeRequest
import com.basil.grocyscanner.data.remote.GrocyFeatures
import com.basil.grocyscanner.domain.model.ListIcons
import com.basil.grocyscanner.data.repository.GrocyHouseholdSource
import com.basil.grocyscanner.domain.model.Chore
import com.basil.grocyscanner.domain.model.ChoreLogEntry
import com.basil.grocyscanner.domain.model.ChorePerson
import com.basil.grocyscanner.domain.model.ChoresView
import com.basil.grocyscanner.domain.model.EntityItem
import com.basil.grocyscanner.domain.model.EntitySetup
import com.basil.grocyscanner.domain.model.EntityNumbering
import com.basil.grocyscanner.domain.model.FieldDraft
import com.basil.grocyscanner.domain.model.FieldProblem
import com.basil.grocyscanner.domain.model.FoundItem
import com.basil.grocyscanner.domain.model.ItemCodeChange
import com.basil.grocyscanner.domain.model.ItemLabels
import com.basil.grocyscanner.domain.model.EntityValues
import com.basil.grocyscanner.domain.model.LookupResult
import com.basil.grocyscanner.domain.model.FieldLookupSource
import com.basil.grocyscanner.domain.model.UserEntity
import com.basil.grocyscanner.domain.model.ChoreSchedule
import com.basil.grocyscanner.domain.model.Recipe
import com.basil.grocyscanner.domain.model.RecipeFilter
import com.basil.grocyscanner.domain.model.RecipeIngredients
import com.basil.grocyscanner.domain.model.RecipeList
import com.basil.grocyscanner.domain.model.RecipeSteps
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import com.basil.grocyscanner.domain.model.EntityScan
import com.basil.grocyscanner.domain.model.EntityScanOutcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.basil.grocyscanner.data.Connectivity
import com.basil.grocyscanner.ui.components.offlineMessage
import java.time.LocalDate
import java.time.LocalDateTime

data class RecipesUiState(
    val recipes: List<Recipe> = emptyList(),
    val loaded: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null,
    val query: String = "",
    val filter: RecipeFilter = RecipeFilter.ALL,
    // Ingredient names of the recipes opened so far, which search looks in too
    val ingredientNames: Map<Int, List<String>> = emptyMap(),
    // The recipe open in its sheet
    val openId: Int? = null,
    val ingredients: RecipeIngredients? = null,
    val ingredientsError: String? = null,
    // Cooking, adding to the list or planning: its buttons wait
    val isBusy: Boolean = false,
    // The open recipe's instructions as steps; null until read
    val steps: List<String>? = null,
    // Cooking mode: the open recipe full screen, one step at a time
    val cooking: Boolean = false,
    // The open recipe's steps in their editor
    val editingSteps: Boolean = false,
    // Basil Server's requests: people ask for recipes, and Requested lists them (requestsOn)
    val requestsOn: Boolean = false,
    val requests: List<RecipeRequest> = emptyList(),
    // On plan: recipes on the meal plan from today on, with the first day each is on (empty with the meal plan off)
    val planned: Map<Int, com.basil.grocyscanner.domain.model.PlannedRecipe> = emptyMap(),
    // A request being sent for this recipe: its button waits
    val requesting: Int? = null,
    // Basil Server's recipe_share: a recipe can have a public link, and its card has Share
    val shareOn: Boolean = false,
    // The open recipe's link, once read (null until then, or without recipe_share)
    val share: com.basil.grocyscanner.domain.model.RecipeShare? = null,
    // Sharing or stopping: Share waits
    val sharing: Boolean = false,
    // The "is shared" dialog, with the link, Send, Copy link and Stop sharing
    val shareOpen: Boolean = false,
    // The address this device reaches the server at, for a link when the server has no Public address
    val serverUrl: String = "",
    // The products to link a text-only ingredient to, once read for the picker
    val productChoices: List<com.basil.grocyscanner.domain.model.ImportProduct>? = null,
) {
    /** The open recipe's whole link, when it's shared and there's an address to give. */
    val shareLink: String? get() = share?.link(serverUrl)
    val shown: List<Recipe> get() = RecipeList.filter(recipes, if (!requestsOn && filter == RecipeFilter.REQUESTED) RecipeFilter.ALL else filter, query, ingredientNames, requests)
    val open: Recipe? get() = openId?.let { id -> recipes.firstOrNull { it.id == id } }
    fun requestOf(id: Int): RecipeRequest? = requests.firstOrNull { it.recipeId == id }
}

/** Dashboards (Basil Server): the period picked and the figures for it, once read. */
data class DashboardUiState(
    val days: Int = com.basil.grocyscanner.domain.model.Dashboards.DEFAULT_DAYS,
    // The last figures read; shown only for the period they're of
    val board: com.basil.grocyscanner.domain.model.Dashboard? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    // With more than one dashboard (stock, and each custom entity shown on Dashboards), the one picked:
    // its key, "stock" or "entity:<id>"; null for the first
    val section: String? = null,
    // Gemini's insights (Basil Server's dashboard_insights) are shown: the server offers them and AI is on
    val insightsOn: Boolean = false,
    // What Gemini made of each section and period asked about, by Dashboards.insightsKey
    val insights: Map<String, DashboardInsightsState> = emptyMap(),
) {
    val shown: com.basil.grocyscanner.domain.model.Dashboard? get() = board?.takeIf { it.days == days }

    /** The key of the section on screen: the one picked, or the first (the only one, with one). */
    val shownSection: String?
        get() = shown?.sections?.let { all -> all.firstOrNull { it.key == section } ?: all.firstOrNull() }?.key

    /** The Insights card's state for the section and period on screen; null where it doesn't show. */
    val shownInsights: DashboardInsightsState?
        get() = if (!insightsOn) null else shownSection?.let { insights[com.basil.grocyscanner.domain.model.Dashboards.insightsKey(it, days)] ?: DashboardInsightsState(isLoading = true) }
}

/** One section's Insights card: loading, Gemini's lines, or what went wrong (the server's words). */
data class DashboardInsightsState(
    val insights: com.basil.grocyscanner.domain.model.DashboardInsights? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
)

/**
 * Activity's timeline (Basil Server 0.8.32): what's happened across the household, newest first, from the
 * sources picked at the top ([chosen], this device's; none for all). [reviewing] shows To review instead.
 */
data class ActivityUiState(
    val sources: List<com.basil.grocyscanner.domain.model.ActivitySource> = emptyList(),
    val items: List<com.basil.grocyscanner.domain.model.ActivityEntry> = emptyList(),
    val next: String? = null,
    val loaded: Boolean = false,
    val isLoading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val chosen: List<String> = emptyList(),
    val reviewing: Boolean = false,
    // activity_filters_2: who, which device and when, kept on this device; and the search, this visit's only
    val filters: com.basil.grocyscanner.domain.model.ActivityFilters = com.basil.grocyscanner.domain.model.ActivityFilters(),
    val query: String = "",
    // What the page shown was asked for, so Show older asks the same
    val asked: com.basil.grocyscanner.domain.model.ActivityQuery = com.basil.grocyscanner.domain.model.ActivityQuery(),
    // Who and which devices can be picked, as the server last said
    val people: List<com.basil.grocyscanner.domain.model.ActivityPerson> = emptyList(),
    val devices: List<String> = emptyList(),
) {
    /** The sources picked that this user may still see; none is all of them. */
    val picked: List<String> get() = com.basil.grocyscanner.domain.model.Activity.picked(chosen, sources)
}

/**
 * To review (Basil Server): the products waiting to be looked over, the ones ticked to dismiss,
 * and the fix open on one of them. [count] is how many are waiting, for the menu, read even when the list isn't.
 */
data class RecentUiState(
    val items: List<com.basil.grocyscanner.domain.model.RecentProduct> = emptyList(),
    val loaded: Boolean = false,
    val count: Int = 0,
    val picked: Set<Int> = emptySet(),
    val fix: com.basil.grocyscanner.domain.model.RecentFix? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    val serverUrl: String = "",
)

data class ChoresUiState(
    val chores: List<Chore> = emptyList(),
    val loaded: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null,
    val soonDays: Int = 5,
    val myUserId: Int? = null,
    // Grocy's users, for By person
    val people: List<ChorePerson> = emptyList(),
    // By due date, By person, or Mine: just the chores whose turn is yours
    val view: ChoresView = ChoresView.DUE,
    // The chore open in its sheet, and its latest times done
    val openId: Int? = null,
    val log: List<ChoreLogEntry>? = null,
    val isBusy: Boolean = false,
) {
    val open: Chore? get() = openId?.let { id -> chores.firstOrNull { it.id == id } }

    // Someone's turn is tracked for some chore: By person and Mine make sense
    val hasAssignments: Boolean get() = chores.any { it.assigneeId != null }

    fun dueNow(now: LocalDateTime = LocalDateTime.now()): Int = ChoreSchedule.dueNowCount(chores, now, soonDays)
}

data class EntitiesUiState(
    // Grocy's custom entities, each a page under More
    val entities: List<UserEntity> = emptyList(),
    // Items by entity id, once read
    val items: Map<Int, List<EntityItem>> = emptyMap(),
    val loadingItems: Set<Int> = emptySet(),
    val error: String? = null,
    val query: String = "",
    // The code last scanned into the search, while it's still there: when nothing has it, the
    // screen offers to add an item with it
    val scannedCode: String? = null,
    // The item being added (id null) or changed, in its sheet
    val editing: EntityEdit? = null,
    val isSaving: Boolean = false,
    // For the items' pictures
    val serverUrl: String = "",
    // An entity being added or changed, with its fields, in its sheet
    val setup: EntitySetupOpen? = null,
    // One of its fields, in its dialog
    val field: FieldOpen? = null,
    // A change to an entity or its fields is being saved
    val isSettingUp: Boolean = false,
    // A page for the shell to go to, once: a new entity's, or More's list when one is deleted
    val navigate: EntityNavigation? = null,
    // The databases a field's code can be looked up in (Basil Server), once read; null before
    val lookupSources: List<FieldLookupSource>? = null,
    // The open item's label is being printed (Basil Server's item_labels)
    val isPrinting: Boolean = false,
) {
    fun entity(id: Int?): UserEntity? = id?.let { entities.firstOrNull { e -> e.id == it } }

    /** An item as last read, with its label code. */
    fun item(entityId: Int, itemId: Int?): EntityItem? = itemId?.let { id -> items[entityId]?.firstOrNull { it.id == id } }
}

/** The entity sheet: a new entity when [entityId] is null. */
data class EntitySetupOpen(val entityId: Int?)

/** The field dialog: a new field of [entityId] when [fieldId] is null, and what stopped its last save. */
data class FieldOpen(val entityId: Int, val fieldId: Int?, val error: FieldProblem? = null)

/**
 * Go to entity [to]'s page, or More's list when null; with [from], only from that entity's page.
 * [toMore] switches to the More tab first: an item a scan found, from Scan.
 */
data class EntityNavigation(val to: Int?, val from: Int? = null, val toMore: Boolean = false)

/**
 * An item of [entityId] open in its sheet: [itemId] null for a new one, and its values as first read.
 * [lookUp] names a field whose code is looked up as the sheet opens: a new item added from a scan.
 */
data class EntityEdit(val entityId: Int, val itemId: Int?, val values: Map<String, String>, val lookUp: String? = null)

/** A chore just done or skipped, which the snackbar offers to undo. */
data class ChoreUndo(val logId: Int, val choreId: Int, val message: String)

/**
 * Recipes and Chores, the pages under More: their state and what they do in Grocy. Messages go
 * to the app's snackbar through [message]; [onStockChanged] re-reads stock and the shopping list
 * after something changes them.
 */
class MoreController(
    private val scope: CoroutineScope,
    private val source: GrocyHouseholdSource,
    private val message: (String) -> Unit,
    private val onStockChanged: () -> Unit,
) {
    /** Offline: says [what] needs a connection, and the caller stops before asking the server. */
    private fun needsServer(what: String): Boolean {
        if (Connectivity.isOnline) return false
        message(offlineMessage(what))
        return true
    }

    private val _features = MutableStateFlow(GrocyFeatures())
    val features: StateFlow<GrocyFeatures> = _features.asStateFlow()

    private val _recipes = MutableStateFlow(RecipesUiState())
    val recipes: StateFlow<RecipesUiState> = _recipes.asStateFlow()

    private val _chores = MutableStateFlow(ChoresUiState())
    val chores: StateFlow<ChoresUiState> = _chores.asStateFlow()

    private val _choreUndo = MutableStateFlow<ChoreUndo?>(null)
    val choreUndo: StateFlow<ChoreUndo?> = _choreUndo.asStateFlow()

    private val _dashboard = MutableStateFlow(DashboardUiState())
    val dashboard: StateFlow<DashboardUiState> = _dashboard.asStateFlow()

    private val _recent = MutableStateFlow(RecentUiState())
    val recent: StateFlow<RecentUiState> = _recent.asStateFlow()

    private val _activity = MutableStateFlow(ActivityUiState())
    val activity: StateFlow<ActivityUiState> = _activity.asStateFlow()

    private val _entities = MutableStateFlow(EntitiesUiState())
    val entities: StateFlow<EntitiesUiState> = _entities.asStateFlow()

    // The first load() is done: features and entities are what the server says, not defaults
    private val _loaded = MutableStateFlow(false)
    // The menu is known: from the device's copy, the server, or after a few seconds of neither.
    // Until then the tab bar holds its items back, so it fills in once instead of shifting.
    private val _menuReady = MutableStateFlow(false)
    val menuReady: StateFlow<Boolean> = _menuReady.asStateFlow()
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private var recipesJob: Job? = null
    private var choresJob: Job? = null
    private var dashboardJob: Job? = null

    // Read from the server this run: the cached menu no longer applies to them
    @Volatile private var featuresRead = false
    @Volatile private var entitiesRead = false

    init {
        // The menu as it was last time (GrocyCache), so the tab bar starts where it was and doesn't
        // shift once the server answers. What the server has already sent wins.
        scope.launch {
            val (features, entities) = source.cachedMenu()
            if (features != null && !featuresRead) _features.value = features
            if (entities != null && !entitiesRead) _entities.update { if (it.entities.isEmpty()) it.copy(entities = entities, serverUrl = source.serverUrl()) else it }
            if (features != null && entities != null) {
                _loaded.value = true
                _menuReady.value = true
            }
        }
        // No copy and a slow server: show the menu as it stands rather than none
        scope.launch {
            kotlinx.coroutines.delay(3_000)
            _menuReady.value = true
        }
        // Chores' view as kept (and synced from Basil Server, which may change it)
        scope.launch { source.choresView().collect { view -> _chores.update { it.copy(view = view) } } }
        // Activity's sources as this device keeps them
        scope.launch { source.activitySources().collect { chosen -> _activity.update { it.copy(chosen = com.basil.grocyscanner.domain.model.Activity.saved(chosen)) } } }
        // and its who, which device and when
        scope.launch { source.activityFilters().collect { filters -> _activity.update { it.copy(filters = filters) } } }
    }

    /** Grocy's feature flags, and what's due among the chores for the More tab's badge. */
    // The household's pantry staples (Basil Server's pantry_staples); the default until read, and on grocy
    private val _staples = MutableStateFlow(com.basil.grocyscanner.domain.model.PantryStaples())
    val staples: StateFlow<com.basil.grocyscanner.domain.model.PantryStaples> = _staples.asStateFlow()
    private var staplesRead = false

    /** Reads the household's pantry staples, for meal ideas and recipe import to show and use. */
    fun loadStaples() {
        if (!_features.value.pantryStaples) return
        scope.launch { source.pantryStaples().onSuccess { staplesRead = true; _staples.value = it } }
    }

    /** What Gemini is told is always at hand: the household's list, read now if it hasn't been. */
    suspend fun stapleNames(): List<String> {
        if (!_features.value.pantryStaples) return com.basil.grocyscanner.domain.model.Staples.DEFAULT
        if (!staplesRead) source.pantryStaples().onSuccess { staplesRead = true; _staples.value = it }
        return _staples.value.staples
    }

    /** Saves the list (Edit on Recipes); shown at once, and put back if it fails. */
    fun setStaples(list: List<String>) {
        val before = _staples.value
        _staples.value = before.copy(staples = list)
        scope.launch {
            source.savePantryStaples(list)
                .onSuccess { _staples.value = it }
                .onFailure { e -> _staples.value = before; message("Couldn't save the staples: ${e.message ?: "Error"}") }
        }
    }

    fun load() {
        scope.launch {
            source.features().onSuccess {
                featuresRead = true
                _features.value = it
            }
            if (_features.value.chores) loadChores() else _chores.value = ChoresUiState()
            if (_features.value.recentPage) loadRecentCount() else _recent.value = RecentUiState()
            loadEntities()
            _loaded.value = true
            _menuReady.value = true
        }
    }

    // ------------------------------------------------------------------ Activity

    private var activityJob: Job? = null

    /**
     * What Activity shows: the timeline from the sources picked, or To review while it's open (and alone,
     * on a server before 0.8.32). [announce] says so once it's in (a pull to refresh).
     */
    fun loadActivity(announce: Boolean = false) {
        if (!_features.value.activityFeed || _activity.value.reviewing) {
            loadRecent(announce)
            return
        }
        activityJob?.cancel()
        _activity.update { it.copy(isLoading = true, error = null) }
        activityJob = scope.launch {
            val chosen = com.basil.grocyscanner.domain.model.Activity.saved(source.activitySources().first())
            // Who, which device, when and the search, where the server can filter by them (activity_filters_2)
            val filters = source.activityFilters().first()
            val asked = com.basil.grocyscanner.domain.model.Activity.query(chosen, filters, _activity.value.query, _features.value.activityFilters2)
            source.activity(asked)
                .onSuccess { page ->
                    _activity.update {
                        it.copy(
                            sources = com.basil.grocyscanner.domain.model.Activity.chipSources(page.sources),
                            items = page.items,
                            next = page.next,
                            loaded = true,
                            isLoading = false,
                            loadingMore = false,
                            chosen = chosen,
                            filters = filters,
                            asked = asked,
                            people = page.people,
                            devices = page.devices,
                        )
                    }
                    page.waiting?.let { n -> _recent.update { it.copy(count = n) } }
                    if (announce) message("Activity synced")
                    // A filter that matched nothing in the newest entries looks further back once on its own
                    if (com.basil.grocyscanner.domain.model.Activity.followOn(page.items.isEmpty(), page.next)) loadOlderActivity()
                }
                .onFailure { e -> _activity.update { it.copy(isLoading = false, error = e.message ?: "Couldn't load Activity.") } }
        }
    }

    /** The page before the oldest shown (Show older). */
    fun loadOlderActivity() {
        val before = _activity.value
        val next = before.next ?: return
        if (before.loadingMore || needsServer("Showing older activity")) return
        _activity.update { it.copy(loadingMore = true) }
        scope.launch {
            source.activity(before.asked, next)
                .onSuccess { page ->
                    _activity.update { s ->
                        // A reload since then (another filter, say) wins over this page
                        if (s.next != next) s.copy(loadingMore = false) else s.copy(items = s.items + page.items, next = page.next, loadingMore = false)
                    }
                }
                .onFailure { e ->
                    _activity.update { it.copy(loadingMore = false) }
                    message(e.message ?: "Couldn't load older activity.")
                }
        }
    }

    /** Opening Activity: a new visit starts with an empty search, then loads. */
    fun openActivity() {
        activityTyping?.cancel()
        _activity.update { it.copy(query = "") }
        loadActivity()
    }

    /** Module's dialog shown: the modules ticked (every one is all of them), kept on this device. */
    fun setActivityModules(ticked: List<String>) {
        val chosen = com.basil.grocyscanner.domain.model.Activity.modules(ticked, _activity.value.sources)
        _activity.update { it.copy(chosen = chosen, reviewing = false) }
        scope.launch {
            source.setActivitySources(chosen)
            loadActivity()
        }
    }

    /** Who's, Device's or When's dialog shown: kept on this device. */
    fun setActivityFilters(filters: com.basil.grocyscanner.domain.model.ActivityFilters) {
        _activity.update { it.copy(filters = filters, reviewing = false) }
        scope.launch {
            source.setActivityFilters(filters)
            loadActivity()
        }
    }

    /** Clear: every filter and the search off. */
    fun clearActivityFilters() {
        activityTyping?.cancel()
        val none = com.basil.grocyscanner.domain.model.ActivityFilters()
        _activity.update { it.copy(chosen = emptyList(), filters = none, query = "", reviewing = false) }
        scope.launch {
            source.setActivitySources(emptyList())
            source.setActivityFilters(none)
            loadActivity()
        }
    }

    private var activityTyping: Job? = null

    /** The search box: a new feed from the top once typing pauses. */
    fun setActivityQuery(query: String) {
        if (_activity.value.query == query) return
        _activity.update { it.copy(query = query) }
        activityTyping?.cancel()
        activityTyping = scope.launch {
            delay(350)
            loadActivity()
        }
    }

    /** To review's chip: the new products in place of the timeline, or back. */
    fun toggleNeedsALook() {
        val reviewing = !_activity.value.reviewing
        _activity.update { it.copy(reviewing = reviewing) }
        if (reviewing) loadRecent() else if (!_activity.value.loaded) loadActivity()
    }

    // The products looked over no longer need a look on the timeline either
    private fun lookedOver(ids: Collection<Int>) = _activity.update { s ->
        s.copy(items = s.items.map { e -> if (e.needsReview && e.productId in ids) e.copy(needsReview = false) else e })
    }

    // ------------------------------------------------------------------ To review

    private var recentJob: Job? = null

    /** How many products are waiting, for the menu's badge. */
    private suspend fun loadRecentCount() {
        source.recentCount().onSuccess { n -> _recent.update { it.copy(count = n) } }
    }

    /** The products waiting to be looked over; [announce] says so once they're in (a pull to refresh). */
    fun loadRecent(announce: Boolean = false) {
        recentJob?.cancel()
        _recent.update { it.copy(isLoading = true, error = null) }
        recentJob = scope.launch {
            val url = source.serverUrl()
            source.recentProducts()
                .onSuccess { (items, count) ->
                    val ids = items.map { it.id }.toSet()
                    _recent.update { s ->
                        s.copy(items = items, count = count, loaded = true, isLoading = false, serverUrl = url,
                            picked = s.picked intersect ids, fix = s.fix?.takeIf { it.productId in ids })
                    }
                    if (announce) message("Activity synced")
                }
                .onFailure { e -> _recent.update { it.copy(isLoading = false, error = e.message ?: "Couldn't load the new products.") } }
        }
    }

    fun toggleRecentPick(id: Int) = _recent.update { s -> s.copy(picked = if (id in s.picked) s.picked - id else s.picked + id) }

    fun toggleRecentPickAll() = _recent.update { s ->
        s.copy(picked = if (s.picked.size == s.items.size) emptySet() else s.items.map { it.id }.toSet())
    }

    fun openRecentFix(id: Int) = _recent.update { s ->
        s.copy(fix = s.items.firstOrNull { it.id == id }?.let(com.basil.grocyscanner.domain.model.RecentlyAdded::startFix))
    }

    fun editRecentFix(change: (com.basil.grocyscanner.domain.model.RecentFix) -> com.basil.grocyscanner.domain.model.RecentFix) =
        _recent.update { s -> s.copy(fix = s.fix?.let(change)) }

    fun closeRecentFix() = _recent.update { it.copy(fix = null) }

    /** To review's Share with Open Food Facts, through Basil Server (feature "off_contribute"). */
    val offShare: OffShareActions = object : OffShareActions {
        override suspend fun preview(productId: Int) = source.offPreview(productId)
        override suspend fun send(productId: Int, send: com.basil.grocyscanner.domain.model.OffSend) = source.offSend(productId, send)
        override suspend fun decline(productId: Int, barcode: String) = source.offDecline(productId, barcode)
        override suspend fun picture(fileName: String) = source.productPicture(fileName)
    }

    /**
     * Takes [ids] off the list at once and tells the server, for everyone; puts them back if it refuses.
     * The ones on screen only: one made since the list was read still waits to be seen.
     */
    fun markRecentFine(ids: List<Int>) {
        if (ids.isEmpty() || needsServer("Marking products fine")) return
        val before = _recent.value
        val said = com.basil.grocyscanner.domain.model.RecentlyAdded.fineText(ids, before.items)
        _recent.update { s ->
            val left = s.items.filter { it.id !in ids }
            s.copy(items = left, count = (s.count - (s.items.size - left.size)).coerceAtLeast(0), picked = s.picked - ids.toSet(),
                fix = s.fix?.takeIf { it.productId !in ids })
        }
        scope.launch {
            source.markReviewed(ids)
                .onSuccess { n ->
                    _recent.update { it.copy(count = maxOf(n, it.items.size)) }
                    lookedOver(ids)
                    message(said)
                }
                .onFailure { e ->
                    _recent.value = before
                    message("Couldn't save: ${e.message}")
                }
        }
    }

    /** Delete's warning for a product on To review: what goes with it, starting with what's in stock. */
    suspend fun recentDeleteWarning(product: com.basil.grocyscanner.domain.model.RecentProduct): String =
        (source.deleteImpact(product.id).getOrNull() ?: com.basil.grocyscanner.domain.model.DeleteImpact()).warning(product.name)

    /** To review's Delete: deletes the product, taking it off the list at once; puts it back if the server refuses. */
    fun deleteRecent(id: Int) {
        if (needsServer("Deleting a product")) return
        val before = _recent.value
        val product = before.items.firstOrNull { it.id == id } ?: return
        _recent.update { s ->
            s.copy(items = s.items.filter { it.id != id }, count = (s.count - 1).coerceAtLeast(0), picked = s.picked - id,
                fix = s.fix?.takeIf { it.productId != id })
        }
        scope.launch {
            source.deleteProduct(id)
                .onSuccess {
                    lookedOver(listOf(id))
                    message("Deleted ${product.name}")
                    onStockChanged()
                }
                .onFailure { e ->
                    _recent.value = before
                    message(e.message ?: "Couldn't delete ${product.name}")
                }
        }
    }

    /** Saves the open fix (what changed, and a new picture), which also takes the product off the list. */
    fun saveRecentFix() {
        val before = _recent.value
        val fix = before.fix ?: return
        val product = before.items.firstOrNull { it.id == fix.productId } ?: return
        val changes = com.basil.grocyscanner.domain.model.RecentlyAdded.changes(product, fix)
        if (changes == null) {
            message("Give it a name")
            return
        }
        if (needsServer("Saving a fix")) return
        _recent.update { s ->
            s.copy(items = s.items.filter { it.id != product.id }, count = (s.count - 1).coerceAtLeast(0), picked = s.picked - product.id, fix = null)
        }
        scope.launch {
            source.fixRecentProduct(product.id, changes, fix.picture)
                .onSuccess { n ->
                    _recent.update { it.copy(count = maxOf(n, it.items.size)) }
                    lookedOver(listOf(product.id))
                    message("Saved ${fix.name.trim()}")
                    // Stock shows the fix too
                    if (changes.isNotEmpty() || fix.picture != null) onStockChanged()
                }
                .onFailure { e ->
                    _recent.value = before
                    message("Couldn't save: ${e.message}")
                }
        }
    }

    // ------------------------------------------------------------------ dashboards

    /** The figures for the period picked; [announce] says so once they're in (a pull to refresh). */
    fun loadDashboard(announce: Boolean = false) {
        dashboardJob?.cancel()
        val days = _dashboard.value.days
        _dashboard.update { it.copy(isLoading = true, error = null) }
        dashboardJob = scope.launch {
            source.dashboard(days)
                .onSuccess { board ->
                    _dashboard.update { it.copy(board = board, isLoading = false) }
                    if (announce) message("Dashboards synced")
                    loadDashboardInsights()
                }
                .onFailure { e -> _dashboard.update { it.copy(isLoading = false, error = e.message ?: "Couldn't load the figures.") } }
        }
    }

    /** Shows the dashboard with [key] ("stock" or "entity:<id>"), when there's more than one. */
    fun setDashboardSection(key: String) {
        _dashboard.update { it.copy(section = key) }
        loadDashboardInsights()
    }

    /**
     * Whether Gemini's insights show: the server's dashboard_insights and Gemini AI on in settings (which
     * takes in the admin's AI allowed). Turned on, the section on screen's insights are read.
     */
    fun setDashboardInsightsOn(aiOn: Boolean) {
        val on = com.basil.grocyscanner.domain.model.Dashboards.insightsShown(_features.value.dashboardInsights, aiOn)
        if (on == _dashboard.value.insightsOn) return
        _dashboard.update { it.copy(insightsOn = on) }
        loadDashboardInsights()
    }

    /**
     * Gemini's insights on the section and period on screen, after the figures: kept in memory, so each
     * is asked for once unless [refresh] asks the server for new ones.
     */
    fun loadDashboardInsights(refresh: Boolean = false) {
        val state = _dashboard.value
        if (!state.insightsOn) return
        val section = state.shownSection ?: return
        val days = state.days
        val key = com.basil.grocyscanner.domain.model.Dashboards.insightsKey(section, days)
        val had = state.insights[key]
        if (had?.isLoading == true || (!refresh && had != null && had.error == null)) return
        _dashboard.update { it.copy(insights = it.insights + (key to DashboardInsightsState(insights = had?.insights, isLoading = true))) }
        scope.launch {
            source.dashboardInsights(section, days, refresh)
                .onSuccess { got -> _dashboard.update { it.copy(insights = it.insights + (key to DashboardInsightsState(insights = got))) } }
                .onFailure { e ->
                    _dashboard.update { it.copy(insights = it.insights + (key to DashboardInsightsState(error = e.message ?: "Couldn't load the insights."))) }
                }
        }
    }

    fun setDashboardDays(days: Int) {
        if (days == _dashboard.value.days) return
        _dashboard.update { it.copy(days = days) }
        loadDashboard()
    }

    // ------------------------------------------------------------------ recipes

    fun loadRecipes(announce: Boolean = false) {
        recipesJob?.cancel()
        _recipes.update { it.copy(isLoading = true, error = null) }
        recipesJob = scope.launch {
            val requestsOn = _features.value.recipeRequests
            val requests = if (requestsOn) async { source.recipeRequests().getOrNull() } else null
            val planOn = _features.value.mealPlan
            val planned = if (planOn) async { source.plannedRecipes(LocalDate.now()).getOrNull() } else null
            val shareOn = _features.value.recipeShare
            val serverUrl = source.serverUrl()
            source.recipes(_features.value.recipeAmountChecks)
                .onSuccess { list ->
                    val asked = requests?.await()
                    val onPlan = if (planOn) planned?.await() else emptyMap()
                    _recipes.update {
                        it.copy(recipes = list, loaded = true, isLoading = false, requestsOn = requestsOn, requests = asked ?: it.requests, planned = onPlan ?: it.planned,
                            shareOn = shareOn, serverUrl = serverUrl)
                    }
                    if (announce) message("Recipes synced")
                }
                .onFailure { e -> _recipes.update { it.copy(isLoading = false, error = e.message ?: "Couldn't load the recipes.") } }
        }
    }

    fun setRecipeQuery(query: String) = _recipes.update { it.copy(query = query) }

    fun setRecipeFilter(filter: RecipeFilter) = _recipes.update { it.copy(filter = filter) }

    /** The recipe requests again, as they stand on the server (marking a meal done clears its recipe's). */
    fun refreshRequests() {
        if (!_recipes.value.requestsOn) return
        scope.launch { source.recipeRequests().getOrNull()?.let { all -> _recipes.update { it.copy(requests = all) } } }
    }

    /** Asks for recipe [id] to be made, once, or takes this user's request back: it stays until marked done on the plan. */
    fun toggleRequest(id: Int) {
        if (_recipes.value.requesting != null) return
        if (needsServer("Requesting a recipe")) return
        val on = _recipes.value.requestOf(id)?.mine != true
        _recipes.update { it.copy(requesting = id) }
        scope.launch {
            source.setRecipeRequest(id, on)
                .onSuccess { q ->
                    // The whole list again, for its order; failing that, this one in place
                    val all = source.recipeRequests().getOrNull()
                    _recipes.update { s ->
                        s.copy(requests = all ?: (s.requests.filter { it.recipeId != id } + listOfNotNull(q.takeIf { it.count > 0 })), requesting = null)
                    }
                    message(if (!on) "Request taken back" else if (q.count > 1) "Requested, with ${q.count - 1} other${if (q.count == 2) "" else "s"}" else "Requested")
                }
                .onFailure { e ->
                    _recipes.update { it.copy(requesting = null) }
                    message("Couldn't ${if (on) "request" else "take back"} it: ${e.message ?: "Error"}")
                }
        }
    }

    fun openRecipe(id: Int) {
        _recipes.update { it.copy(openId = id, ingredients = null, ingredientsError = null, steps = null, cooking = false, editingSteps = false, share = null, shareOpen = false) }
        loadIngredients(id)
        loadSteps(id)
        loadShare(id)
    }

    // ------------------------------------------------------------------ sharing (Basil Server's recipe_share)

    private fun loadShare(id: Int) {
        if (!_recipes.value.shareOn) return
        scope.launch {
            source.recipeShare(id).onSuccess { s -> _recipes.update { if (it.openId == id) it.copy(share = s) else it } }
        }
    }

    /**
     * Share on a recipe's card, as on Basil Web: an unshared recipe gets its public link, and [send] opens the
     * share sheet with it; a shared one (or one with no address to give) opens the dialog with the link, Send,
     * Copy link and Stop sharing.
     */
    fun shareRecipe(id: Int, send: (name: String, link: String) -> Unit) {
        val state = _recipes.value
        if (state.sharing || state.openId != id) return
        if (state.share?.shared == true) {
            _recipes.update { it.copy(shareOpen = true) }
            return
        }
        if (needsServer("Sharing a recipe")) return
        _recipes.update { it.copy(sharing = true) }
        scope.launch {
            source.setRecipeShare(id, true)
                .onSuccess { s ->
                    _recipes.update { if (it.openId == id) it.copy(share = s, sharing = false) else it.copy(sharing = false) }
                    val now = _recipes.value
                    val link = s.link(now.serverUrl)
                    val name = now.recipes.firstOrNull { it.id == id }?.name.orEmpty()
                    if (link != null && now.openId == id) {
                        message("Shared. Anyone with the link can see the recipe.")
                        send(name, link)
                    } else if (now.openId == id) _recipes.update { it.copy(shareOpen = true) }
                }
                .onFailure { e ->
                    _recipes.update { it.copy(sharing = false) }
                    message("Couldn't share it: ${e.message ?: "Error"}")
                }
        }
    }

    fun closeShare() = _recipes.update { it.copy(shareOpen = false) }

    fun linkCopied() = message("Link copied")

    /** Stop sharing: the link stops working for anyone who has it, and sharing again makes a new one. */
    fun stopSharing(id: Int) {
        if (_recipes.value.sharing) return
        if (needsServer("Stopping sharing")) return
        _recipes.update { it.copy(sharing = true, shareOpen = false) }
        scope.launch {
            source.setRecipeShare(id, false)
                .onSuccess { s ->
                    _recipes.update { if (it.openId == id) it.copy(share = s, sharing = false) else it.copy(sharing = false) }
                    message("Stopped sharing: the link no longer works")
                }
                .onFailure { e ->
                    _recipes.update { it.copy(sharing = false) }
                    message("Couldn't stop sharing: ${e.message ?: "Error"}")
                }
        }
    }

    /**
     * Basil Web's Manual entry: a new recipe called [name], opened, where its steps can be added (its
     * ingredients are added in Basil Web).
     */
    fun createRecipe(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return message("Give it a name.")
        if (needsServer("Adding a recipe")) return
        if (_recipes.value.recipes.any { it.name.equals(clean, ignoreCase = true) }) return message("There's already a recipe called $clean.")
        scope.launch {
            source.createRecipe(clean)
                .onSuccess { id ->
                    source.recipes(_features.value.recipeAmountChecks).onSuccess { list -> _recipes.update { it.copy(recipes = list, loaded = true) } }
                    openRecipe(id)
                    message("Added $clean")
                }
                .onFailure { e -> message("Couldn't add the recipe: ${e.message ?: "Error"}") }
        }
    }

    fun closeRecipe() = _recipes.update {
        it.copy(openId = null, ingredients = null, ingredientsError = null, steps = null, cooking = false, editingSteps = false, share = null, shareOpen = false)
    }

    private fun loadSteps(id: Int) {
        val recipe = _recipes.value.recipes.firstOrNull { it.id == id } ?: return
        scope.launch {
            val steps = source.steps(recipe, _features.value.recipeSteps).getOrElse { RecipeSteps.split(recipe.description) }
            _recipes.update { if (it.openId == id) it.copy(steps = steps) else it }
        }
    }

    /** Cooking mode for the open recipe, or out of it. */
    fun setCooking(on: Boolean) = _recipes.update { it.copy(cooking = on && !it.steps.isNullOrEmpty()) }

    fun setEditingSteps(on: Boolean) = _recipes.update { it.copy(editingSteps = on) }

    /** Saves the open recipe's steps (Basil Server keeps them; on Grocy, its description). */
    fun saveSteps(id: Int, steps: List<String>) {
        if (needsServer("Saving the steps")) return
        val recipe = _recipes.value.recipes.firstOrNull { it.id == id } ?: return
        val clean = RecipeSteps.clean(steps)
        busyRecipe {
            source.saveSteps(id, clean, _features.value.recipeSteps)
                .onSuccess {
                    _recipes.update { state ->
                        state.copy(
                            steps = if (state.openId == id) clean else state.steps,
                            editingSteps = false,
                            recipes = state.recipes.map { if (it.id == id) it.copy(description = RecipeSteps.render(clean), instructions = clean.joinToString("\n")) else it },
                        )
                    }
                    message("Saved the steps of ${recipe.name}")
                }
                .onFailure { e -> message("Couldn't save the steps: ${e.message}") }
        }
    }

    private fun loadIngredients(id: Int) {
        scope.launch {
            source.ingredients(id, _features.value.recipeAmountChecks, _features.value.recipeTextIngredients)
                .onSuccess { ingredients ->
                    _recipes.update { state ->
                        val names = state.ingredientNames + (id to ingredients.all.map { it.name })
                        if (state.openId == id) state.copy(ingredients = ingredients, ingredientNames = names) else state.copy(ingredientNames = names)
                    }
                }
                .onFailure { e -> _recipes.update { if (it.openId == id) it.copy(ingredientsError = e.message) else it } }
        }
    }

    /** Fewer or more servings: Grocy scales the ingredients, cooking and missing ones to them. */
    fun changeServings(id: Int, by: Int) {
        val recipe = _recipes.value.recipes.firstOrNull { it.id == id } ?: return
        val next = (recipe.servings + by).coerceAtLeast(1.0)
        if (next == recipe.servings) return
        _recipes.update { state -> state.copy(recipes = state.recipes.map { if (it.id == id) it.copy(servings = next) else it }) }
        scope.launch {
            source.setServings(id, next).onFailure { e -> message("Couldn't change the servings: ${e.message}") }
            refreshAfterChange(id)
        }
    }

    fun cook(id: Int) {
        if (needsServer("Cooking a recipe")) return
        val recipe = _recipes.value.recipes.firstOrNull { it.id == id } ?: return
        busyRecipe {
            source.cook(id)
                .onSuccess {
                    message("Cooked ${recipe.name}: its ingredients came out of stock")
                    onStockChanged()
                }
                .onFailure { e ->
                    val reason = e.message.orEmpty()
                    message(
                        if (Regex("not enough|amount", RegexOption.IGNORE_CASE).containsMatchIn(reason)) {
                            "Couldn't cook ${recipe.name}: not enough in stock. $reason"
                        } else {
                            "Couldn't cook ${recipe.name}: $reason"
                        },
                    )
                }
            refreshAfterChange(id)
        }
    }

    fun addMissingToShoppingList(id: Int) {
        if (needsServer("Adding to the shopping list")) return
        val recipe = _recipes.value.recipes.firstOrNull { it.id == id } ?: return
        busyRecipe {
            source.addMissingToShoppingList(id)
                .onSuccess {
                    message("Added what ${recipe.name} is missing to the shopping list")
                    onStockChanged()
                }
                .onFailure { e -> message("Couldn't add to the shopping list: ${e.message}") }
            refreshAfterChange(id)
        }
    }

    fun planRecipe(id: Int, day: LocalDate, sectionId: Int?, whenText: String, onPlanned: () -> Unit) {
        if (needsServer("Changing the meal plan")) return
        val recipe = _recipes.value.recipes.firstOrNull { it.id == id } ?: return
        busyRecipe {
            source.planRecipe(id, day, sectionId, recipe.servings)
                .onSuccess {
                    message("Planned ${recipe.name} for $whenText")
                    // Its chip at once: the first day it's on from today
                    if (day >= LocalDate.now()) _recipes.update { s ->
                        val had = s.planned[id]
                        if (had != null && had.day <= day) s
                        else s.copy(planned = s.planned + (id to com.basil.grocyscanner.domain.model.PlannedRecipe(day, sectionId?.takeIf { it > 0 })))
                    }
                    onPlanned()
                }
                .onFailure { e -> message("Couldn't plan ${recipe.name}: ${e.message}") }
        }
    }

    private fun busyRecipe(block: suspend () -> Unit) {
        if (_recipes.value.isBusy) return
        _recipes.update { it.copy(isBusy = true) }
        scope.launch {
            try {
                block()
            } finally {
                _recipes.update { it.copy(isBusy = false) }
            }
        }
    }

    // Readiness and ingredients follow stock, the list and servings
    private suspend fun refreshAfterChange(id: Int) {
        source.recipes(_features.value.recipeAmountChecks).onSuccess { list -> _recipes.update { it.copy(recipes = list) } }
        if (_recipes.value.openId == id) loadIngredients(id)
    }

    // ------------------------------------------------------------------ text-only ingredients (recipe_text_ingredients)

    /** The household's products, a generic one marked, for a recipe import's prompt; empty if they can't be read. */
    suspend fun importProducts(): List<com.basil.grocyscanner.domain.model.ImportProduct> = source.productChoices().getOrDefault(emptyList())

    /** An imported PDF's dish photo as [recipeId]'s picture, where the server can; whether it worked. */
    suspend fun pictureFromPdf(recipeId: Int, page: Int?, pdf: ByteArray): Boolean =
        _features.value.recipePdfPicture && source.pictureFromPdf(recipeId, page, pdf).isSuccess

    /** Reads the products to link a text-only ingredient to, for its picker. */
    fun loadProductChoices() {
        if (_recipes.value.productChoices != null) return
        scope.launch {
            source.productChoices()
                .onSuccess { list -> _recipes.update { it.copy(productChoices = list) } }
                .onFailure { e -> message("Couldn't read the products: ${e.message ?: "Error"}") }
        }
    }

    /** Links the open recipe's text-only [ingredient] to [productName]: it becomes an ingredient checked against stock. */
    fun linkTextIngredient(ingredient: com.basil.grocyscanner.domain.model.TextIngredient, productName: String) {
        if (needsServer("Changing a recipe")) return
        val id = _recipes.value.openId ?: return
        val rest = _recipes.value.ingredients?.text.orEmpty().let { list -> list.filterIndexed { i, _ -> i != list.indexOf(ingredient) } }
        busyRecipe {
            source.linkTextIngredient(id, ingredient, productName, rest)
                .onSuccess { message("${ingredient.name} is linked to $productName") }
                .onFailure { e -> message("Couldn't link ${ingredient.name}: ${e.message}") }
            refreshAfterChange(id)
        }
    }

    /** Takes the text-only [ingredient] off the open recipe. */
    fun removeTextIngredient(ingredient: com.basil.grocyscanner.domain.model.TextIngredient) {
        if (needsServer("Changing a recipe")) return
        val id = _recipes.value.openId ?: return
        val rest = _recipes.value.ingredients?.text.orEmpty().let { list -> list.filterIndexed { i, _ -> i != list.indexOf(ingredient) } }
        busyRecipe {
            source.saveTextIngredients(id, rest)
                .onSuccess { message("Removed ${ingredient.name}") }
                .onFailure { e -> message("Couldn't remove ${ingredient.name}: ${e.message}") }
            refreshAfterChange(id)
        }
    }

    /** The word the ingredient row [recipePosId]'s count reads with: [label] is its whole amount, "6 nuggets". */
    fun setCountLabel(recipePosId: Int, label: String) {
        if (needsServer("Changing a recipe")) return
        val id = _recipes.value.openId ?: return
        busyRecipe {
            source.setCountLabel(recipePosId, label).onFailure { e -> message("Couldn't change the ingredient: ${e.message}") }
            refreshAfterChange(id)
        }
    }

    /** Fixes an ingredient's amount as Basil Server's amount check says ([fix]), or keeps it as it is. */
    fun settleAmountCheck(recipePosId: Int, fix: Boolean) {
        if (needsServer("Changing a recipe")) return
        val id = _recipes.value.openId ?: return
        busyRecipe {
            source.settleAmountCheck(recipePosId, fix)
                .onSuccess { message(if (fix) "Amount fixed" else "Kept as it is") }
                .onFailure { e -> message("Couldn't change the ingredient: ${e.message}") }
            refreshAfterChange(id)
        }
    }

    // ------------------------------------------------------------------ chores

    fun loadChores(announce: Boolean = false) {
        choresJob?.cancel()
        _chores.update { it.copy(isLoading = true, error = null) }
        choresJob = scope.launch {
            source.chores()
                .onSuccess { snap ->
                    _chores.update {
                        it.copy(chores = snap.chores, soonDays = snap.soonDays, myUserId = snap.myUserId, people = snap.people, loaded = true, isLoading = false)
                    }
                    if (announce) message("Chores synced")
                }
                .onFailure { e -> _chores.update { it.copy(isLoading = false, error = e.message ?: "Couldn't load the chores.") } }
        }
    }

    fun setChoresView(view: ChoresView) {
        _chores.update { it.copy(view = view) }
        scope.launch { runCatching { source.setChoresView(view) } }
    }

    /** How far ahead Chores shows what's coming up; kept on the server, for every Basil app. */
    fun setSoonDays(days: Int) {
        if (needsServer("Changing it")) return
        val before = _chores.value.soonDays
        _chores.update { it.copy(soonDays = days) }
        scope.launch {
            source.setChoresSoonDays(days).onFailure {
                _chores.update { it.copy(soonDays = before) }
                message("Couldn't save it on the server")
            }
        }
    }

    fun openChore(id: Int) {
        _chores.update { it.copy(openId = id, log = null) }
        loadLog(id)
    }

    fun closeChore() = _chores.update { it.copy(openId = null, log = null) }

    private fun loadLog(id: Int) {
        scope.launch {
            source.choreLog(id).onSuccess { log -> _chores.update { if (it.openId == id) it.copy(log = log) else it } }
        }
    }

    /** Done now, on [day], or skipped; the snackbar offers to undo it. */
    fun trackChore(id: Int, day: LocalDate? = null, skipped: Boolean = false) {
        val chore = _chores.value.chores.firstOrNull { it.id == id } ?: return
        if (_chores.value.isBusy) return
        val now = LocalDateTime.now()
        if (day != null && day.isAfter(now.toLocalDate())) {
            message("That day hasn't come yet.")
            return
        }
        val at = day?.let { ChoreSchedule.trackedTimeFor(it, now, chore.dateOnly) }
        _chores.update { it.copy(isBusy = true) }
        scope.launch {
            val offline = !com.basil.grocyscanner.data.Connectivity.isOnline
            source.executeChore(id, at, skipped, chore.name)
                .onSuccess { logId ->
                    reloadChores(id)
                    if (offline) {
                        message("${if (skipped) "Skipped" else "Done"}: ${chore.name} · sends when you're back online")
                        return@onSuccess
                    }
                    if (chore.consumesProduct && !skipped) onStockChanged()
                    val next = _chores.value.chores.firstOrNull { it.id == id }
                    val nextText = next?.takeIf { it.nextDue != null }
                        ?.let { ChoreSchedule.dueOf(it, LocalDateTime.now(), _chores.value.soonDays).label }
                        ?.let { " · " + it.replaceFirst("Due", "next due").let { t -> if (t.first().isDigit()) "next $t" else t } }
                        .orEmpty()
                    val text = "${if (skipped) "Skipped" else "Done"}: ${chore.name}$nextText"
                    if (logId != null) _choreUndo.value = ChoreUndo(logId, id, text) else message(text)
                }
                .onFailure { e ->
                    val reason = e.message.orEmpty()
                    message(
                        if (reason.contains("not enough", ignoreCase = true)) {
                            "Couldn't mark ${chore.name} done: there isn't enough of its product in stock."
                        } else {
                            "Couldn't mark ${chore.name} done: $reason"
                        },
                    )
                }
            _chores.update { it.copy(isBusy = false) }
        }
    }

    /**
     * Pauses [id] from [from] through [until] (Basil Server's chore_pause): what falls in it is due on the
     * first day its schedule has afterwards. [from] today or before is from now; [until] null takes it off.
     */
    fun pauseChore(id: Int, from: LocalDate?, until: LocalDate?) {
        if (needsServer("Chores")) return
        val chore = _chores.value.chores.firstOrNull { it.id == id } ?: return
        if (_chores.value.isBusy) return
        val today = LocalDate.now()
        if (until != null && until.isBefore(today)) {
            message("That day has already gone by.")
            return
        }
        if (until != null && from != null && until.isBefore(from)) {
            message("The pause can't end before it starts.")
            return
        }
        _chores.update { it.copy(isBusy = true) }
        scope.launch {
            source.setChorePause(id, from?.takeIf { it.isAfter(today) }, until)
                .onSuccess {
                    reloadChores(id)
                    val now = _chores.value.chores.firstOrNull { it.id == id }
                    message(if (until == null) "${chore.name} isn't paused" else "${now?.let { ChoreSchedule.pauseText(it) } ?: "Paused"}: ${chore.name}")
                }
                .onFailure { e -> message("Couldn't pause ${chore.name}: ${e.message}") }
            _chores.update { it.copy(isBusy = false) }
        }
    }

    /**
     * Grocy's reschedule, for the next time only: due on [day] (at the time of day it's usually due) and
     * [userId]'s turn, each left as it is when null or unchanged. [backToUsual] takes a reschedule off.
     * Once it's done or skipped, the chore is back to its usual schedule and turns.
     */
    fun rescheduleChore(id: Int, day: LocalDate?, userId: Int?, backToUsual: Boolean = false) {
        if (needsServer("Chores")) return
        val chore = _chores.value.chores.firstOrNull { it.id == id } ?: return
        if (_chores.value.isBusy) return
        val newDay = day?.takeIf { it != chore.nextDue?.toLocalDate() }
        if (newDay != null && newDay.isBefore(LocalDate.now())) {
            message("That day has already gone by.")
            return
        }
        val at = newDay?.atTime(if (chore.dateOnly) java.time.LocalTime.MIDNIGHT else chore.nextDue?.toLocalTime() ?: java.time.LocalTime.MIDNIGHT)
        val who = userId?.takeIf { it != chore.assigneeId }
        if (!backToUsual && at == null && who == null) return
        _chores.update { it.copy(isBusy = true) }
        scope.launch {
            source.rescheduleChore(id, at, who, backToUsual)
                .onSuccess {
                    reloadChores(id)
                    val state = _chores.value
                    val now = state.chores.firstOrNull { it.id == id }
                    message(
                        if (backToUsual || now == null) {
                            "${chore.name} is back to usual"
                        } else {
                            val turn = now.assigneeName?.let { if (state.myUserId != null && now.assigneeId == state.myUserId) "your turn" else "$it\u2019s turn" }
                            "${chore.name}: " + listOfNotNull(ChoreSchedule.dueOf(now, LocalDateTime.now(), state.soonDays).label, turn).joinToString(" \u00b7 ")
                        },
                    )
                }
                .onFailure { e -> message("Couldn't reschedule ${chore.name}: ${e.message}") }
            _chores.update { it.copy(isBusy = false) }
        }
    }

    fun consumeChoreUndo() {
        _choreUndo.value = null
    }

    /** A stock change undone from Activity (sabourinj/Basil#20); a leftover eaten and deleted since comes back. */
    fun undoActivity(entry: com.basil.grocyscanner.domain.model.ActivityEntry) {
        if (needsServer("Changing stock")) return
        scope.launch {
            source.undoStock(entry.transactionId, entry.bookingId)
                .onSuccess {
                    _activity.update { s -> s.copy(items = s.items.map { if (it.id == entry.id) it.copy(undone = true) else it }) }
                    message("Undone")
                    onStockChanged()
                    loadActivity()
                }
                .onFailure { e -> message(if (e.message.orEmpty().contains("undone", ignoreCase = true)) "Already undone" else "Couldn't undo it: ${e.message}") }
        }
    }

    fun undoChore(logId: Int, choreId: Int) {
        if (needsServer("Chores")) return
        scope.launch {
            source.undoChore(logId)
                .onSuccess { message("Undone") }
                .onFailure { e -> message("Couldn't undo it: ${e.message}") }
            reloadChores(choreId)
        }
    }

    // ------------------------------------------------------------------ custom entities

    private suspend fun refreshFeatures() {
        source.features().onSuccess { _features.value = it }
    }

    /**
     * A sync: this user's levels in each module read again, so a change an admin made on Basil
     * Server shows without restarting Basil (sabourinj/Basil#12), and the household's people.
     */
    suspend fun refreshAccess() {
        source.forgetPeople()
        refreshFeatures()
        if (_features.value.recentPage) loadRecentCount()
    }

    /** The custom entities and their fields; a Grocy without them (or refusing) shows none. */
    suspend fun loadEntities() {
        source.entities()
            .onSuccess { list ->
                entitiesRead = true
                _entities.update { it.copy(entities = list, error = null, serverUrl = source.serverUrl()) }
            }
            .onFailure { e -> _entities.update { it.copy(error = e.message) } }
    }

    /** [entityId]'s items; what was read before stays on screen while they're read again. */
    fun loadItems(entityId: Int, announce: Boolean = false) {
        scope.launch {
            if (_entities.value.entities.none { it.id == entityId }) loadEntities()
            val entity = _entities.value.entity(entityId) ?: return@launch
            _entities.update { it.copy(loadingItems = it.loadingItems + entityId, error = null) }
            source.entityItems(entity)
                .onSuccess { items ->
                    _entities.update { it.copy(items = it.items + (entityId to items), loadingItems = it.loadingItems - entityId) }
                    if (announce) message("${entity.label} synced")
                }
                .onFailure { e -> _entities.update { it.copy(loadingItems = it.loadingItems - entityId, error = e.message ?: "Couldn't load ${entity.label}.") } }
        }
    }

    fun setEntityQuery(query: String) = _entities.update { it.copy(query = query, scannedCode = null) }

    // Scans for the item sheet open over a list's screen: it puts them in its empty scan field
    private val _sheetScans = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val sheetScans: Flow<String> = _sheetScans.asSharedFlow()

    /**
     * A code scanned on entity [entityId]'s screen (the hardware scanner or the search's camera):
     * the search finds the items that have it (EntityScan), from those already loaded, so it works
     * offline. One opens; several stay filtered in the list; for none, the list's empty state offers
     * to add one with the code (no snackbar, so it doesn't cover Add item). A code no item here has may be another list's label (Basil Server's
     * item_labels): that item opens in its own list. An item sheet open over the list takes the
     * code instead, into its scan field.
     */
    fun scanIntoList(entityId: Int, code: String) {
        val c = code.trim()
        if (c.isEmpty()) return
        val state = _entities.value
        val entity = state.entity(entityId) ?: return
        if (state.setup != null || state.field != null) {
            message("Close the sheet to scan into ${entity.label}.")
            return
        }
        if (state.editing != null) {
            _sheetScans.tryEmit(c)
            return
        }
        _entities.update { it.copy(query = c, scannedCode = c) }
        // Not loaded yet: the search shows what has it once they're in
        val items = state.items[entityId] ?: return
        when (val outcome = EntityScan.outcome(entity, items, c)) {
            is EntityScanOutcome.Open -> openItem(entityId, outcome.item.id)
            is EntityScanOutcome.Several -> message("${outcome.items.size} in ${entity.label} have $c")
            EntityScanOutcome.None -> findElsewhere(entity, c)
        }
    }

    /**
     * Enter in a list's search: a code one item has opens it, as Basil Web does; one another list's
     * label has opens it there. Typed words just filter.
     */
    fun findInList(entityId: Int, query: String) {
        val c = query.trim()
        val state = _entities.value
        val entity = state.entity(entityId) ?: return
        if (!EntityScan.looksLikeCode(c)) return
        val items = state.items[entityId] ?: return
        when (val outcome = EntityScan.outcome(entity, items, c)) {
            is EntityScanOutcome.Open -> openItem(entityId, outcome.item.id)
            is EntityScanOutcome.Several -> Unit
            EntityScanOutcome.None -> findElsewhere(entity, c)
        }
    }

    // Basil Server's by-code lookup, for a label of another list (or an item not loaded here yet).
    // Nothing found needs no message: the list's empty state says so, with Add item.
    private fun findElsewhere(entity: UserEntity, code: String) {
        if (!_features.value.itemLabels || !Connectivity.isOnline || !EntityScan.looksLikeCode(code)) return
        scope.launch {
            val found = source.itemByCode(code).getOrNull() ?: return@launch
            // Scanned again, or typed over, while it was asked
            if (_entities.value.query.trim() != code) return@launch
            if (found.entityId != entity.id) _entities.update { it.copy(query = "", scannedCode = null) }
            showFoundItem(found)
        }
    }

    /**
     * Opens an item to change, or a new one ([itemId] null) with its fields' defaults. A new one
     * added from a scan takes [code] in its first scan field, looked up as the sheet opens.
     */
    fun openItem(entityId: Int, itemId: Int?, code: String? = null) {
        val state = _entities.value
        val entity = state.entity(entityId) ?: return
        var lookUp: String? = null
        val values = if (itemId == null) {
            val defaults = EntityValues.defaults(entity, LocalDateTime.now())
            val field = code?.trim()?.takeIf { it.isNotEmpty() }?.let { EntityScan.addField(entity) }
            if (field == null) {
                defaults
            } else {
                lookUp = field.name.takeIf { field.lookup != null }
                defaults + (field.name to code!!.trim())
            }
        } else {
            state.items[entityId]?.firstOrNull { it.id == itemId }?.values ?: return
        }
        _entities.update { it.copy(editing = EntityEdit(entityId, itemId, values, lookUp)) }
    }

    fun closeItem() = _entities.update { it.copy(editing = null) }

    /**
     * A code scanned over an item nothing was changed in, with nowhere in it to go: the item closes
     * and the code is looked up in the list, so scanning one thing after another just shows each
     * (sabourinj/Basil#11).
     */
    fun scanPastItem(entityId: Int, code: String) {
        closeItem()
        scanIntoList(entityId, code)
    }

    /**
     * Saves the open item with [values] and any new [pictures] (JPEG bytes by field); with [print]
     * (Add & print label), its label prints once it's added.
     */
    fun saveItem(values: Map<String, String>, pictures: Map<String, ByteArray>, print: Boolean = false) {
        if (needsServer("Saving")) return
        val edit = _entities.value.editing ?: return
        val entity = _entities.value.entity(edit.entityId) ?: return
        EntityValues.missingRequired(entity, values + pictures.mapValues { "picture" })?.let {
            message("Fill in ${it.label}.")
            return
        }
        if (_entities.value.isSaving) return
        _entities.update { it.copy(isSaving = true) }
        scope.launch {
            source.saveEntityItem(entity, edit.itemId, values, pictures)
                .onSuccess { id ->
                    val done = if (edit.itemId == null) "Added to ${entity.label}" else "Saved"
                    if (print) {
                        source.printItemLabel(id)
                            .onSuccess { message("$done, label printing") }
                            .onFailure { e -> message("$done, but the label didn't print: ${e.message}") }
                        // Printing numbers an item without a code, and moves its entity's next number on
                        loadEntities()
                    } else {
                        message(done)
                    }
                    _entities.update { it.copy(editing = null) }
                    loadItems(entity.id)
                }
                .onFailure { e -> message("Couldn't save it: ${e.message}") }
            _entities.update { it.copy(isSaving = false) }
        }
    }

    fun deleteItem() {
        if (needsServer("Deleting")) return
        val edit = _entities.value.editing ?: return
        val itemId = edit.itemId ?: return
        _entities.update { it.copy(isSaving = true) }
        scope.launch {
            source.deleteEntityItem(itemId)
                .onSuccess {
                    message("Deleted")
                    _entities.update { state ->
                        state.copy(
                            editing = null,
                            items = state.items + (edit.entityId to state.items[edit.entityId].orEmpty().filter { it.id != itemId }),
                        )
                    }
                }
                .onFailure { e -> message("Couldn't delete it: ${e.message}") }
            _entities.update { it.copy(isSaving = false) }
        }
    }

    // ------------------------------------------------------------------ item labels (Basil Server)

    /**
     * Gives the open item a sticker's code, its entity's next number, or none. [onError] gets the
     * server's reason (a code another item has is a 409 that says which); [onDone] runs once it's saved.
     */
    fun setItemCode(change: ItemCodeChange, onDone: () -> Unit = {}, onError: (String) -> Unit = message) {
        if (needsServer("Changing an item's code")) return
        val edit = _entities.value.editing ?: return
        val itemId = edit.itemId ?: return
        if (change is ItemCodeChange.Sticker) ItemLabels.stickerProblem(change.code)?.let { onError(it); return }
        if (_entities.value.isSaving) return
        _entities.update { it.copy(isSaving = true) }
        scope.launch {
            source.setItemCode(itemId, change)
                .onSuccess { code ->
                    setCodeLocally(edit.entityId, itemId, code)
                    message(
                        when (change) {
                            is ItemCodeChange.Sticker -> "Its code is $code"
                            ItemCodeChange.Number -> "Numbered $code"
                            ItemCodeChange.Remove -> "Code removed"
                        },
                    )
                    // Its entity's next number moved on
                    if (change == ItemCodeChange.Number) loadEntities()
                    onDone()
                }
                .onFailure { e -> onError(e.message ?: "Couldn't change its code.") }
            _entities.update { it.copy(isSaving = false) }
        }
    }

    /** Prints the open item's label; the server numbers it first when it has no code, so it's read again after. */
    fun printItemLabel() {
        if (needsServer("Printing labels")) return
        val edit = _entities.value.editing ?: return
        val itemId = edit.itemId ?: return
        if (_entities.value.isPrinting) return
        val hadCode = !_entities.value.item(edit.entityId, itemId)?.code.isNullOrBlank()
        _entities.update { it.copy(isPrinting = true) }
        scope.launch {
            source.printItemLabel(itemId)
                .onSuccess { code ->
                    if (code != null) setCodeLocally(edit.entityId, itemId, code)
                    message("Label printing")
                    if (!hadCode) loadEntities()
                    loadItems(edit.entityId)
                }
                .onFailure { e -> message("Couldn't print the label: ${e.message}") }
            _entities.update { it.copy(isPrinting = false) }
        }
    }

    /**
     * An item a scanned code found (from Scan): its entity's page opens on the More tab, with the
     * item in its sheet.
     */
    fun showFoundItem(found: FoundItem) {
        scope.launch {
            if (_entities.value.entity(found.entityId) == null) loadEntities()
            if (_entities.value.entity(found.entityId) == null) {
                message("Found it in ${found.entityLabel}, which this app can't show yet.")
                return@launch
            }
            _entities.update { state ->
                val items = state.items[found.entityId]
                val merged = when {
                    items == null -> listOf(found.item)
                    items.any { it.id == found.item.id } -> items.map { if (it.id == found.item.id) found.item else it }
                    else -> items + found.item
                }
                state.copy(
                    items = state.items + (found.entityId to merged),
                    editing = EntityEdit(found.entityId, found.item.id, found.item.values),
                    setup = null,
                    field = null,
                    navigate = EntityNavigation(found.entityId, toMore = true),
                )
            }
        }
    }

    private fun setCodeLocally(entityId: Int, itemId: Int, code: String?) = _entities.update { state ->
        val items = state.items[entityId] ?: return@update state
        state.copy(items = state.items + (entityId to items.map { if (it.id == itemId) it.copy(code = code) else it }))
    }

    // ------------------------------------------------------------------ setting entities up

    /** Opens the sheet that adds an entity ([entityId] null) or changes one and its fields. */
    fun openSetup(entityId: Int?) {
        if (needsServer("Setting up lists")) return
        _entities.update { it.copy(setup = EntitySetupOpen(entityId), field = null) }
        // Deleting it says how many items go with it
        if (entityId != null && _entities.value.items[entityId] == null) loadItems(entityId)
    }

    fun closeSetup() = _entities.update { it.copy(setup = null, field = null) }

    fun consumeNavigate() = _entities.update { it.copy(navigate = null) }

    /**
     * Adds the entity or saves its name, description and side menu; a new one opens to get fields.
     * [numbering] is its code prefix and next number (Basil Server's item_labels), for one that exists.
     * [icon] is the ListIcons id chosen, null for none. [onDashboard] is its Show on Dashboards (Basil
     * Server's dashboards), null where there's no such setting.
     */
    fun saveEntity(
        caption: String,
        description: String,
        inMenu: Boolean,
        numbering: EntityNumbering? = null,
        icon: String? = null,
        onDashboard: Boolean? = null,
    ) {
        if (needsServer("Setting up lists")) return
        val state = _entities.value
        val open = state.setup ?: return
        if (caption.isBlank()) {
            message("Give it a name.")
            return
        }
        val labels = numbering?.takeIf { _features.value.itemLabels }
        val dashboardSetting = onDashboard?.takeIf { _features.value.dashboards }
        labels?.problem()?.let {
            message(it)
            return
        }
        if (state.isSettingUp) return
        _entities.update { it.copy(isSettingUp = true) }
        scope.launch {
            val id = open.entityId
            if (id == null) {
                val name = EntitySetup.entityName(caption, state.entities.map { it.name })
                source.addEntity(name, caption, description, inMenu, ListIcons.classToSave(icon, null)?.takeIf { it.isNotEmpty() }, dashboardSetting)
                    .onSuccess { newId ->
                        // The new entity's Manage comes with module access: re-read it, or Fields stays hidden
                        refreshFeatures()
                        loadEntities()
                        message("Added ${caption.trim()}: now give it fields")
                        _entities.update { it.copy(setup = EntitySetupOpen(newId), navigate = EntityNavigation(newId)) }
                    }
                    .onFailure { e -> message("Couldn't add it: ${e.message}") }
            } else {
                val iconClass = ListIcons.classToSave(icon, state.entities.firstOrNull { it.id == id }?.iconClass)
                source.updateEntity(id, caption, description, inMenu, labels, iconClass, dashboardSetting)
                    .onSuccess {
                        loadEntities()
                        message("Saved ${caption.trim()}")
                        _entities.update { it.copy(setup = null) }
                    }
                    .onFailure { e -> message("Couldn't save it: ${e.message}") }
            }
            _entities.update { it.copy(isSettingUp = false) }
        }
    }

    /** Deletes the open entity with its items and fields. */
    fun deleteEntity() {
        if (needsServer("Deleting a list")) return
        val entity = _entities.value.entity(_entities.value.setup?.entityId) ?: return
        if (_entities.value.isSettingUp) return
        _entities.update { it.copy(isSettingUp = true) }
        scope.launch {
            source.deleteEntity(entity)
                .onSuccess {
                    message("Deleted ${entity.label}")
                    _entities.update {
                        it.copy(setup = null, field = null, items = it.items - entity.id, navigate = EntityNavigation(null, from = entity.id))
                    }
                    refreshFeatures()
                    loadEntities()
                }
                .onFailure { e ->
                    message("Couldn't delete it: ${e.message}")
                    // Some of its items may have gone
                    loadItems(entity.id)
                }
            _entities.update { it.copy(isSettingUp = false) }
        }
    }

    fun openField(entityId: Int, fieldId: Int?) {
        _entities.update { it.copy(field = FieldOpen(entityId, fieldId)) }
        loadLookupSources()
    }

    fun closeField() = _entities.update { it.copy(field = null) }

    /** Adds the open field or saves its changes. */
    fun saveField(draft: FieldDraft) {
        if (needsServer("Setting up lists")) return
        val open = _entities.value.field ?: return
        val entity = _entities.value.entity(open.entityId) ?: return
        // A problem keeps the dialog open, with everything typed, and shows there
        draft.check(entity.fields.filter { it.id != open.fieldId }, entity.label)?.let { problem ->
            _entities.update { it.copy(field = open.copy(error = problem)) }
            return
        }
        _entities.update { it.copy(field = open.copy(error = null)) }
        // A field changed into People, or out of it, holds new values: the server converted them
        val was = open.fieldId?.let { id -> entity.fields.firstOrNull { it.id == id }?.type }
        val converts = was != null && was != draft.savedType && com.basil.grocyscanner.domain.model.UserField.PEOPLE in setOf(was, draft.savedType)
        changeFields("Couldn't save the field", onFailure = { text ->
            _entities.update { s -> s.copy(field = s.field?.copy(error = FieldProblem(text))) }
        }) { source.saveField(entity, open.fieldId, draft, _features.value).onSuccess { if (converts) loadItems(entity.id) } }
    }

    /** What changing field [fieldId] into a People field would keep (Basil Server's user_fields). */
    suspend fun peoplePreview(fieldId: Int) = source.peoplePreview(fieldId)

    /** Clears what stopped the field's last save, once it's being changed. */
    fun clearFieldError() = _entities.update { s -> s.field?.takeIf { it.error != null }?.let { s.copy(field = it.copy(error = null)) } ?: s }

    /**
     * Reads the lookup databases for the field dialog (Basil Server only), each time it opens:
     * Products comes and goes with the admin's barcode catalogs. What was read before shows meanwhile.
     */
    fun loadLookupSources() {
        if (!_features.value.fieldLookup) return
        scope.launch {
            source.lookupSources()
                .onSuccess { list -> _entities.update { it.copy(lookupSources = list) } }
                .onFailure { e -> message("Couldn't read the lookup databases: ${e.message}") }
        }
    }

    /**
     * The outside sources whose data this household keeps, for Attributions after Basil's own: those
     * Basil Server lists as in use. On grocy, its barcode lookup is Open Food Facts unless its admin
     * changed the plugin, and the app asks no source itself.
     */
    suspend fun sourceCredits(): List<com.basil.grocyscanner.ui.Attribution> {
        val f = _features.value
        return when {
            f.attributions -> source.attributions().getOrDefault(emptyList())
            !f.basilServer -> listOf(com.basil.grocyscanner.ui.OPEN_FOOD_FACTS_VIA_GROCY)
            else -> emptyList()
        }
    }

    /** [code] looked up in [sourceId], for an item's sheet to fill its fields from. */
    suspend fun lookUp(sourceId: String, code: String): Result<LookupResult> = source.lookUp(sourceId, code)

    /** A custom entity's log, of one item or all (Basil Server's field_log). */
    suspend fun fieldLog(entityId: Int, itemId: Int?): Result<com.basil.grocyscanner.domain.model.FieldLogData> = source.fieldLog(entityId, itemId)

    /** Logs on an item's field; the list's cards are read again for the new total. */
    suspend fun addFieldLog(entityId: Int, fieldId: Int, itemId: Int, userId: Int?, amount: Double): Result<Pair<com.basil.grocyscanner.domain.model.LogEntry, Double>> =
        source.addFieldLog(fieldId, itemId, userId, amount).onSuccess { loadItems(entityId) }

    suspend fun deleteFieldLog(entityId: Int, entryId: Int): Result<Double> =
        source.deleteFieldLog(entryId).onSuccess { loadItems(entityId) }

    /** A picture a lookup found, as JPEG bytes to save with the item. */
    suspend fun downloadPicture(url: String): Result<ByteArray> = source.downloadPicture(url)

    /** Deletes the open field, and each item's value for it. */
    fun deleteField() {
        if (needsServer("Setting up lists")) return
        val fieldId = _entities.value.field?.fieldId ?: return
        changeFields("Couldn't delete the field") { source.deleteField(fieldId) }
    }

    /** Moves a field up ([by] -1) or down (1) among its entity's. */
    fun moveField(entityId: Int, fieldId: Int, by: Int) {
        if (needsServer("Setting up lists")) return
        val entity = _entities.value.entity(entityId) ?: return
        val numbers = EntitySetup.move(entity.fields, fieldId, by).takeIf { it.isNotEmpty() } ?: return
        changeFields("Couldn't move the field", keepDialog = true) { source.sortFields(numbers) }
    }

    /** Runs [change]; [onFailure], when given, shows its failure (in the field dialog) instead of a message. */
    private fun changeFields(failure: String, keepDialog: Boolean = false, onFailure: ((String) -> Unit)? = null, change: suspend () -> Result<Unit>) {
        if (_entities.value.isSettingUp) return
        _entities.update { it.copy(isSettingUp = true) }
        scope.launch {
            change()
                .onSuccess { if (!keepDialog) _entities.update { it.copy(field = null) } }
                .onFailure { e -> if (onFailure != null) onFailure("$failure: ${e.message}") else message("$failure: ${e.message}") }
            loadEntities()
            _entities.update { it.copy(isSettingUp = false) }
        }
    }

    private suspend fun reloadChores(id: Int) {
        source.chores().onSuccess { snap ->
            _chores.update { it.copy(chores = snap.chores, soonDays = snap.soonDays, myUserId = snap.myUserId, people = snap.people, loaded = true) }
        }
        if (_chores.value.openId == id) loadLog(id)
    }
}
