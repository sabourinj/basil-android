package com.basil.grocyscanner

import com.basil.grocyscanner.data.GrocyScanApi
import com.basil.grocyscanner.data.UserfieldCreateRequest
import com.basil.grocyscanner.data.remote.GrocyHttpException
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.toFields
import com.basil.grocyscanner.data.remote.GrocyCreateBarcodeRequest
import com.basil.grocyscanner.data.remote.GrocyStockAddRequest
import com.basil.grocyscanner.data.remote.GrocyStockConsumeRequest
import com.basil.grocyscanner.data.remote.GrocyStockOpenRequest
import com.basil.grocyscanner.data.remote.ProductFlag
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

// The Scan screen's calls on the shared Grocy client, checked at the HTTP level
// against what the old Retrofit + Gson client sent and accepted, through the real
// OkHttp engine. Replies use the
// old-Grocy habit of numbers as strings.
class GrocyScanApiTest {

    private lateinit var server: MockWebServer
    private lateinit var api: GrocyScanApi

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        // The scanner's saved URL may end in /api; the client adds it back to each path
        api = GrocyScanApi(server.url("/api/").toString(), "secret")
    }

    @After
    fun tearDown() = server.shutdown()

    private fun reply(body: String, code: Int = 200) =
        server.enqueue(MockResponse().setResponseCode(code).setBody(body).setHeader("Content-Type", "application/json"))

    private fun noContent() = server.enqueue(MockResponse().setResponseCode(204))

    private fun taken(): RecordedRequest = server.takeRequest()

    private fun json(text: String): Map<*, *> = GrocyJson.parseToJsonElement(text).toFields()!!

    @Test
    fun `product by barcode, with the scanner's fields`() = runBlocking {
        reply(
            """{"product":{"id":"7","name":"Ketchup","location_id":"2","default_best_before_days":"30",
               "parent_product_id":"3","no_own_stock":"0","qu_factor_purchase_to_stock":"6.0",
               "default_best_before_days_after_freezing":null,"row_created_timestamp":"x"},
               "stock_amount":"2","stock_amount_aggregated":"5","last_price":"2.49",
               "barcode":{"id":"10","product_id":"7","barcode":"012","amount":"6"},
               "location":{"id":"2","name":"Pantry"}}"""
        )
        val r = api.getProductByBarcode("01 2/3")
        val req = taken()
        assertEquals("/api/stock/products/by-barcode/01%202%2F3", req.path)
        assertEquals("secret", req.getHeader("GROCY-API-KEY"))

        assertEquals(7, r.product.id)
        assertEquals(2, r.product.location_id)
        assertEquals(30, r.product.default_best_before_days)
        assertEquals(3, r.product.parent_product_id)
        assertEquals(6.0, r.product.qu_factor_purchase_to_stock!!, 0.0)
        assertEquals(0, r.product.default_best_before_days_after_freezing)
        assertEquals(5.0, r.stock_amount_aggregated!!, 0.0)
        assertEquals(2.49, r.last_price!!, 0.0)
        assertEquals(6.0, r.barcode!!.amount!!, 0.0)
    }

    @Test
    fun `unknown barcode throws GrocyHttpException with Grocy's message`() = runBlocking {
        reply("""{"error_message":"No product with barcode 999 found"}""", code = 400)
        try {
            api.getProductByBarcode("999")
            fail("expected GrocyHttpException")
        } catch (e: GrocyHttpException) {
            assertEquals(400, e.code)
            assertTrue(e.body.contains("No product"))
        }
    }

    @Test
    fun `purchase sends the old fields and reads the booking`() = runBlocking {
        reply("""[{"id":"3","product_id":"7","amount":"1","stock_id":"s1","transaction_id":"t1","location_id":"4"}]""")
        val bookings = api.addStock(7, GrocyStockAddRequest(1.0, bestBeforeDate = "2027-01-12", price = 2.5, locationId = 4))
        val req = taken()
        assertEquals("POST", req.method)
        assertEquals("/api/stock/products/7/add", req.path)
        assertEquals("application/json", req.getHeader("Content-Type"))
        val body = json(req.body.readUtf8())
        assertEquals(1.0, body["amount"])
        assertEquals("2027-01-12", body["best_before_date"])
        assertEquals(2.5, body["price"])
        assertEquals(4.0, body["location_id"])
        assertFalse("nulls are left out", body.containsKey("note"))
        assertEquals("s1", bookings.single().stockId)
        assertEquals("t1", bookings.single().transactionId)
    }

    @Test
    fun `consume and its booking's location`() = runBlocking {
        reply("""[{"id":"9","product_id":"7","amount":"-1","transaction_id":"t2","location_id":"2"}]""")
        val bookings = api.consumeStock(7, GrocyStockConsumeRequest(1.0, locationId = 2))
        val body = json(taken().body.readUtf8())
        assertEquals(2.0, body["location_id"])
        assertEquals("consume", body["transaction_type"])
        assertEquals(2, bookings.single().locationId)
    }

    @Test
    fun `undo, open and label calls that answer with no body`() = runBlocking {
        noContent(); noContent(); noContent()
        api.undoTransaction("t1")
        assertEquals("/api/stock/transactions/t1/undo", taken().path)
        api.openStock(7, GrocyStockOpenRequest(stockEntryId = "s1"))
        assertEquals("""{"amount":1.0,"stock_entry_id":"s1"}""", taken().body.readUtf8())
        api.printLabel(7)
        assertEquals("/api/stock/products/7/printlabel", taken().path)
    }

    @Test
    fun `an error on a no-body call still throws`() = runBlocking {
        reply("""{"error_message":"This transaction was already undone"}""", code = 400)
        try {
            api.undoTransaction("t1")
            fail("expected GrocyHttpException")
        } catch (e: GrocyHttpException) {
            assertEquals(400, e.code)
        }
    }

    @Test
    fun `map bodies keep their types and drop nulls`() = runBlocking {
        noContent()
        api.updateStockEntry(5, mapOf("amount" to 2.0, "open" to false, "purchased_date" to "2026-12-13"))
        val req = taken()
        assertEquals("PUT", req.method)
        assertEquals("/api/stock/entry/5", req.path)
        assertEquals("""{"amount":2.0,"open":false,"purchased_date":"2026-12-13"}""", req.body.readUtf8())
    }

    @Test
    fun `stock entries carry what the scanner reads`() = runBlocking {
        reply("""[{"id":"4","amount":"0.5","open":"1","location_id":"2","stock_id":"s1","price":null,"purchased_date":"2026-12-01"}]""")
        val e = api.getStockEntries(7).single()
        assertEquals("/api/stock/products/7/entries", taken().path)
        assertEquals(4, e.id)
        assertEquals(1, e.open)
        assertEquals("s1", e.stock_id)
        assertNull(e.price)
    }

    @Test
    fun `barcode lookup by filter`() = runBlocking {
        reply("""[{"id":"10","product_id":"7","barcode":"012","amount":null}]""")
        val b = api.getBarcodeDetails("barcode=012").single()
        assertEquals("barcode=012", taken().requestUrl!!.queryParameter("query[]"))
        assertEquals(10, b.id)
        assertNull(b.amount)

        reply("""{"created_object_id":"11"}""")
        api.addBarcode(GrocyCreateBarcodeRequest(productId = 7, barcode = "013", amount = 1.0))
        assertEquals("/api/objects/product_barcodes", taken().path)
    }

    @Test
    fun `locations, groups and userfields`() = runBlocking {
        reply("""[{"id":"1","name":"Pantry","is_freezer":"0"},{"id":"2","name":"Freezer","is_freezer":"1"}]""")
        assertEquals(listOf(0, 1), api.getLocations().map { it.is_freezer })
        assertEquals("/api/objects/locations", taken().path)

        reply("""[{"id":"1","name":"Dairy","userfields":{"expiration_strategy":"user_entry"}},{"id":"2","name":"Cans","userfields":null}]""")
        val groups = api.getProductGroups()
        assertEquals("user_entry", groups[0].userfields?.expiration_strategy)
        assertNull(groups[1].userfields?.expiration_strategy)
        taken()

        reply("""{"do_not_buy":"1","leftover":null}""")
        val fields = api.getProductUserfields(7)
        assertEquals("/api/userfields/products/7", taken().path)
        assertEquals("1", fields["do_not_buy"])
        assertNull(fields["leftover"])

        // Basil Server: the group's own column, over the userfield the migration left behind
        reply("""[{"id":"3","name":"Bread","expiration_strategy":"not_required","userfields":{"expiration_strategy":"user_entry"}}]""")
        assertEquals("not_required", api.getProductGroups()[0].userfields?.expiration_strategy)
        assertEquals("/api/objects/product_groups", taken().path)
    }

    @Test
    fun `auto print label, from one barcode read on its own`() = runBlocking {
        // grocy: the userfield, which comes with the barcode
        reply("""{"id":"10","product_id":"7","barcode":"012","userfields":{"auto_print_label":"1"}}""")
        assertTrue(api.isBarcodeAutoPrint(10))
        assertEquals("/api/objects/product_barcodes/10", taken().path)

        reply("""{"id":"10","product_id":"7","barcode":"012","userfields":null}""")
        assertFalse(api.isBarcodeAutoPrint(10))
        taken()

        // Basil Server: the column, over the userfield
        reply("""{"id":"10","product_id":"7","barcode":"012","auto_print_label":0,"userfields":{"auto_print_label":"1"}}""")
        assertFalse(api.isBarcodeAutoPrint(10))
        assertEquals("/api/objects/product_barcodes/10", taken().path)
    }

    @Test
    fun `a new parent is flagged in its column, or its userfield on grocy`() = runBlocking {
        // Basil Server with product_fields: the product has the column, so it's set there
        reply("""{"id":"5","name":"Ketchup","parent_product":0,"leftover":0,"do_not_buy":0}""")
        noContent()
        api.setProductFlag(5, ProductFlag.PARENT_PRODUCT, true)
        assertEquals("/api/objects/products/5", taken().path)
        val put = taken()
        assertEquals("PUT", put.method)
        assertEquals("/api/objects/products/5", put.path)
        assertEquals("""{"parent_product":1}""", put.body.readUtf8())

        // grocy, or a Basil Server from before the column: the userfield, as before
        reply("""{"id":"5","name":"Ketchup","leftover":0,"do_not_buy":0,"userfields":null}""")
        noContent()
        api.setProductFlag(5, ProductFlag.PARENT_PRODUCT, true)
        taken()
        val userfield = taken()
        assertEquals("PUT", userfield.method)
        assertEquals("/api/userfields/products/5", userfield.path)
        assertEquals("""{"parent_product":"1"}""", userfield.body.readUtf8())
    }

    @Test
    fun `new product returns its id`() = runBlocking {
        reply("""{"created_object_id":"42"}""")
        val id = api.createProduct(mapOf("name" to "Soda", "no_own_stock" to 1))
        val req = taken()
        assertEquals("/api/objects/products", req.path)
        assertEquals("""{"name":"Soda","no_own_stock":1}""", req.body.readUtf8())
        assertEquals(42, id)
    }

    @Test
    fun `userfield setup sends Basil's defaults`() = runBlocking {
        reply("""{"created_object_id":"1"}"""); reply("""{"created_object_id":"2"}""")
        api.createUserfield(UserfieldCreateRequest())
        val first = json(taken().body.readUtf8())
        assertEquals("expiration_strategy", first["name"])
        assertEquals("product_groups", first["entity"])
        assertTrue(first.containsKey("config"))

        api.createUserfield(UserfieldCreateRequest(name = "do_not_buy", caption = "Do Not Buy", type = "checkbox", entity = "products", config = null))
        assertFalse(json(taken().body.readUtf8()).containsKey("config"))
    }

    @Test
    fun `who the key belongs to, object or list`() = runBlocking {
        reply("""{"id":"1","username":"admin","display_name":"Kitchen"}""")
        assertEquals("Kitchen", api.getCurrentUserName())
        reply("""[{"id":"1","username":"basil","display_name":""}]""")
        assertEquals("basil", api.getCurrentUserName())
        assertEquals("/api/user", taken().path)
    }
}
