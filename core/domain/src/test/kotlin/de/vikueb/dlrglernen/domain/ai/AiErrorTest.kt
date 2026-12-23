package de.vikueb.dlrglernen.domain.ai

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Duration

class AiErrorTest {
    @Test
    fun onlyTransientErrorsAreRetryable() {
        val retryable =
            listOf(AiError.RateLimited(Duration.ofSeconds(3)), AiError.Overloaded, AiError.Offline, AiError.EmptyAnswer)
        val final =
            listOf(
                AiError.MissingKey,
                AiError.Unauthorized,
                AiError.Forbidden,
                AiError.CheckNotAllowed,
                AiError.ModelUnavailable,
                AiError.InvalidRequest,
                AiError.Unknown,
                AiError.Billing,
                AiError.PaidTierRequired,
                AiError.Refused,
                AiError.RequestTooLarge,
            )

        assertThat(retryable.all { it.retryable }).isTrue()
        assertThat(final.none { it.retryable }).isTrue()
    }

    @Test
    fun onlyRateLimitsOverloadAndOfflineArePassingStates() {
        assertThat(AiError.RateLimited(null).transient).isTrue()
        assertThat(AiError.Overloaded.transient).isTrue()
        assertThat(AiError.Offline.transient).isTrue()
        // Retryable, but a new attempt costs again and may fail the same way.
        assertThat(AiError.EmptyAnswer.transient).isFalse()
        assertThat(AiError.DocumentUnavailable.transient).isFalse()
        assertThat(AiError.Unauthorized.transient).isFalse()
    }
}
