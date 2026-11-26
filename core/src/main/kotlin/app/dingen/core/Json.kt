package app.dingen.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Small helpers over kotlinx.serialization's JSON tree. Entity data is kept
 * as open JSON objects everywhere, so fields this client does not know
 * survive a round trip (protocol.md 1.3).
 */
val DingenJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = false
}

fun parseJson(text: String): JsonElement = DingenJson.parseToJsonElement(text)

fun parseJsonOrNull(text: String): JsonElement? =
    try {
        DingenJson.parseToJsonElement(text)
    } catch (_: Exception) {
        null
    }

fun JsonElement?.isNullish(): Boolean = this == null || this is JsonNull

fun JsonElement?.asObjectOrNull(): JsonObject? = this as? JsonObject

fun JsonElement?.asArrayOrNull(): JsonArray? = this as? JsonArray

fun JsonElement?.asStringOrNull(): String? =
    (this as? JsonPrimitive)?.takeIf { it.isString }?.content

fun JsonElement?.asBooleanOrNull(): Boolean? =
    (this as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull

/** A whole number, or null when the value is absent, not a number or not whole. */
fun JsonElement?.asLongOrNull(): Long? {
    val primitive = (this as? JsonPrimitive)?.takeIf { !it.isString && it !is JsonNull } ?: return null
    primitive.longOrNull?.let { return it }
    val double = primitive.doubleOrNull ?: return null
    return if (double == Math.floor(double) && !double.isInfinite() && Math.abs(double) < 9.0e15) double.toLong() else null
}

fun JsonElement?.asIntOrNull(): Int? =
    asLongOrNull()?.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()

fun JsonObject.string(key: String): String? = this[key].asStringOrNull()

fun JsonObject.boolean(key: String): Boolean? = this[key].asBooleanOrNull()

fun JsonObject.obj(key: String): JsonObject? = this[key].asObjectOrNull()

fun JsonObject.array(key: String): JsonArray? = this[key].asArrayOrNull()

fun jsonString(value: String?): JsonElement = if (value == null) JsonNull else JsonPrimitive(value)

fun jsonObjectOf(vararg pairs: Pair<String, JsonElement>): JsonObject = JsonObject(linkedMapOf(*pairs))

/** A copy of this object with the given entries set (insertion order kept). */
fun JsonObject.with(vararg pairs: Pair<String, JsonElement>): JsonObject {
    val map = LinkedHashMap<String, JsonElement>(this)
    for ((key, value) in pairs) map[key] = value
    return JsonObject(map)
}

/**
 * Compares two JSON values the way the conformance set asks: objects without
 * regard to key order, arrays in order, numbers by value.
 */
fun jsonEquals(a: JsonElement?, b: JsonElement?): Boolean {
    if (a.isNullish() && b.isNullish()) return true
    if (a == null || b == null) return false
    return when (a) {
        is JsonObject -> b is JsonObject && a.size == b.size && a.all { (key, value) -> b.containsKey(key) && jsonEquals(value, b[key]) }
        is JsonArray -> b is JsonArray && a.size == b.size && a.indices.all { jsonEquals(a[it], b[it]) }
        is JsonPrimitive -> {
            if (b !is JsonPrimitive || b is JsonNull || a is JsonNull) return false
            if (a.isString != b.isString) return false
            if (a.isString) return a.content == b.content
            val aBool = a.booleanOrNull
            val bBool = b.booleanOrNull
            if (aBool != null || bBool != null) return aBool == bBool
            val aNum = a.doubleOrNull
            val bNum = b.doubleOrNull
            if (aNum != null && bNum != null) aNum == bNum else a.content == b.content
        }
    }
}
