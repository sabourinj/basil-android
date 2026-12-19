package com.basil.grocyscanner.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

data class GeminiModelOption(val id: String, val label: String)

// Lists the Gemini models worth offering in Settings: stable Flash models that
// can generate text, newest first.
object GeminiModels {
    // Variants that aren't plain text models, or aren't stable
    private val EXCLUDED = listOf("preview", "exp", "tts", "image", "live", "audio", "embedding", "thinking", "latest")
    private val VERSION = Regex("""gemini-(\d+(?:\.\d+)?)""")

    // "gemini-3.10-flash" -> 3, then 10 (compared as numbers, so 3.10 beats 3.8)
    private fun versionPart(id: String, index: Int): Int =
        VERSION.find(id)?.groupValues?.get(1)?.split(".")?.getOrNull(index)?.toIntOrNull() ?: 0

    val latestOption = GeminiModelOption(GeminiConfig.LATEST_FLASH_ALIAS, "Latest Flash (auto)")

    suspend fun fetchFlashModels(access: GeminiAccess): List<GeminiModelOption> =
        flashModels(GeminiClient.shared.listModels(access))

    // Picks and orders the Flash models from Gemini's model list
    fun flashModels(models: List<JsonObject>): List<GeminiModelOption> = models
        .filter { m ->
            val methods = (m["supportedGenerationMethods"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
            val id = m.id()
            "generateContent" in methods && id.startsWith("gemini-") && "flash" in id && EXCLUDED.none { it in id }
        }
        .map { m ->
            val id = m.id()
            GeminiModelOption(id, m.optString("displayName").ifBlank { id })
        }
        .distinctBy { it.id }
        .sortedWith(
            compareByDescending<GeminiModelOption> { versionPart(it.id, 0) }
                .thenByDescending { versionPart(it.id, 1) }
                .thenBy { "lite" in it.id } // Flash before Flash-Lite
                .thenBy { it.id }
        )

    private fun JsonObject.id() = optString("name").removePrefix("models/")
}
