package de.vikueb.dlrglernen.ai

import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.models.ErrorType
import de.vikueb.dlrglernen.domain.ai.AiError
import java.io.IOException
import java.time.Duration
import java.util.concurrent.CompletionException
import java.util.concurrent.ExecutionException

/** Error codes (`error.details.error_code`) meaning the account may not spend more. */
private val SPEND_LIMIT_CODES = setOf("enforced_spend_limit_reached", "contract_spend_limit_reached")

private const val BAD_REQUEST = 400
private const val UNAUTHORIZED = 401
private const val PAYMENT_REQUIRED = 402
private const val FORBIDDEN = 403
private const val NOT_FOUND = 404
private const val PAYLOAD_TOO_LARGE = 413
private const val TOO_MANY_REQUESTS = 429
private const val SERVER_ERRORS = 500

/**
 * The [AiError] for a failure of the SDK (unwrapping the async client's wrappers). Classified by HTTP status, error type and error code as documented; the
 * human-readable message is never inspected (its wording may change) nor passed on (it is untrusted).
 */
internal fun Throwable.toAiError(): AiError =
    when (this) {
        is CompletionException, is ExecutionException -> cause?.toAiError() ?: AiError.Unknown
        is AnthropicServiceException -> toAiError()
        is AnthropicIoException, is IOException -> AiError.Offline
        else -> AiError.Unknown
    }

private fun AnthropicServiceException.toAiError(): AiError {
    val type = type().orElse(null)
    val status = statusCode()
    val spendLimit = errorCode().orElse(null) in SPEND_LIMIT_CODES
    return when {
        spendLimit || type == ErrorType.BILLING_ERROR || status == PAYMENT_REQUIRED -> AiError.Billing
        type == ErrorType.AUTHENTICATION_ERROR || status == UNAUTHORIZED -> AiError.Unauthorized
        type == ErrorType.PERMISSION_ERROR || status == FORBIDDEN -> AiError.Forbidden
        type == ErrorType.NOT_FOUND_ERROR || status == NOT_FOUND -> AiError.ModelUnavailable
        type == ErrorType.RATE_LIMIT_ERROR || status == TOO_MANY_REQUESTS -> AiError.RateLimited(retryAfter())
        type?.asString() == "request_too_large" || status == PAYLOAD_TOO_LARGE -> AiError.RequestTooLarge
        type in SERVER_TYPES || status >= SERVER_ERRORS -> AiError.Overloaded
        type == ErrorType.INVALID_REQUEST_ERROR || status == BAD_REQUEST -> AiError.InvalidRequest
        else -> AiError.Unknown
    }
}

private val SERVER_TYPES = setOf(ErrorType.OVERLOADED_ERROR, ErrorType.API_ERROR, ErrorType.TIMEOUT_ERROR)

/** The `retry-after` header in seconds; HTTP dates and nonsense are ignored. */
private fun AnthropicServiceException.retryAfter(): Duration? =
    headers()
        .values("retry-after")
        .firstOrNull()
        ?.trim()
        ?.toLongOrNull()
        ?.takeIf { it >= 0 }
        ?.let(Duration::ofSeconds)
