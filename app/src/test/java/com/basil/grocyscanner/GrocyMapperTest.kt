package com.basil.grocyscanner

import com.basil.grocyscanner.data.local.BasilSettings
import com.basil.grocyscanner.data.remote.GrocyClientFactory
import com.basil.grocyscanner.data.remote.GrocyHttpException
import com.basil.grocyscanner.data.remote.GrocyLocationDto
import com.basil.grocyscanner.data.remote.GrocyLocationStockEntryDto
import com.basil.grocyscanner.data.remote.GrocyMapper
import com.basil.grocyscanner.data.remote.GrocyProductBarcodeDto
import com.basil.grocyscanner.data.remote.GrocyProductDto
import com.basil.grocyscanner.data.remote.GrocyProductGroupDto
import com.basil.grocyscanner.data.remote.GrocyQrParser
import com.basil.grocyscanner.data.remote.GrocyQuantityUnitDto
import com.basil.grocyscanner.data.remote.GrocyShoppingListDto
import com.basil.grocyscanner.data.remote.GrocyShoppingListItemDto
import com.basil.grocyscanner.data.remote.GrocyStockAddRequest
import com.basil.grocyscanner.data.remote.GrocyStockConsumeRequest
import com.basil.grocyscanner.data.remote.GrocyStockEntryDto
import com.basil.grocyscanner.data.remote.GrocyStockInventoryRequest
import com.basil.grocyscanner.data.remote.GrocyStockTransferRequest
import com.basil.grocyscanner.data.remote.GrocyUrlValidator
import com.basil.grocyscanner.domain.model.ExpirationHelper
import com.basil.grocyscanner.domain.model.InventoryCategoryOption
import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.InventoryLocationOption
import com.basil.grocyscanner.domain.model.ItemCategory
import com.basil.grocyscanner.domain.model.SmartOptionRanker
import com.basil.grocyscanner.data.remote.GrocyApi
import com.basil.grocyscanner.data.remote.GrocyHttp.followGrocyRedirects
import com.basil.grocyscanner.data.remote.GrocyHttp.grocyDefaults
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.jsonFields
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class GrocyMapperTest {

    @Test
    fun validator_normalizesValidHttpsAndStripsApiSuffix() {
        val result = GrocyUrlValidator.validateAndNormalize("https://grocy.myhome.org/subpath/api/")
        assertTrue(result is GrocyUrlValidator.ValidationResult.Valid)
        val valid = result as GrocyUrlValidator.ValidationResult.Valid
        assertEquals("https://grocy.myhome.org/subpath/", valid.normalizedBaseUrl)
        assertFalse(valid.isCleartextHttp)
    }

    @Test
    fun validator_flagsCleartextHttpAndRejectsInvalidSchemes() {
        val httpResult = GrocyUrlValidator.validateAndNormalize("http://192.168.1.40:9283")
        assertTrue(httpResult is GrocyUrlValidator.ValidationResult.Valid)
        assertTrue((httpResult as GrocyUrlValidator.ValidationResult.Valid).isCleartextHttp)

        val badScheme = GrocyUrlValidator.validateAndNormalize("ftp://grocy.example.com")
        assertTrue(badScheme is GrocyUrlValidator.ValidationResult.Invalid)

        val embeddedCreds = GrocyUrlValidator.validateAndNormalize("https://admin:secret@grocy.example.com")
        assertTrue(embeddedCreds is GrocyUrlValidator.ValidationResult.Invalid)
    }

    @Test
    fun mapper_mapsGrocyProductsStockLocationsAndThresholds() {
        val locations = listOf(
            GrocyLocationDto(id = 1, name = "House Pantry"),
            GrocyLocationDto(id = 2, name = "Top Shelf"),
        )
        val groups = listOf(
            GrocyProductGroupDto(id = 10, name = "Dairy & Eggs"),
            GrocyProductGroupDto(id = 11, name = "Pantry & Dry Goods"),
        )
        val units = listOf(
            GrocyQuantityUnitDto(id = 1, name = "carton", namePlural = "cartons"),
            GrocyQuantityUnitDto(id = 2, name = "bag", namePlural = "bags"),
        )
        val products = listOf(
            GrocyProductDto(
                id = 101,
                name = "Whole Milk",
                description = "<p>Brand: Horizon</p><p>Organic half gallon</p>",
                locationId = 1,
                productGroupId = 10,
                quIdStock = 1,
                quIdPurchase = 1,
                minStockAmount = 2.0,
                pictureFileName = "milk.jpg",
            ),
            GrocyProductDto(
                id = 102,
                name = "Basmati Rice 2kg",
                description = "Brand: Tilda\nBack of the shelf",
                locationId = 2,
                productGroupId = 11,
                quIdStock = 2,
                quIdPurchase = 2,
                minStockAmount = 4.0,
            ),
        )
        // Only Whole Milk has positive stock; the rice is out of stock (0)
        val stock = listOf(
            GrocyStockEntryDto(productId = 101, amount = 3.0),
        )
        val barcodes = listOf(
            GrocyProductBarcodeDto(id = 50, productId = 101, barcode = "012345678905"),
            GrocyProductBarcodeDto(id = 51, productId = 102, barcode = "041333415017"),
        )

        val items = GrocyMapper.toDomainItems(
            products = products,
            stockEntries = stock,
            locations = locations,
            productGroups = groups,
            quantityUnits = units,
            productBarcodes = barcodes,
            settings = BasilSettings(grocyServerUrl = "https://grocy.example.com/"),
        )

        assertEquals(2, items.size)
        // Out-of-stock / low-stock items sort first
        assertEquals("102", items.first().id)
        val rice = items.first { it.id == "102" }
        assertEquals(ItemCategory.PANTRY, rice.category)
        assertEquals("2", rice.locationId)
        assertEquals("Top Shelf", rice.locationName)
        assertEquals("Top Shelf", rice.effectiveLocationName)
        assertEquals(null, rice.imageUrl)
        assertEquals(0, rice.quantity)
        assertTrue(rice.isLowStock)
        assertTrue(rice.isOutOfStock)
        // No brand field: a "Brand:" line is just part of the notes now
        assertEquals("Brand: Tilda\nBack of the shelf", rice.notes)
        assertEquals("041333415017", rice.barcode)

        val milk = items.first { it.id == "101" }
        assertEquals(ItemCategory.DAIRY_EGGS, milk.category)
        assertEquals("1", milk.locationId)
        assertEquals("House Pantry", milk.locationName)
        assertEquals("House Pantry", milk.effectiveLocationName)
        assertEquals(
            "https://grocy.example.com/api/files/productpictures/bWlsay5qcGc=?force_serve_as=picture&best_fit_width=256",
            milk.imageUrl,
        )
        assertEquals(3, milk.quantity)
        assertFalse(milk.isLowStock)
        assertEquals("Brand: Horizon\nOrganic half gallon", milk.notes)
        assertEquals("cartons", milk.unit)
    }

    @Test
    fun mapper_mapsStockStoredInNonDefaultAndMultipleLocationsAndFractionalAmounts() {
        val locations = listOf(
            GrocyLocationDto(id = 1, name = "House Pantry"),
            GrocyLocationDto(id = 3, name = "Garage"),
        )
        val products = listOf(
            // Default location is House Pantry (1), but physical stock is actually in Garage (3)
            GrocyProductDto(id = 10, name = "Windshield Washer Fluid", locationId = 1, minStockAmount = 1.0),
            // Split across both House Pantry (1) and Garage (3), with fractional stock in Garage
            GrocyProductDto(id = 11, name = "Microfiber Towels", locationId = 1, minStockAmount = 0.0),
        )
        val locationEntries = listOf(
            GrocyLocationStockEntryDto(id = 1, productId = 10, amount = 2.0, locationId = 3),
            GrocyLocationStockEntryDto(id = 2, productId = 11, amount = 4.0, locationId = 1),
            GrocyLocationStockEntryDto(id = 3, productId = 11, amount = 0.4, locationId = 3),
        )

        val items = GrocyMapper.toDomainItems(
            products = products,
            stockEntries = emptyList(),
            locations = locations,
            productGroups = emptyList(),
            quantityUnits = emptyList(),
            productBarcodes = emptyList(),
            settings = BasilSettings(),
            locationStockEntries = locationEntries,
        )

        assertEquals(3, items.size)
        val washer = items.first { it.name == "Windshield Washer Fluid" }
        assertEquals("3", washer.locationId)
        assertEquals("Garage", washer.locationName)
        assertEquals(2, washer.quantity)

        val garageItems = items.filter { it.locationId == "3" }
        assertEquals(2, garageItems.size)
        val garageTowels = garageItems.first { it.name == "Microfiber Towels" }
        assertEquals("11@3", garageTowels.id)
        assertEquals(1, garageTowels.quantity)
    }

    @Test
    fun mapper_buildsLocationOptionsFromGrocyLocationsSortedByName() {
        val locations = listOf(
            GrocyLocationDto(id = 5, name = "Storage Room"),
            GrocyLocationDto(id = 1, name = "Basement"),
            GrocyLocationDto(id = 3, name = "Fridge"),
            GrocyLocationDto(id = 2, name = "Freezer"),
            GrocyLocationDto(id = 4, name = "Pantry"),
        )
        val options = GrocyMapper.toLocationOptions(locations)
        assertEquals(
            listOf("Basement", "Freezer", "Fridge", "Pantry", "Storage Room"),
            options.map { it.name },
        )
        assertEquals(listOf("1", "2", "3", "4", "5"), options.map { it.id })
    }

    @Test
    fun mapper_buildsProductPictureUrlWithBase64Encoding() {
        val url = GrocyMapper.buildProductPictureUrl(
            baseServerUrl = "http://192.168.1.25:9283/grocy/api",
            pictureFileName = "cookies.jpg",
        )
        assertEquals(
            "http://192.168.1.25:9283/grocy/api/files/productpictures/Y29va2llcy5qcGc=?force_serve_as=picture&best_fit_width=256",
            url,
        )
        assertEquals(null, GrocyMapper.buildProductPictureUrl("https://grocy.example.com", null))
        assertEquals(null, GrocyMapper.buildProductPictureUrl("https://grocy.example.com", "   "))
        assertEquals(null, GrocyMapper.buildProductPictureUrl("", "cookies.jpg"))
    }

    @Test
    fun json_parsesQuotedNumericStringsFromPhpSqliteGrocy() {
        val json = """
            {
              "id": "42",
              "name": "Peanut Butter",
              "location_id": "2",
              "min_stock_amount": "4.0"
            }
        """.trimIndent()
        val parsed = GrocyJson.decodeFromString<GrocyProductDto>(json)
        assertEquals(42, parsed.id)
        assertEquals(2, parsed.locationId)
        assertEquals(4.0, parsed.minStockAmount!!, 0.001)
    }

    @Test
    fun qrParser_extractsNormalizedUrlAndApiKeyFromPipePayload() {
        val result = GrocyQrParser.parse("https://grocy.example.com/api/|AbC123SecretKeyXYZ")
        assertTrue(result is GrocyQrParser.ParseResult.Success)
        val ok = result as GrocyQrParser.ParseResult.Success
        assertEquals("https://grocy.example.com/", ok.normalizedServerUrl)
        assertEquals("AbC123SecretKeyXYZ", ok.apiKey)
        assertFalse(ok.isCleartextHttp)
    }

    @Test
    fun qrParser_flagsLocalHttpAndRejectsNonGrocyPayloads() {
        val lan = GrocyQrParser.parse("http://192.168.1.25:9283/api|LocalKey999")
        assertTrue(lan is GrocyQrParser.ParseResult.Success)
        assertEquals("http://192.168.1.25:9283/", (lan as GrocyQrParser.ParseResult.Success).normalizedServerUrl)
        assertTrue(lan.isCleartextHttp)

        val missingPipe = GrocyQrParser.parse("https://grocy.example.com")
        assertTrue(missingPipe is GrocyQrParser.ParseResult.Error)

        val blankKey = GrocyQrParser.parse("https://grocy.example.com/api/|   ")
        assertTrue(blankKey is GrocyQrParser.ParseResult.Error)

        val badUrl = GrocyQrParser.parse("ftp://grocy.example.com|Key123")
        assertTrue(badUrl is GrocyQrParser.ParseResult.Error)
    }

    @Test
    fun inventoryItem_onlyCountsLowStockWhenMinimumIsDefined() {
        val noMinimumZeroQty = InventoryItem(
            id = "1",
            name = "Spare Sugar",
            category = ItemCategory.PANTRY,
            quantity = 0,
            unit = "bag",
            lowStockThreshold = 0,
        )
        assertTrue(noMinimumZeroQty.isOutOfStock)
        assertFalse(noMinimumZeroQty.hasDefinedMinimum)
        assertFalse(noMinimumZeroQty.isLowStock)

        val definedMinimumZeroQty = noMinimumZeroQty.copy(id = "2", lowStockThreshold = 2)
        assertTrue(definedMinimumZeroQty.hasDefinedMinimum)
        assertTrue(definedMinimumZeroQty.isLowStock)

        val definedMinimumAbove = definedMinimumZeroQty.copy(quantity = 3)
        assertFalse(definedMinimumAbove.isLowStock)
    }

    @Test
    fun mapper_preservesGrocyProductGroupsAndBuildsSortedCategoryOptions() {
        val groups = listOf(
            GrocyProductGroupDto(id = 20, name = "Spices & Baking"),
            GrocyProductGroupDto(id = 12, name = "Automotive"),
            GrocyProductGroupDto(id = 15, name = "Dairy"),
        )
        val options = GrocyMapper.toCategoryOptions(groups)
        assertEquals(listOf("Automotive", "Dairy", "Spices & Baking"), options.map { it.name })
        assertEquals(listOf("12", "15", "20"), options.map { it.id })

        val products = listOf(
            GrocyProductDto(id = 1, name = "Motor Oil", productGroupId = 12),
            GrocyProductDto(id = 2, name = "Mystery Tape", productGroupId = null),
        )
        val items = GrocyMapper.toDomainItems(
            products = products,
            stockEntries = emptyList(),
            locations = emptyList(),
            productGroups = groups,
            quantityUnits = emptyList(),
            productBarcodes = emptyList(),
            settings = BasilSettings(),
        )
        val oil = items.first { it.id == "1" }
        assertEquals("12", oil.productGroupId)
        assertEquals("Automotive", oil.productGroupName)
        assertEquals("Automotive", oil.effectiveCategoryName)

        val tape = items.first { it.id == "2" }
        assertNull(tape.productGroupId)
        assertNull(tape.productGroupName)

        val suggestedDairy = GrocyMapper.suggestProductGroup(groups, ItemCategory.DAIRY_EGGS, "Whole Milk")
        assertEquals(15, suggestedDairy?.id)
    }

    @Test
    fun mapper_mapsGrocyShoppingListItemsWithProductsNotesUnitsAndSorting() {
        val products = listOf(
            GrocyProductDto(
                id = 10,
                name = "Oat Milk",
                locationId = 1,
                quIdPurchase = 2,
                quIdStock = 2,
                pictureFileName = "oat.jpg",
            ),
        )
        val locations = listOf(GrocyLocationDto(id = 1, name = "Fridge"))
        val units = listOf(GrocyQuantityUnitDto(id = 2, name = "carton", namePlural = "cartons"))
        val stock = listOf(GrocyStockEntryDto(productId = 10, amount = 1.0))
        val lists = listOf(
            GrocyShoppingListDto(id = 1, name = "Main"),
            GrocyShoppingListDto(id = 2, name = "Hardware Store"),
        )
        val entries = listOf(
            GrocyShoppingListItemDto(id = 100, productId = 10, amount = 2.0, note = "Unsweetened", shoppingListId = 1, done = 0),
            GrocyShoppingListItemDto(id = 101, productId = null, amount = 1.0, note = "Wood glue", shoppingListId = 2, done = 0),
            GrocyShoppingListItemDto(id = 102, productId = null, amount = 3.0, note = "Paper towels", shoppingListId = 1, done = 1),
        )

        val mapped = GrocyMapper.toShoppingListItems(
            entries = entries,
            shoppingLists = lists,
            products = products,
            stockEntries = stock,
            locations = locations,
            quantityUnits = units,
            settings = BasilSettings(grocyServerUrl = "https://grocy.example.com/"),
        )

        assertEquals(3, mapped.size)
        // Unchecked items sort first, ordered by list id then name; done items sort last
        assertEquals(100, mapped[0].id)
        assertEquals("Oat Milk", mapped[0].displayTitle)
        assertEquals("2 cartons", mapped[0].formattedAmount)
        assertEquals("Unsweetened", mapped[0].note)
        assertEquals("Main", mapped[0].shoppingListName)
        assertEquals(1, mapped[0].currentStock)
        assertEquals("Fridge", mapped[0].locationName)
        assertTrue(mapped[0].imageUrl!!.contains("api/files/productpictures/"))
        assertFalse(mapped[0].isDone)

        assertEquals(101, mapped[1].id)
        assertEquals("Wood glue", mapped[1].displayTitle)
        assertEquals("1", mapped[1].formattedAmount)
        assertEquals("Hardware Store", mapped[1].shoppingListName)
        assertNull(mapped[1].currentStock)

        assertEquals(102, mapped[2].id)
        assertTrue(mapped[2].isDone)
        assertEquals("Paper towels", mapped[2].displayTitle)
    }

    @Test
    fun grocyClientFactory_serializesWriteRequestsAndExplicitNullsCleanly() {
        val addJson = GrocyJson.encodeToString<GrocyStockAddRequest>(
                GrocyStockAddRequest(
                    amount = 2.0,
                    bestBeforeDate = "2026-12-31",
                    transactionType = "purchase",
                    locationId = 3,
                ),
            )
        assertTrue(addJson.contains("\"amount\":2.0"))
        assertTrue(addJson.contains("\"best_before_date\":\"2026-12-31\""))
        assertTrue(addJson.contains("\"transaction_type\":\"purchase\""))
        assertTrue(addJson.contains("\"location_id\":3"))
        assertFalse(addJson.contains("\"note\""))

        val consumeJson = GrocyJson.encodeToString<GrocyStockConsumeRequest>(GrocyStockConsumeRequest(amount = 1.0, locationId = 2))
        assertTrue(consumeJson.contains("\"transaction_type\":\"consume\""))
        assertTrue(consumeJson.contains("\"spoiled\":false"))
        assertFalse(consumeJson.contains("exact_amount"))

        val invJson = GrocyJson.encodeToString<GrocyStockInventoryRequest>(
                GrocyStockInventoryRequest(
                    newAmount = 5.0,
                    bestBeforeDate = "2999-12-31",
                    locationId = 1,
                ),
            )
        assertTrue(invJson.contains("\"new_amount\":5.0"))
        assertTrue(invJson.contains("\"best_before_date\":\"2999-12-31\""))
        assertTrue(invJson.contains("\"location_id\":1"))

        val transferJson = GrocyJson.encodeToString<GrocyStockTransferRequest>(
                GrocyStockTransferRequest(
                    amount = 2.5,
                    locationIdFrom = 1,
                    locationIdTo = 3,
                ),
            )
        assertTrue(transferJson.contains("\"amount\":2.5"))
        assertTrue(transferJson.contains("\"location_id_from\":1"))
        assertTrue(transferJson.contains("\"location_id_to\":3"))
        assertFalse(transferJson.contains("stock_entry_id"))

        val productPutJson = jsonFields(
            linkedMapOf(
                "name" to "Oat Milk",
                "description" to "",
                "location_id" to 1,
                "min_stock_amount" to 2,
                "product_group_id" to null,
            ),
            keepNulls = true,
        ).toString()
        assertTrue(productPutJson.contains("\"product_group_id\":null"))
        assertTrue(productPutJson.contains("\"min_stock_amount\":2"))
        assertTrue(productPutJson.contains("\"description\":\"\""))
    }

    @Test
    fun grocyClientFactory_extractsErrorMessagesAndIgnoresHtml() {
        assertEquals(
            "A due date is required",
            GrocyClientFactory.extractErrorMessage("""{"error_message":"A due date is required"}"""),
        )
        assertEquals(
            "Invalid field",
            GrocyClientFactory.extractErrorMessage("""{"message":"Invalid field"}"""),
        )
        assertNull(GrocyClientFactory.extractErrorMessage("<html><body>400 Bad Request</body></html>"))
        assertNull(GrocyClientFactory.extractErrorMessage("   "))
        // A problem-details body (a proxy's) gives its detail; anything else isn't shown raw
        assertEquals("The origin is down", GrocyClientFactory.extractErrorMessage("""{"type":"x","title":"Error 1033","status":530,"detail":"The origin is down"}"""))
        assertNull(GrocyClientFactory.extractErrorMessage("Something broke at line 12"))
    }

    @Test
    fun aProxyThatCantReachTheServerSaysSoPlainly() {
        val cloudflare = GrocyHttpException(530, """{"type":"https://developers.cloudflare.com/x","title":"Error 1033: Cloudflare Tunnel error","status":530}""")
        assertEquals(GrocyClientFactory.UNREACHABLE, cloudflare.message)
        assertTrue(GrocyClientFactory.unreachable(cloudflare))
        assertTrue(GrocyClientFactory.unreachable(java.net.ConnectException("refused")))
        assertTrue(GrocyClientFactory.unreachable(RuntimeException("wrapped", java.net.SocketTimeoutException())))
        assertTrue((502..504).all(GrocyClientFactory::unreachableCode) && (520..530).all(GrocyClientFactory::unreachableCode))
        assertFalse(GrocyClientFactory.unreachableCode(500) || GrocyClientFactory.unreachableCode(404))
        // An answer from the server itself keeps its own words
        val refused = GrocyHttpException(400, """{"error_message":"A due date is required"}""")
        assertEquals("HTTP 400: A due date is required", refused.message)
        assertFalse(GrocyClientFactory.unreachable(refused))
        assertFalse(GrocyClientFactory.unreachable(javax.net.ssl.SSLHandshakeException("bad certificate")))
    }

    // A client like the app's, on a fake Grocy that answers each request with [handler]
    private fun fakeGrocy(seen: MutableList<HttpRequestData>, handler: (HttpRequestData) -> Pair<HttpStatusCode, String?>) =
        GrocyApi(
            "http://grocy.example.com/",
            "secret-key",
            HttpClient(MockEngine { req ->
                seen += req
                val (status, location) = handler(req)
                respond("", status, if (location != null) headersOf(HttpHeaders.Location, location) else headersOf())
            }) { grocyDefaults() }.followGrocyRedirects(),
        )

    private fun HttpRequestData.bodyText() = String((body as OutgoingContent.ByteArrayContent).bytes())

    @Test
    fun grocyRedirects_keepMethodBodyKeyAndPlainJsonTypeAcrossHttpToHttps() = runBlocking {
        val seen = mutableListOf<HttpRequestData>()
        val api = fakeGrocy(seen) { req ->
            if (req.url.protocol.name == "http") {
                HttpStatusCode.MovedPermanently to "https://grocy.example.com/api/objects/products/7"
            } else {
                HttpStatusCode.NoContent to null
            }
        }

        val reply = api.updateProductRaw(7, jsonFields(mapOf("name" to "Milk"), keepNulls = false))
        assertEquals(204, reply.code)
        assertEquals(2, seen.size)
        val redirected = seen[1]
        assertEquals("PUT", redirected.method.value)
        assertEquals("https", redirected.url.protocol.name)
        assertEquals("secret-key", redirected.headers["GROCY-API-KEY"])
        assertEquals("application/json", redirected.body.contentType.toString())
        assertEquals("""{"name":"Milk"}""", redirected.bodyText())
    }

    @Test
    fun grocyRedirects_sendTheQueryOnce() = runBlocking {
        val seen = mutableListOf<HttpRequestData>()
        val api = GrocyApi(
            "http://grocy.example.com/old/",
            "secret-key",
            HttpClient(MockEngine { req ->
                seen += req
                if (req.url.encodedPath.startsWith("/old/")) {
                    val moved = req.url.encodedPath.removePrefix("/old") + "?" + req.url.encodedQuery
                    respond("", HttpStatusCode.PermanentRedirect, headersOf(HttpHeaders.Location, moved))
                } else {
                    respond("[]", HttpStatusCode.OK)
                }
            }) { grocyDefaults() }.followGrocyRedirects(),
        )
        api.getMealPlan(listOf("day>=2026-12-07", "day<=2026-12-13"))
        assertEquals(2, seen.size)
        assertEquals("/api/objects/meal_plan", seen[1].url.encodedPath)
        assertEquals(listOf("day>=2026-12-07", "day<=2026-12-13"), seen[1].url.parameters.getAll("query[]"))
    }

    @Test
    fun grocyRedirects_turnA303IntoAGetWithoutBody() = runBlocking {
        val seen = mutableListOf<HttpRequestData>()
        val api = fakeGrocy(seen) { req ->
            if (req.url.encodedPath.endsWith("/add")) HttpStatusCode.SeeOther to "/api/stock" else HttpStatusCode.OK to null
        }
        api.addStock(1, GrocyStockAddRequest(amount = 1.0))
        assertEquals("GET", seen[1].method.value)
        assertEquals("/api/stock", seen[1].url.encodedPath)
        assertTrue(seen[1].body is OutgoingContent.NoContent)
    }

    @Test
    fun grocyRedirects_blockCrossHostDowngradeAndLoops() = runBlocking {
        val crossHost = fakeGrocy(mutableListOf()) { HttpStatusCode.Found to "http://auth.example.com/login" }
        try {
            crossHost.addStock(1, GrocyStockAddRequest(amount = 1.0))
            fail("Expected IOException for cross-host redirect")
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("auth.example.com"))
        }

        val https = GrocyApi(
            "https://grocy.example.com/",
            "secret-key",
            HttpClient(MockEngine {
                respond("", HttpStatusCode.MovedPermanently, headersOf(HttpHeaders.Location, "http://grocy.example.com/api/stock/products/1/add"))
            }) { grocyDefaults() }.followGrocyRedirects(),
        )
        try {
            https.addStock(1, GrocyStockAddRequest(amount = 1.0))
            fail("Expected IOException for HTTPS to HTTP downgrade")
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("insecure HTTP"))
        }

        val seen = mutableListOf<HttpRequestData>()
        val loop = fakeGrocy(seen) { HttpStatusCode.TemporaryRedirect to "/api/stock/products/1/add" }
        try {
            loop.addStock(1, GrocyStockAddRequest(amount = 1.0))
            fail("Expected IOException for a redirect loop")
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("Too many redirects"))
        }
        assertEquals(4, seen.size)
    }

    @Test
    fun userfields_parsesBooleanFormatsAndFiltersParentProductAndFlagsDoNotBuy() {
        assertTrue(GrocyMapper.parseBooleanUserfield(mapOf("do_not_buy" to "1"), "do_not_buy"))
        assertTrue(GrocyMapper.parseBooleanUserfield(mapOf("DO_NOT_BUY" to "true"), "do_not_buy"))
        assertTrue(GrocyMapper.parseBooleanUserfield(mapOf("do_not_buy" to true), "do_not_buy"))
        assertTrue(GrocyMapper.parseBooleanUserfield(mapOf("do_not_buy" to 1.0), "do_not_buy"))
        assertFalse(GrocyMapper.parseBooleanUserfield(mapOf("do_not_buy" to "0"), "do_not_buy"))
        assertFalse(GrocyMapper.parseBooleanUserfield(mapOf("do_not_buy" to false), "do_not_buy"))
        assertFalse(GrocyMapper.parseBooleanUserfield(mapOf("do_not_buy" to 0), "do_not_buy"))
        assertFalse(GrocyMapper.parseBooleanUserfield(mapOf("do_not_buy" to null), "do_not_buy"))
        assertFalse(GrocyMapper.parseBooleanUserfield(null, "do_not_buy"))

        val products = listOf(
            GrocyProductDto(
                id = 1,
                name = "Dairy Parent Category",
                userfields = mapOf("parent_product" to "1", "do_not_buy" to "0"),
            ),
            GrocyProductDto(
                id = 2,
                name = "Bitter Oat Milk",
                userfields = mapOf("parent_product" to "0", "do_not_buy" to "1"),
            ),
            GrocyProductDto(
                id = 3,
                name = "Favorite Whole Milk",
                userfields = mapOf("parent_product" to "0", "do_not_buy" to "0"),
            ),
        )
        val items = GrocyMapper.toDomainItems(
            products = products,
            stockEntries = listOf(
                GrocyStockEntryDto(productId = 1, amount = 5.0),
                GrocyStockEntryDto(productId = 2, amount = 1.0),
                GrocyStockEntryDto(productId = 3, amount = 2.0),
            ),
            locations = emptyList(),
            productGroups = emptyList(),
            quantityUnits = emptyList(),
            productBarcodes = emptyList(),
            settings = BasilSettings(),
        )

        assertEquals(2, items.size)
        assertTrue(items.none { it.id == "1" })
        val disliked = items.first { it.id == "2" }
        assertTrue(disliked.doNotBuy)
        val favorite = items.first { it.id == "3" }
        assertFalse(favorite.doNotBuy)

        val shoppingItems = GrocyMapper.toShoppingListItems(
            entries = listOf(
                GrocyShoppingListItemDto(id = 10, productId = 2, amount = 1.0, shoppingListId = 1, done = 0),
                GrocyShoppingListItemDto(id = 11, productId = 3, amount = 2.0, shoppingListId = 1, done = 0),
            ),
            shoppingLists = listOf(GrocyShoppingListDto(id = 1, name = "Main")),
            products = products,
            stockEntries = emptyList(),
            locations = emptyList(),
            quantityUnits = emptyList(),
            settings = BasilSettings(),
        )
        assertTrue(shoppingItems.first { it.id == 10 }.doNotBuy)
        assertFalse(shoppingItems.first { it.id == 11 }.doNotBuy)
    }

    @Test
    fun json_parsesProductUserfieldsObjectNullAndEmptyArray() {
        val withObject = GrocyJson.decodeFromString<GrocyProductDto>(
            """{"id":"10","name":"Test","userfields":{"do_not_buy":"1","parent_product":"0"}}""",
        )
        assertTrue(GrocyMapper.parseBooleanUserfield(withObject.userfields, GrocyMapper.USERFIELD_DO_NOT_BUY))
        assertFalse(GrocyMapper.parseBooleanUserfield(withObject.userfields, GrocyMapper.USERFIELD_PARENT_PRODUCT))

        val withNull = GrocyJson.decodeFromString<GrocyProductDto>("""{"id":"11","name":"NullUf","userfields":null}""")
        assertNull(withNull.userfields)

        val withEmptyArray = GrocyJson.decodeFromString<GrocyProductDto>("""{"id":"12","name":"PhpEmptyArray","userfields":[]}""")
        assertFalse(GrocyMapper.parseBooleanUserfield(withEmptyArray.userfields, GrocyMapper.USERFIELD_DO_NOT_BUY))
    }

    @Test
    fun expirationHelper_validatesDatesIgnoresGrocySentinelAndFormatsLabels() {
        assertNull(ExpirationHelper.normalizeIsoDate("2999-12-31"))
        assertNull(ExpirationHelper.normalizeIsoDate(""))
        assertNull(ExpirationHelper.normalizeIsoDate("not-a-date"))
        assertEquals("2026-12-15", ExpirationHelper.normalizeIsoDate("2026-12-15"))
        assertEquals("2026-12-15", ExpirationHelper.normalizeIsoDate("2026-12-15 00:00:00"))
        assertEquals(
            "2026-12-12",
            ExpirationHelper.earliestValidDate(listOf("2999-12-31", "2026-12-20", "2026-12-12", null)),
        )

        val fixedToday = java.util.Calendar.getInstance().apply {
            clear()
            set(2026, java.util.Calendar.DECEMBER, 10, 12, 0, 0)
        }.timeInMillis

        assertEquals(-2, ExpirationHelper.daysUntilExpiration("2026-12-08", fixedToday))
        assertEquals(0, ExpirationHelper.daysUntilExpiration("2026-12-10", fixedToday))
        assertEquals(3, ExpirationHelper.daysUntilExpiration("2026-12-13", fixedToday))

        assertEquals("Expired 2d ago", ExpirationHelper.formatExpirationLabel(-2))
        assertEquals("Expired yesterday", ExpirationHelper.formatExpirationLabel(-1))
        assertEquals("Expires today", ExpirationHelper.formatExpirationLabel(0))
        assertEquals("Expires tomorrow", ExpirationHelper.formatExpirationLabel(1))
        assertEquals("Expires in 4d", ExpirationHelper.formatExpirationLabel(4))
        assertEquals("EXPIRED", ExpirationHelper.formatCompactBadge(-1))
        assertEquals("TODAY", ExpirationHelper.formatCompactBadge(0))
        assertEquals("3D LEFT", ExpirationHelper.formatCompactBadge(3))

        val expiringItem = InventoryItem(
            id = "1",
            name = "Yogurt",
            category = ItemCategory.DAIRY_EGGS,
            quantity = 2,
            unit = "cup",
            lowStockThreshold = 1,
            bestBeforeDate = "2026-12-13",
        )
        assertTrue(ExpirationHelper.isExpiringSoon(expiringItem, windowDays = 5, todayMillis = fixedToday))
        assertFalse(ExpirationHelper.isExpiringSoon(expiringItem, windowDays = 2, todayMillis = fixedToday))
        assertFalse(ExpirationHelper.isExpiringSoon(expiringItem.copy(quantity = 0), windowDays = 5, todayMillis = fixedToday))
    }

    @Test
    fun mapper_picksEarliestValidBestBeforeDatePerLocationAndIgnoresSentinel() {
        val locations = listOf(
            GrocyLocationDto(id = 1, name = "Fridge"),
            GrocyLocationDto(id = 2, name = "Pantry"),
        )
        val products = listOf(
            GrocyProductDto(id = 10, name = "Greek Yogurt", locationId = 1),
            GrocyProductDto(id = 11, name = "Canned Beans", locationId = 2),
        )
        val locationEntries = listOf(
            GrocyLocationStockEntryDto(id = 1, productId = 10, amount = 1.0, locationId = 1, bestBeforeDate = "2026-12-18"),
            GrocyLocationStockEntryDto(id = 2, productId = 10, amount = 1.0, locationId = 1, bestBeforeDate = "2026-12-12"),
            GrocyLocationStockEntryDto(id = 3, productId = 11, amount = 3.0, locationId = 2, bestBeforeDate = "2999-12-31"),
        )
        val items = GrocyMapper.toDomainItems(
            products = products,
            stockEntries = emptyList(),
            locations = locations,
            productGroups = emptyList(),
            quantityUnits = emptyList(),
            productBarcodes = emptyList(),
            settings = BasilSettings(),
            locationStockEntries = locationEntries,
        )
        assertEquals("2026-12-12", items.first { it.id == "10" }.bestBeforeDate)
        assertNull(items.first { it.id == "11" }.bestBeforeDate)
    }

    @Test
    fun mapper_carriesPurchasedDateOfTheSoonestDueStockEntry() {
        val locations = listOf(GrocyLocationDto(id = 1, name = "Fridge"))
        val products = listOf(
            GrocyProductDto(id = 10, name = "Greek Yogurt", locationId = 1),
            GrocyProductDto(id = 11, name = "Butter", locationId = 1),
        )
        val locationEntries = listOf(
            GrocyLocationStockEntryDto(
                id = 1, productId = 10, amount = 1.0, locationId = 1,
                bestBeforeDate = "2026-12-18", purchasedDate = "2026-12-08",
            ),
            GrocyLocationStockEntryDto(
                id = 2, productId = 10, amount = 1.0, locationId = 1,
                bestBeforeDate = "2026-12-12", purchasedDate = "2026-12-01",
            ),
            // Never expires: no due date, so no purchase date carried either
            GrocyLocationStockEntryDto(
                id = 3, productId = 11, amount = 1.0, locationId = 1,
                bestBeforeDate = "2999-12-31", purchasedDate = "2026-12-01",
            ),
        )
        val items = GrocyMapper.toDomainItems(
            products = products,
            stockEntries = emptyList(),
            locations = locations,
            productGroups = emptyList(),
            quantityUnits = emptyList(),
            productBarcodes = emptyList(),
            settings = BasilSettings(),
            locationStockEntries = locationEntries,
        )
        val yogurt = items.first { it.id == "10" }
        assertEquals("2026-12-12", yogurt.bestBeforeDate)
        assertEquals("2026-12-01", yogurt.purchasedDate)
        val butter = items.first { it.id == "11" }
        assertNull(butter.bestBeforeDate)
        assertNull(butter.purchasedDate)

        val json = """{"id":"5","product_id":"10","amount":"1","location_id":"1","best_before_date":"2026-12-12","purchased_date":"2026-12-01"}"""
        val parsed = GrocyJson.decodeFromString<GrocyLocationStockEntryDto>(json)
        assertEquals("2026-12-01", parsed.purchasedDate)
    }

    @Test
    fun mapper_countsOwnStockOnlyAndSkipsArchivedProducts() {
        // As on web: Granola holds nothing itself (its children do, amount_aggregated 4), and
        // Cream of Mushroom is archived with 1 left. Neither is in stock.
        val products = listOf(
            GrocyProductDto(id = 320, name = "Granola", locationId = 1),
            GrocyProductDto(id = 321, name = "Maple Granola", locationId = 1, parentProductId = 320),
            GrocyProductDto(id = 1364, name = "Cream of Mushroom", locationId = 1, active = 0),
            GrocyProductDto(id = 12, name = "Rice", locationId = 1, active = 1),
        )
        val stock = listOf(
            GrocyStockEntryDto(productId = 320, amount = 0.0, amountAggregated = 4.0),
            GrocyStockEntryDto(productId = 321, amount = 4.0, amountAggregated = 4.0),
            GrocyStockEntryDto(productId = 1364, amount = 1.0, amountAggregated = 1.0),
            GrocyStockEntryDto(productId = 12, amount = 2.0, amountAggregated = 2.0),
        )
        val items = GrocyMapper.toDomainItems(
            products = products,
            stockEntries = stock,
            locations = listOf(GrocyLocationDto(id = 1, name = "Pantry")),
            productGroups = emptyList(),
            quantityUnits = emptyList(),
            productBarcodes = emptyList(),
            settings = BasilSettings(),
        )
        assertEquals(0, items.first { it.id == "320" }.quantity)
        assertEquals(4, items.first { it.id == "321" }.quantity)
        assertEquals(2, items.first { it.id == "12" }.quantity)
        assertTrue(items.none { it.id == "1364" })
    }

    @Test
    fun smartOptionRanker_pinsSelectedOptionAndRanksContextualMatchesFirst() {
        val locations = listOf(
            InventoryLocationOption(id = "1", name = "Attic", itemCount = 2),
            InventoryLocationOption(id = "2", name = "Basement Shelf", itemCount = 8),
            InventoryLocationOption(id = "3", name = "Garage Freezer", itemCount = 5),
            InventoryLocationOption(id = "4", name = "Kitchen Fridge", itemCount = 12),
            InventoryLocationOption(id = "5", name = "Main Pantry", itemCount = 15),
            InventoryLocationOption(id = "6", name = "Hall Closet", itemCount = 6),
        )

        val milkRanked = SmartOptionRanker.rankLocations(
            itemName = "Organic Oat Milk",
            category = ItemCategory.DAIRY_EGGS,
            allLocations = locations,
            selectedLocationId = null,
            maxCount = 4,
        )
        assertEquals(4, milkRanked.size)
        assertEquals("Kitchen Fridge", milkRanked.first().name)

        val pinnedSelection = SmartOptionRanker.rankLocations(
            itemName = "Organic Oat Milk",
            category = ItemCategory.DAIRY_EGGS,
            allLocations = locations,
            selectedLocationId = "1",
            maxCount = 4,
        )
        assertEquals("1", pinnedSelection.first().id)

        val frozenRanked = SmartOptionRanker.rankLocations(
            itemName = "Frozen Garden Peas",
            category = ItemCategory.FROZEN,
            allLocations = locations,
            maxCount = 4,
        )
        assertEquals("Garage Freezer", frozenRanked.first().name)

        val groups = listOf(
            InventoryCategoryOption(id = "10", name = "Cleaning", itemCount = 5),
            InventoryCategoryOption(id = "11", name = "Coffee & Tea", itemCount = 9),
            InventoryCategoryOption(id = "12", name = "Dairy", itemCount = 10),
            InventoryCategoryOption(id = "13", name = "Hardware", itemCount = 4),
            InventoryCategoryOption(id = "14", name = "Pasta & Grains", itemCount = 7),
            InventoryCategoryOption(id = "15", name = "Snacks", itemCount = 11),
        )
        val coffeeGroups = SmartOptionRanker.rankCategories(
            itemName = "Dark Roast Espresso Coffee Beans",
            allGroups = groups,
            selectedGroupId = "10",
            maxCount = 4,
        )
        assertEquals(4, coffeeGroups.size)
        assertEquals("10", coffeeGroups[0].id)
        assertEquals("11", coffeeGroups[1].id)
    }
}
