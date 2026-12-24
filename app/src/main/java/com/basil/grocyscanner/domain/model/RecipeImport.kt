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

/** A recipe Gemini read from a photo or a file, ready for Basil Server's POST /api/basil/recipes. */
data class ImportedRecipe(
    val name: String,
    val servings: Int,
    val ingredients: List<MealIngredient>,
    val steps: List<String>,
)

/**
 * A recipe from a photo or a file: Gemini reads it into the shape Basil Server's POST /api/basil/recipes
 * takes (as a saved meal idea is), and the server matches each ingredient to a product, or makes one
 * for what's missing. Basil Web's recipes.js asks Gemini the same, word for word: change both together.
 */
object RecipeImport {
    // What Gemini is sent at most: Basil Server passes on 20 MB, and base64 makes a file a third bigger
    const val MAX_BYTES = 14 * 1024 * 1024
    const val MAX_PRODUCTS = 1000
    // A photo's long side as Gemini reads it: small print stays legible
    const val MAX_PHOTO_EDGE = 2000

    // What Choose a file offers
    val FILE_TYPES = arrayOf("image/*", "application/pdf", "text/plain", "text/markdown", "text/html")

    fun buildPrompt(products: List<String>): String {
        val listed = products.take(MAX_PRODUCTS)
        return (
            listOf(
                "You are reading a recipe for Basil, a household's kitchen app, from what's attached: a photo of a cookbook page or a handwritten card, a screenshot, or a document.",
                "A recipe can run across several pages or photos: read everything attached, in order, as one recipe.",
                "If nothing attached is a recipe, answer with \"found\": false and, in \"problem\", one short sentence saying what you see instead. Otherwise \"found\" is true and \"problem\" is \"\".",
                "",
                "Copy the recipe as it is written. Don't invent, improve, convert or translate anything. Where a word is hard to read, give your best reading rather than leaving it out.",
                "",
                "\"title\": the recipe's own name. Leave out words like \"Recipe:\", page numbers and credits. If it is written in capitals, give it in title case.",
                "",
                "\"servings\": how many people it serves, as a whole number. For a range (\"serves 4-6\"), the smaller number. For a yield (\"makes 24 cookies\", \"1 loaf\") that doesn't say how many people, how many it would usually serve. When it doesn't say at all, your best estimate from the amounts.",
                "",
                "\"ingredients\": every ingredient line, in the recipe's order, each once. Include the lines under subheadings (\"For the sauce:\") but not the subheadings themselves, and leave out equipment. A line that names two ingredients (\"salt and pepper\") is two ingredients.",
                "- \"name\": the food itself, as written, without its amount, unit, size, ripeness or preparation: \"red onion\", \"all-purpose flour\", \"eggs\". \"2 large ripe bananas, mashed\" is \"bananas\", with \"large, ripe, mashed\" in \"note\".",
                "- \"amount\": a number: 0.5 for ½, 1.5 for 1 ½, 0.33 for ⅓. For a range (\"2-3\"), the smaller number. null when the line has no amount (\"salt to taste\", \"oil for frying\").",
                "- \"unit\": for these units, one of g, kg, mg, ml, l, tsp, tbsp, cup, oz, lb, however the recipe writes them (\"tablespoons\" is tbsp, \"grams\" is g). Any other unit as one short singular word, as written (\"clove\", \"can\", \"pinch\", \"slice\", \"stick\", \"bunch\"). \"\" for a plain count (\"3 eggs\", \"2 onions\"). Keep the recipe's own unit: never convert one unit into another. When a line gives two (\"1 cup (240 ml)\"), use the first.",
                "- \"note\": the rest of the line, short: preparation, size and anything else (\"finely chopped\", \"softened\", \"large\", \"optional\", \"plus more to serve\"), and a range or second unit you didn't use (\"2-3\", \"240 ml\"). \"\" when there's nothing.",
                "- \"stock_item\": when the ingredient is plainly one of the household's products listed below, that product's name exactly as listed; otherwise \"\". Only the same food: \"Large Brown Eggs\" for eggs, but not \"Butter\" for margarine or \"Milk\" for buttermilk.",
                "- \"from\": \"stock\" when \"stock_item\" is set; otherwise \"staple\" for salt, pepper, cooking oil and water; otherwise \"buy\".",
                "",
                "\"steps\": the method, in order: one step for each numbered step or paragraph, worded as the recipe words it, without the numbers. Keep the amounts, times and temperatures in them. Leave out stories, tips, nutrition and serving suggestions that aren't part of making it.",
                "",
                "The household's products:",
            ) +
                listed.ifEmpty { listOf("(none)") } +
                (if (products.size > listed.size) listOf("(and ${products.size - listed.size} more)") else emptyList()) +
                listOf(
                    "",
                    "Answer only with JSON in exactly this shape:",
                    "{\"found\": true, \"problem\": \"\", \"title\": \"the recipe's name\", \"servings\": 4, \"ingredients\": [{ \"amount\": 2, \"unit\": \"tbsp\", \"name\": \"olive oil\", \"note\": \"\", \"stock_item\": \"Olive Oil\", \"from\": \"stock\" }], \"steps\": [\"one step of the method\"]}",
                )
            ).joinToString("\n")
    }

    /** The answer's shape, for Gemini's structured output. */
    val SCHEMA: JsonObject = buildJsonObject {
        fun JsonObjectBuilder.names(vararg names: String) {
            putJsonArray("required") { names.forEach { add(it) } }
            putJsonArray("propertyOrdering") { names.forEach { add(it) } }
        }
        fun JsonObjectBuilder.typed(name: String, type: String, nullable: Boolean = false) = putJsonObject(name) {
            put("type", type)
            if (nullable) put("nullable", true)
        }
        put("type", "OBJECT")
        names("found", "problem", "title", "servings", "ingredients", "steps")
        putJsonObject("properties") {
            typed("found", "BOOLEAN")
            typed("problem", "STRING")
            typed("title", "STRING")
            typed("servings", "INTEGER", nullable = true)
            putJsonObject("ingredients") {
                put("type", "ARRAY")
                putJsonObject("items") {
                    put("type", "OBJECT")
                    names("amount", "unit", "name", "note", "stock_item", "from")
                    putJsonObject("properties") {
                        typed("amount", "NUMBER", nullable = true)
                        typed("unit", "STRING")
                        typed("name", "STRING")
                        typed("note", "STRING")
                        typed("stock_item", "STRING")
                        putJsonObject("from") {
                            put("type", "STRING")
                            putJsonArray("enum") { add(MealIngredient.FROM_STOCK); add(MealIngredient.FROM_STAPLE); add(MealIngredient.FROM_BUY) }
                        }
                    }
                }
            }
            putJsonObject("steps") {
                put("type", "ARRAY")
                putJsonObject("items") { put("type", "STRING") }
            }
        }
    }

    @Serializable
    private class Reply(
        val found: Boolean? = null,
        val problem: String? = null,
        val title: String? = null,
        val servings: Double? = null,
        val ingredients: List<ReplyIngredient>? = null,
        val steps: List<String?>? = null,
    )

    @Serializable
    private class ReplyIngredient(
        val amount: Double? = null,
        val unit: String? = null,
        val name: String? = null,
        val note: String? = null,
        @SerialName("stock_item") val stockItem: String? = null,
        val from: String? = null,
    )

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
    private val STEP_NUMBER = Regex("""^(?:step\s*)?\d+\s*[.):-]\s*""", RegexOption.IGNORE_CASE)
    private val WORD_START = Regex("""(^|[\s(-])(\p{L})""")
    private val FROM = setOf(MealIngredient.FROM_STOCK, MealIngredient.FROM_STAPLE, MealIngredient.FROM_BUY)

    /**
     * Gemini's answer as a recipe to save. Throws [IllegalArgumentException] saying what's wrong
     * when it found no recipe, or nothing in it.
     */
    fun parse(text: String): ImportedRecipe {
        val reply = runCatching {
            json.decodeFromString(Reply.serializer(), text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim())
        }.getOrElse { throw IllegalArgumentException("Gemini gave no recipe. Try again.") }
        if (reply.found == false) {
            val problem = reply.problem?.trim().orEmpty().removeSuffix(".")
            throw IllegalArgumentException(if (problem.isNotEmpty()) "That doesn't look like a recipe: $problem." else "That doesn't look like a recipe.")
        }
        val ingredients = reply.ingredients.orEmpty().mapNotNull { g ->
            val name = g.name?.trim().orEmpty()
            if (name.isEmpty()) return@mapNotNull null
            MealIngredient(
                amount = g.amount?.takeIf { it > 0 },
                unit = g.unit?.trim().orEmpty(),
                name = name,
                stockItem = g.stockItem?.trim().orEmpty(),
                from = g.from?.takeIf { it in FROM } ?: MealIngredient.FROM_BUY,
                note = g.note?.trim().orEmpty(),
            )
        }
        // Numbers some recipes keep on their steps ("1.", "Step 2:") go; cooking mode numbers them itself
        val steps = reply.steps.orEmpty().mapNotNull { it?.trim()?.replace(STEP_NUMBER, "")?.trim()?.takeIf(String::isNotEmpty) }
        if (ingredients.isEmpty() && steps.isEmpty()) {
            throw IllegalArgumentException("Gemini found no ingredients or steps in it. Try a clearer picture.")
        }
        val servings = reply.servings?.let { Math.round(it).toInt() }?.takeIf { it in 1..100 } ?: 4
        val name = titleCase(reply.title?.trim().orEmpty()).ifEmpty { "Imported recipe" }
        return ImportedRecipe(name = name, servings = servings, ingredients = ingredients, steps = steps)
    }

    // A title still in capitals, as a cookbook prints it, in title case
    internal fun titleCase(name: String): String =
        if (name.isNotEmpty() && name == name.uppercase() && name.any(Char::isLetter)) {
            WORD_START.replace(name.lowercase()) { it.groupValues[1] + it.groupValues[2].uppercase() }
        } else {
            name
        }

    /** A name no recipe has yet: "Banana Bread (2)" beside "Banana Bread". */
    fun freeName(name: String, taken: Collection<String>): String {
        val lower = taken.map { it.lowercase() }.toSet()
        var out = name.take(190)
        var n = 2
        while (out.lowercase() in lower) out = "${name.take(185)} (${n++})"
        return out
    }
}
