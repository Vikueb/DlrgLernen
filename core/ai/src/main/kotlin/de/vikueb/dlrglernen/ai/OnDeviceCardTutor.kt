package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiEvent
import de.vikueb.dlrglernen.domain.ai.CardTutor
import de.vikueb.dlrglernen.domain.ai.TutorRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import java.io.File

/** Where the verified file of the installed on-device model is, or null if none is installed. */
internal fun interface InstalledModelFile {
    suspend fun locate(): File?
}

/**
 * Answers card questions with the on-device model (docs/design/phase9-on-device.md §2): nothing leaves the phone.
 * The answer streams through [AnswerText] (untrusted model output) without guideline blocks ([MarkerLineFilter]).
 * Without an installed model or if it cannot be loaded the answer fails with [AiError.ModelUnavailable], a smaller
 * model may work then; nothing is thrown.
 */
internal class OnDeviceCardTutor(
    private val modelFile: InstalledModelFile,
    private val host: LocalLlmHost,
) : CardTutor {
    override fun ask(request: TutorRequest): Flow<AiEvent> =
        flow {
            val file = modelFile.locate()
            if (file == null) {
                emit(AiEvent.Failed(AiError.ModelUnavailable))
                return@flow
            }
            val conversation = OnDevicePrompt.conversation(request)
            val answer = AnswerText()
            val last =
                try {
                    host.use(file) { llm -> stream(llm, conversation, answer) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: LoadFailure) {
                    AiEvent.Failed(AiError.ModelUnavailable)
                } catch (e: Exception) {
                    // The engine fails in its own ways (native errors); the port never throws.
                    AiEvent.Failed(AiError.Unknown)
                }
            emit(last)
        }

    private suspend fun FlowCollector<AiEvent>.stream(
        llm: LocalLlm,
        conversation: LocalConversation,
        answer: AnswerText,
    ): AiEvent {
        val filter = MarkerLineFilter()
        llm.answer(conversation).collect { piece ->
            if (!answer.full) answer.append(filter.accept(piece))?.let { emit(it) }
        }
        if (!answer.full) answer.append(filter.finish())?.let { emit(it) }
        return if (answer.isBlank) AiEvent.Failed(AiError.EmptyAnswer) else AiEvent.Completed(answer.value, answer.full)
    }
}
