package de.vikueb.dlrglernen.ai

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiEvent
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.ChatLimits
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.security.ApiKey
import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.toList
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit

private const val PERIOD_BYTES = 32_768

class GeminiCardTutorTest {
    private val server = MockWebServer().apply { start() }
    private val tutor = GeminiCardTutor(FakeSecretStore(TEST_GEMINI_KEY, AiProvider.GEMINI), server.gemini(), Dispatchers.IO)

    @After
    fun stopServer() = server.shutdown()

    private fun ask(
        model: AiModelChoice = AiModelChoice.BALANCED,
        history: List<ChatMessage> = emptyList(),
    ) = runIo { tutor.ask(geminiRequest(model, history)).toList() }

    @Test
    fun streamsTheAnswer() {
        server.enqueue(geminiAnswer("Weil ", "Sauerstoff ", "fehlt."))

        assertThat(ask())
            .containsExactly(
                AiEvent.Delta("Weil "),
                AiEvent.Delta("Sauerstoff "),
                AiEvent.Delta("fehlt."),
                AiEvent.Completed("Weil Sauerstoff fehlt.", truncated = false),
            ).inOrder()
    }

    @Test
    fun sendsTheKeyOnlyInTheHeader() {
        server.enqueue(geminiAnswer("ok"))

        ask()

        val sent = server.takeRequest()
        assertThat(sent.method).isEqualTo("POST")
        assertThat(sent.path).isEqualTo("/v1beta/models/gemini-helium:streamGenerateContent?alt=sse")
        assertThat(sent.getHeader("x-goog-api-key")).isEqualTo(TEST_GEMINI_KEY.value)
        assertThat(sent.requestUrl.toString()).doesNotContain(TEST_GEMINI_KEY.value)
        assertThat(sent.requestUrl?.queryParameter("key")).isNull()
        assertThat(sent.getHeader("Authorization")).isNull()
    }

    @Test
    fun sendsTheSharedPromptWithoutLogging() {
        server.enqueue(geminiAnswer("ok"))
        val history =
            listOf(
                ChatMessage(ChatMessage.Role.USER, "Alt?", Instant.EPOCH),
                ChatMessage(ChatMessage.Role.ASSISTANT, "Alt.", Instant.EPOCH),
            )

        ask(history = history)

        val body = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        val system =
            body
                .getValue("systemInstruction")
                .jsonObject
                .getValue("parts")
                .jsonArray
        assertThat(
            system
                .single()
                .jsonObject
                .getValue("text")
                .jsonPrimitive.content,
        ).isEqualTo(TutorPrompt.SYSTEM)
        val contents = body.getValue("contents").jsonArray.map { it.jsonObject }
        assertThat(contents.map { it.getValue("role").jsonPrimitive.content }).containsExactly("user", "model", "user").inOrder()
        val texts =
            contents.map { turn ->
                turn.getValue("parts").jsonArray.map {
                    it.jsonObject
                        .getValue("text")
                        .jsonPrimitive.content
                }
            }
        assertThat(texts[0].first()).startsWith("<karte>")
        assertThat(texts[0].last()).isEqualTo("Alt?")
        assertThat(texts[1]).containsExactly("Alt.")
        assertThat(texts[2]).containsExactly("Warum?")
        val config = body.getValue("generationConfig").jsonObject
        assertThat(config.getValue("maxOutputTokens").jsonPrimitive.content).isEqualTo("$TUTOR_MAX_OUTPUT_TOKENS")
        assertThat(
            config
                .getValue("thinkingConfig")
                .jsonObject
                .getValue("thinkingLevel")
                .jsonPrimitive.content,
        ).isEqualTo("LOW")
        assertThat(body.getValue("store").jsonPrimitive.content).isEqualTo("false")
        assertThat(body.keys).containsExactly("systemInstruction", "contents", "generationConfig", "store")
    }

    @Test
    fun sendsPassagesBeforeTheQuestionWithTheirRules() {
        server.enqueue(geminiAnswer("ok"))
        val withPassages =
            geminiRequest(
                AiModelChoice.BALANCED,
                emptyList(),
            ).copy(passages = listOf(sourcePassage("Die stabile Seitenlage")))

        runIo { tutor.ask(withPassages).toList() }

        val body = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject

        val system =
            body
                .getValue("systemInstruction")
                .jsonObject
                .getValue("parts")
                .jsonArray
                .single()
                .jsonObject
                .getValue("text")
                .jsonPrimitive.content
        assertThat(system).contains("statt etwas zu erfinden")
        val parts =
            body
                .getValue("contents")
                .jsonArray
                .single()
                .jsonObject
                .getValue("parts")
                .jsonArray
                .map {
                    it.jsonObject
                        .getValue("text")
                        .jsonPrimitive.content
                }
        assertThat(parts).hasSize(3)
        assertThat(parts[1]).contains("<stelle seite=\"S. 32\">Die stabile Seitenlage</stelle>")
        assertThat(parts[2]).isEqualTo("Warum?")
    }

    @Test
    fun mapsEachTierToAStableModel() {
        val expected =
            mapOf(
                AiModelChoice.FAST to ("gemini-3.5-flash-lite" to "LOW"),
                AiModelChoice.BALANCED to ("gemini-helium" to "LOW"),
                AiModelChoice.THOROUGH to ("gemini-4-neon" to "MEDIUM"),
            )
        expected.forEach { (model, idAndLevel) ->
            server.enqueue(geminiAnswer("ok"))
            ask(model)
            val sent = server.takeRequest()
            assertThat(sent.path).isEqualTo("/v1beta/models/${idAndLevel.first}:streamGenerateContent?alt=sse")
            assertThat(sent.body.readUtf8()).contains("\"thinkingLevel\":\"${idAndLevel.second}\"")
        }
    }

    @Test
    fun answerCutByTheOutputLimitIsTruncated() {
        server.enqueue(geminiAnswer("Erst", finishReason = "MAX_TOKENS"))

        assertThat(ask().last()).isEqualTo(AiEvent.Completed("Erst", truncated = true))
    }

    @Test
    fun answerTextIsCleanedAndCutAtTheLimit() {
        server.enqueue(geminiAnswer("a\\u202Eb", "c\\u200B\\n"))
        assertThat(ask())
            .containsExactly(AiEvent.Delta("ab"), AiEvent.Delta("c\n"), AiEvent.Completed("abc\n", truncated = false))
            .inOrder()

        val chunk = "x".repeat(9_000)
        server.enqueue(geminiAnswer(chunk, chunk, chunk, "nie gesendet"))
        val events = ask()
        assertThat(events.dropLast(1))
            .containsExactly(AiEvent.Delta(chunk), AiEvent.Delta(chunk), AiEvent.Delta("x".repeat(2_000)))
            .inOrder()
        assertThat(events.last()).isEqualTo(AiEvent.Completed("x".repeat(ChatLimits.MAX_ANSWER_CHARS), truncated = true))
    }

    @Test
    fun thoughtsAreSkipped() {
        server.enqueue(
            geminiSse(
                """{"candidates":[{"content":{"role":"model","parts":[{"text":"Ich denke nach","thought":true}]}}]}""",
                """{"candidates":[{"content":{"role":"model","parts":[{"text":"Hallo"}]},"finishReason":"STOP"}]}""",
            ),
        )

        assertThat(ask()).containsExactly(AiEvent.Delta("Hallo"), AiEvent.Completed("Hallo", truncated = false)).inOrder()
    }

    @Test
    fun blankAnswerFailsAsEmpty() {
        server.enqueue(geminiAnswer(" ", "\\n"))
        server.enqueue(geminiSse("""{"candidates":[{"content":{"role":"model","parts":[]},"finishReason":"STOP"}]}"""))

        assertThat(ask().last()).isEqualTo(AiEvent.Failed(AiError.EmptyAnswer))
        assertThat(ask()).containsExactly(AiEvent.Failed(AiError.EmptyAnswer))
    }

    @Test
    fun safetyBlocksAreRefusalsEvenAfterPartialText() {
        listOf("SAFETY", "RECITATION", "PROHIBITED_CONTENT", "BLOCKLIST", "SPII", "LANGUAGE").forEach { reason ->
            server.enqueue(geminiAnswer("Teil", finishReason = reason))
            assertThat(ask().last()).isEqualTo(AiEvent.Failed(AiError.Refused))
        }
    }

    @Test
    fun aBlockedQuestionIsARefusal() {
        server.enqueue(geminiSse("""{"promptFeedback":{"blockReason":"SAFETY"}}"""))

        assertThat(ask()).containsExactly(AiEvent.Failed(AiError.Refused))
    }

    @Test
    fun anUnexpectedFinishReasonFailsAfterTheTextSoFar() {
        server.enqueue(geminiAnswer("Teil", finishReason = "MALFORMED_RESPONSE"))

        assertThat(ask()).containsExactly(AiEvent.Delta("Teil"), AiEvent.Failed(AiError.Unknown)).inOrder()
    }

    @Test
    fun mapsHttpErrors() {
        val cases =
            listOf(
                geminiError(400, "INVALID_ARGUMENT", reason = "API_KEY_INVALID") to AiError.Unauthorized,
                geminiError(401, "UNAUTHENTICATED") to AiError.Unauthorized,
                geminiError(400, "FAILED_PRECONDITION") to AiError.Forbidden,
                geminiError(403, "PERMISSION_DENIED") to AiError.Forbidden,
                geminiError(402, "PAYMENT_REQUIRED") to AiError.Billing,
                geminiError(404, "NOT_FOUND") to AiError.ModelUnavailable,
                geminiError(413, "INVALID_ARGUMENT") to AiError.RequestTooLarge,
                geminiError(429, "RESOURCE_EXHAUSTED", retryDelay = "31s") to AiError.RateLimited(Duration.ofSeconds(31)),
                geminiError(429, "RESOURCE_EXHAUSTED", retryDelay = "1.2s") to AiError.RateLimited(Duration.ofSeconds(2)),
                geminiError(429, "RESOURCE_EXHAUSTED").setHeader("Retry-After", "7") to AiError.RateLimited(Duration.ofSeconds(7)),
                geminiError(429, "RESOURCE_EXHAUSTED") to AiError.RateLimited(null),
                geminiError(500, "INTERNAL") to AiError.Overloaded,
                geminiError(503, "UNAVAILABLE") to AiError.Overloaded,
                geminiError(504, "DEADLINE_EXCEEDED") to AiError.Overloaded,
                geminiError(400, "INVALID_ARGUMENT") to AiError.InvalidRequest,
                geminiError(409, "ABORTED") to AiError.Unknown,
                MockResponse().setResponseCode(503).setBody("<html>Service Unavailable</html>") to AiError.Overloaded,
            )
        cases.forEach { (response, error) ->
            server.enqueue(response)
            assertThat(ask()).containsExactly(AiEvent.Failed(error))
        }
    }

    @Test
    fun aModelWithoutFreeTierQuotaNeedsThePaidTier() {
        // Gründlich is paid-only: on the free tier, its quota is 0 and every request fails, waiting does not help.
        server.enqueue(freeTierQuotaError("gemini-4-neon"))
        server.enqueue(freeTierQuotaError("gemini-helium", quotaValue = "0"))

        assertThat(ask()).containsExactly(AiEvent.Failed(AiError.PaidTierRequired))
        assertThat(ask()).containsExactly(AiEvent.Failed(AiError.PaidTierRequired))
    }

    @Test
    fun anExhaustedFreeTierQuotaIsARateLimit() {
        server.enqueue(freeTierQuotaError("gemini-helium", quotaValue = "250", retryDelay = "41s"))
        server.enqueue(freeTierQuotaError("gemini-helium"))

        assertThat(ask()).containsExactly(AiEvent.Failed(AiError.RateLimited(Duration.ofSeconds(41))))
        assertThat(ask()).containsExactly(AiEvent.Failed(AiError.RateLimited(Duration.ofSeconds(41))))
    }

    @Test
    fun aHugeErrorBodyIsNotRead() {
        server.enqueue(oversized(geminiError(400, "INVALID_ARGUMENT", reason = "API_KEY_INVALID")))

        assertThat(ask()).containsExactly(AiEvent.Failed(AiError.InvalidRequest))
    }

    @Test
    fun anOverlongLineIsMalformed() {
        // Valid JSON (ignored metadata), but longer than a line may be.
        val line = """data: {"usageMetadata":{"note":"${"x".repeat(1024 * 1024)}"}}"""
        server.enqueue(MockResponse().setHeader("content-type", "text/event-stream").setBody("$line\r\n\r\n"))

        assertThat(ask()).containsExactly(AiEvent.Failed(AiError.Unknown))
    }

    @Test
    fun anOverlongEventIsMalformed() {
        // One valid JSON object over two data lines, each fine, together longer than an event may be.
        val pad = "x".repeat(600 * 1024)
        server.enqueue(
            MockResponse().setHeader("content-type", "text/event-stream").setBody(
                """data: {"candidates":[{"content":{"parts":[{"text":"Teil"}]}}]}""" + "\n\n" +
                    """data: {"usageMetadata":{"note":"$pad"},""" + "\n" + """data: "pad":"$pad"}""" + "\n\n",
            ),
        )

        assertThat(ask()).containsExactly(AiEvent.Delta("Teil"), AiEvent.Failed(AiError.Unknown)).inOrder()
    }

    @Test
    fun anOverlongResponseIsCutOff() {
        // Each event is fine on its own (ignored metadata); together they exceed what one answer may take.
        val event = """{"usageMetadata":{"note":"${"x".repeat(900 * 1024)}"}}"""
        server.enqueue(geminiSse(*Array(20) { event }))

        assertThat(ask()).containsExactly(AiEvent.Failed(AiError.Unknown))
    }

    @Test
    fun aTimedOutRequestCanBeRetried() {
        // OkHttp itself repeats a 408 once; only the second one reaches the tutor.
        repeat(2) { server.enqueue(MockResponse().setResponseCode(408)) }

        assertThat(ask()).containsExactly(AiEvent.Failed(AiError.Overloaded))
    }

    @Test
    fun aRedirectIsNotFollowed() {
        val events =
            withElsewhere { elsewhere ->
                server.enqueue(redirectTo(elsewhere))
                ask()
            }

        assertThat(events).containsExactly(AiEvent.Failed(AiError.Unknown))
    }

    @Test
    fun anErrorInTheStreamFailsAfterTheTextSoFar() {
        server.enqueue(
            geminiSse(
                """{"candidates":[{"content":{"role":"model","parts":[{"text":"Teil"}]}}]}""",
                """{"error":{"code":503,"message":"overloaded","status":"UNAVAILABLE"}}""",
            ),
        )

        assertThat(ask()).containsExactly(AiEvent.Delta("Teil"), AiEvent.Failed(AiError.Overloaded)).inOrder()
    }

    @Test
    fun malformedEventsAreUnknownErrors() {
        server.enqueue(geminiSse("""{"candidates":[{"content":{"parts":[{"text":"Teil"}]}}]}""", "{nicht json"))
        server.enqueue(geminiSse("""["kein","objekt"]"""))

        assertThat(ask()).containsExactly(AiEvent.Delta("Teil"), AiEvent.Failed(AiError.Unknown)).inOrder()
        assertThat(ask()).containsExactly(AiEvent.Failed(AiError.Unknown))
    }

    @Test
    fun streamEndingWithoutAFinishReasonIsOffline() {
        server.enqueue(geminiSse("""{"candidates":[{"content":{"parts":[{"text":"Teil"}]}}]}"""))

        assertThat(ask().last()).isEqualTo(AiEvent.Failed(AiError.Offline))
    }

    @Test
    fun droppedConnectionIsOffline() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))

        assertThat(ask()).containsExactly(AiEvent.Failed(AiError.Offline))
    }

    @Test
    fun missingKeyFailsWithoutARequest() {
        val anthropicOnly = GeminiCardTutor(FakeSecretStore(TEST_KEY), server.gemini(), Dispatchers.IO)

        assertThat(runIo { anthropicOnly.ask(geminiRequest()).toList() }).containsExactly(AiEvent.Failed(AiError.MissingKey))
        assertThat(server.requestCount).isEqualTo(0)
    }

    @Test
    fun failuresBeforeTheRequestAreEmittedNotThrown() {
        val brokenStore =
            object : SecretStore by FakeSecretStore(TEST_GEMINI_KEY, AiProvider.GEMINI) {
                override suspend fun apiKey(provider: AiProvider): ApiKey = throw IllegalStateException("keystore unavailable")
            }

        assertThat(runIo { GeminiCardTutor(brokenStore, server.gemini(), Dispatchers.IO).ask(geminiRequest()).toList() })
            .containsExactly(AiEvent.Failed(AiError.Unknown))
        assertThat(server.requestCount).isEqualTo(0)
    }

    @Test
    fun cancellingTheCollectionClosesTheStream() {
        // The first period sends the first delta (padded with an SSE comment), the rest 2 s later, after the collector has cancelled.
        val first = geminiSse("""{"candidates":[{"content":{"parts":[{"text":"Erst"}]}}]}""").getBody()!!.readUtf8()
        val padded = first + ": " + "x".repeat(PERIOD_BYTES - first.length - 3) + "\n"
        val rest = geminiAnswer("Dann").getBody()!!.readUtf8()
        server.enqueue(geminiSse().setBody(padded + rest).throttleBody(PERIOD_BYTES.toLong(), 2, TimeUnit.SECONDS))

        runIo {
            tutor.ask(geminiRequest()).test(timeout = IO_TIMEOUT) {
                assertThat(awaitItem()).isEqualTo(AiEvent.Delta("Erst"))
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Test
    fun theFlowIsColdAndRepeatable() {
        server.enqueue(geminiAnswer("a"))
        server.enqueue(geminiAnswer("b"))
        val flow = tutor.ask(geminiRequest())

        runIo {
            assertThat(flow.first()).isEqualTo(AiEvent.Delta("a"))
            assertThat(flow.last()).isEqualTo(AiEvent.Completed("b", truncated = false))
        }
    }
}
