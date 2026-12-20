package com.basil.grocyscanner.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.basil.grocyscanner.domain.model.EntityView
import com.basil.grocyscanner.domain.model.StockSort
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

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

/** The most days "due soon" can reach; Grocy itself sets no limit. */
const val MAX_DUE_SOON_DAYS = 90

data class BasilSettings(
    val notificationsEnabled: Boolean = true,
    val expiringAlertsEnabled: Boolean = true,
    val expiringSoonDays: Int = 5,
    val unknownBarcodeLookup: UnknownBarcodeLookup = UnknownBarcodeLookup.GROCY,
    // Products have a Brand (Basil Server); grocy has none
    val productBrand: Boolean = false,
    // The Stock list's order
    val stockSort: StockSort = StockSort.DEFAULT,
    // Chores grouped by person rather than by when they're due
    val choresByPerson: Boolean = false,
    // Each custom entity's view (List, Grid or Tiles) by entity id, as last chosen on this device
    val entityViews: Map<Int, EntityView> = emptyMap(),
    val backendMode: DatabaseBackendMode = DatabaseBackendMode.GROCY,
    val grocyServerUrl: String = "",
    val grocyApiKey: String = "",
) {
    val isGrocyConfigured: Boolean
        get() = grocyServerUrl.isNotBlank() && grocyApiKey.isNotBlank()
}

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val EXPIRING_ALERTS_ENABLED = booleanPreferencesKey("expiring_alerts_enabled")
        val EXPIRING_SOON_DAYS = intPreferencesKey("expiring_soon_days")
        // The old on/off switch: read only to carry an "off" over
        val AUTO_LOOKUP_UNKNOWN = booleanPreferencesKey("auto_lookup_unknown")
        val UNKNOWN_BARCODE_LOOKUP = stringPreferencesKey("unknown_barcode_lookup")
        val PRODUCT_BRAND = booleanPreferencesKey("product_brand")
        val STOCK_SORT = stringPreferencesKey("stock_sort")
        // "person" or "due", like Basil Web's choresView
        val CHORES_VIEW = stringPreferencesKey("chores_view")
        val ENTITY_VIEWS = stringPreferencesKey("entity_views")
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
            unknownBarcodeLookup = prefs[Keys.UNKNOWN_BARCODE_LOOKUP]
                ?.let { saved -> UnknownBarcodeLookup.entries.firstOrNull { it.name == saved } }
                ?: if (prefs[Keys.AUTO_LOOKUP_UNKNOWN] == false) UnknownBarcodeLookup.OFF else UnknownBarcodeLookup.GROCY,
            productBrand = prefs[Keys.PRODUCT_BRAND] ?: false,
            stockSort = StockSort.fromName(prefs[Keys.STOCK_SORT]),
            choresByPerson = prefs[Keys.CHORES_VIEW] == "person",
            entityViews = EntityView.decode(prefs[Keys.ENTITY_VIEWS]),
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

    suspend fun setExpiringSoonDays(days: Int) {
        context.basilSettingsStore.edit { it[Keys.EXPIRING_SOON_DAYS] = days.coerceIn(1, MAX_DUE_SOON_DAYS) }
    }

    suspend fun setUnknownBarcodeLookup(lookup: UnknownBarcodeLookup) {
        context.basilSettingsStore.edit { it[Keys.UNKNOWN_BARCODE_LOOKUP] = lookup.name }
    }

    suspend fun setProductBrand(supported: Boolean) {
        context.basilSettingsStore.edit { it[Keys.PRODUCT_BRAND] = supported }
    }

    suspend fun setStockSort(sort: StockSort) {
        context.basilSettingsStore.edit { it[Keys.STOCK_SORT] = sort.name }
    }

    suspend fun setChoresByPerson(on: Boolean) {
        context.basilSettingsStore.edit { it[Keys.CHORES_VIEW] = if (on) "person" else "due" }
    }

    suspend fun setEntityView(entityId: Int, view: EntityView) {
        context.basilSettingsStore.edit {
            it[Keys.ENTITY_VIEWS] = EntityView.encode(EntityView.decode(it[Keys.ENTITY_VIEWS]) + (entityId to view))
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
