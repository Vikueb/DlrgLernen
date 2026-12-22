package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.AiSelection
import de.vikueb.dlrglernen.domain.ai.TutorRequest
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.security.ApiKey
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer

/** Obviously fake, in the classic `AIza` format; never a real key. */
internal val TEST_GEMINI_KEY = checkNotNull(ApiKey.parseInput("AIzaTEST000" + "0".repeat(28), AiProvider.GEMINI))

/** Talks to [this] local test server. */
internal fun MockWebServer.gemini() = GeminiHttp(baseUrl = url("/"))

internal fun geminiRequest(
    model: AiModelChoice = AiModelChoice.BALANCED,
    history: List<ChatMessage> = emptyList(),
) = TutorRequest(qaCard(), "San A", history, "Warum?", AiSelection(AiProvider.GEMINI, model))

/** A server-sent event stream with one `data:` event per entry of [data], lines ending in CRLF. */
internal fun geminiSse(vararg data: String): MockResponse =
    MockResponse()
        .setHeader("content-type", "text/event-stream")
        .setBody(data.joinToString("") { "data: $it\r\n\r\n" })

/** A complete streamed answer of [deltas]; the last chunk carries [finishReason]. */
internal fun geminiAnswer(
    vararg deltas: String,
    finishReason: String = "STOP",
): MockResponse =
    geminiSse(
        *deltas
            .mapIndexed { index, text ->
                val finish = if (index == deltas.lastIndex) ""","finishReason":"$finishReason"""" else ""
                """{"candidates":[{"content":{"role":"model","parts":[{"text":"$text"}]}$finish,"index":0}],""" +
                    """"modelVersion":"gemini-helium"}"""
            }.toTypedArray(),
    )

/** A Google API error; the message echoes the key like some real ones do, so tests see it is never passed on. */
internal fun geminiError(
    code: Int,
    status: String,
    reason: String? = null,
    retryDelay: String? = null,
): MockResponse {
    val details =
        listOfNotNull(
            reason?.let { """{"@type":"type.googleapis.com/google.rpc.ErrorInfo","reason":"$it","domain":"googleapis.com"}""" },
            retryDelay?.let { """{"@type":"type.googleapis.com/google.rpc.RetryInfo","retryDelay":"$it"}""" },
        )
    return MockResponse()
        .setResponseCode(code)
        .setHeader("content-type", "application/json")
        .setBody(
            """{"error":{"code":$code,"message":"API key not valid: ${TEST_GEMINI_KEY.value}","status":"$status",""" +
                """"details":[${details.joinToString(",")}]}}""",
        )
}

/**
 * A 429 as Google sends it when a free-tier quota is hit (shape as reported on discuss.ai.google.dev, 2025/2026):
 * `Help`, a `QuotaFailure` naming the per-model free-tier quotas and `RetryInfo`. [quotaValue] is the limit, if Google
 * includes it; [model] is the quota's model dimension.
 */
internal fun freeTierQuotaError(
    model: String,
    quotaValue: String? = null,
    retryDelay: String = "41s",
): MockResponse {
    val value = quotaValue?.let { ""","quotaValue":"$it"""" }.orEmpty()

    fun violation(id: String) =
        """{"quotaMetric":"generativelanguage.googleapis.com/generate_content_free_tier_requests",""" +
            """"quotaId":"$id","quotaDimensions":{"model":"$model","location":"global"}$value}"""
    return MockResponse()
        .setResponseCode(429)
        .setHeader("content-type", "application/json")
        .setBody(
            """{"error":{"code":429,"message":"You exceeded your current quota, please check your plan and billing """ +
                """details. * Quota exceeded for metric: generativelanguage.googleapis.com/generate_content_free_tier_requests, """ +
                """limit: 0, model: $model","status":"RESOURCE_EXHAUSTED","details":[""" +
                """{"@type":"type.googleapis.com/google.rpc.Help","links":[{"description":"Learn more about Gemini API """ +
                """quotas","url":"https://ai.google.dev/gemini-api/docs/rate-limits"}]},""" +
                """{"@type":"type.googleapis.com/google.rpc.QuotaFailure","violations":[""" +
                violation("GenerateRequestsPerDayPerProjectPerModel-FreeTier") + "," +
                violation("GenerateRequestsPerMinutePerProjectPerModel-FreeTier") + "]}," +
                """{"@type":"type.googleapis.com/google.rpc.RetryInfo","retryDelay":"$retryDelay"}]}}""",
        )
}

/** A redirect to [target]: a client that followed it would send the key and the content to another host. */
internal fun redirectTo(target: MockWebServer): MockResponse =
    MockResponse().setResponseCode(302).setHeader("Location", target.url("/elsewhere"))

/** Runs [block] with a second server that must stay untouched, and asserts that it did. */
internal fun <T> withElsewhere(block: (MockWebServer) -> T): T {
    val elsewhere = MockWebServer().apply { start() }
    try {
        repeat(3) { elsewhere.enqueue(MockResponse().setBody("{}")) }
        return block(elsewhere).also { check(elsewhere.requestCount == 0) { "a redirect was followed" } }
    } finally {
        elsewhere.shutdown()
    }
}

/** [response]'s error body grown past the 64 KiB that are read of an error; only its HTTP status counts then. */
internal fun oversized(response: MockResponse): MockResponse {
    val body = response.getBody()!!.readUtf8()
    return response.setBody(body.dropLast(2) + ""","padding":"${"x".repeat(64 * 1024)}"}}""")
}
