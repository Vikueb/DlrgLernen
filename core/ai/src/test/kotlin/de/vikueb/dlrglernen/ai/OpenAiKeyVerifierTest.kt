package de.vikueb.dlrglernen.ai

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiError
import kotlinx.coroutines.Dispatchers
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Test

class OpenAiKeyVerifierTest {
    private val server = MockWebServer().apply { start() }
    private val verifier = OpenAiKeyVerifier(server.openAi(), Dispatchers.IO)

    @After
    fun stopServer() = server.shutdown()

    @Test
    fun anAcceptedKeyListsTheModelsWithTheKeyInTheHeaderOnly() {
        server.enqueue(json("""{"object":"list","data":[{"id":"gpt-6.2-sol","object":"model"}]}"""))

        assertThat(runIo { verifier.verify(TEST_OPENAI_KEY) }).isNull()

        val sent = server.takeRequest()
        assertThat(sent.method).isEqualTo("GET")
        assertThat(sent.path).isEqualTo("/v1/models")
        assertThat(sent.getHeader("Authorization")).isEqualTo("Bearer ${TEST_OPENAI_KEY.value}")
        assertThat(sent.requestUrl.toString()).doesNotContain(TEST_OPENAI_KEY.value)
    }

    @Test
    fun mapsRejectionsAndFailures() {
        val cases =
            listOf(
                openAiError(401, "invalid_request_error", "invalid_api_key") to AiError.Unauthorized,
                openAiError(403, "invalid_request_error", "unsupported_country_region_territory") to AiError.Forbidden,
                // A restricted key without "Models: Read" may still answer questions: it cannot be checked this way.
                openAiError(403, "invalid_request_error") to AiError.CheckNotAllowed,
                openAiError(403, "invalid_request_error", "insufficient_permissions") to AiError.CheckNotAllowed,
                openAiError(429, "insufficient_quota", "insufficient_quota") to AiError.Billing,
                openAiError(503, "service_unavailable_error") to AiError.Overloaded,
            )
        cases.forEach { (response, error) ->
            server.enqueue(response)
            assertThat(runIo { verifier.verify(TEST_OPENAI_KEY) }).isEqualTo(error)
        }
    }

    @Test
    fun aRedirectIsNotFollowed() {
        val result =
            withElsewhere { elsewhere ->
                server.enqueue(redirectTo(elsewhere))
                runIo { verifier.verify(TEST_OPENAI_KEY) }
            }

        assertThat(result).isEqualTo(AiError.Unknown)
    }

    @Test
    fun aDroppedConnectionIsOffline() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))

        assertThat(runIo { verifier.verify(TEST_OPENAI_KEY) }).isEqualTo(AiError.Offline)
    }
}
