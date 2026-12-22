package de.vikueb.dlrglernen.ai

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.security.ApiKey
import kotlinx.coroutines.Dispatchers
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

class GeminiUploadsTest {
    private val server = MockWebServer().apply { start() }
    private val pending = FakePendingUploads()

    @After
    fun stopServer() = server.shutdown()

    private fun uploads(key: ApiKey? = TEST_GEMINI_KEY) =
        GeminiUploads(FakeSecretStore(key, AiProvider.GEMINI), server.gemini(), pending, Dispatchers.IO, Clock.fixed(NOW, ZoneOffset.UTC))

    private fun requests(): List<RecordedRequest> = generateSequence { server.takeRequest(0, TimeUnit.SECONDS) }.toList()

    @Test
    fun leftoversAreDeletedWithTheGeminiKeyAndForgotten() {
        pending.geminiTimes["files/abc-1"] = NOW.minus(Duration.ofHours(30))
        pending.geminiTimes["files/abc-2"] = null
        server.enqueue(json("{}"))
        server.enqueue(geminiError(404, "NOT_FOUND"))

        runIo { uploads().clean() }

        val sent = requests()
        assertThat(sent.map { it.method + " " + it.path }).containsExactly("DELETE /v1beta/files/abc-1", "DELETE /v1beta/files/abc-2")
        sent.forEach { assertThat(it.getHeader("x-goog-api-key")).isEqualTo(TEST_GEMINI_KEY.value) }
        assertThat(pending.geminiTimes).isEmpty()
    }

    @Test
    fun filesGoogleHasDeletedAlreadyAndIdsThatAreNoFileNamesAreForgottenWithoutARequest() {
        pending.geminiTimes["files/abc-1"] = NOW.minus(GeminiUploads.EXPIRY)
        pending.geminiTimes["files/../models"] = NOW
        pending.geminiTimes["file_anthropic"] = NOW

        runIo { uploads().clean() }

        assertThat(requests()).isEmpty()
        assertThat(pending.geminiTimes).isEmpty()
    }

    @Test
    fun withoutAKeyNothingIsSentAndTheIdsStay() {
        pending.geminiTimes["files/abc-1"] = NOW

        runIo { uploads(key = null).clean() }

        assertThat(requests()).isEmpty()
        assertThat(pending.geminiTimes.keys).containsExactly("files/abc-1")
    }

    @Test
    fun aFailedDeletionKeepsTheId() {
        pending.geminiTimes["files/abc-1"] = NOW
        server.enqueue(geminiError(500, "INTERNAL"))

        runIo { uploads().clean() }

        assertThat(pending.geminiTimes.keys).containsExactly("files/abc-1")
    }

    @Test
    fun eachProviderDeletesItsOwnLeftoversWithItsOwnKeyAtAppStart() {
        pending.times["file_1"] = NOW
        pending.geminiTimes["files/abc-1"] = NOW
        server.enqueue(deleted("file_1"))
        server.enqueue(json("{}"))
        val store = FakeSecretStore(mapOf(AiProvider.ANTHROPIC to TEST_KEY, AiProvider.GEMINI to TEST_GEMINI_KEY))
        val clock = Clock.fixed(NOW, ZoneOffset.UTC)
        val cleaner =
            ProviderUploadCleaner(
                listOf(
                    AnthropicUploads(store, server.clients(), pending, Dispatchers.IO, clock),
                    GeminiUploads(store, server.gemini(), pending, Dispatchers.IO, clock),
                ),
            )

        runIo { cleaner.clean() }

        val sent = requests()
        assertThat(
            sent.map { it.method + " " + it.path },
        ).containsExactly("DELETE /v1/files/file_1", "DELETE /v1beta/files/abc-1").inOrder()
        assertThat(sent[0].getHeader("Authorization")).isEqualTo("Bearer ${TEST_KEY.value}")
        assertThat(sent[0].getHeader("x-goog-api-key")).isNull()
        assertThat(sent[1].getHeader("x-goog-api-key")).isEqualTo(TEST_GEMINI_KEY.value)
        assertThat(sent[1].getHeader("Authorization")).isNull()
        assertThat(pending.times).isEmpty()
        assertThat(pending.geminiTimes).isEmpty()
    }
}
