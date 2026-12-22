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
 * status, `status`, `ErrorInfo.reason` and the free-tier quotas in `QuotaFailure`; the message is never inspected (its wording may change) nor
 * passed on (it is untrusted and may echo the key). A 400 with `API_KEY_INVALID` is Google's answer to a wrong key.
 * [refersToFile]: the request referenced an uploaded file.
 */
internal fun geminiError(
    httpStatus: Int,
    error: JsonObject?,
    retryAfterHeader: String? = null,
    refersToFile: Boolean = false,
): AiError {
    val details = error?.array("details").orEmpty().mapNotNull { it as? JsonObject }
    val reasons = details.mapNotNull { it.string("reason") }
    return when {
        "API_KEY_INVALID" in reasons -> AiError.Unauthorized

        error?.string("status") == "FAILED_PRECONDITION" -> AiError.Forbidden

        details.quotaViolations().any { it.isClosedFreeTier() } -> AiError.PaidTierRequired

        // A request with an uploaded file the key may not read: the file is gone (expired or deleted), unless Google
        // names a key problem. A real key problem fails the re-upload of the retry anyway.
        refersToFile && httpStatus == FORBIDDEN && reasons.none { it.startsWith("API_KEY_") } -> AiError.DocumentUnavailable

        else -> httpStatusError(httpStatus) { details.retryDelay() ?: retryAfterSeconds(retryAfterHeader) }
    }
}

/**
 * The [AiError] for this unsuccessful response. Its body is read only if smaller than 64 KiB; a larger one is not
 * Google's error format, and the HTTP status is enough.
 */
internal fun Response.geminiError(refersToFile: Boolean = false): AiError =
    geminiError(code, body?.source()?.smallJsonObject()?.obj("error"), header("Retry-After"), refersToFile)

private const val FORBIDDEN = 403

/** The violations of a `google.rpc.QuotaFailure` detail (sent with a 429 `RESOURCE_EXHAUSTED`). */
private fun List<JsonObject>.quotaViolations(): List<JsonObject> =
    filter { it.string("@type")?.endsWith("google.rpc.QuotaFailure") == true }
        .flatMap { it.array("violations").orEmpty() }
        .mapNotNull { it as? JsonObject }

/**
 * A free-tier quota (`quotaId` ending in "-FreeTier") that is 0: the model has no free tier. Google leaves out the
 * limit (`quotaValue`) at times; then a model known to be paid-only stands for it. A free-tier quota above 0 that is
 * used up is an ordinary rate limit.
 */
private fun JsonObject.isClosedFreeTier(): Boolean {
    if (string("quotaId")?.endsWith(FREE_TIER_SUFFIX) != true) return false
    val limit = string("quotaValue")
    return limit == "0" || (limit == null && obj("quotaDimensions")?.string("model") in GEMINI_PAID_ONLY_MODELS)
}

private const val FREE_TIER_SUFFIX = "-FreeTier"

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
