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
private const val REQUEST_TIMEOUT = 408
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
    val spendLimit = errorCode().orElse(null) in SPEND_LIMIT_CODES
    return when {
        spendLimit || type == ErrorType.BILLING_ERROR -> AiError.Billing
        type == ErrorType.AUTHENTICATION_ERROR -> AiError.Unauthorized
        type == ErrorType.PERMISSION_ERROR -> AiError.Forbidden
        type == ErrorType.NOT_FOUND_ERROR -> AiError.ModelUnavailable
        type == ErrorType.RATE_LIMIT_ERROR -> AiError.RateLimited(retryAfter())
        type?.asString() == "request_too_large" -> AiError.RequestTooLarge
        type in SERVER_TYPES -> AiError.Overloaded
        else -> httpStatusError(statusCode()) { retryAfter() }
    }
}

/**
 * The [AiError] for an HTTP error [status] alone, shared by all providers once their own error details are checked.
 * [retryAfter] is asked only for a 429.
 */
internal fun httpStatusError(
    status: Int,
    retryAfter: () -> Duration?,
): AiError =
    when {
        status == PAYMENT_REQUIRED -> AiError.Billing
        status == UNAUTHORIZED -> AiError.Unauthorized
        status == FORBIDDEN -> AiError.Forbidden
        status == NOT_FOUND -> AiError.ModelUnavailable
        status == TOO_MANY_REQUESTS -> AiError.RateLimited(retryAfter())
        status == PAYLOAD_TOO_LARGE -> AiError.RequestTooLarge
        status >= SERVER_ERRORS || status == REQUEST_TIMEOUT -> AiError.Overloaded
        status == BAD_REQUEST -> AiError.InvalidRequest
        else -> AiError.Unknown
    }

private val SERVER_TYPES = setOf(ErrorType.OVERLOADED_ERROR, ErrorType.API_ERROR, ErrorType.TIMEOUT_ERROR)

private fun AnthropicServiceException.retryAfter(): Duration? = retryAfterSeconds(headers().values("retry-after").firstOrNull())

/** A `retry-after` header value in seconds; HTTP dates and nonsense are ignored. */
internal fun retryAfterSeconds(header: String?): Duration? =
    header
        ?.trim()
        ?.toLongOrNull()
        ?.takeIf { it >= 0 }
        ?.let(Duration::ofSeconds)
