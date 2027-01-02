package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.GrocyFeatures
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocySystemInfoDto
import com.basil.grocyscanner.data.remote.OffPreviewDto
import com.basil.grocyscanner.data.remote.OffSentDto
import com.basil.grocyscanner.domain.model.OffSend
import com.basil.grocyscanner.domain.model.OffShare
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Share with Open Food Facts, from To review (Basil Server's feature "off_contribute"). */
class OffShareTest {

    // What Basil Server sends: one barcode OFF knows without a brand or photos, one it doesn't know
    private val reply = """
        {"product_id": 27, "name": "Ritz Crackers", "server": "world.openfoodfacts.org",
         "prefill": {"product_name": "Ritz Crackers", "brands": "Nabisco", "quantity": null},
         "offer": true,
         "barcodes": [
           {"barcode": "0044000032029", "reachable": true, "known": true,
            "off": {"fields": {"product_name": "Ritz Original", "brands": null, "quantity": "374 g"},
                    "images": {"front": false, "ingredients": false, "nutrition": true}},
            "missing_fields": ["brands"], "missing_images": ["front", "ingredients"],
            "would_fill": {"brands": "Nabisco"},
            "contributions": [{"id": 4, "status": "partial", "created": "2026-12-30 10:00:00", "created_by_name": "Sam"}],
            "declined": false, "offer": true},
           {"barcode": "0044000099998", "reachable": true, "known": false, "off": null,
            "missing_fields": ["product_name", "brands", "quantity"], "missing_images": ["front", "ingredients", "nutrition"],
            "would_fill": {"product_name": "Ritz Crackers", "brands": "Nabisco"},
            "contributions": [], "declined": true, "offer": false}
        ]}
    """.trimIndent()

    private val preview = OffShare.from(GrocyJson.decodeFromString<OffPreviewDto>(reply))
    private val known = preview.barcodes[0]
    private val unknown = preview.barcodes[1]

    @Test
    fun `reads what the server sends`() {
        assertEquals(27, preview.productId)
        assertEquals(mapOf("product_name" to "Ritz Crackers", "brands" to "Nabisco"), preview.prefill)
        assertTrue(known.known)
        assertEquals("Ritz Original", known.offName)
        assertEquals(listOf("brands"), known.missingFields)
        assertEquals("partial", known.lastStatus)
        assertEquals("Sam", known.lastBy)
        assertFalse(unknown.known)
        assertNull(unknown.offName)
        assertTrue(unknown.declined)
    }

    @Test
    fun `starts on the first barcode still offered`() {
        assertEquals("0044000032029", OffShare.first(preview)?.barcode)
    }

    @Test
    fun `fields start from Basil's values, only where OFF lacks them`() {
        assertEquals(mapOf("brands" to "Nabisco"), OffShare.startFields(preview, known))
        assertEquals(mapOf("product_name" to "Ritz Crackers", "brands" to "Nabisco", "quantity" to ""), OffShare.startFields(preview, unknown))
    }

    @Test
    fun `the front photo is always offered, the others only where missing`() {
        assertEquals(listOf("front", "ingredients"), OffShare.photosShown(known).map { it.first })
        assertEquals(listOf("front", "ingredients", "nutrition"), OffShare.photosShown(unknown).map { it.first })
    }

    @Test
    fun `says what OFF has and what happened before`() {
        assertEquals(
            "Open Food Facts knows 0044000032029 as Ritz Original, but has no brand, front photo and ingredients photo. " +
                "Basil adds only those: nothing it has is changed.",
            OffShare.intro(known),
        )
        assertTrue(OffShare.intro(unknown).startsWith("Open Food Facts doesn't know 0044000099998 yet."))
        assertEquals("Some of it was sent by Sam.", OffShare.history(known))
        assertEquals("Someone chose Not this one before.", OffShare.history(unknown))
    }

    @Test
    fun `send needs the front photo, the confirmation, and a new product's name`() {
        val photo = mapOf("front" to byteArrayOf(1, 2, 3))
        assertTrue(OffShare.ready(known, OffSend(known.barcode, emptyMap(), photo, confirmed = true)))
        assertFalse(OffShare.ready(known, OffSend(known.barcode, emptyMap(), emptyMap(), confirmed = true)))
        assertFalse(OffShare.ready(known, OffSend(known.barcode, emptyMap(), photo, confirmed = false)))
        assertFalse(OffShare.ready(unknown, OffSend(unknown.barcode, mapOf("product_name" to " "), photo, confirmed = true)))
        assertTrue(OffShare.ready(unknown, OffSend(unknown.barcode, mapOf("product_name" to "Ritz"), photo, confirmed = true)))
    }

    @Test
    fun `the product's picture is a front photo only when it's big enough for Open Food Facts`() {
        assertTrue(OffShare.fitsOff(640, 160))
        assertTrue(OffShare.fitsOff(160, 640))
        assertTrue(OffShare.fitsOff(1600, 1200))
        assertFalse(OffShare.fitsOff(639, 480))
        assertFalse(OffShare.fitsOff(1600, 159))
        assertFalse(OffShare.fitsOff(200, 200))
    }

    @Test
    fun `the body leaves out blank fields and sends photos as JPEG data URLs`() {
        val body = OffShare.body(OffSend("0044000032029", mapOf("brands" to " Nabisco ", "quantity" to ""), mapOf("front" to byteArrayOf(1, 2, 3)), true))
        assertEquals("0044000032029", body["barcode"]!!.jsonPrimitive.content)
        assertEquals("true", body["confirmed"]!!.jsonPrimitive.content)
        assertEquals("Nabisco", body["brands"]!!.jsonPrimitive.content)
        assertFalse("quantity" in body)
        val photos = body["photos"]!!.jsonObject
        assertEquals("data:image/jpeg;base64,AQID", photos["front"]!!.jsonPrimitive.content)
        assertTrue(body["photos"] is JsonObject)
    }

    @Test
    fun `the message after sending`() {
        assertEquals("Added Ritz to Open Food Facts. Thank you!", OffShare.sentText("Ritz", OffSentDto(status = "sent", created = true)))
        assertEquals("Added to Ritz on Open Food Facts. Thank you!", OffShare.sentText("Ritz", OffSentDto(status = "sent")))
        assertTrue(OffShare.sentText("Ritz", OffSentDto(status = "partial", error = "too small")).startsWith("Sent, but"))
    }

    @Test
    fun `shown only when the server has an OFF account and To review`() {
        val info = GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"server": {"name": "basil-server", "features": ["product_review", "off_contribute"]}}""")
        assertTrue(info.offContribute)
        assertFalse(GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"server": {"features": ["product_review"]}}""").offContribute)
        assertTrue(GrocyFeatures(productReview = true, offContribute = true).offShare)
        assertFalse(GrocyFeatures(productReview = false, offContribute = true).offShare)
        assertFalse(GrocyFeatures(productReview = true, offContribute = false).offShare)
    }
}
