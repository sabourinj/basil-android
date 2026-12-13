package com.basil.grocyscanner.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class OpenFactsResponseDto(
    val status: Int? = null,
    val product: OpenFactsProductDto? = null,
)

@Serializable
data class OpenFactsProductDto(
    @SerialName("product_name") val productName: String? = null,
    @SerialName("product_name_en") val productNameEn: String? = null,
    @SerialName("generic_name") val genericName: String? = null,
    val brands: String? = null,
    val categories: String? = null,
    val quantity: String? = null,
    @SerialName("image_front_small_url") val imageFrontSmallUrl: String? = null,
    @SerialName("image_url") val imageUrl: String? = null,
)

@Serializable
data class UpcItemDbResponseDto(
    val code: String? = null,
    val total: Int? = null,
    val items: List<UpcItemDto>? = null,
)

@Serializable
data class UpcItemDto(
    val title: String? = null,
    val brand: String? = null,
    val category: String? = null,
    val description: String? = null,
    val size: String? = null,
    val images: List<String>? = null,
)

/**
 * The public barcode catalogs: Open Food Facts, Open Products Facts and UPCitemdb.
 * An error status or a reply that isn't the JSON expected throws.
 */
class BarcodeCatalogs(private val client: HttpClient = defaultClient) {

    suspend fun openFoodFacts(barcode: String): OpenFactsResponseDto = openFacts("https://world.openfoodfacts.org/", barcode)

    suspend fun openProductsFacts(barcode: String): OpenFactsResponseDto = openFacts("https://world.openproductsfacts.org/", barcode)

    suspend fun upcItemDb(upc: String): UpcItemDbResponseDto =
        decode(client.get("https://api.upcitemdb.com/prod/trial/lookup") { parameter("upc", upc) }.bodyAsText())

    private suspend fun openFacts(site: String, barcode: String): OpenFactsResponseDto =
        decode(
            client.get("${site}api/v2/product/${barcode.encodeURLPathPart()}.json") {
                parameter("fields", OPEN_FACTS_FIELDS)
            }.bodyAsText(),
        )

    private inline fun <reified T> decode(text: String): T = json.decodeFromString(text)

    companion object {
        private const val OPEN_FACTS_FIELDS =
            "product_name,product_name_en,generic_name,brands,categories,quantity,image_front_small_url,image_url"

        private val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            isLenient = true
        }

        private val defaultClient by lazy {
            HttpClient(OkHttp) {
                expectSuccess = true
                install(HttpTimeout) {
                    connectTimeoutMillis = 6_000
                    socketTimeoutMillis = 8_000
                }
                defaultRequest { header(HttpHeaders.UserAgent, "BasilInventoryAndroid/1.0") }
            }
        }
    }
}
