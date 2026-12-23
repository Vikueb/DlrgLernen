package de.vikueb.dlrglernen.domain.ai

import java.time.Duration

/** What a streamed AI answer emits: [Delta]s, then exactly one [Completed] or [Failed]. */
sealed interface AiEvent {
    /** The next piece of the answer text. */
    data class Delta(
        val text: String,
    ) : AiEvent

    /** The answer is complete; [truncated] if it hit the output limit. */
    data class Completed(
        val text: String,
        val truncated: Boolean,
    ) : AiEvent

    /**
     * The answer failed. Text received before is kept by the caller as an incomplete answer, except on
     * [AiError.Refused]: then it must be discarded.
     */
    data class Failed(
        val error: AiError,
    ) : AiEvent
}

/** Why an AI request failed. Server messages are never carried along: they are untrusted and may echo the key. */
sealed interface AiError {
    /** Whether sending the same request again later may succeed. */
    val retryable: Boolean get() = false

    /**
     * A passing state of the service or connection (rate limit, overload, no connection): waiting is the remedy, so
     * it is retried automatically and always may be retried again.
     */
    val transient: Boolean get() = false

    /** No API key is stored. */
    data object MissingKey : AiError

    /** The key was rejected (HTTP 401). */
    data object Unauthorized : AiError

    /** The key is valid but may not do this, e.g. a region or workspace restriction (HTTP 403). */
    data object Forbidden : AiError

    /**
     * The key may not run the key check itself, so whether it works is unknown: an OpenAI key restricted to some
     * endpoints may answer questions without being allowed to list models (HTTP 403). Only a key check returns it.
     */
    data object CheckNotAllowed : AiError

    /** The chosen model is unknown or not available to the account (HTTP 404); another model may work. */
    data object ModelUnavailable : AiError

    /** The API rejected the request as invalid (HTTP 400); sending it again fails the same way. */
    data object InvalidRequest : AiError

    /** The account cannot pay for the request (HTTP 402, or a reached spend limit). */
    data object Billing : AiError

    /**
     * The chosen model is not part of the account's free tier (Gemini: its free-tier quota is 0). Waiting does not
     * help; another model or turning on billing does.
     */
    data object PaidTierRequired : AiError

    /** Too many requests (HTTP 429); [retryAfter] is the server's hint, if any. */
    data class RateLimited(
        val retryAfter: Duration?,
    ) : AiError {
        override val retryable get() = true

        override val transient get() = true
    }

    /** The service is overloaded or failing (HTTP 529 or 5xx). */
    data object Overloaded : AiError {
        override val retryable get() = true

        override val transient get() = true
    }

    /** No connection, a timeout or a connection dropped mid-answer. */
    data object Offline : AiError {
        override val retryable get() = true

        override val transient get() = true
    }

    /** The model or its safety classifiers declined to answer (`stop_reason` `refusal`). */
    data object Refused : AiError

    /** The model finished without any visible text; asking again usually helps. */
    data object EmptyAnswer : AiError {
        override val retryable get() = true
    }

    /** An uploaded document is gone (it expired or was deleted); a new attempt uploads it again. */
    data object DocumentUnavailable : AiError {
        override val retryable get() = true
    }

    /** The request is too large (HTTP 413). */
    data object RequestTooLarge : AiError

    /** Anything else, e.g. an unexpected response. */
    data object Unknown : AiError
}
