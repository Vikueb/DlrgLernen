package de.vikueb.dlrglernen.ai

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonArrayBuilder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okio.BufferedSource

/** A text part (`{"text": …}`) of a Gemini `Content`. */
internal fun JsonArrayBuilder.addText(text: String) = addJsonObject { put("text", text) }

/** The request's `systemInstruction`: [text] as its only part. */
internal fun JsonObjectBuilder.putSystemInstruction(
    text: String,
) = putJsonObject("systemInstruction") { putJsonArray("parts") { addText(text) } }

internal fun JsonObject.obj(name: String): JsonObject? = this[name] as? JsonObject

internal fun JsonObject.array(name: String): JsonArray? = this[name] as? JsonArray

internal fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content

internal fun parseJsonObject(text: String): JsonObject? =
    try {
        Json.parseToJsonElement(text) as? JsonObject
    } catch (_: SerializationException) {
        null
    }

/** Reads [this] body as JSON if it is smaller than 64 KiB (Google's errors and file metadata are far smaller). */
internal fun BufferedSource.smallJsonObject(): JsonObject? = if (request(MAX_SMALL_BODY_BYTES)) null else parseJsonObject(readUtf8())

private const val MAX_SMALL_BODY_BYTES = 64L * 1024
