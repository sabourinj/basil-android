package com.basil.grocyscanner.data.remote

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.nullable
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/**
 * How Basil reads and writes Grocy's JSON. Unknown fields are skipped, a null where a
 * default exists takes the default, defaults are sent, and null fields are left out.
 */
val GrocyJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    explicitNulls = false
    encodeDefaults = true
    isLenient = true
}

// Grocy on PHP + SQLite sends some numbers as strings ("2", "4.0"), and some flags as
// true/false. Fields of these types read any of those. Unreadable gives 0 where the field
// can't be null, null where it can.
typealias GrocyInt = @Serializable(with = GrocyIntSerializer::class) Int
typealias GrocyIntOrNull = @Serializable(with = GrocyIntOrNullSerializer::class) Int?
typealias GrocyDouble = @Serializable(with = GrocyDoubleSerializer::class) Double
typealias GrocyDoubleOrNull = @Serializable(with = GrocyDoubleOrNullSerializer::class) Double?

// Free-form fields (userfields): strings, numbers (as Double), booleans, null, and
// nested maps and lists. PHP sends an empty one as [], which reads as an empty map.
typealias GrocyFields = @Serializable(with = GrocyFieldsSerializer::class) Map<String, Any?>
typealias GrocyFieldsOrNull = @Serializable(with = GrocyFieldsOrNullSerializer::class) Map<String, Any?>?

private fun Decoder.element(): JsonElement =
    (this as? JsonDecoder)?.decodeJsonElement() ?: error("Grocy's JSON types only read JSON")

// A number, a number in a string, or (when booleans count) true/false as 1/0
private fun JsonElement.number(booleansCount: Boolean): Double? {
    val p = this as? JsonPrimitive ?: return null
    if (p is JsonNull) return null
    if (p.isString) return p.content.trim().toDoubleOrNull()
    p.booleanOrNull?.let { return if (booleansCount) (if (it) 1.0 else 0.0) else null }
    return p.content.toDoubleOrNull()
}

object GrocyIntSerializer : KSerializer<Int> {
    override val descriptor = PrimitiveSerialDescriptor("GrocyInt", PrimitiveKind.INT)
    override fun serialize(encoder: Encoder, value: Int) = encoder.encodeInt(value)
    override fun deserialize(decoder: Decoder): Int = decoder.element().number(booleansCount = true)?.toInt() ?: 0
}

object GrocyIntOrNullSerializer : KSerializer<Int?> {
    override val descriptor = PrimitiveSerialDescriptor("GrocyIntOrNull", PrimitiveKind.INT).nullable
    override fun serialize(encoder: Encoder, value: Int?) =
        if (value == null) encoder.encodeNull() else encoder.encodeInt(value)
    override fun deserialize(decoder: Decoder): Int? = decoder.element().number(booleansCount = true)?.toInt()
}

object GrocyDoubleSerializer : KSerializer<Double> {
    override val descriptor = PrimitiveSerialDescriptor("GrocyDouble", PrimitiveKind.DOUBLE)
    override fun serialize(encoder: Encoder, value: Double) = encoder.encodeDouble(value)
    override fun deserialize(decoder: Decoder): Double = decoder.element().number(booleansCount = false) ?: 0.0
}

object GrocyDoubleOrNullSerializer : KSerializer<Double?> {
    override val descriptor = PrimitiveSerialDescriptor("GrocyDoubleOrNull", PrimitiveKind.DOUBLE).nullable
    override fun serialize(encoder: Encoder, value: Double?) =
        if (value == null) encoder.encodeNull() else encoder.encodeDouble(value)
    override fun deserialize(decoder: Decoder): Double? = decoder.element().number(booleansCount = false)
}

object GrocyFieldsSerializer : KSerializer<Map<String, Any?>> {
    override val descriptor: SerialDescriptor = JsonObject.serializer().descriptor
    override fun serialize(encoder: Encoder, value: Map<String, Any?>) =
        (encoder as JsonEncoder).encodeJsonElement(value.toJsonElement())
    override fun deserialize(decoder: Decoder): Map<String, Any?> = decoder.element().toFields() ?: emptyMap()
}

object GrocyFieldsOrNullSerializer : KSerializer<Map<String, Any?>?> {
    override val descriptor: SerialDescriptor = JsonObject.serializer().descriptor.nullable
    override fun serialize(encoder: Encoder, value: Map<String, Any?>?) =
        if (value == null) encoder.encodeNull() else (encoder as JsonEncoder).encodeJsonElement(value.toJsonElement())
    override fun deserialize(decoder: Decoder): Map<String, Any?>? {
        val element = decoder.element()
        return if (element is JsonNull) null else element.toFields() ?: emptyMap()
    }
}

/** An object's fields as plain values; null when it isn't an object. */
fun JsonElement.toFields(): Map<String, Any?>? =
    (this as? JsonObject)?.mapValues { (_, v) -> v.toPlainValue() }

/** A JSON value as a plain one: String, Double, Boolean, null, Map or List. */
fun JsonElement.toPlainValue(): Any? = when (this) {
    JsonNull -> null
    is JsonPrimitive -> when {
        isString -> content
        booleanOrNull != null -> booleanOrNull
        else -> content.toDoubleOrNull() ?: contentOrNull
    }
    is JsonObject -> toFields()
    is JsonArray -> map { it.toPlainValue() }
}

/** The fields Basil builds as maps (product edits, userfields) as JSON. */
fun Any?.toJsonElement(): JsonElement = when (this) {
    null -> JsonNull
    is JsonElement -> this
    is String -> JsonPrimitive(this)
    is Number -> JsonPrimitive(this)
    is Boolean -> JsonPrimitive(this)
    is Map<*, *> -> JsonObject(entries.associate { (k, v) -> k.toString() to v.toJsonElement() })
    is Iterable<*> -> JsonArray(map { it.toJsonElement() })
    else -> throw IllegalArgumentException("Can't send ${this::class.simpleName} as JSON")
}

/** [fields] as a JSON object; null values are sent as null only with [keepNulls]. */
fun jsonFields(fields: Map<String, Any?>, keepNulls: Boolean): JsonObject =
    JsonObject(fields.filter { keepNulls || it.value != null }.mapValues { (_, v) -> v.toJsonElement() })
