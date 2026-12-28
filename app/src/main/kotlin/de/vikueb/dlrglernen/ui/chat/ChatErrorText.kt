package de.vikueb.dlrglernen.ui.chat

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.ui.settings.text
import java.time.Duration

/** What the user can do about a failed question. */
enum class ErrorAction {
    NONE,
    RETRY,

    /** The API key settings. */
    SETTINGS,

    /** The model choice in the settings overview. */
    MODEL_CHOICE,
}

/** The app's own texts for each error; server messages are never shown (untrusted, may echo the key). */
private data class ErrorTexts(
    @param:StringRes val title: Int,
    @param:StringRes val body: Int,
    val action: ErrorAction,
)

private fun AiError.texts(): ErrorTexts =
    when (this) {
        AiError.MissingKey -> {
            ErrorTexts(R.string.chat_no_key_title, R.string.chat_no_key_body, ErrorAction.SETTINGS)
        }

        AiError.Unauthorized -> {
            ErrorTexts(
                R.string.chat_error_unauthorized_title,
                R.string.chat_error_unauthorized_body,
                ErrorAction.SETTINGS,
            )
        }

        // Only a key check returns CheckNotAllowed; should a chat ever get it, it is a matter of the key's rights.
        AiError.Forbidden, AiError.CheckNotAllowed -> {
            ErrorTexts(R.string.chat_error_forbidden_title, R.string.chat_error_forbidden_body, ErrorAction.SETTINGS)
        }

        AiError.ModelUnavailable -> {
            ErrorTexts(R.string.chat_error_model_title, R.string.chat_error_model_body, ErrorAction.MODEL_CHOICE)
        }

        is AiError.RateLimited -> {
            ErrorTexts(
                R.string.chat_error_rate_limit_title,
                R.string.chat_error_rate_limit_body_unknown,
                ErrorAction.RETRY,
            )
        }

        AiError.Overloaded -> {
            ErrorTexts(R.string.chat_error_overloaded_title, R.string.chat_error_overloaded_body, ErrorAction.RETRY)
        }

        AiError.Offline -> {
            ErrorTexts(R.string.chat_error_offline_title, R.string.chat_error_offline_body, ErrorAction.RETRY)
        }

        AiError.Billing -> {
            ErrorTexts(R.string.chat_error_billing_title, R.string.chat_error_billing_body, ErrorAction.NONE)
        }

        AiError.PaidTierRequired -> {
            ErrorTexts(R.string.chat_error_paid_tier_title, R.string.chat_error_paid_tier_body, ErrorAction.MODEL_CHOICE)
        }

        AiError.Refused -> {
            ErrorTexts(R.string.chat_error_refusal_title, R.string.chat_error_refusal_body, ErrorAction.NONE)
        }

        AiError.EmptyAnswer -> {
            ErrorTexts(R.string.chat_error_empty_title, R.string.chat_error_empty_body, ErrorAction.RETRY)
        }

        AiError.DocumentUnavailable -> {
            ErrorTexts(R.string.generate_error_document_title, R.string.generate_error_document_body, ErrorAction.RETRY)
        }

        AiError.InvalidRequest -> {
            ErrorTexts(R.string.chat_error_invalid_title, R.string.chat_error_invalid_body, ErrorAction.NONE)
        }

        AiError.RequestTooLarge -> {
            ErrorTexts(R.string.chat_error_too_large_title, R.string.chat_error_too_large_body, ErrorAction.NONE)
        }

        AiError.Unknown -> {
            ErrorTexts(R.string.chat_error_unknown_title, R.string.chat_error_unknown_body, ErrorAction.RETRY)
        }
    }

val AiError.action: ErrorAction get() = texts().action

@Composable
fun AiError.title(): String = stringResource(texts().title)

/** Rate-limit waits are cut to this: retry never stays disabled for longer, whatever the server asks. */
val MAX_RETRY_WAIT: Duration = Duration.ofSeconds(60)

/** The seconds to wait before retrying: a rate limit's hint, at most [MAX_RETRY_WAIT]; 0 if there is none. */
val AiError.retryWaitSeconds: Long
    get() =
        (this as? AiError.RateLimited)
            ?.retryAfter
            ?.takeIf { !it.isNegative }
            ?.let { minOf(it, MAX_RETRY_WAIT).seconds }
            ?: 0

/** The body, naming the company behind [provider] where the text needs it (e.g. "Google hat deinen Schlüssel …"). */
@Composable
fun AiError.body(provider: AiProvider): String {
    val seconds = retryWaitSeconds.toInt()
    return if (seconds > 0) {
        pluralStringResource(R.plurals.chat_error_rate_limit_body, seconds, seconds)
    } else {
        stringResource(bodyRes(provider), stringResource(provider.text.organization))
    }
}

/** Without a key there is no account: an unavailable model is one that did not load on the device. */
@StringRes
private fun AiError.bodyRes(provider: AiProvider): Int =
    if (this == AiError.ModelUnavailable && !provider.usesKey) R.string.chat_error_on_device_model_body else texts().body

/** "Erneut versuchen", with the seconds left while a wait runs. */
@Composable
fun retryLabel(secondsLeft: Long): String =
    if (secondsLeft > 0) {
        pluralStringResource(R.plurals.retry_in, secondsLeft.toInt(), secondsLeft.toInt())
    } else {
        stringResource(R.string.retry)
    }
