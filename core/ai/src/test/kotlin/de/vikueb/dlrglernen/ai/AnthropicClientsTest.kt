package de.vikueb.dlrglernen.ai

import com.google.common.truth.Truth.assertThat
import org.junit.Test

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
}
