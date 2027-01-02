package com.basil.grocyscanner.data.remote

import com.basil.grocyscanner.domain.model.Chore
import com.basil.grocyscanner.domain.model.ChoreLogEntry
import com.basil.grocyscanner.domain.model.ChorePerson
import com.basil.grocyscanner.domain.model.ChoreRights
import com.basil.grocyscanner.domain.model.EntityItem
import com.basil.grocyscanner.domain.model.EntityValues
import com.basil.grocyscanner.domain.model.UserEntity
import com.basil.grocyscanner.domain.model.UserField
import com.basil.grocyscanner.domain.model.ChoreSchedule
import com.basil.grocyscanner.domain.model.ShoppingListNote
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import java.time.LocalDate
import java.util.Locale

/**
 * What Grocy has turned on (its feature flags, as /system/config gives them), and on Basil Server
 * what this user may do in each module: None, View, Mine, Edit or Manage ([modules], from
 * /basil/me/modules; Mine only where the server has access_mine). Null [modules] means everything is allowed, as on grocy. Saved on the
 * device as last read (GrocyCache), so the menu starts as it was.
 */
@Serializable
data class GrocyFeatures(
    val recipes: Boolean = true,
    val chores: Boolean = true,
    val mealPlan: Boolean = true,
    val modules: Map<String, String>? = null,
    // An admin on Basil Server; grocy has no such check, so anyone there counts
    val admin: Boolean = true,
    // Basil Server: custom fields that scan a barcode, and that look their code up (grocy has neither)
    val fieldScan: Boolean = false,
    val fieldLookup: Boolean = false,
    // Basil Server lists the outside sources in use, for Attributions (/basil/attributions)
    val attributions: Boolean = false,
    // Basil Server: a custom field can be a Log (field_log)
    val fieldLog: Boolean = false,
    // Basil Server: a custom field can hold people (user_fields)
    val userFields: Boolean = false,
    // Basil Server: a meal period can stop being suggested (meal_suggest); a list can turn labels off (label_switch)
    val mealSuggest: Boolean = false,
    val labelSwitch: Boolean = false,
    // Basil Server: custom entities' items have codes of their own and print labels (item_labels)
    val itemLabels: Boolean = false,
    // Basil Server: a custom entity's cards may leave out its items' codes (codes_on_cards)
    val codesOnCards: Boolean = false,
    // Grocy's label printer is turned on (FEATURE_FLAG_LABEL_PRINTER), so Print label shows
    val labelPrinter: Boolean = true,
    // Basil Server: recipes keep their instructions as steps (recipe_steps)
    val recipeSteps: Boolean = false,
    // Basil Server: ingredient amounts that look like the wrong unit are asked about (recipe_amount_checks)
    val recipeAmountChecks: Boolean = false,
    // Basil Server: people ask for recipes to be made, and Recipes has a Requested filter (recipe_requests)
    val recipeRequests: Boolean = false,
    // Basil Server: a recipe can be shared as a public link (recipe_share)
    val recipeShare: Boolean = false,
    // Basil Server: a recipe keeps ingredients linked to no product, and an import makes no products (recipe_text_ingredients)
    val recipeTextIngredients: Boolean = false,
    // Basil Server: the household's pantry staples, one list for meal ideas and recipe import (pantry_staples)
    val pantryStaples: Boolean = false,
    // Basil Server: an imported PDF's dish photo can be the recipe's picture (recipe_pdf_picture)
    val recipePdfPicture: Boolean = false,
    // Basil Server: Dashboards, and a custom entity's Show on Dashboards (dashboards)
    val dashboards: Boolean = false,
    // Basil Server: Gemini's insights on Dashboards, where it has a key and this user may use AI (dashboard_insights)
    val dashboardInsights: Boolean = false,
    // Basil Server: a chore can be paused for a stretch of days (chore_pause)
    val chorePause: Boolean = false,
    // Basil Server: a shopping list note's product group and store (shopping_note_details)
    val shoppingNoteDetails: Boolean = false,
    // Basil Server: To review, new products waiting to be looked over (product_review)
    val productReview: Boolean = false,
    // Basil Server: To review's Share with Open Food Facts, where the admin set up an OFF account (off_contribute)
    val offContribute: Boolean = false,
    // Basil Server: Activity, what's happened across the household (activity)
    val activity: Boolean = false,
    // Basil Server: Activity filtered by who and which device (activity_filters)
    val activityFilters: Boolean = false,
    // Basil Server 0.8.50: Activity's filters as a custom list's, with a search (activity_filters_2)
    val activityFilters2: Boolean = false,
    // Basil Server: a purchase lowers or ticks its shopping list item, and its undo puts it back
    // (purchase_settles_list), so Scan has the list read again after either. Grocy leaves the list be.
    val purchaseSettlesList: Boolean = false,
    // Grocy's several shopping lists (FEATURE_FLAG_SHOPPINGLIST_MULTIPLE_LISTS) and stores with prices
    // (FEATURE_FLAG_STOCK_PRICE_TRACKING): Settings lists them, as Basil Web does
    val multipleLists: Boolean = true,
    val priceTracking: Boolean = true,
    // The server is Basil Server, not grocy
    val basilServer: Boolean = false,
    // Basil Server: an admin may act as another user (act_as)
    val actAs: Boolean = false,
    // The signed-in user's id, read where the server has the Mine level (access_mine): what Mine
    // lets them change is what's theirs. Null where it isn't read.
    val myUserId: Int? = null,
) {
    /** Whether this user has at least [level] ("view", "mine", "edit" or "manage") in [module]. */
    fun can(module: String, level: String): Boolean {
        val have = modules ?: return true
        return rank(have[module] ?: "edit") >= rank(level)
    }

    /** Stock and the shopping list show unless they're None; Scan adds and consumes, so needs Edit. */
    val stock: Boolean get() = can("stock", "view")
    val scan: Boolean get() = can("stock", "edit")
    val shoppingList: Boolean get() = can("shopping_list", "view")

    /**
     * The Dashboards page shows where the server has it and this user isn't None on it (Basil Server
     * 0.8.17). [dashboards] alone is the server's feature, which a custom entity's Show on Dashboards needs.
     */
    val dashboardsPage: Boolean get() = dashboards && can("dashboards", "view")

    /** To review shows where the server has it (Basil Server 0.8.30), for admins and anyone with Manage on Stock. */
    val recentPage: Boolean get() = productReview && can("stock", "manage")

    /** Share with Open Food Facts shows on To review's fix card where the server has an OFF account (Basil Server 0.8.53). */
    val offShare: Boolean get() = offContribute && recentPage

    /** This user manages some module; an admin manages them all, and so does anyone on a grocy (no levels). */
    val managesAny: Boolean get() = admin || modules?.let { m -> m.values.any { it == "manage" } } ?: true

    /** Activity's timeline shows where the server has it (Basil Server 0.8.32), for anyone who manages something. */
    val activityFeed: Boolean get() = activity && managesAny

    /** The Activity page: its timeline, or To review alone on a server before 0.8.32. */
    val activityPage: Boolean get() = activityFeed || recentPage

    /** A custom entity's level key. */
    fun canEntity(id: Int, level: String): Boolean = can("entity:$id", level)

    /**
     * Mine on [module] (Basil Server's access_mine; Chores and custom entities): everything shows as
     * with View, and only what's this user's can be changed. Never on grocy.
     */
    fun isMine(module: String): Boolean = modules?.get(module) == "mine"

    /** What this user may do with chores: everything from Edit up; with Mine, their own turn only. */
    val choreRights: ChoreRights
        get() = when {
            can("chores", "edit") -> ChoreRights(track = true, myUserId = myUserId)
            isMine("chores") -> ChoreRights(track = true, onlyMine = true, myUserId = myUserId)
            else -> ChoreRights(track = false, myUserId = myUserId)
        }

    /**
     * Whether this user may change [item] of [entity] (null: a new one): Edit on the list, or Mine
     * and one of its people fields names them. Mine never adds an item.
     */
    fun canEditItem(entity: UserEntity, item: EntityItem?): Boolean =
        canEntity(entity.id, "edit") ||
            (item != null && isMine("entity:${entity.id}") && EntityValues.namesUser(entity, item, myUserId))

    /** The fields of [entity] this user may not change on an item they may: with Mine, its people fields. */
    fun lockedFields(entity: UserEntity): Set<String> =
        if (canEntity(entity.id, "edit") || !isMine("entity:${entity.id}")) emptySet()
        else entity.fields.filter { it.type == UserField.PEOPLE }.map { it.name }.toSet()

    /** Deleting an item needs Edit: Mine never deletes, its own included. */
    fun canDeleteItem(entity: UserEntity): Boolean = canEntity(entity.id, "edit")

    /** A new custom entity is an admin's to add on Basil Server; changing one needs its Manage. */
    val canAddEntity: Boolean get() = admin

    /** The flags with this user's levels folded in: a module that is None is off. */
    fun withModules(levels: Map<String, String>?): GrocyFeatures {
        val with = copy(modules = levels)
        return with.copy(
            recipes = recipes && with.can("recipes", "view"),
            chores = chores && with.can("chores", "view"),
            mealPlan = mealPlan && with.can("meal_plan", "view"),
        )
    }

    companion object {
        // Mine sits between View and Edit: it sees what View sees, and changes less than Edit
        internal val LEVELS = listOf("none", "view", "mine", "edit", "manage")
        // A level this app doesn't know reads as Edit, as before levels were sent
        internal fun rank(level: String): Int = LEVELS.indexOf(level).let { if (it < 0) LEVELS.indexOf("edit") else it }

        /** Grocy's flags; one it doesn't send is on, as on a Grocy too old to have it. */
        fun from(config: JsonObject): GrocyFeatures {
            fun flag(name: String): Boolean {
                val value = config[name] as? JsonPrimitive ?: return true
                value.booleanOrNull?.let { return it }
                return when (value.contentOrNull?.trim()?.lowercase()) {
                    "0", "false", "" -> false
                    else -> true
                }
            }
            return GrocyFeatures(
                recipes = flag("FEATURE_FLAG_RECIPES"),
                chores = flag("FEATURE_FLAG_CHORES"),
                mealPlan = flag("FEATURE_FLAG_RECIPES_MEALPLAN"),
                labelPrinter = flag("FEATURE_FLAG_LABEL_PRINTER"),
                multipleLists = flag("FEATURE_FLAG_SHOPPINGLIST_MULTIPLE_LISTS"),
                priceTracking = flag("FEATURE_FLAG_STOCK_PRICE_TRACKING"),
            )
        }
    }
}

/** Turns Grocy's chores, their definitions and log into what Chores shows. */
object ChoreMapper {

    /** The active chores, each from /chores joined with its definition. */
    fun toChores(
        current: List<GrocyChoreCurrentDto>,
        definitions: List<GrocyChoreDto>,
        users: List<GrocyUserDto>,
        locale: Locale = Locale.getDefault(),
    ): List<Chore> {
        val defsById = definitions.associateBy { it.id }
        val usersById = users.associateBy { it.id }
        return current.mapNotNull { row ->
            val def = defsById[row.choreId]
            if (def != null && def.active == 0) return@mapNotNull null
            val description = ShoppingListNote.htmlToPlainText(def?.description.orEmpty())
            val assignee = row.nextExecutionAssignedUser
                ?: row.nextExecutionAssignedToUserId?.let(usersById::get)
            Chore(
                id = row.choreId,
                name = row.choreName?.trim()?.takeIf { it.isNotEmpty() }
                    ?: def?.name?.trim()?.takeIf { it.isNotEmpty() }
                    ?: "Chore",
                description = description,
                schedule = ChoreSchedule.scheduleText(def?.periodType, def?.periodInterval, def?.periodConfig, def?.periodDays, locale),
                lastTracked = ChoreSchedule.parseTime(row.lastTrackedTime),
                nextDue = ChoreSchedule.parseTime(row.nextEstimatedExecutionTime),
                dateOnly = (row.trackDateOnly ?: def?.trackDateOnly) == 1,
                assigneeId = row.nextExecutionAssignedToUserId,
                assigneeName = assignee?.let { choreName(it, users) }?.takeIf { it.isNotEmpty() },
                listed = ChoreSchedule.listedText(description),
                consumesProduct = def?.consumeProductOnExecution == 1 && def.productId != null,
                rotation = rotationOf(def),
                pausedFrom = row.pausedFrom?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() },
                pausedUntil = row.pausedUntil?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() },
                paused = row.isPaused == 1,
                rescheduled = row.isRescheduled == 1,
                reassigned = row.isReassigned == 1,
            )
        }
    }

    /** Who takes turns at [def]: none when it isn't assigned to anyone. */
    fun rotationOf(def: GrocyChoreDto?): List<Int> {
        val type = def?.assignmentType?.trim().orEmpty()
        if (type.isEmpty() || type == "no-assignment") return emptyList()
        return def?.assignmentConfig.orEmpty().split(',').mapNotNull { it.trim().toIntOrNull() }.distinct()
    }

    /**
     * [user] as Chores names them: their first name; two with the same first name add their last
     * initial (Sam K.), and the full last name if that's the same too. No first name: Grocy's display
     * name, or the username. [everyone] is Grocy's user list, for the clashes.
     */
    fun choreName(user: GrocyUserDto, everyone: List<GrocyUserDto>): String {
        val first = user.firstName?.trim().orEmpty()
        if (first.isEmpty()) return user.shownName
        val last = user.lastName?.trim().orEmpty()
        val same = everyone.filter { it.id != user.id && it.firstName?.trim().equals(first, ignoreCase = true) }
        if (same.isEmpty() || last.isEmpty()) return first
        val initial = last.first().uppercaseChar()
        return if (same.any { it.lastName?.trim()?.firstOrNull()?.uppercaseChar() == initial }) "$first $last" else "$first $initial."
    }

    /** Grocy's users as Chores names them, in Grocy's order. */
    fun toPeople(users: List<GrocyUserDto>): List<ChorePerson> =
        users.mapNotNull { u -> choreName(u, users).takeIf { it.isNotEmpty() }?.let { ChorePerson(u.id, it) } }

    /** The latest times a chore was done or skipped, newest first. */
    fun toLog(rows: List<GrocyChoreLogDto>, users: List<GrocyUserDto>, limit: Int = 6): List<ChoreLogEntry> {
        val usersById = users.associateBy { it.id }
        return rows
            .filter { it.undone != 1 }
            .mapNotNull { row ->
                val at = ChoreSchedule.parseTime(row.trackedTime) ?: return@mapNotNull null
                ChoreLogEntry(
                    id = row.id,
                    at = at,
                    skipped = row.skipped == 1,
                    doneBy = row.doneByUserId?.let(usersById::get)?.let { choreName(it, users) }?.takeIf { it.isNotEmpty() },
                    doneById = row.doneByUserId,
                )
            }
            .sortedWith(compareByDescending<ChoreLogEntry> { it.at }.thenByDescending { it.id })
            .take(limit)
    }
}
