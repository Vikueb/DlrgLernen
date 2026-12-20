package de.vikueb.dlrglernen.domain.ai

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Duration

class AiErrorTest {
    @Test
    fun onlyTransientErrorsAreRetryable() {
        val retryable =
            listOf(AiError.RateLimited(Duration.ofSeconds(3)), AiError.Overloaded, AiError.Offline, AiError.EmptyAnswer, AiError.Unknown)
        val final = listOf(AiError.MissingKey, AiError.Unauthorized, AiError.Billing, AiError.Refused, AiError.RequestTooLarge)

        assertThat(retryable.all { it.retryable }).isTrue()
        assertThat(final.none { it.retryable }).isTrue()
    }
}
