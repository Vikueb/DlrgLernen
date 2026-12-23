package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.AiSelection
import de.vikueb.dlrglernen.domain.ai.TutorRequest
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.security.ApiKey
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer

/** Obviously fake, in the project key format; never a real key. */
internal val TEST_OPENAI_KEY = checkNotNull(ApiKey.parseInput("sk-proj-TEST000" + "0".repeat(120), AiProvider.OPENAI))

/** Talks to [this] local test server. */
internal fun MockWebServer.openAi() = OpenAiHttp(baseUrl = url("/"))

internal fun openAiRequest(
    model: AiModelChoice = AiModelChoice.BALANCED,
    history: List<ChatMessage> = emptyList(),
) = TutorRequest(qaCard(), "San A", history, "Warum?", AiSelection(AiProvider.OPENAI, model))

/** One Responses API stream event: `event:` and `data:` lines, as OpenAI sends them. */
internal fun openAiEvent(json: String): String {
    val type = Regex("\"type\":\"([^\"]+)\"").find(json)?.groupValues?.get(1) ?: "unknown"
    return "event: $type\ndata: $json\n\n"
}

/** A stream of [events] (JSON objects). */
internal fun openAiSse(vararg events: String): MockResponse =
    MockResponse()
        .setHeader("content-type", "text/event-stream; charset=utf-8")
        .setBody(events.joinToString("") { openAiEvent(it) })

internal fun outputTextDelta(text: String) =
    """{"type":"response.output_text.delta","item_id":"msg_1","output_index":1,"content_index":0,""" +
        """"delta":${JsonPrimitive(text)},"sequence_number":3,"logprobs":[],"obfuscation":"x1"}"""

internal const val CREATED = """{"type":"response.created","response":{"id":"resp_1","status":"in_progress"},"sequence_number":0}"""
internal const val COMPLETED =
    """{"type":"response.completed","response":{"id":"resp_1","status":"completed","output":[""" +
        """{"type":"reasoning","id":"rs_1","summary":[]},""" +
        """{"type":"message","id":"msg_1","role":"assistant","content":[{"type":"output_text","text":"…"}]}]},""" +
        """"sequence_number":9}"""

internal fun incomplete(reason: String) =
    """{"type":"response.incomplete","response":{"id":"resp_1","status":"incomplete",""" +
        """"incomplete_details":{"reason":"$reason"}},"sequence_number":9}"""

internal fun failed(code: String) =
    """{"type":"response.failed","response":{"id":"resp_1","status":"failed",""" +
        """"error":{"code":"$code","message":"failed: ${TEST_OPENAI_KEY.value}"}},"sequence_number":9}"""

/** A complete streamed answer of [deltas]. */
internal fun openAiAnswer(
    vararg deltas: String,
): MockResponse = openAiSse(CREATED, *deltas.map(::outputTextDelta).toTypedArray(), COMPLETED)

/** An OpenAI API error; the message echoes the key like some real ones do, so tests see it is never passed on. */
internal fun openAiError(
    status: Int,
    type: String,
    code: String? = null,
): MockResponse =
    MockResponse()
        .setResponseCode(status)
        .setHeader("content-type", "application/json")
        .setBody(
            """{"error":{"message":"Incorrect API key provided: ${TEST_OPENAI_KEY.value}","type":"$type",""" +
                """"param":null,"code":${code?.let { "\"$it\"" } ?: "null"}}}""",
        )
