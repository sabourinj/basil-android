package com.basil.grocyscanner

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.basil.grocyscanner.data.Connectivity
import com.basil.grocyscanner.data.SecurePrefs
import com.basil.grocyscanner.data.remote.ActAs
import com.basil.grocyscanner.data.local.SettingsDataStore
import com.basil.grocyscanner.work.OfflineSyncWorker
import com.basil.grocyscanner.data.remote.BarcodeLookupRepository
import com.basil.grocyscanner.data.remote.GrocyUrlValidator
import com.basil.grocyscanner.data.repository.InventoryRepository
import com.basil.grocyscanner.notifications.LowStockCheckWorker
import com.basil.grocyscanner.notifications.LowStockNotifier
import com.basil.grocyscanner.data.local.BasilSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Holds what the Scan, Stock, Plan and Shop screens and the alerts share. The Grocy server
 * and key still come from Basil's own setup; [syncGrocyConnection] copies them over.
 */
class BasilApplication : Application(), ImageLoaderFactory {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Read by the image loader on every request, so kept in memory
    @Volatile private var latestSettings: BasilSettings? = null

    val settingsStore: SettingsDataStore by lazy { SettingsDataStore(this) }
    val lowStockNotifier: LowStockNotifier by lazy { LowStockNotifier(this) }
    private val lookupRepository: BarcodeLookupRepository by lazy { BarcodeLookupRepository() }

    val inventoryRepository: InventoryRepository by lazy {
        InventoryRepository(
            lookupRepository = lookupRepository,
            settingsStore = settingsStore,
            lowStockNotifier = lowStockNotifier,
            // Grocy's last replies, so the tabs open showing something
            cacheDir = java.io.File(cacheDir, "grocy"),
            // Not under the cache folder, which Android may empty: these are the user's changes
            pendingTicksFile = java.io.File(filesDir, "offline/shopping_ticks.json"),
            pendingChangesFile = java.io.File(filesDir, "offline/changes.json"),
            onTicksWaiting = { OfflineSyncWorker.enqueue(this) },
        )
    }

    override fun onCreate() {
        super.onCreate()
        // Before any request: an admin acting as someone else stays so until they stop
        runCatching { ActAs.load(SecurePrefs.get(this)) }
        lowStockNotifier.ensureChannel()
        Connectivity.start(this)
        // Every read's last answer, so every page shows something offline
        com.basil.grocyscanner.data.remote.ReplyCache.dir = java.io.File(cacheDir, "grocy/replies")
        appScope.launch {
            settingsStore.settingsFlow.collect {
                latestSettings = it
                // Acting started on a key Basil no longer signs in with (signed in again some other way)
                if (ActAs.acting && ActAs.userIdFor(it.grocyApiKey) == null) runCatching { ActAs.stop(SecurePrefs.get(this@BasilApplication)) }
                // Only this server's answers say whether Basil is online
                Connectivity.serverUrl = it.grocyServerUrl.trimEnd('/')
            }
        }
        // Changes left from last time go as soon as there's a network
        appScope.launch {
            if (inventoryRepository.hasPendingChanges()) OfflineSyncWorker.enqueue(this@BasilApplication)
        }
    }

    /** Points the tab screens at the Grocy server Basil was set up with. */
    suspend fun syncGrocyConnection(url: String, apiKey: String) {
        val normalized = (GrocyUrlValidator.validateAndNormalize(url) as? GrocyUrlValidator.ValidationResult.Valid)
            ?.normalizedBaseUrl ?: return
        val current = settingsStore.getCurrentSettings()
        if (current.grocyServerUrl != normalized || current.grocyApiKey != apiKey.trim()) {
            settingsStore.saveGrocyConfig(serverUrl = normalized, apiKey = apiKey)
        }
        LowStockCheckWorker.schedule(this)
        if (current.choreAlerts != com.basil.grocyscanner.data.local.ChoreAlerts.OFF) {
            com.basil.grocyscanner.notifications.ChoreCheckWorker.schedule(this)
        }
    }

    /** Logout: forget the server, so the next one connected starts clean. */
    suspend fun clearGrocyConnection() {
        ActAs.stop(SecurePrefs.get(this))
        // What the server said is the signed-out user's: not kept for whoever signs in next
        withContext(Dispatchers.IO) { com.basil.grocyscanner.data.remote.ReplyCache.clear() }
        settingsStore.clearGrocyConfig()
    }

    /**
     * Starts acting as [choice] for [by], or stops (null), then starts Basil again, as Basil Web
     * reloads: what was read from the server, here and kept on the phone, was the other user's.
     */
    suspend fun changeActing(choice: ActAs.Choice?, by: String) {
        withContext(Dispatchers.IO) {
            val prefs = SecurePrefs.get(this@BasilApplication)
            if (choice == null) ActAs.stop(prefs)
            else ActAs.start(prefs, settingsStore.getCurrentSettings().grocyApiKey, choice.id, choice.label, by)
            forgetServerCaches()
        }
        restart()
    }

    /** What Basil kept of the server's answers and the user's views, so the new user's are read afresh. */
    suspend fun forgetServerCaches() {
        java.io.File(cacheDir, "grocy").listFiles()?.forEach { it.deleteRecursively() }
        settingsStore.forgetViews()
    }

    /** Starts Basil again from its first screen, in a new process, so nothing is left in memory. */
    fun restart() {
        startActivity(android.content.Intent.makeRestartActivityTask(android.content.ComponentName(this, MainActivity::class.java)))
        Runtime.getRuntime().exit(0)
    }

    // Grocy serves product pictures only with the API key. The scanner's screens add the
    // header themselves; this covers the tab screens and notifications too.
    override fun newImageLoader(): ImageLoader {
        val imageClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request()
                val settings = latestSettings
                val apiKey = settings?.grocyApiKey?.trim().orEmpty()
                // Stored already normalized (see syncGrocyConnection)
                val baseUrl = settings?.grocyServerUrl?.takeIf { it.isNotBlank() }?.toHttpUrlOrNull()
                val isGrocyRequest = baseUrl != null && apiKey.isNotEmpty() &&
                    request.url.scheme == baseUrl.scheme &&
                    request.url.host.equals(baseUrl.host, ignoreCase = true) &&
                    request.url.port == baseUrl.port &&
                    request.url.encodedPath.startsWith(baseUrl.encodedPath)
                if (!isGrocyRequest) return@addInterceptor chain.proceed(request)
                val signed = request.newBuilder()
                if (request.header("GROCY-API-KEY") == null) signed.header("GROCY-API-KEY", apiKey)
                // Acting as someone else: pictures are fetched as them too
                val actAs = ActAs.headerFor(request.header("GROCY-API-KEY") ?: apiKey)
                if (actAs != null && request.header(ActAs.HEADER) == null) signed.header(ActAs.HEADER, actAs)
                chain.proceed(signed.build())
            }
            .build()

        return ImageLoader.Builder(this)
            .okHttpClient(imageClient)
            // Kept whatever the server says, so pictures show offline: Basil names every new picture
            // afresh, so a kept one never hides a changed one
            .respectCacheHeaders(false)
            .crossfade(true)
            .build()
    }
}
