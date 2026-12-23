package com.basil.grocyscanner.data.repository

import com.basil.grocyscanner.data.local.SettingsDataStore
import com.basil.grocyscanner.data.remote.ActAs
import com.basil.grocyscanner.data.remote.GrocyApi
import com.basil.grocyscanner.data.remote.GrocyClientFactory
import com.basil.grocyscanner.domain.model.ApiKeyInfo
import com.basil.grocyscanner.domain.model.NamedEntry
import com.basil.grocyscanner.domain.model.QuantityUnit
import com.basil.grocyscanner.domain.model.ServerAccount
import com.basil.grocyscanner.domain.model.ServerLists
import com.basil.grocyscanner.domain.model.ShoppingListNote
import com.basil.grocyscanner.domain.model.UnitConversion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/**
 * What Settings lists besides locations, groups and meals, read when it opens: Grocy's quantity
 * units, unit conversions, shopping lists and stores, and on Basil Server who is signed in. Changes
 * go through [GrocyInventoryDataSource.writeGrocyObject], like the other lists.
 */
class ServerListsSource(private val settingsStore: SettingsDataStore) {

    /** Everything, read at once; a list the server won't give (module access, an old grocy) is empty. */
    suspend fun load(basilServer: Boolean): Result<ServerLists> = call { api ->
        coroutineScope {
            val units = async { orNull { api.getQuantityUnits() }.orEmpty() }
            val conversions = async { orNull { api.getQuantityUnitConversions() }.orEmpty() }
            val lists = async { orNull { api.getShoppingLists() }.orEmpty() }
            val stores = async { orNull { api.getShoppingLocations() }.orEmpty() }
            val me = async { if (basilServer) orNull { api.getAdminMe() } else null }
            ServerLists(
                units = units.await().map {
                    QuantityUnit(it.id, it.name, it.namePlural.orEmpty(), plain(it.description))
                },
                conversions = conversions.await().map {
                    UnitConversion(it.id, it.productId, it.fromQuId, it.toQuId, it.factor ?: 0.0)
                },
                shoppingLists = lists.await().map { NamedEntry(it.id, it.name) },
                stores = stores.await().map { NamedEntry(it.id, it.name, plain(it.description)) },
                account = me.await()?.let { m ->
                    ServerAccount(
                        isAdmin = m.isAdmin,
                        userId = m.user?.id,
                        publicUrl = m.publicUrl?.takeIf { it.isNotBlank() },
                        actingBy = m.actingBy?.let { ActAs.nameOf(it) },
                        userName = m.user?.let { ActAs.nameOf(it) },
                    )
                },
                loaded = true,
            )
        }
    }

    /** The caller's keys as Basil Server lists them (an admin's list is every key). */
    suspend fun apiKeys(): Result<List<ApiKeyInfo>> = call { api ->
        api.getApiKeys().map { ApiKeyInfo(it.id, it.description, it.userId, it.keyType, it.lastUsed, it.preview) }
    }

    /** Everyone an admin may act as: the server's users but [myId]. */
    suspend fun actAsChoices(myId: Int?): Result<List<ActAs.Choice>> = call { api -> ActAs.choices(api.getUsers(), myId) }

    suspend fun revokeApiKey(id: Int): Result<Unit> = call { api ->
        api.revokeApiKey(id).orThrow()
        Unit
    }

    private fun plain(html: String?): String = ShoppingListNote.htmlToPlainText(html.orEmpty()).trim()

    private suspend fun <T> call(block: suspend (GrocyApi) -> T): Result<T> = try {
        val settings = settingsStore.getCurrentSettings()
        check(settings.isGrocyConfigured) { "The server URL and API key are not set up." }
        val api = GrocyClientFactory.create(settings.grocyServerUrl, settings.grocyApiKey)
        Result.success(withContext(Dispatchers.IO) { block(api) })
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(IllegalStateException(GrocyHouseholdSource.messageOf(e), e))
    }

    private suspend fun <T> orNull(block: suspend () -> T): T? = try {
        block()
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        null
    }
}
