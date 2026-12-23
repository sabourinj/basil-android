package com.basil.grocyscanner.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.basil.grocyscanner.R
import com.basil.grocyscanner.data.local.BasilSettings
import com.basil.grocyscanner.data.local.DatabaseBackendMode
import com.basil.grocyscanner.data.local.SettingsDataStore
import com.basil.grocyscanner.data.remote.GrocyClientFactory
import com.basil.grocyscanner.data.remote.GrocyMapper
import com.basil.grocyscanner.domain.model.ExpirationHelper
import com.basil.grocyscanner.domain.model.InventoryItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.TimeUnit

class LowStockCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = SettingsDataStore(applicationContext).getCurrentSettings()
        if (!settings.notificationsEnabled && !settings.expiringAlertsEnabled) {
            return Result.success()
        }
        // Alerts are the admin's own: none while acting as someone else
        if (com.basil.grocyscanner.data.remote.ActAs.acting) return Result.success()

        return checkGrocyAlerts(settings)
    }

    private suspend fun checkGrocyAlerts(settings: BasilSettings): Result {
        if (!settings.isGrocyConfigured) return Result.success()
        return try {
            val api = GrocyClientFactory.create(settings.grocyServerUrl, settings.grocyApiKey)
            val items = coroutineScope {
                val stockDeferred = async { api.getCurrentStockIfAllowed() }
                val productsDeferred = async { api.getProducts() }
                val locationsDeferred = async { api.getLocations() }
                val groupsDeferred = async { api.getProductGroups() }
                val unitsDeferred = async { api.getQuantityUnits() }
                val barcodesDeferred = async { api.getProductBarcodes() }

                // Without Stock (Basil Server's None) there's nothing to alert about
                val stock = stockDeferred.await() ?: return@coroutineScope emptyList()
                val products = productsDeferred.await()
                val locations = locationsDeferred.await()
                val groups = groupsDeferred.await()
                val units = unitsDeferred.await()
                val barcodes = barcodesDeferred.await()

                val locationStockEntries = locations
                    .filter { it.id > 0 }
                    .map { loc ->
                        async {
                            runCatching {
                                api.getLocationStockEntries(loc.id).map { entry ->
                                    if ((entry.locationId ?: 0) <= 0) {
                                        entry.copy(locationId = loc.id)
                                    } else {
                                        entry
                                    }
                                }
                            }.getOrElse { emptyList() }
                        }
                    }
                    .awaitAll()
                    .flatten()

                GrocyMapper.toDomainItems(
                    products = products,
                    stockEntries = stock,
                    locations = locations,
                    productGroups = groups,
                    quantityUnits = units,
                    productBarcodes = barcodes,
                    settings = settings,
                    locationStockEntries = locationStockEntries,
                )
            }

            dispatchAlerts(items, settings)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private suspend fun dispatchAlerts(items: List<InventoryItem>, settings: BasilSettings) {
        val notifier = LowStockNotifier(applicationContext)
        if (settings.notificationsEnabled) {
            val lowItems = items.filter { it.isLowStock }.distinctBy { it.productKey }
            // Like the expiring alert: only when a product runs low or runs out since the last one
            val keys = lowItems.map { ExpiringAlertMemory.lowStockKey(it.productKey, it.isOutOfStock) }.toSet()
            val prefs = applicationContext.getSharedPreferences(ALERT_PREFS, Context.MODE_PRIVATE)
            val previous = prefs.getStringSet(SENT_LOW_STOCK, emptySet()).orEmpty()
            if (lowItems.isNotEmpty() && ExpiringAlertMemory.shouldAlert(previous, keys)) {
                notifier.notifyLowStockSummary(lowItems)
            }
            prefs.edit().putStringSet(SENT_LOW_STOCK, keys).apply()
        }
        if (settings.expiringAlertsEnabled) {
            val expiringItems = items.filter {
                ExpirationHelper.isExpiringSoon(it, settings.expiringSoonDays)
            }
            // Alert only when something comes due or moves on a stage since the last alert
            val keys = expiringItems.mapNotNull { item ->
                ExpirationHelper.daysUntilExpiration(item.bestBeforeDate)?.let { days ->
                    ExpiringAlertMemory.key(item.id, item.bestBeforeDate, days)
                }
            }.toSet()
            val prefs = applicationContext.getSharedPreferences(ALERT_PREFS, Context.MODE_PRIVATE)
            val previous = prefs.getStringSet(SENT_EXPIRING, emptySet()).orEmpty()
            if (expiringItems.isNotEmpty() && ExpiringAlertMemory.shouldAlert(previous, keys)) {
                notifier.notifyExpiringSoonSummary(expiringItems, settings.expiringSoonDays)
            }
            // What's no longer due drops out, so it alerts again if it comes back
            prefs.edit().putStringSet(SENT_EXPIRING, keys).apply()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "basil_low_stock_periodic_check"
        private const val ALERT_PREFS = "basil_alerts"
        private const val SENT_EXPIRING = "sent_expiring"
        private const val SENT_LOW_STOCK = "sent_low_stock"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<LowStockCheckWorker>(
                repeatInterval = 12,
                repeatIntervalTimeUnit = TimeUnit.HOURS,
            ).build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
