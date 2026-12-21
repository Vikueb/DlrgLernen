package de.vikueb.dlrglernen.ai

import com.google.common.truth.Truth.assertThat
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

class AnthropicUploadsTest {
    private val server = MockWebServer().apply { start() }
    private val pending = FakePendingUploads()

    @After
    fun stopServer() = server.shutdown()

    private fun uploads(key: ApiKey? = TEST_KEY) =
        AnthropicUploads(FakeSecretStore(key), server.clients(), pending, Dispatchers.IO, Clock.fixed(NOW, ZoneOffset.UTC))

    private fun requests(): List<RecordedRequest> = generateSequence { server.takeRequest(0, TimeUnit.SECONDS) }.toList()

    @Test
    fun leftoversAreDeletedAtTheProviderAndForgotten() {
        pending.times["file_1"] = NOW.minus(Duration.ofHours(2))
        pending.times["file_old"] = null
        server.enqueue(deleted("file_1"))
        server.enqueue(errorResponse(404, "not_found_error"))

        runIo { uploads().clean() }

        assertThat(requests().map { it.method + " " + it.path })
            .containsExactly("DELETE /v1/files/file_1", "DELETE /v1/files/file_old")
        assertThat(pending.times).isEmpty()
    }

    @Test
    fun expiredUploadsAreForgottenWithoutARequest() {
        pending.times["file_1"] = NOW.minusSeconds(AnthropicDeckGenerator.UPLOAD_EXPIRY_SECONDS)

        runIo { uploads().clean() }

        assertThat(requests()).isEmpty()
        assertThat(pending.times).isEmpty()
    }

    @Test
    fun withoutAKeyNothingIsSentAndTheIdsStay() {
        pending.times["file_1"] = NOW

        runIo { uploads(key = null).clean() }

        assertThat(requests()).isEmpty()
        assertThat(pending.times.keys).containsExactly("file_1")
    }

    @Test
    fun aFailedDeletionKeepsTheId() {
        pending.times["file_1"] = NOW
        server.enqueue(errorResponse(500, "api_error"))

        runIo { uploads().clean() }

        assertThat(pending.times.keys).containsExactly("file_1")
    }
}
