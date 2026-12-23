package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.generation.PendingUploads
import de.vikueb.dlrglernen.security.ApiKey
import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import java.time.Instant
import kotlin.time.Duration.Companion.seconds

/**
 * Generous real-time limit for tests doing real I/O against the local server: the first request of a test JVM pays
 * the SDK, OkHttp and Jackson warm-up, which is slow on CI runners. Virtual-time timeouts must not be used here.
 */
internal val IO_TIMEOUT = 30.seconds

/** Runs [block] on a real thread with [IO_TIMEOUT]. */
internal fun <T> runIo(block: suspend CoroutineScope.() -> T): T = runBlocking { withTimeout(IO_TIMEOUT, block) }

/** Holds [keys], one per provider at most. */
internal class FakeSecretStore(
    private val keys: Map<AiProvider, ApiKey>,
) : SecretStore {
    /** Holds [key] for [provider] only. */
    constructor(key: ApiKey?, provider: AiProvider = AiProvider.ANTHROPIC) : this(listOfNotNull(key?.let { provider to it }).toMap())

    override fun hasApiKey(provider: AiProvider): Flow<Boolean> = flowOf(provider in keys)

    override suspend fun apiKey(provider: AiProvider) = keys[provider]

    override suspend fun saveApiKey(
        provider: AiProvider,
        key: ApiKey,
    ) = error("not used")

    override suspend fun clearApiKey(provider: AiProvider) = error("not used")
}

/** Clients talking to [this] local test server, without retries. */
internal fun MockWebServer.clients() = AnthropicClients(baseUrl = url("/").toString().removeSuffix("/"), maxRetries = 0)

/** A server-sent event stream of [events] (event name to JSON data). */
internal fun sse(vararg events: Pair<String, String>): MockResponse =
    MockResponse()
        .setHeader("content-type", "text/event-stream")
        .setBody(events.joinToString("") { (name, data) -> "event: $name\ndata: $data\n\n" })

internal fun messageStart() =
    "message_start" to
        """{"type":"message_start","message":{"id":"msg_1","type":"message","role":"assistant","model":"claude-opus-5-5",""" +
        """"content":[],"stop_reason":null,"stop_sequence":null,"usage":{"input_tokens":10,"output_tokens":1}}}"""

internal fun textStart(index: Int = 0) =
    "content_block_start" to """{"type":"content_block_start","index":$index,"content_block":{"type":"text","text":""}}"""

internal fun textDelta(
    text: String,
    index: Int = 0,
) = "content_block_delta" to """{"type":"content_block_delta","index":$index,"delta":{"type":"text_delta","text":"$text"}}"""

internal fun blockStop(index: Int = 0) = "content_block_stop" to """{"type":"content_block_stop","index":$index}"""

internal fun messageDelta(stopReason: String) =
    "message_delta" to """{"type":"message_delta","delta":{"stop_reason":"$stopReason","stop_sequence":null},"usage":{"output_tokens":5}}"""

internal fun messageStop() = "message_stop" to """{"type":"message_stop"}"""

/** A complete streamed answer made of [deltas], ending with [stopReason]. */
internal fun answer(
    vararg deltas: String,
    stopReason: String = "end_turn",
): MockResponse =
    sse(messageStart(), textStart(), *deltas.map { textDelta(it) }.toTypedArray(), blockStop(), messageDelta(stopReason), messageStop())

internal fun errorResponse(
    status: Int,
    type: String,
    errorCode: String? = null,
): MockResponse {
    val details = errorCode?.let { ""","details":{"error_code":"$it"}""" }.orEmpty()
    return MockResponse()
        .setResponseCode(status)
        .setHeader("content-type", "application/json")
        .setBody("""{"type":"error","error":{"type":"$type","message":"Secret detail sk-ant-test-000"$details}}""")
}

internal val NOW: Instant = Instant.parse("2026-12-21T12:00:00Z")

internal class FakePendingUploads : PendingUploads {
    private val byProvider = AiProvider.entries.associateWith { mutableMapOf<String, Instant?>() }

    /** Anthropic's ids. */
    val times: MutableMap<String, Instant?> get() = byProvider.getValue(AiProvider.ANTHROPIC)

    val geminiTimes: MutableMap<String, Instant?> get() = byProvider.getValue(AiProvider.GEMINI)

    val openAiTimes: MutableMap<String, Instant?> get() = byProvider.getValue(AiProvider.OPENAI)

    override suspend fun all(provider: AiProvider): Map<String, Instant?> = byProvider.getValue(provider).toMap()

    override suspend fun add(
        provider: AiProvider,
        id: String,
        uploadedAt: Instant,
    ) {
        byProvider.getValue(provider)[id] = uploadedAt
    }

    override suspend fun remove(
        provider: AiProvider,
        id: String,
    ) {
        byProvider.getValue(provider) -= id
    }
}

internal fun uploaded(id: String): MockResponse =
    json(
        """{"id":"$id","type":"file","filename":"a1b2.pdf","mime_type":"application/pdf","size_bytes":8,""" +
            """"created_at":"2026-12-21T00:00:00Z","downloadable":false,"expires_at":"2026-12-22T00:00:00Z"}""",
    )

internal fun deleted(id: String): MockResponse = json("""{"id":"$id","type":"file_deleted"}""")

internal fun json(body: String): MockResponse = MockResponse().setHeader("content-type", "application/json").setBody(body)
