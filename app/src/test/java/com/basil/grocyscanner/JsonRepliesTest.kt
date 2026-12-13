package com.basil.grocyscanner

import com.basil.grocyscanner.data.optDouble
import com.basil.grocyscanner.data.optInt
import com.basil.grocyscanner.data.optString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

// Gemini's answers are read as org.json's opt* read them before.
class JsonRepliesTest {

    private val o = Json.parseToJsonElement(
        """{"name":"Soda","days":"14","price":3.99,"int_as_double":7.9,"nothing":null,"flag":true}"""
    ).jsonObject

    @Test
    fun strings() {
        assertEquals("Soda", o.optString("name"))
        assertEquals("", o.optString("missing"))
        assertEquals("", o.optString("nothing"))
        assertEquals("3.99", o.optString("price"))
    }

    @Test
    fun numbers() {
        assertEquals(14, o.optInt("days", 0))
        assertEquals(7, o.optInt("int_as_double", 0))
        assertEquals(0, o.optInt("nothing", 0))
        assertEquals(0, o.optInt("flag", 0))
        assertEquals(-1, o.optInt("name", -1))
        assertEquals(3.99, o.optDouble("price", 0.0), 0.0)
        assertEquals(0.0, o.optDouble("missing", 0.0), 0.0)
    }
}
