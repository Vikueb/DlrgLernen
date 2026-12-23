package de.vikueb.dlrglernen.ai

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Duration

class AnthropicClientsTest {
    @Test
    fun productionTalksHttpsToAnthropicOnly() {
        assertThat(AnthropicClients.PRODUCTION_URL).isEqualTo("https://api.anthropic.com")
    }

    @Test
    fun clientUsesTheKeyWithoutRevealingIt() {
        val client = AnthropicClients().create(TEST_KEY)
        try {
            assertThat(client.options().baseUrl()).isEqualTo(AnthropicClients.PRODUCTION_URL)
            assertThat(client.toString()).doesNotContain(TEST_KEY.value)
        } finally {
            client.close()
        }
    }

    @Test
    fun keyVerificationFailsFastWithoutRetries() {
        val client = AnthropicClients.forVerification().create(TEST_KEY)
        try {
            assertThat(client.options().maxRetries).isEqualTo(0)
            assertThat(client.options().timeout.request()).isEqualTo(Duration.ofSeconds(20))
        } finally {
            client.close()
        }
    }

    @Test
    fun theGenerationLeavesRetriesToItsOwnCountedWaits() {
        // The SDK would repeat a request on top of TransientRetry, unseen and unannounced.
        val client = AnthropicClients.forGeneration().create(TEST_KEY)
        try {
            assertThat(client.options().maxRetries).isEqualTo(0)
        } finally {
            client.close()
        }
    }
}
