package com.basil.grocyscanner.data.remote

import com.basil.grocyscanner.domain.model.Chore
import com.basil.grocyscanner.domain.model.ChoreLogEntry
import com.basil.grocyscanner.domain.model.ChoreSchedule
import com.basil.grocyscanner.domain.model.ShoppingListNote
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import java.util.Locale

/** What Grocy has turned on: its feature flags, as /system/config gives them. */
data class GrocyFeatures(
    val recipes: Boolean = true,
    val chores: Boolean = true,
    val mealPlan: Boolean = true,
) {
    companion object {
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
                assigneeName = assignee?.shownName?.takeIf { it.isNotEmpty() },
                listed = ChoreSchedule.listedText(description),
                consumesProduct = def?.consumeProductOnExecution == 1 && def.productId != null,
            )
        }
    }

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
                    doneBy = row.doneByUserId?.let(usersById::get)?.shownName?.takeIf { it.isNotEmpty() },
                )
            }
            .sortedWith(compareByDescending<ChoreLogEntry> { it.at }.thenByDescending { it.id })
            .take(limit)
    }
}
