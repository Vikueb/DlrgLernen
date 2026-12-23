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

class OpenAiUploadsTest {
    private val server = MockWebServer().apply { start() }
    private val pending = FakePendingUploads()

    @After
    fun stopServer() = server.shutdown()

    private fun uploads(key: ApiKey? = TEST_OPENAI_KEY) =
        OpenAiUploads(FakeSecretStore(key, AiProvider.OPENAI), server.openAi(), pending, Dispatchers.IO, Clock.fixed(NOW, ZoneOffset.UTC))

    private fun requests(): List<RecordedRequest> = generateSequence { server.takeRequest(0, TimeUnit.SECONDS) }.toList()

    @Test
    fun leftoversAreDeletedWithTheOpenAiKeyAndForgotten() {
        pending.openAiTimes["file-Abc1"] = NOW.minus(Duration.ofMinutes(90))
        pending.openAiTimes["file-Abc2"] = null
        server.enqueue(json("""{"id":"file-Abc1","object":"file","deleted":true}"""))
        server.enqueue(openAiError(404, "invalid_request_error"))

        runIo { uploads().clean() }

        val sent = requests()
        assertThat(sent.map { it.method + " " + it.path }).containsExactly("DELETE /v1/files/file-Abc1", "DELETE /v1/files/file-Abc2")
        sent.forEach {
            assertThat(it.getHeader("Authorization")).isEqualTo("Bearer ${TEST_OPENAI_KEY.value}")
            assertThat(it.requestUrl.toString()).doesNotContain(TEST_OPENAI_KEY.value)
        }
        assertThat(pending.openAiTimes).isEmpty()
    }

    @Test
    fun expiredFilesAndIdsThatAreNoFileIdsAreForgottenWithoutARequest() {
        pending.openAiTimes["file-Abc1"] = NOW.minus(OpenAiUploads.EXPIRY)
        pending.openAiTimes["file-../models"] = NOW
        pending.openAiTimes["files/abc-1"] = NOW

        runIo { uploads().clean() }

        assertThat(requests()).isEmpty()
        assertThat(pending.openAiTimes).isEmpty()
    }

    @Test
    fun withoutAKeyNothingIsSentAndTheIdsStay() {
        pending.openAiTimes["file-Abc1"] = NOW

        runIo { uploads(key = null).clean() }

        assertThat(requests()).isEmpty()
        assertThat(pending.openAiTimes.keys).containsExactly("file-Abc1")
    }

    @Test
    fun aFailedDeletionKeepsTheId() {
        pending.openAiTimes["file-Abc1"] = NOW
        server.enqueue(openAiError(500, "server_error"))

        runIo { uploads().clean() }

        assertThat(pending.openAiTimes.keys).containsExactly("file-Abc1")
    }

    @Test
    fun theOtherProvidersIdsAreLeftAlone() {
        pending.geminiTimes["files/abc-1"] = NOW
        pending.times["file_1"] = NOW

        runIo { uploads().clean() }

        assertThat(requests()).isEmpty()
        assertThat(pending.geminiTimes.keys).containsExactly("files/abc-1")
        assertThat(pending.times.keys).containsExactly("file_1")
    }
}
