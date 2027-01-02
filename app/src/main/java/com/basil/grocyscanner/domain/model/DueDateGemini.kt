package com.basil.grocyscanner.domain.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.time.LocalDate

/**
 * The date prompt's "Ask Gemini", when the camera's own text recognition ([DueDateReader]) found no
 * clear due date: one photo of the package, and Gemini reads only its printed due date.
 */
object DueDateGemini {
    // A photo's long side as Gemini reads it: small print stays legible
    const val MAX_PHOTO_EDGE = 1600

    fun buildPrompt(today: LocalDate): String = listOf(
        "The attached photo shows part of a food or household product's package. Find the due date printed on it: the date after BEST BY, BEST BEFORE, USE BY, EXP, SELL BY or the like, in any language.",
        "Ignore the packing or manufacturing date, lot numbers and times. Today is $today, which helps with two-digit years and with which of day and month comes first.",
        "A date with only a month and a year means the last day of that month.",
        "If you can read a due date, answer with \"found\": true and \"date\" as YYYY-MM-DD. If there is none, or you can't read it, answer with \"found\": false and \"date\": \"\".",
        "Answer only with JSON in exactly this shape: {\"found\": true, \"date\": \"2027-03-15\"}",
    ).joinToString("\n")

    /** The answer's shape, for Gemini's structured output. */
    val SCHEMA: JsonObject = buildJsonObject {
        put("type", "OBJECT")
        putJsonArray("required") { add("found"); add("date") }
        putJsonArray("propertyOrdering") { add("found"); add("date") }
        putJsonObject("properties") {
            putJsonObject("found") { put("type", "BOOLEAN") }
            putJsonObject("date") { put("type", "STRING") }
        }
    }

    @Serializable
    private class Reply(val found: Boolean? = null, val date: String? = null)

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    /** The date in Gemini's answer, or null when it found none or read an implausible one. */
    fun parse(text: String, today: LocalDate = LocalDate.now()): LocalDate? {
        val reply = runCatching {
            json.decodeFromString(Reply.serializer(), text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim())
        }.getOrNull() ?: return null
        if (reply.found == false) return null
        val date = runCatching { LocalDate.parse(reply.date?.trim().orEmpty()) }.getOrNull() ?: return null
        return date.takeIf { DueDateReader.plausible(it, today) }
    }
}
