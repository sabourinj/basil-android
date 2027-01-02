package com.basil.grocyscanner.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.time.LocalDate
import java.util.Locale

/**
 * One ingredient of a meal idea, with its amount for the servings asked for: 6 eggs, 200 g
 * spinach. From stock (named as the stock item it is), a pantry staple, or one to buy.
 */
data class MealIngredient(
    // null: to taste
    val amount: Double? = null,
    // "g", "tbsp", or "" for a count
    val unit: String = "",
    val name: String,
    // The stock item it's from, as Basil listed it; "" otherwise
    val stockItem: String = "",
    val from: String = FROM_STOCK,
    // The rest of the recipe's line: "finely chopped", "optional" (an imported recipe's)
    val note: String = "",
) {
    /** "6", "200 g", "½ cup": the amount as a person writes it; "" when it's to taste. */
    val amountText: String
        get() {
            val number = when {
                amount == null -> ""
                kotlin.math.abs(amount - 0.5) < 1e-9 -> "½"
                kotlin.math.abs(amount - 0.25) < 1e-9 -> "¼"
                amount == kotlin.math.floor(amount) -> amount.toLong().toString()
                else -> String.format(Locale.US, "%.2f", amount).trimEnd('0').trimEnd('.')
            }
            return listOf(number, unit).filter { it.isNotBlank() }.joinToString(" ")
        }

    /** "200 g spinach (to buy)": a line of the ingredient list. */
    val line: String
        get() = listOf(amountText, name).filter { it.isNotBlank() }.joinToString(" ") + if (from == FROM_BUY) " (to buy)" else ""

    companion object {
        const val FROM_STOCK = "stock"
        const val FROM_STAPLE = "staple"
        const val FROM_BUY = "buy"
    }
}

/** A meal Gemini thinks can be made from what's in stock. */
data class MealSuggestion(
    val title: String,
    // One line: what it is and why now
    val summary: String = "",
    // Stock it uses, by name; the expiring ones also appear in [usesExpiring]
    val uses: List<String> = emptyList(),
    val usesExpiring: List<String> = emptyList(),
    // What it needs that isn't in stock
    val missing: List<String> = emptyList(),
    val steps: List<String> = emptyList(),
    // Every ingredient with its amount; empty in a reply from before Basil asked for them
    val ingredients: List<MealIngredient> = emptyList(),
) {
    /**
     * What goes in the meal plan entry's Instructions: what it is, what it uses and still
     * needs, then the steps. The dish name is the entry's note.
     */
    fun asInstructions(servings: Int? = null): String = buildList {
        if (summary.isNotBlank()) add(summary)
        if (ingredients.isNotEmpty()) {
            if (isNotEmpty()) add("")
            servings?.let { add("Serves $it") }
            ingredients.forEach { add("- ${it.line}") }
        } else {
            if (uses.isNotEmpty()) add("Uses: ${uses.joinToString()}")
            if (missing.isNotEmpty()) add("Also needs: ${missing.joinToString()}")
        }
        if (steps.isNotEmpty()) {
            if (isNotEmpty()) add("")
            steps.forEachIndexed { index, step -> add("${index + 1}. $step") }
        }
    }.joinToString("\n")
}

/**
 * What the meal ideas are for, asked before Gemini is: which meal ("Dinner"), who's eating
 * ("Kids") and anything else to bear in mind ("quick, no nuts").
 */
data class MealRequest(
    val meal: String,
    val eaters: String = EVERYONE,
    val note: String = "",
    // How many it's for: the ingredients' amounts, and the recipe an idea becomes
    val servings: Int = DEFAULT_SERVINGS,
) {
    /** "Kids · Dinner", or just "Dinner" for everyone. */
    val label: String
        get() = listOf(eaters.takeIf { it != EVERYONE }.orEmpty(), meal).filter { it.isNotBlank() }.joinToString(" · ")

    companion object {
        const val EVERYONE = "Everyone"
        const val DEFAULT_SERVINGS = 4
        val MEALS = listOf("Breakfast", "Lunch", "Dinner", "Snack", "Dessert")
        val EATERS = listOf(EVERYONE, "Kids", "Adults")

        /**
         * The question already answered for one of Grocy's sections: "Dinner" is everyone's
         * dinner, "Kids Breakfast" the kids' breakfast, and any other name is its own meal.
         * [previous] keeps its note, and who's eating when the section doesn't say.
         */
        fun forSection(section: String, previous: MealRequest? = null): MealRequest {
            val name = section.trim()
            val note = previous?.note.orEmpty()
            fun meal(text: String) = MEALS.firstOrNull { it.equals(text.trim(), ignoreCase = true) }
            meal(name)?.let { return MealRequest(meal = it, eaters = EVERYONE, note = note) }
            val first = name.substringBefore(' ')
            val eater = EATERS.firstOrNull { it != EVERYONE && it.trimEnd('s').equals(first.trimEnd('s'), ignoreCase = true) }
            val rest = meal(name.substringAfter(' ', ""))
            if (eater != null && rest != null) return MealRequest(meal = rest, eaters = eater, note = note)
            return MealRequest(meal = name, eaters = previous?.eaters ?: EVERYONE, note = note)
        }

        /** The meal it's likely time to plan: breakfast in the morning, lunch midday, then dinner. */
        fun mealFor(time: java.time.LocalTime): String = when {
            time.isBefore(java.time.LocalTime.of(10, 30)) -> "Breakfast"
            time.isBefore(java.time.LocalTime.of(14, 30)) -> "Lunch"
            else -> "Dinner"
        }
    }
}

object MealSuggestions {
    const val DEFAULT_COUNT = 4

    // What Basil sends: enough to cook from, without flooding the prompt
    private const val MAX_ITEMS = 150

    /**
     * The Gemini prompt: what's in stock, the soon-to-expire items called out, and the JSON
     * shape to answer in. Items without a name or stock are left out.
     */
    fun buildPrompt(
        items: List<InventoryItem>,
        expiringSoonDays: Int,
        today: LocalDate = LocalDate.now(),
        count: Int = DEFAULT_COUNT,
        request: MealRequest? = null,
        // The household's pantry staples (PantryStaples)
        staples: List<String> = Staples.DEFAULT,
    ): String {
        val inStock = items
            .filter { it.quantity > 0 && it.name.isNotBlank() }
            // A leftover past its date is thrown out, not cooked with
            .filterNot { it.leftover && (daysLeft(it, today) ?: 0) < 0 }
            .groupBy { it.productKey }
            .values
            .map { rows -> rows.minByOrNull { daysLeft(it, today) ?: Int.MAX_VALUE } ?: rows.first() }
        val expiring = inStock
            .mapNotNull { item -> daysLeft(item, today)?.takeIf { it <= expiringSoonDays }?.let { item to it } }
            .sortedBy { it.second }
        val expiringKeys = expiring.map { it.first.productKey }.toSet()
        val others = inStock.filter { it.productKey !in expiringKeys }.sortedBy { it.name.lowercase() }

        fun line(item: InventoryItem): String {
            val total = if (item.productQuantity >= 0) item.productQuantity else item.quantity
            val leftover = if (item.leftover) ", a cooked leftover" else ""
            return "- ${item.name} (${total} ${item.unitFor(total)}$leftover)"
        }
        val leftoverLines = if (inStock.any { it.leftover }) {
            listOf(
                "Items marked as a cooked leftover are dishes already made: suggest eating them up first,",
                "warmed up as they are or with a simple side from stock, rather than as raw ingredients.",
            )
        } else {
            emptyList()
        }

        val expiringLines = expiring.take(MAX_ITEMS).joinToString("\n") { (item, days) ->
            val due = when {
                days < 0 -> "expired ${-days} days ago"
                days == 0 -> "due today"
                days == 1 -> "due tomorrow"
                else -> "due in $days days"
            }
            "${line(item)}, $due"
        }
        val otherLines = others.take((MAX_ITEMS - expiring.size).coerceAtLeast(0)).joinToString("\n") { line(it) }
        val servings = request?.servings ?: MealRequest.DEFAULT_SERVINGS
        val servingsText = if (servings == 1) "1 serving" else "$servings servings"

        return (listOf(
            "You are helping a household decide what to cook from what they already have.",
            "Suggest $count different meals that can be made mostly from the stock below.",
        ) + requestLines(request) + listOf(
            "Give every ingredient with the amount needed for $servingsText, in everyday kitchen units (6 eggs, 200 g spinach, 1 tbsp oil),",
            "and never more of a stock item than is listed. Put the amounts in the steps too where they matter.",
            "Each ingredient's \"amount\" is a number (0.5 for half) or null when it's to taste, and \"unit\" a short unit (g, kg, ml, l, tbsp, tsp, cup)",
            "or \"\" when it's a count (6 eggs). For one from stock, \"stock_item\" is that stock item's name exactly as listed below; otherwise \"\".",
            "Write the steps for someone cooking with the recipe open beside them: one action each, in order, with times and heat where they matter.",
            "Use up the expiring items first: every suggestion should use at least one of them if any are listed,",
            "and together the suggestions should cover as many of them as is sensible.",
        ) + leftoverLines + listOf(
            if (staples.isEmpty()) "Assume no pantry staples are available beyond the stock below." else "Assume these pantry staples are available: ${staples.joinToString()}.",
            "Use them freely where a dish needs them, but don't build a suggestion around one or count it as using up stock,",
            "and leave them out of \"uses\", \"uses_expiring\" and \"missing\". List them in \"ingredients\" with \"from\": \"staple\".",
            "Keep the missing ingredients to a short list, and none at all where you can.",
            "Ignore non-food items. Don't suggest using expired items that would be unsafe to eat.",
            "",
            "Expiring soon or already expired:",
            expiringLines.ifBlank { "(none)" },
            "",
            "Everything else in stock:",
            otherLines.ifBlank { "(none)" },
            "",
            "Answer only with JSON in exactly this shape:",
            """{"suggestions": [{""",
            """  "title": "short dish name",""",
            """  "summary": "one sentence: what it is and which expiring items it uses up",""",
            """  "ingredients": [{"amount": 2, "unit": "", "name": "onions", "stock_item": "Onions", "from": "stock | staple | buy"}],""",
            """  "uses": ["stock item names exactly as listed above"],""",
            """  "uses_expiring": ["the expiring item names it uses, exactly as listed above"],""",
            """  "missing": ["ingredients not in stock and not staples"],""",
            """  "steps": ["4 to 8 short steps, one action each"]""",
            """}]}""",
        )).joinToString("\n")
    }

    // Which meal, for whom: a kids' dinner isn't a breakfast
    private fun requestLines(request: MealRequest?): List<String> {
        if (request == null) return emptyList()
        val meal = request.meal.trim().ifBlank { return emptyList() }
        val eaters = when (request.eaters.trim().lowercase()) {
            "", MealRequest.EVERYONE.lowercase() -> "the whole household"
            "kids" -> "kids"
            "adults" -> "adults"
            else -> request.eaters.trim()
        }
        return buildList {
            val servings = if (request.servings == 1) "1 serving" else "${request.servings} servings"
            add("They're planning ${meal.lowercase()} for $eaters, $servings.")
            add("Every suggestion must suit that: a real ${meal.lowercase()} dish, at the size and effort that meal usually takes.")
            when (eaters) {
                "kids" -> add("Make them kid-friendly: familiar flavours, mild rather than spicy, easy to eat.")
                "adults" -> add("They can be more grown-up in flavour; no need to keep them kid-friendly.")
            }
            request.note.trim().takeIf { it.isNotEmpty() }?.let { add("Also keep this in mind: $it") }
        }
    }

    private fun daysLeft(item: InventoryItem, today: LocalDate): Int? {
        val iso = ExpirationHelper.normalizeIsoDate(item.bestBeforeDate) ?: return null
        val date = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return null
        return java.time.temporal.ChronoUnit.DAYS.between(today, date).toInt()
    }

    @Serializable
    private class Reply(val suggestions: List<ReplyItem>? = null)

    @Serializable
    private class ReplyItem(
        val title: String? = null,
        val summary: String? = null,
        val uses: List<String>? = null,
        @SerialName("uses_expiring") val usesExpiring: List<String>? = null,
        val missing: List<String>? = null,
        val steps: List<String>? = null,
        val ingredients: List<ReplyIngredient>? = null,
    )

    @Serializable
    private class ReplyIngredient(
        val amount: Double? = null,
        val unit: String? = null,
        val name: String? = null,
        @SerialName("stock_item") val stockItem: String? = null,
        val from: String? = null,
    )

    /** The reply's shape, for Gemini's structured output: the JSON the prompt asks for. */
    val SCHEMA: JsonObject = buildJsonObject {
        fun JsonObjectBuilder.strings() = putJsonObject("items") { put("type", "STRING") }
        put("type", "OBJECT")
        putJsonArray("required") { add("suggestions") }
        putJsonObject("properties") {
            putJsonObject("suggestions") {
                put("type", "ARRAY")
                putJsonObject("items") {
                    put("type", "OBJECT")
                    putJsonArray("required") { listOf("title", "summary", "ingredients", "steps").forEach { add(it) } }
                    putJsonArray("propertyOrdering") {
                        listOf("title", "summary", "ingredients", "uses", "uses_expiring", "missing", "steps").forEach { add(it) }
                    }
                    putJsonObject("properties") {
                        putJsonObject("title") { put("type", "STRING") }
                        putJsonObject("summary") { put("type", "STRING") }
                        putJsonObject("ingredients") {
                            put("type", "ARRAY")
                            putJsonObject("items") {
                                put("type", "OBJECT")
                                putJsonArray("required") { add("name"); add("from") }
                                putJsonArray("propertyOrdering") { listOf("amount", "unit", "name", "stock_item", "from").forEach { add(it) } }
                                putJsonObject("properties") {
                                    putJsonObject("amount") { put("type", "NUMBER"); put("nullable", true) }
                                    putJsonObject("unit") { put("type", "STRING") }
                                    putJsonObject("name") { put("type", "STRING") }
                                    putJsonObject("stock_item") { put("type", "STRING") }
                                    putJsonObject("from") {
                                        put("type", "STRING")
                                        putJsonArray("enum") {
                                            add(MealIngredient.FROM_STOCK); add(MealIngredient.FROM_STAPLE); add(MealIngredient.FROM_BUY)
                                        }
                                    }
                                }
                            }
                        }
                        listOf("uses", "uses_expiring", "missing", "steps").forEach { name ->
                            putJsonObject(name) { put("type", "ARRAY"); strings() }
                        }
                    }
                }
            }
        }
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Gemini's reply as suggestions; ones without a title, or repeating one, are dropped. Throws on a reply that isn't the JSON asked for. */
    fun parse(json: String): List<MealSuggestion> {
        val text = json.trim().removePrefix("```json").removePrefix("```").removeSuffix("```")
        if (text.isBlank()) throw IllegalArgumentException("Empty reply")
        val reply = this.json.decodeFromString<Reply>(text)
        fun List<String>?.clean() = orEmpty().map { it.trim() }.filter { it.isNotEmpty() }
        return reply.suggestions.orEmpty().mapNotNull { s ->
            val title = s.title?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            MealSuggestion(
                title = title,
                summary = s.summary?.trim().orEmpty(),
                uses = s.uses.clean(),
                usesExpiring = s.usesExpiring.clean(),
                missing = s.missing.clean(),
                steps = s.steps.clean(),
                ingredients = s.ingredients.orEmpty().mapNotNull { g ->
                    val name = g.name?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                    val from = g.from?.trim()?.lowercase()
                        ?.takeIf { it in listOf(MealIngredient.FROM_STOCK, MealIngredient.FROM_STAPLE, MealIngredient.FROM_BUY) }
                        ?: if (g.stockItem.isNullOrBlank()) MealIngredient.FROM_BUY else MealIngredient.FROM_STOCK
                    MealIngredient(
                        amount = g.amount?.takeIf { it > 0 && it.isFinite() },
                        unit = g.unit?.trim().orEmpty(),
                        name = name,
                        stockItem = g.stockItem?.trim().orEmpty(),
                        from = from,
                    )
                },
            )
        }
            // The title is how the list and "Planned" tell them apart
            .distinctBy { it.title.lowercase() }
    }
}
