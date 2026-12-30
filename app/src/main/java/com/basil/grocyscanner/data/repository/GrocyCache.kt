package com.basil.grocyscanner.data.repository

import android.util.Log
import com.basil.grocyscanner.data.remote.GrocyFeatures
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocyLocationDto
import com.basil.grocyscanner.data.remote.GrocyLocationStockEntryDto
import com.basil.grocyscanner.data.remote.GrocyMealPlanEntryDto
import com.basil.grocyscanner.data.remote.GrocyMealPlanSectionDto
import com.basil.grocyscanner.data.remote.GrocyProductBarcodeDto
import com.basil.grocyscanner.data.remote.GrocyProductDto
import com.basil.grocyscanner.data.remote.GrocyProductGroupDto
import com.basil.grocyscanner.data.remote.GrocyQuantityUnitDto
import com.basil.grocyscanner.data.remote.GrocyRecipeDto
import com.basil.grocyscanner.data.remote.GrocyRecipeFulfillmentDto
import com.basil.grocyscanner.data.remote.GrocyShoppingListDto
import com.basil.grocyscanner.data.remote.GrocyShoppingListItemDto
import com.basil.grocyscanner.data.remote.GrocyShoppingLocationDto
import com.basil.grocyscanner.data.remote.GrocyStockEntryDto
import com.basil.grocyscanner.data.remote.GrocyUserEntityDto
import com.basil.grocyscanner.data.remote.GrocyUserDto
import com.basil.grocyscanner.data.remote.GrocyUserfieldDto
import kotlinx.serialization.Serializable
import java.io.File

/** Grocy's replies behind Stock and Shop, as last fetched from [serverUrl]. */
@Serializable
data class InventoryCacheBundle(
    val serverUrl: String,
    val stock: List<GrocyStockEntryDto>,
    val products: List<GrocyProductDto>,
    val locations: List<GrocyLocationDto>,
    val groups: List<GrocyProductGroupDto>,
    val units: List<GrocyQuantityUnitDto>,
    val barcodes: List<GrocyProductBarcodeDto>,
    val shoppingListEntries: List<GrocyShoppingListItemDto>,
    val shoppingLists: List<GrocyShoppingListDto>,
    val locationStockEntries: List<GrocyLocationStockEntryDto>,
    // Missing from a cache an older Basil wrote
    val stores: List<GrocyShoppingLocationDto> = emptyList(),
)

/** Grocy's replies behind one week of the Plan tab, starting [start] (yyyy-MM-dd). */
@Serializable
data class MealPlanCacheBundle(
    val serverUrl: String,
    val start: String,
    val entries: List<GrocyMealPlanEntryDto>,
    val sections: List<GrocyMealPlanSectionDto>,
    val recipes: List<GrocyRecipeDto>,
    val fulfillment: List<GrocyRecipeFulfillmentDto>,
    val products: List<GrocyProductDto>,
    val units: List<GrocyQuantityUnitDto>,
    // Basil Server's school meals hidden for the week's days
    val hiddenSchool: List<com.basil.grocyscanner.data.remote.HiddenSchoolMealDto> = emptyList(),
)

/**
 * What the menu is built from, as last read for [account] (a hash of the API key: another user
 * has other access) on [serverUrl]: the feature flags with this user's module levels, and the
 * custom entities with their fields. Basil starts from it, so the tab bar doesn't shift once
 * the server answers.
 */
@Serializable
data class MenuCacheBundle(
    val serverUrl: String,
    val account: String,
    val features: GrocyFeatures? = null,
    val entities: List<GrocyUserEntityDto>? = null,
    val fields: List<GrocyUserfieldDto> = emptyList(),
    // The household's people, read when a list has a People field
    val users: List<GrocyUserDto> = emptyList(),
)

/**
 * Keeps the last Grocy replies on disk, so Stock, Shop and Plan show what they showed
 * last time the moment Basil opens, and then update from Grocy behind it. Replies are
 * kept raw and mapped again on load, so a cache from an older Basil still reads. A
 * cache from another server than the one Basil is set to is ignored. Nothing here
 * throws: a missing or unreadable cache is just no cache.
 */
class GrocyCache(private val dir: File?) {

    fun readInventory(serverUrl: String): InventoryCacheBundle? =
        read(INVENTORY_FILE) { GrocyJson.decodeFromString<InventoryCacheBundle>(it) }?.takeIf { it.serverUrl == serverUrl }

    fun writeInventory(bundle: InventoryCacheBundle) =
        write(INVENTORY_FILE) { GrocyJson.encodeToString(bundle) }

    fun readMenu(serverUrl: String, account: String): MenuCacheBundle? =
        read(MENU_FILE) { GrocyJson.decodeFromString<MenuCacheBundle>(it) }
            ?.takeIf { it.serverUrl == serverUrl && it.account == account }

    /** Saves [change] over what's kept for this server and account (a fresh bundle for another). */
    @Synchronized
    fun updateMenu(serverUrl: String, account: String, change: (MenuCacheBundle) -> MenuCacheBundle) {
        val now = readMenu(serverUrl, account) ?: MenuCacheBundle(serverUrl, account)
        write(MENU_FILE) { GrocyJson.encodeToString(change(now)) }
    }

    fun readMealPlan(serverUrl: String, start: String): MealPlanCacheBundle? =
        read(mealPlanFile(start)) { GrocyJson.decodeFromString<MealPlanCacheBundle>(it) }?.takeIf { it.serverUrl == serverUrl }

    /**
     * The plan for the week from [start] as well as the saved weeks can tell: that exact week
     * if it was saved, otherwise pieced together from the weeks saved around it (Plan's
     * "Next 7 days" starts on a new day each day, so offline it rarely has its own file).
     */
    fun readMealPlanCovering(serverUrl: String, start: String): MealPlanCacheBundle? {
        readMealPlan(serverUrl, start)?.let { return it }
        val saved = dir?.listFiles { f -> f.name.startsWith(MEAL_PLAN_PREFIX) && f.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() }
            ?.mapNotNull { f -> read(f.name) { GrocyJson.decodeFromString<MealPlanCacheBundle>(it) }?.takeIf { it.serverUrl == serverUrl } }
            .orEmpty()
        return mergeMealPlanWeeks(saved, start)
    }

    /** Meal plan entry [entryId] as last saved from [serverUrl], from the newest saved week that has it. */
    fun findMealPlanEntry(serverUrl: String, entryId: Int): GrocyMealPlanEntryDto? =
        dir?.listFiles { f -> f.name.startsWith(MEAL_PLAN_PREFIX) && f.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() }
            ?.firstNotNullOfOrNull { f ->
                read(f.name) { GrocyJson.decodeFromString<MealPlanCacheBundle>(it) }
                    ?.takeIf { it.serverUrl == serverUrl }
                    ?.entries?.firstOrNull { it.id == entryId }
            }

    fun writeMealPlan(bundle: MealPlanCacheBundle) {
        write(mealPlanFile(bundle.start)) { GrocyJson.encodeToString(bundle) }
        // Only the most recent weeks are worth keeping
        dir?.listFiles { f -> f.name.startsWith(MEAL_PLAN_PREFIX) }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(MEAL_PLAN_WEEKS_KEPT)
            ?.forEach { it.delete() }
    }

    private fun mealPlanFile(start: String) = "$MEAL_PLAN_PREFIX$start.json"

    private fun <T> read(name: String, parse: (String) -> T?): T? {
        val file = dir?.let { File(it, name) }?.takeIf { it.isFile } ?: return null
        return try {
            parse(file.readText())
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't read cached $name: ${e.message}")
            file.delete()
            null
        }
    }

    private fun write(name: String, json: () -> String) {
        val folder = dir ?: return
        try {
            folder.mkdirs()
            // Written beside it, then swapped in, so a half-written file is never read
            val temp = File(folder, "$name.tmp")
            temp.writeText(json())
            if (!temp.renameTo(File(folder, name))) {
                File(folder, name).delete()
                temp.renameTo(File(folder, name))
            }
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't cache $name: ${e.message}")
        }
    }

    private companion object {
        const val TAG = "GrocyCache"
        const val INVENTORY_FILE = "inventory.json"
        const val MENU_FILE = "menu.json"
        const val MEAL_PLAN_PREFIX = "meal_plan_"
        const val MEAL_PLAN_WEEKS_KEPT = 4
    }
}

/**
 * The week from [start] (yyyy-MM-dd) out of saved weeks, newest first: each saved week
 * vouches for the days it covered (the day before its start through six after), so a
 * day is taken from the newest week that covered it. Sections, recipes, products and
 * units come from the newest week. Null if no saved week covers any of those days.
 */
fun mergeMealPlanWeeks(newestFirst: List<MealPlanCacheBundle>, start: String): MealPlanCacheBundle? {
    val from = runCatching { java.time.LocalDate.parse(start) }.getOrNull() ?: return null
    val wanted = (-1L..6L).map { from.plusDays(it) }
    fun covers(bundle: MealPlanCacheBundle): List<java.time.LocalDate> {
        val s = runCatching { java.time.LocalDate.parse(bundle.start) }.getOrNull() ?: return emptyList()
        return (-1L..6L).map { s.plusDays(it) }
    }
    val dayFrom = wanted.associateWith { day -> newestFirst.firstOrNull { day in covers(it) } }
    if (dayFrom.values.all { it == null }) return null
    val entries = dayFrom.flatMap { (day, bundle) ->
        bundle?.entries?.filter { it.day.take(10) == day.toString() }.orEmpty()
    }
    val newest = newestFirst.first()
    return newest.copy(start = start, entries = entries)
}
