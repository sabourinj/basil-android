package com.basil.grocyscanner.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.IOException

/**
 * Pictures from Gemini's image models: a meal idea's dish, for its meal plan entry.
 * Gemini draws it ([GeminiClient]); Android shrinks it to a small JPEG for Grocy.
 */
object GeminiImages {
    // Used when the model list can't be read. Google renames these often, so the list,
    // not this, is what normally decides.
    const val FALLBACK_MODEL = "gemini-3.1-flash-image"

    // Longest side of the picture kept in Grocy, and its JPEG quality
    private const val MAX_SIDE_PX = 768
    private const val JPEG_QUALITY = 85

    private val VERSION = Regex("""gemini-(\d+(?:\.\d+)?)""")
    private val modelLock = Mutex()
    private var cachedModel: String? = null

    /** A photo of [dish] ([summary] says what's in it), as a JPEG. Throws when Gemini can't draw it. */
    suspend fun drawDish(access: GeminiAccess, dish: String, summary: String): ByteArray = withContext(Dispatchers.IO) {
        val prompt = buildString {
            append("A realistic, appetizing photograph of a home-cooked dish: ").append(dish).append(". ")
            if (summary.isNotBlank()) append(summary.trim()).append(' ')
            append("Plated on a simple plate on a kitchen table, soft natural light, seen from slightly above. ")
            append("Square framing. No text, labels, logos, hands or people.")
        }
        val picture = GeminiClient.shared.generateImage(access, imageModel(access), prompt)
        shrinkToJpeg(picture)
    }

    private fun shrinkToJpeg(bytes: ByteArray): ByteArray {
        val original = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw IOException("Unreadable picture")
        val scale = MAX_SIDE_PX.toFloat() / maxOf(original.width, original.height)
        val sized = if (scale < 1f) {
            Bitmap.createScaledBitmap(original, (original.width * scale).toInt(), (original.height * scale).toInt(), true)
        } else {
            original
        }
        return ByteArrayOutputStream().use { out ->
            sized.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            out.toByteArray()
        }
    }

    /**
     * The newest Flash image model this key can use, stable before preview, read once from
     * Gemini's model list.
     */
    private suspend fun imageModel(access: GeminiAccess): String = modelLock.withLock {
        cachedModel?.let { return it }
        val picked = runCatching { pickImageModel(GeminiClient.shared.listModels(access)) }.getOrNull()
        (picked ?: FALLBACK_MODEL).also { if (picked != null) cachedModel = it }
    }

    /** From Gemini's model list: the newest Flash image model, stable before preview. */
    fun pickImageModel(models: List<JsonObject>): String? = models
        .filter { m ->
            (m["supportedGenerationMethods"] as? JsonArray)?.any { it.jsonPrimitive.contentOrNull == "generateContent" } == true
        }
        .map { it.optString("name").removePrefix("models/") }
        .filter { id -> id.startsWith("gemini-") && "flash" in id && "image" in id }
        .sortedWith(
            compareBy<String> { "preview" in it || "exp" in it }
                .thenByDescending { versionPart(it, 0) }
                .thenByDescending { versionPart(it, 1) }
                .thenBy { it.length },
        )
        .firstOrNull()

    private fun versionPart(id: String, index: Int): Int =
        VERSION.find(id)?.groupValues?.get(1)?.split(".")?.getOrNull(index)?.toIntOrNull() ?: 0
}
