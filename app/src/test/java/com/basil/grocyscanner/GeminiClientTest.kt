package com.basil.grocyscanner

import com.basil.grocyscanner.data.GeminiAccess
import com.basil.grocyscanner.data.GeminiClient
import com.basil.grocyscanner.data.GeminiException
import com.basil.grocyscanner.data.GeminiImages
import com.basil.grocyscanner.data.GeminiModels
import com.basil.grocyscanner.data.optInt
import com.basil.grocyscanner.data.optString
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class GeminiClientTest {

    private val requests = mutableListOf<HttpRequestData>()

    private fun gemini(body: String, status: HttpStatusCode = HttpStatusCode.OK) = GeminiClient(HttpClient(MockEngine { request ->
        requests += request
        respond(body, status, headersOf("Content-Type", "application/json"))
    }))

    @Test
    fun `generate sends the prompt and returns the JSON reply`() = runBlocking {
        val reply = """{"candidates":[{"content":{"role":"model","parts":[
            {"text":"thinking about soda","thought":true},
            {"text":"{\"name\": \"Soda\", "},{"text":"\"default_best_before_days\": 270}"}
        ]},"finishReason":"STOP"}]}"""
        val json = gemini(reply).generateJson(GeminiAccess.OwnKey("key123"), "gemini-flash-latest", "Product: Ginger Ale")

        assertEquals("Soda", json.optString("name"))
        assertEquals(270, json.optInt("default_best_before_days", 0))

        val request = requests.single()
        assertEquals("/v1beta/models/gemini-flash-latest:generateContent", request.url.encodedPath)
        assertEquals("key123", request.headers["x-goog-api-key"])
        assertTrue("key must not be in the URL", "key123" !in request.url.toString())
        val sent = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
        assertEquals("Product: Ginger Ale", sent["contents"]!!.jsonArray[0].jsonObject["parts"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content)
        val config = sent["generationConfig"]!!.jsonObject
        assertEquals("application/json", config["responseMimeType"]!!.jsonPrimitive.content)
        assertEquals(0.0, config["temperature"]!!.jsonPrimitive.content.toDouble(), 0.0)
    }

    @Test
    fun `error status carries Gemini's message`() = runBlocking {
        try {
            gemini("""{"error":{"code":400,"message":"API key not valid.","status":"INVALID_ARGUMENT"}}""", HttpStatusCode.BadRequest)
                .generateJson(GeminiAccess.OwnKey("bad"), "gemini-flash-latest", "x")
            fail("expected GeminiException")
        } catch (e: GeminiException) {
            assertEquals(400, e.code)
            assertEquals("Gemini HTTP 400: API key not valid.", e.message)
        }
    }

    @Test
    fun `blocked or empty replies throw`() = runBlocking {
        val client = gemini("")
        try {
            client.replyText("""{"promptFeedback":{"blockReason":"SAFETY"}}""")
            fail("expected GeminiException")
        } catch (e: GeminiException) {
            assertTrue(e.message!!.contains("SAFETY"))
        }
        try {
            client.replyText("""{"candidates":[{"content":{"parts":[]},"finishReason":"MAX_TOKENS"}]}""")
            fail("expected GeminiException")
        } catch (e: GeminiException) {
            assertTrue(e.message!!.contains("MAX_TOKENS"))
        }
    }

    @Test
    fun `model list keeps stable Flash text models, newest first`() = runBlocking {
        val body = """{"models":[
            {"name":"models/gemini-2.5-flash","displayName":"Gemini 2.5 Flash","supportedGenerationMethods":["generateContent","countTokens"]},
            {"name":"models/gemini-2.5-flash-lite","displayName":"Gemini 2.5 Flash-Lite","supportedGenerationMethods":["generateContent"]},
            {"name":"models/gemini-3-flash","displayName":"Gemini 3 Flash","supportedGenerationMethods":["generateContent"]},
            {"name":"models/gemini-3-flash-preview","displayName":"Preview","supportedGenerationMethods":["generateContent"]},
            {"name":"models/gemini-2.5-pro","displayName":"Pro","supportedGenerationMethods":["generateContent"]},
            {"name":"models/gemini-embedding-001","supportedGenerationMethods":["embedContent"]},
            {"name":"models/gemini-2.0-flash","supportedGenerationMethods":["generateContent"]}
        ]}"""
        val models = GeminiModels.flashModels(gemini(body).listModels(GeminiAccess.OwnKey("k")))
        assertEquals(listOf("gemini-3-flash", "gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.0-flash"), models.map { it.id })
        assertEquals("gemini-2.0-flash", models.last().label) // no display name: the id
        assertEquals("1000", requests.single().url.parameters["pageSize"])
    }

    private fun sentConfig(): JsonObject =
        Json.parseToJsonElement((requests.last().body as TextContent).text).jsonObject["generationConfig"]!!.jsonObject

    @Test
    fun `meal ideas text keeps its temperature`() = runBlocking {
        val reply = """{"candidates":[{"content":{"parts":[{"text":"[{\"title\":\"Soup\"}]"}]}}]}"""
        val text = gemini(reply).generateText(GeminiAccess.OwnKey("k"), "gemini-flash-latest", "ideas", temperature = 0.7f)
        assertEquals("""[{"title":"Soup"}]""", text)
        val config = sentConfig()
        assertEquals(0.7, config["temperature"]!!.jsonPrimitive.content.toDouble(), 0.0001)
        assertEquals("application/json", config["responseMimeType"]!!.jsonPrimitive.content)
    }

    @Test
    fun `meal ideas send the reply's shape for structured output`() = runBlocking {
        val reply = """{"candidates":[{"content":{"parts":[{"text":"{}"}]}}]}"""
        gemini(reply).generateText(
            GeminiAccess.OwnKey("k"), "gemini-flash-latest", "ideas", temperature = 0.7f,
            schema = com.basil.grocyscanner.domain.model.MealSuggestions.SCHEMA,
        )
        val schema = sentConfig()["responseSchema"]!!.jsonObject
        assertEquals("OBJECT", schema["type"]!!.jsonPrimitive.content)
        val idea = schema["properties"]!!.jsonObject["suggestions"]!!.jsonObject["items"]!!.jsonObject
        val ingredient = idea["properties"]!!.jsonObject["ingredients"]!!.jsonObject["items"]!!.jsonObject
        assertEquals(
            listOf("stock", "staple", "buy"),
            ingredient["properties"]!!.jsonObject["from"]!!.jsonObject["enum"]!!.jsonArray.map { it.jsonPrimitive.content },
        )
        assertEquals("NUMBER", ingredient["properties"]!!.jsonObject["amount"]!!.jsonObject["type"]!!.jsonPrimitive.content)

        // Without one, no schema goes
        gemini(reply).generateText(GeminiAccess.OwnKey("k"), "m", "x")
        assertFalse(sentConfig().containsKey("responseSchema"))
    }

    @Test
    fun `picture comes back decoded, under either field name`() = runBlocking {
        val bytes = byteArrayOf(1, 2, 3, 4, 5)
        val b64 = java.util.Base64.getEncoder().encodeToString(bytes)
        val reply = """{"candidates":[{"content":{"parts":[{"text":"Here you go"},{"inlineData":{"mimeType":"image/png","data":"$b64"}}]}}]}"""
        assertArrayEquals(bytes, gemini(reply).generateImage(GeminiAccess.OwnKey("k"), "gemini-3.1-flash-image", "soup"))
        assertEquals("/v1beta/models/gemini-3.1-flash-image:generateContent", requests.last().url.encodedPath)
        val modalities = sentConfig()["responseModalities"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(listOf("TEXT", "IMAGE"), modalities)
        assertFalse(sentConfig().containsKey("responseMimeType"))

        val snake = """{"candidates":[{"content":{"parts":[{"inline_data":{"data":"$b64"}}]}}]}"""
        assertArrayEquals(bytes, gemini(snake).generateImage(GeminiAccess.OwnKey("k"), "m", "soup"))
    }

    @Test
    fun `no picture in the reply throws`() = runBlocking {
        try {
            gemini("""{"candidates":[{"content":{"parts":[{"text":"I can't draw that"}]}}]}""").generateImage(GeminiAccess.OwnKey("k"), "m", "x")
            fail("expected GeminiException")
        } catch (e: GeminiException) {
            assertEquals("Gemini sent no picture", e.message)
        }
    }

    @Test
    fun `image model is the newest stable Flash image model`() {
        fun model(id: String, vararg methods: String) = Json.parseToJsonElement(
            """{"name":"models/$id","supportedGenerationMethods":[${methods.joinToString(",") { "\"$it\"" }}]}"""
        ).jsonObject
        val models = listOf(
            model("gemini-2.5-flash-image", "generateContent"),
            model("gemini-3.1-flash-image-preview", "generateContent"),
            model("gemini-3.1-flash-image", "generateContent"),
            model("gemini-3.1-flash", "generateContent"),
            model("gemini-4-flash-image", "predict"),
        )
        assertEquals("gemini-3.1-flash-image", GeminiImages.pickImageModel(models))
        assertEquals("gemini-3.1-flash-image-preview", GeminiImages.pickImageModel(models.filter { "preview" in it.toString() }))
        assertNull(GeminiImages.pickImageModel(emptyList()))
    }

    @Test
    fun `through Basil Server, the server's address and the Grocy key are used`() = runBlocking {
        val reply = """{"candidates":[{"content":{"parts":[{"text":"{\"name\": \"Soda\"}"}]}}]}"""
        val server = GeminiAccess.Server("https://basil.example.org/", "grocy-key")
        assertEquals("Soda", gemini(reply).generateJson(server, "gemini-flash-latest", "x").optString("name"))
        gemini("""{"models":[]}""").listModels(GeminiAccess.Server("http://10.0.0.5:9283/api", "grocy-key"))

        val (generate, list) = requests
        assertEquals("https://basil.example.org/api/basil/gemini/v1beta/models/gemini-flash-latest:generateContent", generate.url.toString())
        assertEquals("grocy-key", generate.headers["GROCY-API-KEY"])
        assertNull("no Gemini key goes from the device", generate.headers["x-goog-api-key"])
        assertEquals("http://10.0.0.5:9283/api/basil/gemini/v1beta/models", list.url.toString().substringBefore('?'))
    }
}
