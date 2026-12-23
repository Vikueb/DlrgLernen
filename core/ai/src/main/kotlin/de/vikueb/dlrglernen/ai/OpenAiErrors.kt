package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiError
import kotlinx.serialization.json.JsonObject
import okhttp3.Response
import java.time.Duration

/**
 * Codes (`error.code`, or `error.type`) meaning the account may not spend more: prepaid credit used up or a spend
 * limit reached (developers.openai.com/api/docs/guides/error-codes). Retrying does not help.
 */
private val BILLING_CODES =
    setOf(
        "insufficient_quota",
        "credit_balance_exhausted",
        "organization_spend_limit_exceeded",
        "project_spend_limit_exceeded",
        "api_key_spend_limit_exceeded",
        "organization_usage_limit_exceeded",
    )

/**
 * Codes of a request or response a usage policy blocked: a refusal, whatever the HTTP status (also 400 or 403, which
 * would otherwise read as a malformed request or a problem with the key). `invalid_prompt` is OpenAI's flag for a
 * prompt "flagged as potentially violating our usage policy".
 */
private val POLICY_CODES = setOf("bio_policy", "misalignment_policy_violation", "image_content_policy_violation", "invalid_prompt")

private const val CONTEXT_TOO_LONG = "context_length_exceeded"

/**
 * The [AiError] for an OpenAI API error ([httpStatus] and the parsed `error` object, if any). Classified by HTTP
 * status, `code` and `type`; the message is never inspected nor passed on (it is untrusted and may echo the key).
 */
internal fun openAiError(
    httpStatus: Int,
    error: JsonObject?,
    retryAfterMs: String? = null,
    retryAfter: String? = null,
): AiError {
    val codes = listOfNotNull(error?.string("code"), error?.string("type"))
    return when {
        codes.any { it in POLICY_CODES } -> AiError.Refused
        codes.any { it in BILLING_CODES } -> AiError.Billing
        CONTEXT_TOO_LONG in codes -> AiError.RequestTooLarge
        else -> httpStatusError(httpStatus) { retryAfterMillis(retryAfterMs) ?: retryAfterSeconds(retryAfter) }
    }
}

/**
 * The [AiError] for this unsuccessful response. Its body is read only if smaller than 64 KiB; a larger one is not
 * OpenAI's error format, and the HTTP status is enough. For a [keyCheck], a 403 other than for an unsupported country
 * means the key may not list models (a restricted key), not that it is useless: [AiError.CheckNotAllowed].
 */
internal fun Response.openAiError(keyCheck: Boolean = false): AiError {
    val error = body?.source()?.smallJsonObject()?.obj("error")
    val mapped = openAiError(code, error, header("retry-after-ms"), header("Retry-After"))
    val restricted = keyCheck && mapped == AiError.Forbidden && error?.string("code") != UNSUPPORTED_COUNTRY
    return if (restricted) AiError.CheckNotAllowed else mapped
}

/** The code of a 403 for a country, region or territory OpenAI does not serve. */
private const val UNSUPPORTED_COUNTRY = "unsupported_country_region_territory"

/** The [AiError] for the `code` of a failed response or an `error` event in the stream (no HTTP status there). */
internal fun openAiStreamError(code: String?): AiError =
    when {
        code == null -> AiError.Unknown

        code in BILLING_CODES -> AiError.Billing

        code in POLICY_CODES -> AiError.Refused

        code == "server_error" || code == "server_is_overloaded" -> AiError.Overloaded

        code == "rate_limit_exceeded" || code == "slow_down" -> AiError.RateLimited(null)

        code == CONTEXT_TOO_LONG -> AiError.RequestTooLarge

        // The request itself is wrong (e.g. a page image the model cannot read): sending it again fails the same way.
        "image" in code -> AiError.InvalidRequest

        else -> AiError.Unknown
    }

/**
 * OpenAI's `retry-after-ms` header (milliseconds to wait, finer than the standard `Retry-After`, which is preferred
 * second): rounded up to whole seconds, as the app waits in seconds; nonsense is ignored.
 */
private fun retryAfterMillis(header: String?): Duration? =
    header
        ?.trim()
        ?.toLongOrNull()
        ?.takeIf { it >= 0 }
        ?.let { Duration.ofSeconds((it + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND) }

private const val MILLIS_PER_SECOND = 1000L
