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
    // Where the photo of the finished dish is in what was sent, if Gemini saw one
    val photo: RecipePhoto? = null,
)

/**
 * The photo of the dish Gemini saw on [page] (the attachment's index, from 0), inside [box]: its edges as
 * Gemini gives them, top, left, bottom and right, each from 0 to 1000 across the image. The app cuts it from the
 * user's own picture; nothing is drawn.
 */
data class RecipePhoto(val page: Int, val top: Int, val left: Int, val bottom: Int, val right: Int) {
    /**
     * The photo in pixels of an image [width] × [height]: left, top, right and bottom, or null when it's
     * too small to be a picture of the recipe (under an eighth of either side, or 64 pixels).
     */
    fun crop(width: Int, height: Int): IntArray? {
        if (width <= 0 || height <= 0) return null
        val x0 = (left * width / 1000.0).toInt().coerceIn(0, width)
        val x1 = Math.ceil(right * width / 1000.0).toInt().coerceIn(0, width)
        val y0 = (top * height / 1000.0).toInt().coerceIn(0, height)
        val y1 = Math.ceil(bottom * height / 1000.0).toInt().coerceIn(0, height)
        val w = x1 - x0
        val h = y1 - y0
        if (w < 64 || h < 64 || w < width / 8 || h < height / 8) return null
        return intArrayOf(x0, y0, x1, y1)
    }
}

/** One of the household's products as a recipe import lists it for Gemini: a generic one is marked. */
data class ImportProduct(val name: String, val generic: Boolean)

/**
 * A recipe from a photo or a file: Gemini reads it into the shape Basil Server's POST /api/basil/recipes
 * takes (as a saved meal idea is), and the server matches each ingredient to a product; with its
 * recipe_text_ingredients, the rest are kept as text, linked to no product. Basil Web's recipes.js asks
 * Gemini the same, word for word: change both together.
 */
object RecipeImport {
    const val GENERIC = " (generic)"
    // What Gemini is sent at most: Basil Server passes on 20 MB, and base64 makes a file a third bigger
    const val MAX_BYTES = 14 * 1024 * 1024
    const val MAX_PRODUCTS = 1000
    // A photo's long side as Gemini reads it: small print stays legible
    const val MAX_PHOTO_EDGE = 2000

    // What Choose a file offers
    val FILE_TYPES = arrayOf("image/*", "application/pdf", "text/plain", "text/markdown", "text/html")

    /**
     * The household's active products for the prompt, by name, a generic one marked: one an active product has as
     * its generic product (grocy's parent), or that keeps no stock of its own. [rows] are id, name, active,
     * parent product id and no own stock.
     */
    fun products(rows: List<ProductRow>): List<ImportProduct> {
        val generic = rows.filter { it.active }.mapNotNull { it.parentId }.toSet() + rows.filter { it.noOwnStock || it.isParent }.map { it.id }
        return rows.filter { it.active && it.name.isNotBlank() }
            .map { ImportProduct(it.name.trim(), it.id in generic) }
            .sortedBy { it.name.lowercase() }
    }

    // [isParent]: Basil's Parent Product mark (a column on Basil Server, a userfield on grocy)
    data class ProductRow(val id: Int, val name: String, val active: Boolean, val parentId: Int?, val noOwnStock: Boolean, val isParent: Boolean = false)

    /**
     * Where the dish's [photo] is when it's in a PDF, for Basil Server's picture-from-pdf: the attachment, by its
     * index in [types] (each attachment's MIME type, in the order sent), and the PDF's page, from 0. Gemini counts
     * attachments, but given one PDF alone it may well count its pages, so there its number is the page; otherwise
     * it names a PDF among the attachments, and the photo is taken from its first page. Null when it's no PDF's.
     */
    fun pdfPhoto(photo: RecipePhoto, types: List<String>): Pair<Int, Int>? {
        fun pdf(i: Int) = types.getOrNull(i) == "application/pdf"
        return when {
            types.size == 1 && pdf(0) -> 0 to photo.page
            pdf(photo.page) -> photo.page to 0
            else -> null
        }
    }

    /** The produce catalogue's kinds ("Apples", "Peppers"), once each, for the prompt. */
    fun produceNames(items: List<PluItem>): List<String> =
        items.map { it.commodityLabel.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() }

    fun buildPrompt(products: List<ImportProduct>, produce: List<String> = emptyList(), staples: List<String> = Staples.DEFAULT): String {
        val listed = products.take(MAX_PRODUCTS).map { if (it.generic) it.name + GENERIC else it.name }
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
                "- \"stock_item\": when the ingredient is plainly one of the household's products listed below, that product's name exactly as listed, without \" (generic)\"; otherwise \"\". Only the same food: not \"Butter\" for margarine or \"Milk\" for buttermilk.",
                "  A product marked \"(generic)\" stands for every brand and kind of that food. Whenever a generic product fits, give it rather than a brand or a particular kind: \"Eggs\" for eggs, not \"Large Brown Eggs\".",
                "  Fresh produce goes by its plain name, as in the produce names below: \"Roma tomatoes\" are Tomatoes and \"Granny Smith apples\" are Apples, so a listed \"Tomatoes\" or \"Apples\" fits them.",
                "- \"from\": \"stock\" when \"stock_item\" is set; otherwise \"staple\" for ${Staples.words(staples)}; otherwise \"buy\".",
                "",
                "\"steps\": the method, in order: one step for each numbered step or paragraph, worded as the recipe words it, without the numbers. Keep the amounts, times and temperatures in them. Leave out stories, tips, nutrition and serving suggestions that aren't part of making it.",
                "",
                "\"photo\": where a photo of the finished dish is printed in what's attached, to use as the recipe's picture. Only a photograph of the dish as made: never a drawing, a diagram, a photo of the ingredients or of a step, or a page of text.",
                "- \"found\": true when there is such a photo; otherwise false.",
                "- \"page\": which attachment it is in, counting from 0 in the order they are attached.",
                "- \"box\": [ymin, xmin, ymax, xmax] around the photo alone, without its caption or the page around it, each from 0 to 1000 across that attachment's height and width.",
                "When there is none, \"found\" is false, \"page\" is 0 and \"box\" is [0, 0, 0, 0].",
                "",
                "The household's products:",
            ) +
                listed.ifEmpty { listOf("(none)") } +
                (if (products.size > listed.size) listOf("(and ${products.size - listed.size} more)") else emptyList()) +
                listOf(
                    "",
                    "Produce names:",
                    produce.joinToString(", ").ifEmpty { "(none)" },
                    "",
                    "Answer only with JSON in exactly this shape:",
                    "{\"found\": true, \"problem\": \"\", \"title\": \"the recipe's name\", \"servings\": 4, \"ingredients\": [{ \"amount\": 2, \"unit\": \"tbsp\", \"name\": \"olive oil\", \"note\": \"\", \"stock_item\": \"Olive Oil\", \"from\": \"stock\" }], \"steps\": [\"one step of the method\"], \"photo\": { \"found\": true, \"page\": 0, \"box\": [120, 80, 560, 920] }}",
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
        names("found", "problem", "title", "servings", "ingredients", "steps", "photo")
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
            putJsonObject("photo") {
                put("type", "OBJECT")
                names("found", "page", "box")
                putJsonObject("properties") {
                    typed("found", "BOOLEAN")
                    typed("page", "INTEGER")
                    putJsonObject("box") {
                        put("type", "ARRAY")
                        putJsonObject("items") { put("type", "NUMBER") }
                    }
                }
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
        val photo: ReplyPhoto? = null,
    )

    @Serializable
    private class ReplyPhoto(
        val found: Boolean? = null,
        val page: Double? = null,
        val box: List<Double?>? = null,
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
                // The product's name as listed, without the mark a generic one has there
                stockItem = g.stockItem?.trim().orEmpty().removeSuffix(GENERIC.trim()).trim(),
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
        return ImportedRecipe(name = name, servings = servings, ingredients = ingredients, steps = steps, photo = photoOf(reply.photo))
    }

    // The dish's photo as Gemini placed it: found, on an attachment, with a box that has some size
    private fun photoOf(p: ReplyPhoto?): RecipePhoto? {
        if (p?.found != true) return null
        val page = p.page?.let { Math.round(it).toInt() }?.takeIf { it >= 0 } ?: return null
        val box = p.box?.takeIf { it.size == 4 && it.all { n -> n != null } }?.map { Math.round(it!!).toInt().coerceIn(0, 1000) } ?: return null
        val (top, left, bottom, right) = box
        if (bottom <= top || right <= left) return null
        return RecipePhoto(page, top, left, bottom, right)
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
