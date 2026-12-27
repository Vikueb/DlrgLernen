package de.vikueb.dlrglernen.ai

import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import de.vikueb.dlrglernen.domain.model.ChatMessage.Role
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.runInterruptible
import java.io.File

/**
 * Loads a Gemma model with LiteRT-LM on [io]: on the GPU (OpenCL), or on the CPU if that fails (about half as fast).
 * The GPU compiles its shaders on the first start (up to two minutes) and keeps them, with converted weights (about
 * 2 GB), next to the model file: the folder exists, and deleting the model deletes them too.
 * Only runs on a device (native code); its logic is kept in [OnDeviceCardTutor] and [LocalLlmHost], tested there.
 */
internal class LiteRtLoader(
    private val io: CoroutineDispatcher,
) : LocalLlmLoader {
    override suspend fun load(file: File): LocalLlm =
        runInterruptible(io) {
            val engine =
                try {
                    engine(file, Backend.GPU())
                } catch (e: Exception) {
                    // Paths and engine states only, nothing of the user's.
                    Log.w(TAG, "GPU backend failed, using the CPU", e)
                    engine(file, Backend.CPU())
                }
            LiteRtLlm(engine, io)
        }

    private fun engine(
        file: File,
        backend: Backend,
    ) = Engine(EngineConfig(modelPath = file.path, backend = backend, maxNumTokens = LOCAL_CONTEXT_TOKENS, cacheDir = file.parent))
        .apply { initialize() }
}

private const val TAG = "LiteRtLoader"

/** One loaded engine; each answer runs in a new conversation that gets the history as its first messages. */
private class LiteRtLlm(
    private val engine: Engine,
    private val io: CoroutineDispatcher,
) : LocalLlm {
    override fun answer(conversation: LocalConversation): Flow<String> =
        flow {
            val config =
                ConversationConfig(
                    systemInstruction = Contents.of(conversation.system),
                    initialMessages = conversation.history.map { it.message() },
                    maxOutputToken = LOCAL_MAX_OUTPUT_TOKENS,
                )
            engine.createConversation(config).use { chat ->
                try {
                    chat.sendMessageStream(Contents.of(conversation.question)).collect { emit(it.text()) }
                } catch (e: CancellationException) {
                    chat.cancelProcess()
                    throw e
                }
            }
        }.flowOn(io)

    override fun close() = engine.close()

    private fun PromptTurn.message(): Message {
        val text = blocks.joinToString("\n\n")
        return if (role == Role.USER) Message.user(text) else Message.model(text)
    }

    private fun Message.text() = contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }
}
