package com.basil.grocyscanner.data

import com.basil.grocyscanner.domain.model.EntityView
import com.basil.grocyscanner.domain.model.StockSort
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Basil Server's /api/basil/me/views: how this user likes their lists shown. Null or missing is the default. */
@Serializable
data class BasilViewsDto(
    @SerialName("stock_sort") val stockSort: String? = null,
    // Stock's view: "list", "grid" or "tiles", null for the default (grid). A server that leaves it out
    // (before 0.8.43) doesn't keep it: then it reads VIEW_NOT_KEPT, and this device keeps its own
    @SerialName("stock_view") val stockView: String? = ViewPrefs.VIEW_NOT_KEPT,
    // "when" or "person"
    @SerialName("chores_view") val choresView: String? = null,
    @SerialName("chores_mine") val choresMine: Boolean = false,
    // How many days Plan shows: 1, 3, 5 or 7, null for the default. A server that leaves it out (before
    // 0.8.15) doesn't keep it: then it reads NOT_KEPT, and this device keeps its own
    @SerialName("plan_days") val planDays: Int? = ViewPrefs.NOT_KEPT,
    // Custom entity id to "list", "grid" or "tiles"
    val entities: Map<String, String> = emptyMap(),
)

/**
 * The views as this device keeps them. Null is "never chosen here", so the first sync can tell
 * a choice from a default.
 */
data class LocalViews(
    val stockSort: StockSort? = null,
    val stockView: EntityView? = null,
    val choresByPerson: Boolean? = null,
    val choresMine: Boolean? = null,
    val entities: Map<Int, EntityView> = emptyMap(),
    val planDays: Int? = null,
)

/**
 * Stock's sort and view, Chores' view and My turn, and each custom list's view. On Basil Server
 * (view_prefs) they're the user's, kept by the server, so they follow them to every device; this
 * device keeps a copy (SettingsDataStore) for offline use, and changes made offline wait in a patch
 * until the server takes them. On grocy they're this device's alone.
 */
object ViewPrefs {
    /** [BasilViewsDto.planDays] from a server that doesn't keep Plan's days to show. */
    const val NOT_KEPT = -1

    /** [BasilViewsDto.stockView] from a server that doesn't keep Stock's view. */
    const val VIEW_NOT_KEPT = "not_kept"

    private val PLAN_DAYS = listOf(1, 3, 5, 7)

    /** The server keeps Plan's days to show for the user. */
    fun keepsPlanDays(dto: BasilViewsDto): Boolean = dto.planDays != NOT_KEPT

    fun planDaysFromServer(value: Int?): Int? = value?.takeIf { it in PLAN_DAYS }

    /** The server keeps Stock's view for the user. */
    fun keepsStockView(dto: BasilViewsDto): Boolean = dto.stockView != VIEW_NOT_KEPT

    // Stock's view takes the same three names as a custom list's
    fun stockViewFromServer(value: String?): EntityView? = value?.takeIf { it != VIEW_NOT_KEPT }?.let(EntityView::fromName)

    /** Sends a patch to Basil Server; the whole object back when it took it, null when it couldn't. */
    @Volatile var serverSave: (suspend (JsonObject) -> BasilViewsDto?)? = null

    /** Reads the server's views again (a refresh); null where the server doesn't keep them. */
    @Volatile var resync: (suspend () -> Unit)? = null

    fun sortToServer(sort: StockSort): String = sort.name.lowercase()

    fun sortFromServer(value: String?): StockSort? = StockSort.entries.firstOrNull { it.name.equals(value, ignoreCase = true) }

    fun choresViewToServer(byPerson: Boolean): String = if (byPerson) "person" else "when"

    fun choresViewFromServer(value: String?): Boolean? = when (value) {
        "person" -> true
        "when" -> false
        else -> null
    }

    fun entityViewToServer(view: EntityView): String = view.name.lowercase()

    fun fromServer(dto: BasilViewsDto) = LocalViews(
        stockSort = sortFromServer(dto.stockSort),
        stockView = stockViewFromServer(dto.stockView),
        choresByPerson = choresViewFromServer(dto.choresView),
        choresMine = dto.choresMine,
        entities = dto.entities.mapNotNull { (id, view) ->
            val entityId = id.toIntOrNull() ?: return@mapNotNull null
            EntityView.fromName(view)?.let { entityId to it }
        }.toMap(),
        planDays = planDaysFromServer(dto.planDays),
    )

    /** The server has nothing set for this user: every view is its default. */
    fun isEmpty(dto: BasilViewsDto): Boolean =
        sortFromServer(dto.stockSort) == null && stockViewFromServer(dto.stockView) == null &&
            choresViewFromServer(dto.choresView) == null && !dto.choresMine &&
            dto.entities.isEmpty() && planDaysFromServer(dto.planDays) == null

    /** This device has chosen something. My turn off is the default, so it doesn't count. */
    fun hasLocal(local: LocalViews): Boolean =
        local.stockSort != null || local.stockView != null || local.choresByPerson != null || local.choresMine == true ||
            local.entities.isNotEmpty() || local.planDays != null

    /** Everything this device has chosen, as a PUT body. */
    fun upload(local: LocalViews): JsonObject = buildMap {
        local.stockSort?.let { put("stock_sort", JsonPrimitive(sortToServer(it))) }
        local.stockView?.let { put("stock_view", JsonPrimitive(entityViewToServer(it))) }
        local.choresByPerson?.let { put("chores_view", JsonPrimitive(choresViewToServer(it))) }
        local.choresMine?.let { put("chores_mine", JsonPrimitive(it)) }
        local.planDays?.let { put("plan_days", JsonPrimitive(it)) }
        if (local.entities.isNotEmpty()) {
            put("entities", JsonObject(local.entities.entries.associate { (id, view) -> id.toString() to JsonPrimitive(entityViewToServer(view)) }))
        }
    }.let(::JsonObject)

    fun stockSortPatch(sort: StockSort) = JsonObject(mapOf("stock_sort" to JsonPrimitive(sortToServer(sort))))

    fun stockViewPatch(view: EntityView) = JsonObject(mapOf("stock_view" to JsonPrimitive(entityViewToServer(view))))

    fun choresViewPatch(byPerson: Boolean) = JsonObject(mapOf("chores_view" to JsonPrimitive(choresViewToServer(byPerson))))

    fun choresMinePatch(on: Boolean) = JsonObject(mapOf("chores_mine" to JsonPrimitive(on)))

    /** Chores' view as the server keeps it: Mine is chores_mine; the other two are chores_view, with Mine off. */
    fun choresViewPatch(view: com.basil.grocyscanner.domain.model.ChoresView): JsonObject = when (view) {
        com.basil.grocyscanner.domain.model.ChoresView.MINE -> choresMinePatch(true)
        else -> JsonObject(
            mapOf(
                "chores_view" to JsonPrimitive(choresViewToServer(view == com.basil.grocyscanner.domain.model.ChoresView.PERSON)),
                "chores_mine" to JsonPrimitive(false),
            ),
        )
    }

    fun planDaysPatch(days: Int) = JsonObject(mapOf("plan_days" to JsonPrimitive(days)))

    fun entityViewPatch(entityId: Int, view: EntityView?) = JsonObject(
        mapOf("entities" to JsonObject(mapOf(entityId.toString() to (view?.let { JsonPrimitive(entityViewToServer(it)) } ?: JsonNull)))),
    )

    /** [later] on top of [earlier], as the server would take them one after the other: entities merge by id. */
    fun merge(earlier: JsonObject, later: JsonObject): JsonObject {
        val merged = earlier.toMutableMap<String, JsonElement>()
        later.forEach { (key, value) ->
            val before = merged[key]
            merged[key] = if (key == "entities" && before is JsonObject && value is JsonObject) JsonObject(before + value) else value
        }
        return JsonObject(merged)
    }

    /**
     * What to send when the app syncs with the server's [server] views, or null to just take them.
     * A server with nothing set gets everything this device chose, once, so nothing resets; otherwise
     * changes made here while the server couldn't take them ([pending]) go up first. Days to show and
     * Stock's view came later, so a server that keeps one but has none for the user gets this device's,
     * once, on its own.
     */
    fun plan(server: BasilViewsDto, local: LocalViews, pending: JsonObject): JsonObject? {
        if (isEmpty(server) && hasLocal(local)) return upload(local)
        val days = local.planDays
            ?.takeIf { keepsPlanDays(server) && planDaysFromServer(server.planDays) == null }
            ?.let(::planDaysPatch)
        val view = local.stockView
            ?.takeIf { keepsStockView(server) && stockViewFromServer(server.stockView) == null }
            ?.let(::stockViewPatch)
        val body = listOfNotNull(days, view, pending).reduce(::merge)
        return body.takeIf { it.isNotEmpty() }
    }
}
