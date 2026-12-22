package de.vikueb.dlrglernen.ai

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiError
import kotlinx.coroutines.Dispatchers
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Test

class GeminiKeyVerifierTest {
    private val server = MockWebServer().apply { start() }
    private val verifier = GeminiKeyVerifier(server.gemini(), Dispatchers.IO)

    @After
    fun stopServer() = server.shutdown()

    @Test
    fun anAcceptedKeyListsOneModelWithTheKeyInTheHeaderOnly() {
        server.enqueue(json("""{"models":[{"name":"models/gemini-helium"}],"nextPageToken":"x"}"""))

        assertThat(runIo { verifier.verify(TEST_GEMINI_KEY) }).isNull()

        val sent = server.takeRequest()
        assertThat(sent.method).isEqualTo("GET")
        assertThat(sent.path).isEqualTo("/v1beta/models?pageSize=1")
        assertThat(sent.getHeader("x-goog-api-key")).isEqualTo(TEST_GEMINI_KEY.value)
        assertThat(sent.requestUrl.toString()).doesNotContain(TEST_GEMINI_KEY.value)
    }

    @Test
    fun mapsRejectionsAndFailures() {
        val cases =
            listOf(
                geminiError(400, "INVALID_ARGUMENT", reason = "API_KEY_INVALID") to AiError.Unauthorized,
                geminiError(401, "UNAUTHENTICATED") to AiError.Unauthorized,
                geminiError(403, "PERMISSION_DENIED") to AiError.Forbidden,
                geminiError(503, "UNAVAILABLE") to AiError.Overloaded,
            )
        cases.forEach { (response, error) ->
            server.enqueue(response)
            assertThat(runIo { verifier.verify(TEST_GEMINI_KEY) }).isEqualTo(error)
        }
    }

    @Test
    fun aHugeErrorBodyIsNotRead() {
        server.enqueue(oversized(geminiError(400, "INVALID_ARGUMENT", reason = "API_KEY_INVALID")))

        assertThat(runIo { verifier.verify(TEST_GEMINI_KEY) }).isEqualTo(AiError.InvalidRequest)
    }

    @Test
    fun aRedirectIsNotFollowed() {
        val result =
            withElsewhere { elsewhere ->
                server.enqueue(redirectTo(elsewhere))
                runIo { verifier.verify(TEST_GEMINI_KEY) }
            }

        assertThat(result).isEqualTo(AiError.Unknown)
    }

    @Test
    fun aDroppedConnectionIsOffline() {
        // Only honoured on a new connection, so it must be this server's first response.
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))

        assertThat(runIo { verifier.verify(TEST_GEMINI_KEY) }).isEqualTo(AiError.Offline)
    }
}
