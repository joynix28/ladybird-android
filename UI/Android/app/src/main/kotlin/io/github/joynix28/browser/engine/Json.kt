package io.github.joynix28.browser.engine

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

// What the engine sends comes from a process that reads pages, so a member that is missing or of another type is as good
// as none, rather than a reason to stop.

internal fun jsonObjectOf(text: String): JsonObject? = try {
    Json.parseToJsonElement(text) as? JsonObject
} catch (_: SerializationException) {
    null
}

internal fun JsonObject.primitive(key: String): JsonPrimitive? = this[key] as? JsonPrimitive

internal fun JsonObject.text(key: String): String? = primitive(key)?.takeIf { it.isString }?.content

internal fun JsonObject.long(key: String): Long? = primitive(key)?.longOrNull

internal fun JsonObject.int(key: String): Int? = primitive(key)?.intOrNull

internal fun JsonObject.double(key: String): Double? = primitive(key)?.doubleOrNull

internal fun JsonObject.boolean(key: String, default: Boolean = false): Boolean = primitive(key)?.booleanOrNull ?: default

internal fun JsonObject.objectAt(key: String): JsonObject? = this[key] as? JsonObject

internal fun JsonObject.array(key: String): List<JsonElement> = this[key] as? JsonArray ?: emptyList()

internal fun JsonObject.objects(key: String): List<JsonObject> = array(key).filterIsInstance<JsonObject>()

internal fun JsonObject.texts(key: String): List<String> =
    array(key).mapNotNull { element -> (element as? JsonPrimitive)?.takeIf { it.isString }?.content }
