package de.vikueb.dlrglernen.lab

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.ExperimentalApi
import com.google.ai.edge.litertlm.ExperimentalFlags
import com.google.ai.edge.litertlm.Message

/** Context length of the engine (prompt + answer); the app would cap the prompt at ~3,000 tokens. */
private const val MAX_TOKENS = 4096

/** Upper bound of one answer. */
private const val MAX_OUTPUT_TOKENS = 512

/** Gemma via LiteRT-LM. Blocking calls: run them off the main thread. Uses the experimental benchmark API. */
@OptIn(ExperimentalApi::class)
class GemmaRunner(
    private val modelPath: String,
    private val cacheDir: String,
) : AutoCloseable {
    private var engine: Engine? = null

    /** Loads the model on [gpu] or the CPU and returns the load time in seconds. */
    fun load(gpu: Boolean): Double {
        close()
        ExperimentalFlags.enableBenchmark = true
        val started = System.nanoTime()
        val backend = if (gpu) Backend.GPU() else Backend.CPU()
        engine =
            Engine(EngineConfig(modelPath = modelPath, backend = backend, maxNumTokens = MAX_TOKENS, cacheDir = cacheDir))
                .also { it.initialize() }
        return (System.nanoTime() - started) / 1e9
    }

    /** Answers [question] in a fresh conversation; returns the text and the engine's own measurements. */
    fun ask(question: String): Pair<String, com.google.ai.edge.litertlm.BenchmarkInfo> {
        val loaded = checkNotNull(engine) { "model not loaded" }
        val config =
            ConversationConfig(systemInstruction = Contents.of(SYSTEM_INSTRUCTION), maxOutputToken = MAX_OUTPUT_TOKENS)
        return loaded.createConversation(config).use { conversation ->
            val reply = conversation.sendMessage(question)
            reply.text() to conversation.getBenchmarkInfo()
        }
    }

    override fun close() {
        engine?.close()
        engine = null
    }
}

private fun Message.text() = contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }
