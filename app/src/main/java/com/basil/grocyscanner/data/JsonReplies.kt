package com.basil.grocyscanner.data

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

// Reads a JSON reply (Gemini's answers) the way org.json's opt* did: missing, null
// or unreadable gives the fallback; numbers written as text still count.

fun JsonObject.optString(key: String): String =
    (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content ?: ""

fun JsonObject.optDouble(key: String, fallback: Double): Double =
    (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.let { p ->
        if (p.booleanOrNull != null) null else p.content.trim().toDoubleOrNull()
    } ?: fallback

fun JsonObject.optInt(key: String, fallback: Int): Int =
    optDouble(key, Double.NaN).takeUnless { it.isNaN() }?.toInt() ?: fallback
