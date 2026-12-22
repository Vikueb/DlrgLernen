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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.toList
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit

private const val PERIOD_BYTES = 32_768

class AnthropicCardTutorTest {
    private val server = MockWebServer().apply { start() }
    private val tutor = AnthropicCardTutor(FakeSecretStore(TEST_KEY), server.clients())

    @After
    fun stopServer() = server.shutdown()

    private fun ask(model: AiModelChoice = AiModelChoice.THOROUGH) =
        runIo {
            tutor.ask(request(model = model)).toList()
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
    fun sendsPassagesWithTheirRulesAndCachesAWholeDocumentForAnHour() {
        server.enqueue(answer("ok"))
        server.enqueue(answer("ok"))

        runIo { tutor.ask(request(passages = listOf(sourcePassage("Die stabile Seitenlage")))).toList() }
        runIo { tutor.ask(request(passages = listOf(sourcePassage("Ganze Unterlage")), wholeDocument = true)).toList() }

        val excerpts = server.takeRequest().body.readUtf8()
        assertThat(excerpts).contains("<stelle seite=\\\"S. 32\\\">Die stabile Seitenlage</stelle>")
        assertThat(excerpts).contains("statt etwas zu erfinden")
        assertThat(excerpts).contains("\"cache_control\":{\"type\":\"ephemeral\"}")
        val whole = server.takeRequest().body.readUtf8()
        assertThat(whole).contains("umfang=\\\"vollständig\\\"")
        assertThat(whole).contains("\"cache_control\":{\"type\":\"ephemeral\",\"ttl\":\"1h\"}")
    }

    private fun sentJson(request: de.vikueb.dlrglernen.domain.ai.TutorRequest): JsonObject {
        server.enqueue(answer("ok"))
        runIo { tutor.ask(request).toList() }
        return Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
    }

    private fun JsonObject.blocks(message: Int) =
        getValue("messages")
            .jsonArray[message]
            .jsonObject
            .getValue("content")
            .jsonArray
            .map { it.jsonObject }

    private fun JsonObject.blockBreakpoints() =
        getValue("messages").jsonArray.flatMap { message ->
            message.jsonObject
                .getValue("content")
                .jsonArray
                .mapNotNull { it.jsonObject["cache_control"]?.toString() }
        }

    private fun pairs(from: Int, count: Int) =
        (from until from + count).flatMap {
            listOf(
                ChatMessage(ChatMessage.Role.USER, "Frage $it?", Instant.EPOCH),
                ChatMessage(ChatMessage.Role.ASSISTANT, "Antwort $it.", Instant.EPOCH),
            )
        }

    @Test
    fun theWholeDocumentIsCachedForAnHourAtItsOwnBlockSoTheSlidingHistoryKeepsTheCache() {
        val document = listOf(sourcePassage("Ganze Unterlage"))
        val full = ChatLimits.MAX_PROMPT_MESSAGES / 2

        val before = sentJson(request(history = pairs(0, full), passages = document, wholeDocument = true))
        val after = sentJson(request(history = pairs(1, full), passages = document, wholeDocument = true))

        listOf(before, after).forEach { body ->
            val documentBlock = body.blocks(0)[1]
            assertThat(documentBlock.getValue("text").toString()).contains("umfang")
            assertThat(documentBlock["cache_control"].toString()).isEqualTo("{\"type\":\"ephemeral\",\"ttl\":\"1h\"}")
            assertThat(body["cache_control"].toString()).isEqualTo("{\"type\":\"ephemeral\",\"ttl\":\"1h\"}")
            assertThat(body.blockBreakpoints()).hasSize(1)
        }
        // The window slid by one pair: the first question changed, card and document (the cached prefix) did not.
        assertThat(before.blocks(0)[2]).isNotEqualTo(after.blocks(0)[2])
        assertThat(before.blocks(0).take(2)).isEqualTo(after.blocks(0).take(2))
        assertThat(before["system"]).isEqualTo(after["system"])
    }

    @Test
    fun withPassagesTheHistoryBeforeThemIsCachedSoFollowUpsHitTheCache() {
        val passages = listOf(sourcePassage("Die stabile Seitenlage"))

        val body = sentJson(request(history = pairs(0, 2), passages = passages))

        val lastAnswer = body.blocks(3).last()
        assertThat(lastAnswer.getValue("text").toString()).contains("Antwort 1.")
        assertThat(lastAnswer["cache_control"].toString()).isEqualTo("{\"type\":\"ephemeral\"}")
        assertThat(body.blockBreakpoints()).hasSize(1)
        assertThat(body["cache_control"].toString()).isEqualTo("{\"type\":\"ephemeral\"}")
    }

    @Test
    fun withPassagesAndNoHistoryTheCardIsCached() {
        val body = sentJson(request(passages = listOf(sourcePassage("Die stabile Seitenlage"))))

        val blocks = body.blocks(0)
        assertThat(blocks.first().getValue("text").toString()).contains("<karte>")
        assertThat(blocks.first()["cache_control"].toString()).isEqualTo("{\"type\":\"ephemeral\"}")
        assertThat(body.blockBreakpoints()).hasSize(1)
    }

    @Test
    fun withoutPassagesOnlyTheAutomaticBreakpointIsSet() {
        val body = sentJson(request(history = pairs(0, 2)))

        assertThat(body.blockBreakpoints()).isEmpty()
        assertThat(body["cache_control"].toString()).isEqualTo("{\"type\":\"ephemeral\"}")
    }

    @Test
    fun streamsTheAnswer() {
        server.enqueue(answer("Weil ", "Sauerstoff ", "fehlt."))

        assertThat(ask())
            .containsExactly(
                AiEvent.Delta("Weil "),
                AiEvent.Delta("Sauerstoff "),
                AiEvent.Delta("fehlt."),
                AiEvent.Completed("Weil Sauerstoff fehlt.", truncated = false),
            ).inOrder()
    }

    @Test
    fun sendsTheKeyModelPromptAndRefusalFallback() {
        server.enqueue(answer("ok"))

        ask(AiModelChoice.THOROUGH)

        val sent = server.takeRequest()
        val body = sent.body.readUtf8()
        assertThat(sent.path).startsWith("/v1/messages")
        assertThat(sent.getHeader("Authorization")).isEqualTo("Bearer ${TEST_KEY.value}")
        assertThat(sent.getHeader("anthropic-beta")).contains("server-side-fallback-2026-07-01")
        assertThat(body).contains("\"model\":\"claude-opus-5-5\"")
        assertThat(body).contains("\"fallbacks\":\"default\"")
        assertThat(body).contains("\"stream\":true")
        assertThat(body).contains("\"effort\":\"medium\"")
        assertThat(body).contains("\"max_tokens\":$TUTOR_MAX_OUTPUT_TOKENS")
        assertThat(body).contains("<karte>")
        assertThat(body).contains("Lehrgangsmaterial")
        assertThat(body).contains("\"cache_control\":{\"type\":\"ephemeral\"}")
    }

    @Test
    fun haikuHasNoServerFallback() {
        server.enqueue(answer("ok"))

        ask(AiModelChoice.FAST)

        val sent = server.takeRequest()
        val body = sent.body.readUtf8()
        assertThat(body).contains("\"model\":\"claude-haiku-5-5\"")
        assertThat(body).contains("\"effort\":\"low\"")
        assertThat(body).doesNotContain("fallbacks")
        assertThat(sent.getHeader("anthropic-beta").orEmpty()).doesNotContain("server-side-fallback")
    }

    @Test
    fun balancedUsesSonnet() {
        server.enqueue(answer("ok"))

        ask(AiModelChoice.BALANCED)

        assertThat(server.takeRequest().body.readUtf8()).contains("\"model\":\"claude-sonnet-5-5\"")
    }

    @Test
    fun answerCutByTheOutputLimitIsTruncated() {
        server.enqueue(answer("Erst", stopReason = "max_tokens"))

        assertThat(ask().last()).isEqualTo(AiEvent.Completed("Erst", truncated = true))
    }

    @Test
    fun answerTextIsCleanedOfInvisibleCharacters() {
        server.enqueue(answer("a\\u202Eb", "c\\u200B\\n"))

        assertThat(ask())
            .containsExactly(AiEvent.Delta("ab"), AiEvent.Delta("c\n"), AiEvent.Completed("abc\n", truncated = false))
            .inOrder()
    }

    @Test
    fun answerIsCutAtTheLimitAndEndsAsTruncated() {
        val chunk = "x".repeat(9_000)
        server.enqueue(answer(chunk, chunk, chunk, "nie gesendet"))

        val events = ask()

        assertThat(events.dropLast(1))
            .containsExactly(AiEvent.Delta(chunk), AiEvent.Delta(chunk), AiEvent.Delta("x".repeat(2_000)))
            .inOrder()
        assertThat(events.last()).isEqualTo(AiEvent.Completed("x".repeat(ChatLimits.MAX_ANSWER_CHARS), truncated = true))
    }

    @Test
    fun blankAnswerFailsAsEmpty() {
        server.enqueue(answer(" ", "\\n"))
        server.enqueue(sse(messageStart(), messageDelta("end_turn"), messageStop()))

        assertThat(ask().last()).isEqualTo(AiEvent.Failed(AiError.EmptyAnswer))
        assertThat(ask()).containsExactly(AiEvent.Failed(AiError.EmptyAnswer))
    }

    @Test
    fun refusalFailsEvenAfterPartialText() {
        server.enqueue(answer("Teil", stopReason = "refusal"))

        assertThat(ask().last()).isEqualTo(AiEvent.Failed(AiError.Refused))
    }

    @Test
    fun skipsNonTextBlocks() {
        server.enqueue(
            sse(
                messageStart(),
                "content_block_start" to
                    """{"type":"content_block_start","index":0,"content_block":{"type":"thinking","thinking":"","signature":""}}""",
                "content_block_delta" to """{"type":"content_block_delta","index":0,"delta":{"type":"signature_delta","signature":"x"}}""",
                blockStop(0),
                textStart(1),
                textDelta("Hallo", 1),
                blockStop(1),
                messageDelta("end_turn"),
                messageStop(),
            ),
        )

        assertThat(ask()).containsExactly(AiEvent.Delta("Hallo"), AiEvent.Completed("Hallo", truncated = false)).inOrder()
    }

    @Test
    fun textAfterAServerSideFallbackContinuesTheAnswer() {
        // A mid-answer fallback keeps the partial text; the fallback model continues it in a new text block.
        server.enqueue(
            sse(
                messageStart(),
                textStart(0),
                textDelta("Drück ", 0),
                blockStop(0),
                "content_block_start" to
                    """{"type":"content_block_start","index":1,"content_block":{"type":"fallback","from":{"model":"claude-opus-5-5"},"to":{"model":"claude-opus-4-8"}}}""",
                blockStop(1),
                textStart(2),
                textDelta("fest.", 2),
                blockStop(2),
                messageDelta("end_turn"),
                messageStop(),
            ),
        )

        assertThat(ask().last()).isEqualTo(AiEvent.Completed("Drück fest.", truncated = false))
    }

    @Test
    fun mapsHttpErrors() {
        val cases =
            listOf(
                errorResponse(401, "authentication_error") to AiError.Unauthorized,
                errorResponse(403, "permission_error") to AiError.Forbidden,
                errorResponse(402, "billing_error") to AiError.Billing,
                errorResponse(429, "rate_limit_error", "enforced_spend_limit_reached") to AiError.Billing,
                errorResponse(400, "invalid_request_error", "contract_spend_limit_reached") to AiError.Billing,
                errorResponse(429, "rate_limit_error").setHeader("retry-after", "7") to AiError.RateLimited(Duration.ofSeconds(7)),
                errorResponse(429, "rate_limit_error") to AiError.RateLimited(null),
                errorResponse(413, "request_too_large") to AiError.RequestTooLarge,
                errorResponse(529, "overloaded_error") to AiError.Overloaded,
                errorResponse(500, "api_error") to AiError.Overloaded,
                errorResponse(400, "invalid_request_error") to AiError.InvalidRequest,
                errorResponse(404, "not_found_error") to AiError.ModelUnavailable,
                errorResponse(409, "conflict_error") to AiError.Unknown,
            )
        cases.forEach { (response, error) ->
            server.enqueue(response)
            assertThat(ask()).containsExactly(AiEvent.Failed(error))
        }
    }

    @Test
    fun errorEventInTheStreamFailsAfterTheTextSoFar() {
        server.enqueue(
            sse(
                messageStart(),
                textStart(),
                textDelta("Teil"),
                "error" to """{"type":"error","error":{"type":"overloaded_error","message":"Overloaded"}}""",
            ),
        )

        assertThat(ask()).containsExactly(AiEvent.Delta("Teil"), AiEvent.Failed(AiError.Overloaded)).inOrder()
    }

    @Test
    fun streamEndingWithoutMessageStopIsOffline() {
        server.enqueue(sse(messageStart(), textStart(), textDelta("Teil")))

        assertThat(ask().last()).isEqualTo(AiEvent.Failed(AiError.Offline))
    }

    @Test
    fun droppedConnectionIsOffline() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))

        assertThat(ask()).containsExactly(AiEvent.Failed(AiError.Offline))
    }

    @Test
    fun missingKeyFailsWithoutARequest() {
        val events = runIo { AnthropicCardTutor(FakeSecretStore(null), server.clients()).ask(request()).toList() }

        assertThat(events).containsExactly(AiEvent.Failed(AiError.MissingKey))
        assertThat(server.requestCount).isEqualTo(0)
    }

    @Test
    fun failuresBeforeTheRequestAreEmittedNotThrown() {
        val brokenStore =
            object : SecretStore by FakeSecretStore(TEST_KEY) {
                override suspend fun apiKey(provider: AiProvider): ApiKey = throw IllegalStateException("keystore unavailable")
            }
        val brokenUrl = AnthropicCardTutor(FakeSecretStore(TEST_KEY), AnthropicClients(baseUrl = "not a url", maxRetries = 0))

        assertThat(runIo { AnthropicCardTutor(brokenStore, server.clients()).ask(request()).toList() })
            .containsExactly(AiEvent.Failed(AiError.Unknown))
        assertThat(runIo { brokenUrl.ask(request()).toList() }.single()).isInstanceOf(AiEvent.Failed::class.java)
        assertThat(server.requestCount).isEqualTo(0)
    }

    @Test
    fun cancellingTheCollectionClosesTheStream() {
        // The first period sends the first delta (padded with an SSE comment), the rest 2 s later, after the collector has cancelled.
        val first = sse(messageStart(), textStart(), textDelta("Erst")).getBody()!!.readUtf8()
        val padded = first + ": " + "x".repeat(PERIOD_BYTES - first.length - 3) + "\n"
        val rest = sse(textDelta("Dann"), blockStop(), messageDelta("end_turn"), messageStop()).getBody()!!.readUtf8()
        server.enqueue(sse().setBody(padded + rest).throttleBody(PERIOD_BYTES.toLong(), 2, TimeUnit.SECONDS))

        runIo {
            tutor.ask(request()).test(timeout = IO_TIMEOUT) {
                assertThat(awaitItem()).isEqualTo(AiEvent.Delta("Erst"))
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Test
    fun theFlowIsColdAndRepeatable() {
        server.enqueue(answer("a"))
        server.enqueue(answer("b"))
        val flow = tutor.ask(request())

        runIo {
            assertThat(flow.first()).isEqualTo(AiEvent.Delta("a"))
            assertThat(flow.last()).isEqualTo(AiEvent.Completed("b", truncated = false))
        }
    }
}
