package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiError
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Response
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

/**
 * The [AiError] for this unsuccessful response. Its body is read only if smaller than [MAX_ERROR_BYTES]; a larger one
 * is not Google's error format, and the HTTP status is enough.
 */
internal fun Response.geminiError(): AiError {
    val body = body?.source()?.let { if (it.request(MAX_ERROR_BYTES)) null else it.readUtf8() }
    return geminiError(code, body?.let(::parseJsonObject)?.obj("error"), header("Retry-After"))
}

private const val MAX_ERROR_BYTES = 64L * 1024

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
