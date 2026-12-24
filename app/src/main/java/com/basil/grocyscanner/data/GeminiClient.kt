package com.basil.grocyscanner.data

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.content.TextContent
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** Something for Gemini to read along with a prompt: a picture or a PDF as bytes, or a text file's text. */
sealed interface GeminiAttachment {
    class Inline(val mimeType: String, val bytes: ByteArray) : GeminiAttachment
    class Text(val text: String) : GeminiAttachment
}

// Gemini refused or gave nothing usable. code is the HTTP status, when there was one.
class GeminiException(message: String, val code: Int? = null) : Exception(message)

/**
 * Gemini's REST API: text, JSON, pictures and the model list. Called at Google
 * (generativelanguage.googleapis.com) with this device's key, or through Basil Server,
 * which adds its own (see [GeminiAccess]). The key goes in a header, not the URL, so it
 * never shows up in logs.
 */
class GeminiClient(private val client: HttpClient) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * The reply to [prompt] as text: JSON text when [jsonReply], which Gemini then guarantees, in
     * the shape of [schema] when one is given (Gemini's structured output). [attachments] go before
     * the prompt, for it to read.
     */
    suspend fun generateText(
        access: GeminiAccess,
        model: String,
        prompt: String,
        temperature: Float = 0.0f,
        jsonReply: Boolean = true,
        schema: JsonObject? = null,
        attachments: List<GeminiAttachment> = emptyList(),
    ): String {
        val body = request(prompt, attachments) {
            if (jsonReply) put("responseMimeType", "application/json")
            if (jsonReply && schema != null) put("responseSchema", schema)
            put("temperature", temperature)
        }
        return replyText(post(access, model, body))
    }

    /** The reply to [prompt] as a JSON object. temperature 0, so the same product gets the same answer. */
    suspend fun generateJson(access: GeminiAccess, model: String, prompt: String, temperature: Float = 0.0f): JsonObject =
        json.parseToJsonElement(generateText(access, model, prompt, temperature).trim()).jsonObject

    /** A picture for [prompt] from an image model, as the bytes Gemini sent (usually PNG). */
    @OptIn(ExperimentalEncodingApi::class)
    suspend fun generateImage(access: GeminiAccess, model: String, prompt: String): ByteArray {
        val body = request(prompt) {
            putJsonArray("responseModalities") { add("TEXT"); add("IMAGE") }
        }
        val data = imageData(post(access, model, body)) ?: throw GeminiException("Gemini sent no picture")
        return Base64.Default.decode(data.filterNot { it.isWhitespace() })
    }

    /** Every model the key can use, as Gemini lists them. */
    suspend fun listModels(access: GeminiAccess): List<JsonObject> {
        val response = client.get("${access.baseUrl}/models") {
            access.headers.forEach { (name, value) -> header(name, value) }
            parameter("pageSize", 1000)
        }
        val root = json.parseToJsonElement(okBody(response, access)).jsonObject
        return root["models"]?.jsonArray?.map { it.jsonObject }.orEmpty()
    }

    // --- plumbing ---

    @OptIn(ExperimentalEncodingApi::class)
    private fun request(prompt: String, attachments: List<GeminiAttachment> = emptyList(), config: JsonObjectBuilder.() -> Unit) = buildJsonObject {
        putJsonArray("contents") {
            add(buildJsonObject {
                put("role", "user")
                putJsonArray("parts") {
                    attachments.forEach { a ->
                        add(when (a) {
                            is GeminiAttachment.Text -> buildJsonObject { put("text", a.text) }
                            is GeminiAttachment.Inline -> buildJsonObject {
                                putJsonObject("inlineData") {
                                    put("mimeType", a.mimeType)
                                    put("data", Base64.Default.encode(a.bytes))
                                }
                            }
                        })
                    }
                    add(buildJsonObject { put("text", prompt) })
                }
            })
        }
        putJsonObject("generationConfig", config)
    }

    private suspend fun post(access: GeminiAccess, model: String, body: JsonObject): String {
        val response = client.post("${access.baseUrl}/models/${model.encodeURLPathPart()}:generateContent") {
            access.headers.forEach { (name, value) -> header(name, value) }
            setBody(TextContent(body.toString(), ContentType.Application.Json))
        }
        return okBody(response, access)
    }

    private suspend fun okBody(response: HttpResponse, access: GeminiAccess): String {
        val body = response.bodyAsText()
        // Through Basil Server, a proxy's "can't reach it" is the server's, not Gemini's
        if (access is GeminiAccess.Server && com.basil.grocyscanner.data.remote.GrocyClientFactory.unreachableCode(response.status.value)) {
            throw GeminiException(com.basil.grocyscanner.data.remote.GrocyClientFactory.UNREACHABLE, response.status.value)
        }
        if (!response.status.isSuccess()) {
            val reason = runCatching {
                json.parseToJsonElement(body).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
            }.getOrNull()
            val code = response.status.value
            throw GeminiException("Gemini HTTP $code" + (reason?.let { ": $it" } ?: ""), code)
        }
        return body
    }

    // The first candidate's text, without any thinking parts
    internal fun replyText(body: String): String {
        val candidate = firstCandidate(body)
        val text = parts(candidate)
            .filter { it["thought"]?.jsonPrimitive?.booleanOrNull != true }
            .mapNotNull { it["text"]?.jsonPrimitive?.contentOrNull }
            .joinToString("")
        if (text.isBlank()) {
            val finish = candidate["finishReason"]?.jsonPrimitive?.contentOrNull
            throw GeminiException("Empty Gemini reply" + (finish?.let { " ($it)" } ?: ""))
        }
        return text
    }

    // The first picture in any candidate, still base64
    internal fun imageData(body: String): String? {
        val root = json.parseToJsonElement(body).jsonObject
        return root["candidates"]?.jsonArray.orEmpty().asSequence()
            .flatMap { parts(it.jsonObject).asSequence() }
            .mapNotNull { (it["inlineData"] ?: it["inline_data"]) as? JsonObject }
            .mapNotNull { it["data"]?.jsonPrimitive?.contentOrNull?.takeIf { d -> d.isNotEmpty() } }
            .firstOrNull()
    }

    private fun firstCandidate(body: String): JsonObject {
        val root = json.parseToJsonElement(body).jsonObject
        return root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject ?: run {
            val blocked = root["promptFeedback"]?.jsonObject?.get("blockReason")?.jsonPrimitive?.contentOrNull
            throw GeminiException(if (blocked != null) "Gemini blocked the prompt: $blocked" else "Empty Gemini reply")
        }
    }

    private fun parts(candidate: JsonObject): List<JsonObject> =
        candidate["content"]?.jsonObject?.get("parts")?.jsonArray.orEmpty().map { it.jsonObject }

    companion object {
        const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"

        // One for the app: connections are reused. Generous timeouts: pictures and
        // thinking models take a while, and send nothing until they're done, so the
        // socket waits as long as the request (unset, OkHttp gives up after 10s)
        val shared by lazy {
            GeminiClient(HttpClient(OkHttp) {
                expectSuccess = false
                install(HttpTimeout) {
                    connectTimeoutMillis = 15_000
                    // A recipe read from several photos can take a while too
                    requestTimeoutMillis = 180_000
                    socketTimeoutMillis = 180_000
                }
            })
        }
    }
}
