package com.basil.grocyscanner.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.basil.grocyscanner.data.BasilViewsDto
import com.basil.grocyscanner.data.LocalViews
import com.basil.grocyscanner.data.ViewPrefs
import com.basil.grocyscanner.domain.model.Activity
import com.basil.grocyscanner.domain.model.ActivityFilters
import com.basil.grocyscanner.domain.model.EntityFilter
import com.basil.grocyscanner.domain.model.EntityFilters
import com.basil.grocyscanner.domain.model.EntityView
import com.basil.grocyscanner.domain.model.ShopStoreFilter
import com.basil.grocyscanner.domain.model.StockSort
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

private val Context.basilSettingsStore: DataStore<Preferences> by preferencesDataStore(name = "basil_settings")

// Basil is Grocy only; the mode is kept so the tab screens' checks read as before
enum class DatabaseBackendMode {
    GROCY,
}

/** Who looks up a barcode Grocy doesn't know yet. */
enum class UnknownBarcodeLookup(val label: String) {
    // Nobody: a new product is added by hand
    OFF("Disabled"),
    // Grocy's own barcode lookup plugin, which also creates the product
    GROCY("Grocy"),
    // Basil asks Open Food Facts, Open Products Facts and UPCitemdb itself
    BASIL("Basil"),
}

/** Which overdue chores this device alerts about. */
enum class ChoreAlerts(val label: String) {
    OFF("Off"),
    // Chores whose turn is this user's
    MINE("Only mine"),
    EVERYONE("Everyone's"),
}

/** The most days "due soon" can reach; Grocy itself sets no limit. */
const val MAX_DUE_SOON_DAYS = 90

/** Plan's Days to show, as Basil Web offers them; 3 unless changed. */
val PLAN_DAY_CHOICES = listOf(1, 3, 5, 7)
const val DEFAULT_PLAN_DAYS = 3

data class BasilSettings(
    val notificationsEnabled: Boolean = true,
    val expiringAlertsEnabled: Boolean = true,
    val expiringSoonDays: Int = 5,
    // The user's Default location for new products, as the server last gave it (grocy's
    // product_presets_location_id); null when unset. See NewProductLocation.
    val newProductLocationId: Int? = null,
    val unknownBarcodeLookup: UnknownBarcodeLookup = UnknownBarcodeLookup.GROCY,
    // Products have a Brand (Basil Server); grocy has none
    val productBrand: Boolean = false,
    // Two products may share a name (Basil Server 0.8.38); grocy wants names unique
    val duplicateNames: Boolean = false,
    // A meal plan entry's Instructions, AI Generated and Picture are columns (Basil Server's meal_fields)
    val mealFields: Boolean = false,
    // The Stock list's order
    val stockSort: StockSort = StockSort.DEFAULT,
    // How the Stock list shows: rows, cards or tiles, as a custom list's view. Follows the user on Basil
    // Server 0.8.43 or later (ViewPrefs)
    val stockView: EntityView = EntityView.DEFAULT,
    // How many days Plan shows at a time, and its arrows move by: 1, 3, 5 or 7, as in Basil Web. Follows the
    // user on Basil Server 0.8.15 or later (ViewPrefs)
    val planDays: Int = DEFAULT_PLAN_DAYS,
    // Chores' view (ChoresView), kept as Basil Server keeps it: grouped by person rather than by due date,
    // and Mine, which wins over both
    val choresByPerson: Boolean = false,
    val choresMine: Boolean = false,
    // Alerts for overdue chores
    val choreAlerts: ChoreAlerts = ChoreAlerts.OFF,
    // Each custom entity's view (List, Grid or Tiles) by entity id
    val entityViews: Map<Int, EntityView> = emptyMap(),
    // Each custom entity's filters by entity id, then field name; this device's only, as in Basil Web
    val entityFilters: Map<Int, Map<String, EntityFilter>> = emptyMap(),
    // Shop's store filter: store ids and "none", for every shopping list; this device's only, as in Basil Web
    val shopStores: Set<String> = emptySet(),
    // Activity's sources picked at the top, none for all of them; this device's only, as in Basil Web
    val activitySources: List<String> = emptyList(),
    // Activity's who, which device and when (activity_filters_2); this device's only
    val activityFilters: ActivityFilters = ActivityFilters(),
    val backendMode: DatabaseBackendMode = DatabaseBackendMode.GROCY,
    val grocyServerUrl: String = "",
    val grocyApiKey: String = "",
) {
    val isGrocyConfigured: Boolean
        get() = grocyServerUrl.isNotBlank() && grocyApiKey.isNotBlank()

    val choresView: com.basil.grocyscanner.domain.model.ChoresView
        get() = com.basil.grocyscanner.domain.model.ChoresView.of(choresByPerson, choresMine)
}

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val EXPIRING_ALERTS_ENABLED = booleanPreferencesKey("expiring_alerts_enabled")
        val EXPIRING_SOON_DAYS = intPreferencesKey("expiring_soon_days")
        val PLAN_DAYS = intPreferencesKey("plan_days")
        val NEW_PRODUCT_LOCATION = intPreferencesKey("new_product_location_id")
        // The old on/off switch: read only to carry an "off" over
        val AUTO_LOOKUP_UNKNOWN = booleanPreferencesKey("auto_lookup_unknown")
        val UNKNOWN_BARCODE_LOOKUP = stringPreferencesKey("unknown_barcode_lookup")
        val PRODUCT_BRAND = booleanPreferencesKey("product_brand")
        val DUPLICATE_NAMES = booleanPreferencesKey("duplicate_names")
        val MEAL_FIELDS = booleanPreferencesKey("meal_fields")
        val STOCK_SORT = stringPreferencesKey("stock_sort")
        val STOCK_VIEW = stringPreferencesKey("stock_view")
        // "person" or "due", like Basil Web's choresView
        val CHORES_VIEW = stringPreferencesKey("chores_view")
        val CHORES_MINE = booleanPreferencesKey("chores_mine")
        val CHORE_ALERTS = stringPreferencesKey("chore_alerts")
        val ENTITY_VIEWS = stringPreferencesKey("entity_views")
        val ENTITY_FILTERS = stringPreferencesKey("entity_filters")
        val SHOP_STORES = stringPreferencesKey("shop_stores")
        val ACTIVITY_SOURCES = stringPreferencesKey("activity_sources")
        // Activity's first pickers kept one person and one device; they carry over into ACTIVITY_FILTERS
        val ACTIVITY_USER = intPreferencesKey("activity_user")
        val ACTIVITY_VIA = stringPreferencesKey("activity_via")
        val ACTIVITY_FILTERS = stringPreferencesKey("activity_filters")
        // View changes Basil Server hasn't taken yet, as a PUT /basil/me/views body (ViewPrefs)
        val VIEWS_PENDING = stringPreferencesKey("views_pending")
        val BACKEND_MODE = stringPreferencesKey("database_backend_mode")
        val GROCY_SERVER_URL = stringPreferencesKey("grocy_server_url")
        val GROCY_API_KEY = stringPreferencesKey("grocy_api_key")
    }

    val settingsFlow: Flow<BasilSettings> = context.basilSettingsStore.data.map { prefs ->
        val serverUrl = prefs[Keys.GROCY_SERVER_URL].orEmpty()
        val apiKey = prefs[Keys.GROCY_API_KEY].orEmpty()

        BasilSettings(
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            expiringAlertsEnabled = prefs[Keys.EXPIRING_ALERTS_ENABLED] ?: true,
            expiringSoonDays = (prefs[Keys.EXPIRING_SOON_DAYS] ?: 5).coerceIn(1, MAX_DUE_SOON_DAYS),
            newProductLocationId = prefs[Keys.NEW_PRODUCT_LOCATION]?.takeIf { it > 0 },
            unknownBarcodeLookup = prefs[Keys.UNKNOWN_BARCODE_LOOKUP]
                ?.let { saved -> UnknownBarcodeLookup.entries.firstOrNull { it.name == saved } }
                ?: if (prefs[Keys.AUTO_LOOKUP_UNKNOWN] == false) UnknownBarcodeLookup.OFF else UnknownBarcodeLookup.GROCY,
            productBrand = prefs[Keys.PRODUCT_BRAND] ?: false,
            duplicateNames = prefs[Keys.DUPLICATE_NAMES] ?: false,
            mealFields = prefs[Keys.MEAL_FIELDS] ?: false,
            stockSort = StockSort.fromName(prefs[Keys.STOCK_SORT]),
            stockView = EntityView.fromName(prefs[Keys.STOCK_VIEW]) ?: EntityView.DEFAULT,
            planDays = prefs[Keys.PLAN_DAYS]?.takeIf { it in PLAN_DAY_CHOICES } ?: DEFAULT_PLAN_DAYS,
            choresByPerson = prefs[Keys.CHORES_VIEW] == "person",
            choresMine = prefs[Keys.CHORES_MINE] ?: false,
            choreAlerts = ChoreAlerts.entries.firstOrNull { it.name == prefs[Keys.CHORE_ALERTS] } ?: ChoreAlerts.OFF,
            entityViews = EntityView.decode(prefs[Keys.ENTITY_VIEWS]),
            entityFilters = EntityFilters.decode(prefs[Keys.ENTITY_FILTERS]),
            shopStores = ShopStoreFilter.decode(prefs[Keys.SHOP_STORES]),
            activitySources = prefs[Keys.ACTIVITY_SOURCES].orEmpty().split(',').filter { it.isNotBlank() },
            activityFilters = Activity.decodeFilters(prefs[Keys.ACTIVITY_FILTERS], prefs[Keys.ACTIVITY_USER], prefs[Keys.ACTIVITY_VIA]),
            backendMode = DatabaseBackendMode.GROCY,
            grocyServerUrl = serverUrl,
            grocyApiKey = apiKey,
        )
    }

    suspend fun getCurrentSettings(): BasilSettings = settingsFlow.first()

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.basilSettingsStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setExpiringAlertsEnabled(enabled: Boolean) {
        context.basilSettingsStore.edit { it[Keys.EXPIRING_ALERTS_ENABLED] = enabled }
    }

    suspend fun setChoreAlerts(alerts: ChoreAlerts) {
        context.basilSettingsStore.edit { it[Keys.CHORE_ALERTS] = alerts.name }
    }

    suspend fun setPlanDays(days: Int) {
        val kept = days.takeIf { d -> d in PLAN_DAY_CHOICES } ?: DEFAULT_PLAN_DAYS
        context.basilSettingsStore.edit { it[Keys.PLAN_DAYS] = kept }
        saveView(ViewPrefs.planDaysPatch(kept))
    }

    suspend fun setExpiringSoonDays(days: Int) {
        context.basilSettingsStore.edit { it[Keys.EXPIRING_SOON_DAYS] = days.coerceIn(1, MAX_DUE_SOON_DAYS) }
    }

    /** The Default location for new products as the server has it; null (or not above 0) is unset. */
    suspend fun setNewProductLocationId(id: Int?) {
        context.basilSettingsStore.edit { prefs ->
            if (id != null && id > 0) prefs[Keys.NEW_PRODUCT_LOCATION] = id else prefs.remove(Keys.NEW_PRODUCT_LOCATION)
        }
    }

    suspend fun setUnknownBarcodeLookup(lookup: UnknownBarcodeLookup) {
        context.basilSettingsStore.edit { it[Keys.UNKNOWN_BARCODE_LOOKUP] = lookup.name }
    }

    suspend fun setProductBrand(supported: Boolean) {
        context.basilSettingsStore.edit { it[Keys.PRODUCT_BRAND] = supported }
    }

    suspend fun setDuplicateNames(supported: Boolean) {
        context.basilSettingsStore.edit { it[Keys.DUPLICATE_NAMES] = supported }
    }

    suspend fun setMealFields(supported: Boolean) {
        context.basilSettingsStore.edit { it[Keys.MEAL_FIELDS] = supported }
    }

    // The views below follow the user on Basil Server (ViewPrefs): each is kept here, then sent there

    suspend fun setStockSort(sort: StockSort) {
        context.basilSettingsStore.edit { it[Keys.STOCK_SORT] = sort.name }
        saveView(ViewPrefs.stockSortPatch(sort))
    }

    suspend fun setStockView(view: EntityView) {
        context.basilSettingsStore.edit { it[Keys.STOCK_VIEW] = view.name }
        saveView(ViewPrefs.stockViewPatch(view))
    }

    suspend fun setChoresView(view: com.basil.grocyscanner.domain.model.ChoresView) {
        context.basilSettingsStore.edit {
            it[Keys.CHORES_MINE] = view == com.basil.grocyscanner.domain.model.ChoresView.MINE
            if (view != com.basil.grocyscanner.domain.model.ChoresView.MINE) {
                it[Keys.CHORES_VIEW] = if (view == com.basil.grocyscanner.domain.model.ChoresView.PERSON) "person" else "due"
            }
        }
        saveView(ViewPrefs.choresViewPatch(view))
    }

    suspend fun setEntityView(entityId: Int, view: EntityView) {
        context.basilSettingsStore.edit {
            it[Keys.ENTITY_VIEWS] = EntityView.encode(EntityView.decode(it[Keys.ENTITY_VIEWS]) + (entityId to view))
        }
        saveView(ViewPrefs.entityViewPatch(entityId, view))
    }

    /** [entityId]'s filters: kept on this device only, so not sent to Basil Server. */
    suspend fun setEntityFilters(entityId: Int, filters: Map<String, EntityFilter>) {
        context.basilSettingsStore.edit {
            val all = EntityFilters.decode(it[Keys.ENTITY_FILTERS])
            it[Keys.ENTITY_FILTERS] = EntityFilters.encode(if (filters.isEmpty()) all - entityId else all + (entityId to filters))
        }
    }

    /** Shop's store filter: kept on this device only, so not sent to Basil Server. */
    suspend fun setShopStores(picked: Set<String>) {
        context.basilSettingsStore.edit { it[Keys.SHOP_STORES] = ShopStoreFilter.encode(picked) }
    }

    /** Activity's sources: kept on this device only, so not sent to Basil Server. */
    suspend fun setActivitySources(picked: List<String>) {
        context.basilSettingsStore.edit { it[Keys.ACTIVITY_SOURCES] = picked.joinToString(",") }
    }

    /** Activity's who, which device and when: kept on this device only. */
    suspend fun setActivityFilters(filters: ActivityFilters) {
        context.basilSettingsStore.edit {
            it[Keys.ACTIVITY_FILTERS] = Activity.encodeFilters(filters)
            it.remove(Keys.ACTIVITY_USER)
            it.remove(Keys.ACTIVITY_VIA)
        }
    }

    // Sends [patch], with any changes the server hasn't taken yet; what it doesn't take waits for the next sync
    private suspend fun saveView(patch: JsonObject) {
        val save = ViewPrefs.serverSave ?: return
        var pending = patch
        context.basilSettingsStore.edit {
            pending = ViewPrefs.merge(pendingViews(it), patch)
            it[Keys.VIEWS_PENDING] = pending.toString()
        }
        if (save(pending) != null) {
            context.basilSettingsStore.edit { if (it[Keys.VIEWS_PENDING] == pending.toString()) it.remove(Keys.VIEWS_PENDING) }
        }
    }

    private fun pendingViews(prefs: Preferences): JsonObject =
        prefs[Keys.VIEWS_PENDING]?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() } ?: JsonObject(emptyMap())

    private fun localViews(prefs: Preferences) = LocalViews(
        stockSort = prefs[Keys.STOCK_SORT]?.let { saved -> StockSort.entries.firstOrNull { it.name == saved } },
        stockView = EntityView.fromName(prefs[Keys.STOCK_VIEW]),
        choresByPerson = prefs[Keys.CHORES_VIEW]?.let { it == "person" },
        choresMine = prefs[Keys.CHORES_MINE],
        entities = EntityView.decode(prefs[Keys.ENTITY_VIEWS]),
        planDays = prefs[Keys.PLAN_DAYS]?.takeIf { it in PLAN_DAY_CHOICES },
    )

    /**
     * Takes the user's views from Basil Server ([read]), after sending it what it should have
     * first ([ViewPrefs.plan]) with [write]. This device keeps the result for offline use.
     */
    suspend fun syncViews(read: suspend () -> BasilViewsDto, write: suspend (JsonObject) -> BasilViewsDto) {
        val server = read()
        val prefs = context.basilSettingsStore.data.first()
        val pending = pendingViews(prefs)
        val body = ViewPrefs.plan(server, localViews(prefs), pending)
        val answer = if (body != null) write(body) else server
        val views = ViewPrefs.fromServer(answer)
        context.basilSettingsStore.edit {
            // A server that doesn't keep the days leaves this device's alone
            if (ViewPrefs.keepsPlanDays(answer)) views.planDays?.let { days -> it[Keys.PLAN_DAYS] = days } ?: it.remove(Keys.PLAN_DAYS)
            // Stock's view the same way: an older server leaves this device's alone
            if (ViewPrefs.keepsStockView(answer)) views.stockView?.let { view -> it[Keys.STOCK_VIEW] = view.name } ?: it.remove(Keys.STOCK_VIEW)
            if (body != null && it[Keys.VIEWS_PENDING] == prefs[Keys.VIEWS_PENDING]) it.remove(Keys.VIEWS_PENDING)
            views.stockSort?.let { sort -> it[Keys.STOCK_SORT] = sort.name } ?: it.remove(Keys.STOCK_SORT)
            views.choresByPerson?.let { on -> it[Keys.CHORES_VIEW] = if (on) "person" else "due" } ?: it.remove(Keys.CHORES_VIEW)
            it[Keys.CHORES_MINE] = views.choresMine == true
            it[Keys.ENTITY_VIEWS] = EntityView.encode(views.entities)
        }
    }

    /**
     * Forgets the views this device kept for the user, when it becomes someone else (Act as): the
     * next sync takes the new user's from Basil Server, rather than handing them this user's.
     */
    suspend fun forgetViews() {
        context.basilSettingsStore.edit {
            it.remove(Keys.VIEWS_PENDING)
            it.remove(Keys.STOCK_SORT)
            it.remove(Keys.STOCK_VIEW)
            it.remove(Keys.CHORES_VIEW)
            it.remove(Keys.CHORES_MINE)
            it.remove(Keys.ENTITY_VIEWS)
            it.remove(Keys.PLAN_DAYS)
        }
    }

    suspend fun setBackendMode(mode: DatabaseBackendMode) {
        context.basilSettingsStore.edit { it[Keys.BACKEND_MODE] = mode.name }
    }

    suspend fun saveGrocyConfig(
        serverUrl: String,
        apiKey: String,
        switchToGrocy: Boolean = true,
    ) {
        context.basilSettingsStore.edit { prefs ->
            prefs[Keys.GROCY_SERVER_URL] = serverUrl.trim()
            prefs[Keys.GROCY_API_KEY] = apiKey.trim()
            if (switchToGrocy) {
                prefs[Keys.BACKEND_MODE] = DatabaseBackendMode.GROCY.name
            }
        }
    }

    suspend fun clearGrocyConfig() {
        context.basilSettingsStore.edit { prefs ->
            prefs.remove(Keys.BACKEND_MODE)
            prefs.remove(Keys.GROCY_SERVER_URL)
            prefs.remove(Keys.GROCY_API_KEY)
        }
    }
}
