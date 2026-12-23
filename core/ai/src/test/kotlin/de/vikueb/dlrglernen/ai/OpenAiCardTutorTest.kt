package de.vikueb.dlrglernen.ai

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiEvent
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.TutorRequest
import de.vikueb.dlrglernen.domain.model.ChatMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.toList
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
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

class OpenAiCardTutorTest {
    private val server = MockWebServer().apply { start() }
    private val tutor = OpenAiCardTutor(FakeSecretStore(TEST_OPENAI_KEY, AiProvider.OPENAI), server.openAi(), Dispatchers.IO)

    @After
    fun stopServer() = server.shutdown()

    private fun ask(request: TutorRequest = openAiRequest()) = runIo { tutor.ask(request).toList() }

    private fun sentBody(): JsonObject = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject

    private fun JsonObject.input() = getValue("input").jsonArray.map { it.jsonObject }

    private fun JsonObject.parts() = getValue("content").jsonArray.map { it.jsonObject }

    private fun JsonObject.text() = getValue("text").jsonPrimitive.content

    @Test
    fun streamsTheAnswer() {
        server.enqueue(openAiAnswer("Weil ", "Sauerstoff ", "fehlt."))

        assertThat(ask())
            .containsExactly(
                AiEvent.Delta("Weil "),
                AiEvent.Delta("Sauerstoff "),
                AiEvent.Delta("fehlt."),
                AiEvent.Completed("Weil Sauerstoff fehlt.", truncated = false),
            ).inOrder()
    }

    @Test
    fun sendsTheKeyOnlyInTheAuthorizationHeader() {
        server.enqueue(openAiAnswer("ok"))

        ask()

        val sent = server.takeRequest()
        assertThat(sent.method).isEqualTo("POST")
        assertThat(sent.path).isEqualTo("/v1/responses")
        assertThat(sent.getHeader("Authorization")).isEqualTo("Bearer ${TEST_OPENAI_KEY.value}")
        assertThat(sent.requestUrl.toString()).doesNotContain(TEST_OPENAI_KEY.value)
        assertThat(sent.body.readUtf8()).doesNotContain(TEST_OPENAI_KEY.value)
        assertThat(sent.getHeader("OpenAI-Organization")).isNull()
        assertThat(sent.getHeader("OpenAI-Project")).isNull()
    }

    @Test
    fun sendsTheSharedPromptAsAStatelessStreamedRequest() {
        server.enqueue(openAiAnswer("ok"))
        val history =
            listOf(
                ChatMessage(ChatMessage.Role.USER, "Alt?", Instant.EPOCH),
                ChatMessage(ChatMessage.Role.ASSISTANT, "Alt.", Instant.EPOCH),
            )

        ask(openAiRequest(history = history))

        val body = sentBody()
        assertThat(body.keys)
            .containsExactly("model", "input", "prompt_cache_options", "max_output_tokens", "reasoning", "store", "stream")
        // Explicit mode: nothing is written to the cache (and billed at 1.25×) unless a breakpoint asks for it.
        assertThat(body.getValue("prompt_cache_options")).isEqualTo(Json.parseToJsonElement("""{"mode":"explicit"}"""))
        assertThat(body.getValue("model").jsonPrimitive.content).isEqualTo("gpt-6.2-sol")
        assertThat(body.getValue("store").jsonPrimitive.content).isEqualTo("false")
        assertThat(body.getValue("stream").jsonPrimitive.content).isEqualTo("true")
        assertThat(body.getValue("max_output_tokens").jsonPrimitive.content).isEqualTo("$TUTOR_MAX_OUTPUT_TOKENS")
        val input = body.input()
        assertThat(input.map { it.getValue("role").jsonPrimitive.content })
            .containsExactly("developer", "user", "assistant", "user")
            .inOrder()
        // The system prompt is the first input message (cacheable), not `instructions`.
        assertThat(input[0].parts().single().text()).isEqualTo(TutorPrompt.SYSTEM)
        assertThat(input[1].parts().map { it.getValue("type").jsonPrimitive.content }).containsExactly("input_text", "input_text")
        assertThat(input[1].parts().first().text()).startsWith("<karte>")
        assertThat(input[1].parts().last().text()).isEqualTo("Alt?")
        assertThat(input[2].getValue("content").jsonPrimitive.content).isEqualTo("Alt.")
        assertThat(input[3].parts().single().text()).isEqualTo("Warum?")
        // Without document passages nothing is marked for the cache.
        assertThat(body.toString()).doesNotContain("prompt_cache_breakpoint")
    }

    @Test
    fun aWholeDocumentEndsTheCachedPrefixRightAfterIt() {
        server.enqueue(openAiAnswer("ok"))
        val history =
            listOf(
                ChatMessage(ChatMessage.Role.USER, "Alt?", Instant.EPOCH),
                ChatMessage(ChatMessage.Role.ASSISTANT, "Alt.", Instant.EPOCH),
            )

        ask(openAiRequest(history = history).copy(passages = listOf(sourcePassage("Die stabile Seitenlage")), wholeDocument = true))

        val input = sentBody().input()
        assertThat(input[0].parts().single().text()).contains("statt etwas zu erfinden")
        val first = input[1].parts()
        assertThat(first[1].text()).contains("umfang=\"vollständig\"")
        assertThat(first.map { "prompt_cache_breakpoint" in it }).containsExactly(false, true, false).inOrder()
        assertThat(
            first[1]
                .getValue("prompt_cache_breakpoint")
                .jsonObject
                .getValue("mode")
                .jsonPrimitive.content,
        ).isEqualTo("explicit")
    }

    @Test
    fun selectedPassagesGoRightBeforeTheQuestion() {
        server.enqueue(openAiAnswer("ok"))

        ask(openAiRequest().copy(passages = listOf(sourcePassage("Die stabile Seitenlage"))))

        val parts = sentBody().input()[1].parts()
        assertThat(parts).hasSize(3)
        assertThat(parts[1].text()).contains("<stelle seite=\"S. 32\">Die stabile Seitenlage</stelle>")
        assertThat(parts[2].text()).isEqualTo("Warum?")
        // A short card prompt is not worth the write surcharge: only a whole document is cached.
        assertThat(parts.none { "prompt_cache_breakpoint" in it }).isTrue()
    }

    @Test
    fun withoutAWholeDocumentNothingIsMarkedForTheCache() {
        server.enqueue(openAiAnswer("ok"))
        val history =
            listOf(
                ChatMessage(ChatMessage.Role.USER, "Alt?", Instant.EPOCH),
                ChatMessage(ChatMessage.Role.ASSISTANT, "Alt.", Instant.EPOCH),
            )

        ask(openAiRequest(history = history).copy(passages = listOf(sourcePassage("Seitenlage"))))

        val body = sentBody()
        assertThat(
            body
                .input()[2]
                .getValue("content")
                .jsonPrimitive.content,
        ).isEqualTo("Alt.")
        assertThat(body.toString()).doesNotContain("prompt_cache_breakpoint")
        assertThat(
            body
                .getValue("prompt_cache_options")
                .jsonObject
                .getValue("mode")
                .jsonPrimitive.content,
        ).isEqualTo("explicit")
    }

    @Test
    fun mapsEachTierToAModelAndEffort() {
        val expected =
            mapOf(
                AiModelChoice.FAST to ("gpt-6-luna" to "low"),
                AiModelChoice.BALANCED to ("gpt-6.2-sol" to "low"),
                AiModelChoice.THOROUGH to ("gpt-6.3-astra" to "medium"),
            )
        expected.forEach { (model, idAndEffort) ->
            server.enqueue(openAiAnswer("ok"))
            ask(openAiRequest(model))
            val body = sentBody()
            assertThat(body.getValue("model").jsonPrimitive.content).isEqualTo(idAndEffort.first)
            assertThat(
                body
                    .getValue("reasoning")
                    .jsonObject
                    .getValue("effort")
                    .jsonPrimitive.content,
            ).isEqualTo(idAndEffort.second)
        }
    }

    @Test
    fun anAnswerCutByTheOutputLimitIsTruncated() {
        server.enqueue(openAiSse(outputTextDelta("Erst"), incomplete("max_output_tokens")))

        assertThat(ask().last()).isEqualTo(AiEvent.Completed("Erst", truncated = true))
    }

    @Test
    fun refusalsAndTheContentFilterWithholdTheAnswerEvenAfterText() {
        val refusalDelta = """{"type":"response.refusal.delta","item_id":"msg_1","output_index":0,"content_index":0,"delta":"Nein"}"""
        val refusedCompletion =
            """{"type":"response.completed","response":{"status":"completed","output":[{"type":"message",""" +
                """"content":[{"type":"refusal","refusal":"Nein"}]}]}}"""
        server.enqueue(openAiSse(outputTextDelta("Teil"), refusalDelta, COMPLETED))
        server.enqueue(openAiSse(refusedCompletion))
        server.enqueue(openAiSse(outputTextDelta("Teil"), incomplete("content_filter")))

        repeat(3) { assertThat(ask().last()).isEqualTo(AiEvent.Failed(AiError.Refused)) }
    }

    @Test
    fun aBlankAnswerFailsAsEmpty() {
        server.enqueue(openAiAnswer(" ", "\n"))
        server.enqueue(openAiSse(CREATED, COMPLETED))

        assertThat(ask().last()).isEqualTo(AiEvent.Failed(AiError.EmptyAnswer))
        assertThat(ask()).containsExactly(AiEvent.Failed(AiError.EmptyAnswer))
    }

    @Test
    fun anAnswerStoppedEarlyForAnotherReasonKeepsItsTextAsTruncated() {
        listOf("reasoning_deadline_exceeded", "max_messages", "steered").forEach { reason ->
            server.enqueue(openAiSse(outputTextDelta("Teil"), incomplete(reason)))

            assertThat(ask()).containsExactly(AiEvent.Delta("Teil"), AiEvent.Completed("Teil", truncated = true)).inOrder()
        }
        // Without any text there is nothing to keep: asking again may help.
        server.enqueue(openAiSse(CREATED, incomplete("max_messages")))
        assertThat(ask()).containsExactly(AiEvent.Failed(AiError.EmptyAnswer))
    }

    @Test
    fun failedResponsesAndErrorEventsAreMappedByTheirCode() {
        val cases =
            listOf(
                failed("server_error") to AiError.Overloaded,
                failed("rate_limit_exceeded") to AiError.RateLimited(null),
                failed("insufficient_quota") to AiError.Billing,
                failed("bio_policy") to AiError.Refused,
                failed("misalignment_policy_violation") to AiError.Refused,
                failed("invalid_prompt") to AiError.Refused,
                failed("image_parse_error") to AiError.InvalidRequest,
                failed("something_new") to AiError.Unknown,
                """{"type":"error","code":"server_is_overloaded","message":"x","param":null}""" to AiError.Overloaded,
                """{"type":"error","code":"context_length_exceeded","message":"x","param":null}""" to AiError.RequestTooLarge,
                """{"type":"error","code":null,"message":"x","param":null}""" to AiError.Unknown,
                // The code may also come nested, like in an HTTP error body.
                """{"type":"error","error":{"type":"server_error","code":"server_is_overloaded","message":"x"}}""" to AiError.Overloaded,
                """{"type":"error","error":{"type":"invalid_request_error","code":"insufficient_quota"}}""" to AiError.Billing,
            )
        cases.forEach { (event, error) ->
            server.enqueue(openAiSse(outputTextDelta("Teil"), event))
            assertThat(ask()).containsExactly(AiEvent.Delta("Teil"), AiEvent.Failed(error)).inOrder()
        }
    }

    @Test
    fun mapsHttpErrors() {
        val cases =
            listOf(
                openAiError(401, "invalid_request_error", "invalid_api_key") to AiError.Unauthorized,
                openAiError(403, "invalid_request_error", "unsupported_country_region_territory") to AiError.Forbidden,
                // A policy block is a refusal, not a problem with the key.
                openAiError(403, "invalid_request_error", "misalignment_policy_violation") to AiError.Refused,
                openAiError(403, "invalid_request_error", "bio_policy") to AiError.Refused,
                openAiError(400, "invalid_request_error", "invalid_prompt") to AiError.Refused,
                openAiError(404, "invalid_request_error", "model_not_found") to AiError.ModelUnavailable,
                openAiError(429, "insufficient_quota", "insufficient_quota") to AiError.Billing,
                openAiError(429, "insufficient_quota", "credit_balance_exhausted") to AiError.Billing,
                openAiError(429, "requests", "project_spend_limit_exceeded") to AiError.Billing,
                openAiError(429, "requests", "api_key_spend_limit_exceeded") to AiError.Billing,
                openAiError(429, "requests", "organization_spend_limit_exceeded") to AiError.Billing,
                openAiError(429, "requests", "organization_usage_limit_exceeded") to AiError.Billing,
                openAiError(429, "requests", "rate_limit_exceeded") to AiError.RateLimited(null),
                openAiError(429, "rate_limit_error", "slow_down").setHeader("Retry-After", "7") to
                    AiError.RateLimited(Duration.ofSeconds(7)),
                openAiError(429, "requests", "rate_limit_exceeded").setHeader("retry-after-ms", "1200") to
                    AiError.RateLimited(Duration.ofSeconds(2)),
                openAiError(400, "invalid_request_error", "context_length_exceeded") to AiError.RequestTooLarge,
                openAiError(413, "invalid_request_error") to AiError.RequestTooLarge,
                openAiError(400, "invalid_request_error", "invalid_json_schema") to AiError.InvalidRequest,
                openAiError(400, "invalid_request_error") to AiError.InvalidRequest,
                openAiError(500, "server_error") to AiError.Overloaded,
                openAiError(503, "service_unavailable_error", "server_is_overloaded") to AiError.Overloaded,
                openAiError(409, "invalid_request_error") to AiError.Unknown,
                MockResponse().setResponseCode(502).setBody("<html>Bad Gateway</html>") to AiError.Overloaded,
            )
        cases.forEach { (response, error) ->
            server.enqueue(response)
            assertThat(ask()).containsExactly(AiEvent.Failed(error))
        }
    }

    @Test
    fun aHugeErrorBodyIsNotRead() {
        server.enqueue(oversized(openAiError(429, "insufficient_quota", "insufficient_quota")))

        assertThat(ask()).containsExactly(AiEvent.Failed(AiError.RateLimited(null)))
    }

    @Test
    fun eventsSplitAcrossReadsAndDataLinesAreJoined() {
        // One event's JSON over two `data:` lines (joined with a line break, still valid JSON), the whole stream
        // trickling in a few bytes at a time.
        val split = "event: response.output_text.delta\ndata: {\"type\":\"response.output_text.delta\",\ndata: \"delta\":\"Hallo\"}\n\n"
        val body = openAiEvent(CREATED) + split + openAiEvent(outputTextDelta(" Welt")) + openAiEvent(COMPLETED)
        server.enqueue(openAiSse().setBody(body).throttleBody(7, 1, TimeUnit.MILLISECONDS))

        assertThat(ask())
            .containsExactly(AiEvent.Delta("Hallo"), AiEvent.Delta(" Welt"), AiEvent.Completed("Hallo Welt", truncated = false))
            .inOrder()
    }

    @Test
    fun aStreamEndingWithoutAFinalEventIsOffline() {
        server.enqueue(openAiSse(CREATED, outputTextDelta("Teil")))

        assertThat(ask().last()).isEqualTo(AiEvent.Failed(AiError.Offline))
    }

    @Test
    fun malformedEventsAreUnknownErrors() {
        server.enqueue(openAiSse(outputTextDelta("Teil"), "{nicht json"))
        server.enqueue(openAiSse("""["kein","objekt"]"""))

        assertThat(ask()).containsExactly(AiEvent.Delta("Teil"), AiEvent.Failed(AiError.Unknown)).inOrder()
        assertThat(ask()).containsExactly(AiEvent.Failed(AiError.Unknown))
    }

    @Test
    fun anOverlongResponseIsCutOff() {
        // Each event is fine on its own (ignored), together they exceed what one answer may take.
        val event = """{"type":"response.in_progress","note":"${"x".repeat(900 * 1024)}"}"""
        server.enqueue(openAiSse(*Array(20) { event }))

        assertThat(ask()).containsExactly(AiEvent.Failed(AiError.Unknown))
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
    fun aDroppedConnectionIsOffline() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))

        assertThat(ask()).containsExactly(AiEvent.Failed(AiError.Offline))
    }

    @Test
    fun aMissingKeyFailsWithoutARequest() {
        val geminiOnly = OpenAiCardTutor(FakeSecretStore(TEST_GEMINI_KEY, AiProvider.GEMINI), server.openAi(), Dispatchers.IO)

        assertThat(runIo { geminiOnly.ask(openAiRequest()).toList() }).containsExactly(AiEvent.Failed(AiError.MissingKey))
        assertThat(server.requestCount).isEqualTo(0)
    }

    @Test
    fun cancellingTheCollectionClosesTheStream() {
        // The first period sends the first delta (padded with an SSE comment), the rest 2 s later, after the collector has cancelled.
        val first = openAiEvent(outputTextDelta("Erst"))
        val padded = first + ": " + "x".repeat(PERIOD_BYTES - first.length - 3) + "\n"
        val rest = openAiEvent(outputTextDelta("Dann")) + openAiEvent(COMPLETED)
        server.enqueue(openAiSse().setBody(padded + rest).throttleBody(PERIOD_BYTES.toLong(), 2, TimeUnit.SECONDS))

        runIo {
            tutor.ask(openAiRequest()).test(timeout = IO_TIMEOUT) {
                assertThat(awaitItem()).isEqualTo(AiEvent.Delta("Erst"))
                cancelAndIgnoreRemainingEvents()
            }
        }
    }
}
