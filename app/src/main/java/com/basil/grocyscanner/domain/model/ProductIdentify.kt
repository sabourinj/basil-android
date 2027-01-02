package com.basil.grocyscanner.domain.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Identify with Gemini, for a scanned barcode no product has: a photo of the product, which Gemini reads
 * into Create product's fields (its name, brand, group, location and unit) and which becomes its picture.
 * Basil Web's scan.js asks Gemini the same, word for word: change both together.
 */
object ProductIdentify {
    // A photo's long side as Gemini reads it: a label's small print stays legible
    const val MAX_PHOTO_EDGE = 1600

    fun buildPrompt(groups: List<String>, locations: List<String>, units: List<String>): String {
        fun listed(names: List<String>) = names.joinToString(", ").ifEmpty { "(none)" }
        return listOf(
            "You are identifying a grocery or household product for Basil, a household's kitchen app, from the attached photo of it: its package, its label, or the item itself.",
            "If the photo doesn't show a product you can identify, answer with \"found\": false and, in \"problem\", one short sentence saying what you see instead. Otherwise \"found\" is true and \"problem\" is \"\".",
            "",
            "\"name\": what the household would call it on a shopping list: the product itself, with its variety or flavor, in title case. Leave out the brand, the size or weight, and marketing words: \"Oat Milk\", \"Sharp Cheddar Cheese\", \"Honey Nut Cereal\", \"Bananas\".",
            "\"brand\": the brand printed on it, as printed, in title case if it is printed in capitals. \"\" when it has none or it can't be read.",
            "\"group\": the product group it belongs in, exactly as written in this list, or \"\" when none fits: [${listed(groups)}].",
            "\"location\": where the household would keep it, exactly as written in this list, or \"\" when none fits: [${listed(locations)}].",
            "\"unit\": the unit its stock is counted in, exactly as written in this list: [${listed(units)}]. A packaged product is counted in pieces (a piece, an item, a pack or the like); a weight is only for loose food sold by weight. \"\" when none fits.",
            "",
            "Answer only with JSON in exactly this shape:",
            "{\"found\": true, \"problem\": \"\", \"name\": \"Oat Milk\", \"brand\": \"Oatly\", \"group\": \"Dairy\", \"location\": \"Fridge\", \"unit\": \"Piece\"}",
        ).joinToString("\n")
    }

    /** The answer's shape, for Gemini's structured output. */
    val SCHEMA: JsonObject = buildJsonObject {
        val names = listOf("found", "problem", "name", "brand", "group", "location", "unit")
        put("type", "OBJECT")
        putJsonArray("required") { names.forEach { add(it) } }
        putJsonArray("propertyOrdering") { names.forEach { add(it) } }
        putJsonObject("properties") {
            names.forEach { name -> putJsonObject(name) { put("type", if (name == "found") "BOOLEAN" else "STRING") } }
        }
    }

    @Serializable
    private class Reply(
        val found: Boolean? = null,
        val problem: String? = null,
        val name: String? = null,
        val brand: String? = null,
        val group: String? = null,
        val location: String? = null,
        val unit: String? = null,
    )

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    /**
     * Gemini's answer as Create product's fields, starting from [start] (the sheet's own starting
     * choices): what it named from [options] is picked, and what it didn't stays as it was. Throws
     * [IllegalArgumentException] saying what's wrong when it found no product.
     */
    fun parse(text: String, options: NewProductOptions, start: ManualProductDraft): ManualProductDraft {
        val reply = runCatching {
            json.decodeFromString(Reply.serializer(), text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim())
        }.getOrElse { throw IllegalArgumentException("Gemini couldn't tell what it is.") }
        val name = RecipeImport.titleCase(reply.name?.trim().orEmpty()).take(ManualProduct.NAME_MAX)
        if (reply.found == false || name.isEmpty()) {
            val problem = reply.problem?.trim().orEmpty().removeSuffix(".")
            throw IllegalArgumentException(if (problem.isNotEmpty()) "Gemini couldn't tell what it is: $problem." else "Gemini couldn't tell what it is.")
        }
        fun pick(choices: List<NewProductChoice>, said: String?): Int? {
            val wanted = said?.trim().orEmpty()
            if (wanted.isEmpty()) return null
            return choices.firstOrNull { it.name.trim().equals(wanted, ignoreCase = true) }?.id
        }
        return start.copy(
            name = name,
            brand = if (options.rules.brand) RecipeImport.titleCase(reply.brand?.trim().orEmpty()).take(ManualProduct.BRAND_MAX) else start.brand,
            groupId = pick(options.groups, reply.group) ?: start.groupId,
            locationId = pick(options.locations, reply.location) ?: start.locationId,
            unitId = pick(options.units, reply.unit) ?: start.unitId,
        )
    }

    /** What the sheet says when identifying failed ([e]: Gemini found no product, or the call failed). */
    fun failure(e: Throwable): String {
        val why = (e as? IllegalArgumentException)?.message
            ?: ("Gemini couldn't identify it" + (e.message?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "") + ".")
        return "$why Fill it in yourself."
    }
}
