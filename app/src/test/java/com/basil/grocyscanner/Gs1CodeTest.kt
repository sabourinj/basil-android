package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.Gs1Code
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/**
 * GS1 QR (Digital Link) and Data Matrix codes (sabourinj/Basil#46). gs1_cases.json is a copy of the hub's
 * contract/gs1_cases.json, which basil-server's and basil-web's readers are tested against too; the hub's
 * contract tests check this copy matches.
 */
class Gs1CodeTest {

    private val cases: JsonObject = Json.parseToJsonElement(
        javaClass.classLoader!!.getResource("gs1_cases.json")!!.readText(Charsets.UTF_8)
    ).jsonObject

    private fun Gs1Code?.asMap(): Map<String, String?>? = this?.let {
        mapOf(
            "gtin" to gtin, "expiry" to expiry, "best_before" to bestBefore, "sell_by" to sellBy,
            "produced" to produced, "lot" to lot, "serial" to serial, "due" to due,
        )
    }

    @Test
    fun sharedCases() {
        val today = LocalDate.parse(cases["today"]!!.jsonPrimitive.content)
        val list = cases["cases"]!!.jsonArray
        assert(list.size > 20)
        for (case in list.map { it.jsonObject }) {
            val expected = case["expected"]!!.let { e ->
                if (e is JsonNull) null else e.jsonObject.mapValues { it.value.jsonPrimitive.contentOrNull }
            }
            val code = case["code"]!!.jsonPrimitive.content
            assertEquals(case["name"]!!.jsonPrimitive.content, expected, Gs1Code.parse(code, today).asMap())
        }
    }

    @Test
    fun barcodeOfLeavesOtherScansAlone() {
        assertEquals("9506000134352", Gs1Code.barcodeOf("https://id.gs1.org/01/09506000134352?17=270131"))
        assertEquals("012345678905", Gs1Code.barcodeOf("012345678905"))
        assertEquals("grcy:p:12", Gs1Code.barcodeOf("grcy:p:12"))
        assertEquals("https://example.com/promo", Gs1Code.barcodeOf("https://example.com/promo"))
    }
}
