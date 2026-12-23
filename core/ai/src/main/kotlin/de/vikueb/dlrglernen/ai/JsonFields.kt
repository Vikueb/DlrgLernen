package de.vikueb.dlrglernen.ai

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okio.BufferedSource

/** Readers for the JSON of REST answers (Gemini, OpenAI): a field of the wrong type reads as missing. */
internal fun JsonObject.obj(name: String): JsonObject? = this[name] as? JsonObject

internal fun JsonObject.array(name: String): JsonArray? = this[name] as? JsonArray

internal fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content

internal fun parseJsonObject(text: String): JsonObject? =
    try {
        Json.parseToJsonElement(text) as? JsonObject
    } catch (_: SerializationException) {
        null
    }

/** Reads [this] body as JSON if it is smaller than 64 KiB (error bodies and file metadata are far smaller). */
internal fun BufferedSource.smallJsonObject(): JsonObject? = if (request(MAX_SMALL_BODY_BYTES)) null else parseJsonObject(readUtf8())

private const val MAX_SMALL_BODY_BYTES = 64L * 1024
