package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiEvent
import kotlinx.serialization.json.JsonObject

/**
 * The parts of a Responses API stream event the app uses (developers.openai.com/api/reference/resources/responses/
 * streaming-events). Everything else (created, in progress, output items, reasoning summaries, …) is [Other].
 */
internal sealed interface OpenAiEvent {
    /** `response.output_text.delta`: more visible text. */
    data class Text(
        val delta: String,
    ) : OpenAiEvent

    /** `response.refusal.delta`/`.done`, or a completed response whose output is a refusal. */
    data object Refusal : OpenAiEvent

    /** `response.completed`. */
    data object Completed : OpenAiEvent

    /** `response.incomplete` with its `incomplete_details.reason`. */
    data class Incomplete(
        val reason: String?,
    ) : OpenAiEvent

    /** `response.failed`, an `error` event, or unreadable JSON. */
    data class Failed(
        val error: AiError,
    ) : OpenAiEvent

    data object Other : OpenAiEvent

    companion object {
        fun parse(data: String): OpenAiEvent {
            val event = parseJsonObject(data) ?: return Failed(AiError.Unknown)
            val response = event.obj("response")
            return when (event.string("type")) {
                "response.output_text.delta" -> Text(event.string("delta").orEmpty())

                "response.refusal.delta", "response.refusal.done" -> Refusal

                "response.completed" -> if (response?.isRefusal() == true) Refusal else Completed

                "response.incomplete" -> Incomplete(response?.obj("incomplete_details")?.string("reason"))

                "response.failed" -> Failed(openAiStreamError(response?.obj("error")?.string("code")))

                // The code at the top level (documented), or nested like in an HTTP error body.
                "error" -> Failed(openAiStreamError(event.string("code") ?: event.obj("error")?.string("code")))

                else -> Other
            }
        }

        /** Whether a message of the response's `output` holds a `refusal` part. */
        private fun JsonObject.isRefusal(): Boolean =
            array("output")
                .orEmpty()
                .mapNotNull { (it as? JsonObject)?.array("content") }
                .flatten()
                .any { (it as? JsonObject)?.string("type") == "refusal" }

        /** Ends the answer as cut off at `max_output_tokens`. */
        const val MAX_OUTPUT_TOKENS = "max_output_tokens"

        /** Ends the answer as withheld by OpenAI's filters, like a refusal. */
        const val CONTENT_FILTER = "content_filter"
    }
}

/**
 * Turns the stream of a chat answer into [AiEvent]s: only `output_text` is shown; a
 * refusal or the content filter withholds the answer, an error fails it after the text so far. Text is provisional
 * until `response.completed` ("Keep streamed text provisional until you receive response.completed").
 */
internal class OpenAiAnswer : StreamedAnswer {
    private val text = AnswerText()
    private var end: OpenAiEvent? = null
    private var refused = false

    override val done: Boolean get() = text.full || end != null

    override fun accept(data: String): AiEvent.Delta? =
        when (val event = OpenAiEvent.parse(data)) {
            is OpenAiEvent.Text -> {
                text.append(event.delta)
            }

            OpenAiEvent.Refusal -> {
                refused = true
                null
            }

            OpenAiEvent.Other -> {
                null
            }

            else -> {
                end = event
                null
            }
        }

    override fun finish(): AiEvent {
        val end = end
        return when {
            end is OpenAiEvent.Failed -> failed(end.error)

            refused -> failed(AiError.Refused)

            text.full -> completed(truncated = true)

            end == null -> failed(AiError.Offline)

            end is OpenAiEvent.Incomplete && end.reason == OpenAiEvent.CONTENT_FILTER -> failed(AiError.Refused)

            text.isBlank -> failed(AiError.EmptyAnswer)

            end == OpenAiEvent.Completed -> completed(truncated = false)

            // Cut off at the output limit or for another reason (deadline, `max_messages`, …): the text so far stays.
            end is OpenAiEvent.Incomplete -> completed(truncated = true)

            else -> failed(AiError.Unknown)
        }
    }

    private fun failed(error: AiError) = AiEvent.Failed(error)

    private fun completed(truncated: Boolean) = AiEvent.Completed(text.value, truncated)
}
