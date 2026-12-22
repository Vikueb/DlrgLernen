package de.vikueb.dlrglernen.ai

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiError
import kotlinx.coroutines.Dispatchers
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Test

class AnthropicKeyVerifierTest {
    private val server = MockWebServer().apply { start() }
    private val verifier = AnthropicKeyVerifier(server.clients(), Dispatchers.IO)

    @After
    fun stopServer() = server.shutdown()

    @Test
    fun acceptedKeyListsOneModel() {
        server.enqueue(
            MockResponse()
                .setHeader("content-type", "application/json")
                .setBody(
                    """{"data":[{"type":"model","id":"claude-opus-5-5","display_name":"Claude Opus 5.5","created_at":"2026-11-01T00:00:00Z"}],"has_more":true,"first_id":"claude-opus-5-5","last_id":"claude-opus-5-5"}""",
                ),
        )

        assertThat(runIo { verifier.verify(TEST_KEY) }).isNull()
        val sent = server.takeRequest()
        assertThat(sent.method).isEqualTo("GET")
        assertThat(sent.path).isEqualTo("/v1/models?limit=1")
        assertThat(sent.getHeader("Authorization")).isEqualTo("Bearer ${TEST_KEY.value}")
    }

    @Test
    fun aRedirectIsNotFollowed() {
        val result =
            withElsewhere { elsewhere ->
                server.enqueue(redirectTo(elsewhere))
                runIo { verifier.verify(TEST_KEY) }
            }

        assertThat(result).isEqualTo(AiError.Unknown)
    }

    @Test
    fun rejectedKeyIsUnauthorized() {
        server.enqueue(errorResponse(401, "authentication_error"))

        assertThat(runIo { verifier.verify(TEST_KEY) }).isEqualTo(AiError.Unauthorized)
    }

    @Test
    fun unreachableServerIsOffline() {
        server.shutdown()

        assertThat(runIo { verifier.verify(TEST_KEY) }).isEqualTo(AiError.Offline)
    }
}
