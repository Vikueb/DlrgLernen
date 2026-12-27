package de.vikueb.dlrglernen.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** A loaded on-device model. */
internal interface LocalLlm : AutoCloseable {
    /** The answer to [conversation] in pieces; cancelling the collection stops the computation. Failures are thrown. */
    fun answer(conversation: LocalConversation): Flow<String>
}

/** The model could not be loaded (see [LocalLlmLoader]). */
internal class LoadFailure(
    cause: Exception,
) : Exception(cause)

/** Loads the model in a file; slow (seconds) and may fail, e.g. without enough memory. */
internal fun interface LocalLlmLoader {
    suspend fun load(file: File): LocalLlm
}

/**
 * Keeps one model loaded while it is in use: [use] runs one question at a time (a phone cannot compute two), loads
 * the model on first use and releases it [idle] after the last, in [scope], so its memory (gigabytes) is not held
 * for longer than a chat session.
 */
internal class LocalLlmHost(
    private val loader: LocalLlmLoader,
    private val scope: CoroutineScope,
    private val idle: Duration = 2.minutes,
) {
    private val mutex = Mutex()
    private var loaded: Pair<File, LocalLlm>? = null
    private var release: Job? = null

    /** Runs [block] with the model in [file]; a failed load is thrown as [LoadFailure] before [block] runs. */
    suspend fun <T> use(
        file: File,
        block: suspend (LocalLlm) -> T,
    ): T =
        mutex.withLock {
            release?.cancel()
            try {
                block(model(file))
            } finally {
                release = scope.launch { releaseAfter(idle) }
            }
        }

    private suspend fun model(file: File): LocalLlm =
        loaded?.takeIf { it.first == file }?.second ?: run {
            unload()
            val model =
                try {
                    loader.load(file)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    throw LoadFailure(e)
                }
            model.also { loaded = file to it }
        }

    private suspend fun releaseAfter(idle: Duration) {
        delay(idle)
        mutex.withLock { unload() }
    }

    private fun unload() {
        loaded?.second?.close()
        loaded = null
    }
}
