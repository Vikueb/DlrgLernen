package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiEvent
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.CardTutor
import de.vikueb.dlrglernen.domain.ai.TutorRequest
import de.vikueb.dlrglernen.domain.model.ChatMessage.Role
import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * [CardTutor] streaming answers from OpenAI's Responses API (docs/design/phase5b-providers.md §6). The prompt is the
 * shared [TutorPrompt]; nothing is stored server-side (`store: false`). Caching is explicit
 * (`prompt_cache_options.mode`): a cache write costs 1.25× input, so only a whole document gets a breakpoint, right
 * after it ([PromptTurn.breakpoint]); short chats write nothing. That matches the estimate the user confirmed
 * (`WholeDocument.estimate`: the first question writes the prefix, follow-ups read it). Breakpoints are only allowed on
 * input parts, never on earlier answers. Cancelling the collection cancels the HTTP call; the blocking read runs on
 * [ioDispatcher].
 */
internal class OpenAiCardTutor(
    private val secretStore: SecretStore,
    private val http: OpenAiHttp,
    private val ioDispatcher: CoroutineDispatcher,
) : CardTutor {
    override fun ask(request: TutorRequest): Flow<AiEvent> =
        streamedAnswer(
            secretStore,
            AiProvider.OPENAI,
            ioDispatcher,
            start = { http.createResponse(it, requestBody(request)) },
            answer = ::OpenAiAnswer,
            errorOf = { it.openAiError() },
        )

    companion object {
        /**
         * The request for [request]: the system prompt as `developer` message, then the turns. Earlier answers go back
         * as plain `assistant` text (the app keeps no reasoning items).
         */
        fun requestBody(request: TutorRequest): String =
            buildJsonObject {
                put("model", request.selection.model.openAiModelId)
                putJsonArray("input") {
                    addDeveloperMessage(TutorPrompt.system(request))
                    TutorPrompt.turns(request).forEach { turn ->
                        addJsonObject {
                            if (turn.role == Role.USER) {
                                put("role", "user")
                                put(
                                    "content",
                                    buildJsonArray {
                                        turn.blocks.forEachIndexed { index, block ->
                                            addInputText(
                                                block,
                                                breakpoint = request.wholeDocument && index == turn.breakpoint,
                                            )
                                        }
                                    },
                                )
                            } else {
                                put("role", "assistant")
                                put("content", turn.blocks.joinToString("\n\n"))
                            }
                        }
                    }
                }
                putExplicitCaching()
                putResponseSettings(TUTOR_MAX_OUTPUT_TOKENS.toLong(), request.selection.model.openAiEffort)
            }.toString()
    }
}
