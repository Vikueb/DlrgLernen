package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiError
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.Duration

/** `RetryInfo.retryDelay`, e.g. "30s" or "1.5s" (protobuf Duration in JSON). */
private val RETRY_DELAY = Regex("(\\d{1,9})(?:\\.(\\d{1,9}))?s")

/**
 * The [AiError] for a Google API error ([httpStatus] and the parsed `error` object, if any). Classified by HTTP
 * status, `status` and `ErrorInfo.reason` as documented; the message is never inspected (its wording may change) nor
 * passed on (it is untrusted and may echo the key). A 400 with `API_KEY_INVALID` is Google's answer to a wrong key.
 */
internal fun geminiError(
    httpStatus: Int,
    error: JsonObject?,
    retryAfterHeader: String? = null,
): AiError {
    val details = error?.array("details").orEmpty().mapNotNull { it as? JsonObject }
    val reasons = details.mapNotNull { it.string("reason") }
    return when {
        "API_KEY_INVALID" in reasons -> AiError.Unauthorized
        error?.string("status") == "FAILED_PRECONDITION" -> AiError.Forbidden
        else -> httpStatusError(httpStatus) { details.retryDelay() ?: retryAfterSeconds(retryAfterHeader) }
    }
}

/** The `error` object of a Google error body, or null if [body] is no such JSON. */
internal fun errorObject(body: String?): JsonObject? = body?.let(::parseJsonObject)?.obj("error")

private fun List<JsonObject>.retryDelay(): Duration? =
    firstNotNullOfOrNull { detail ->
        detail.string("retryDelay")?.let(RETRY_DELAY::matchEntire)?.let { match ->
            val fraction = match.groupValues[2].isNotEmpty() && match.groupValues[2].any { it != '0' }
            Duration.ofSeconds(match.groupValues[1].toLong() + if (fraction) 1 else 0)
        }
    }

internal fun JsonObject.obj(name: String): JsonObject? = this[name] as? JsonObject

internal fun JsonObject.array(name: String): JsonArray? = this[name] as? JsonArray

internal fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content

internal fun parseJsonObject(text: String): JsonObject? =
    try {
        Json.parseToJsonElement(text) as? JsonObject
    } catch (_: SerializationException) {
        null
    }
