package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiEvent
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.security.ApiKey
import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import okhttp3.Call
import okhttp3.Response
import java.io.IOException

/** Turns the `data:` events of one streamed chat answer into [AiEvent]s; one instance per answer. */
internal interface StreamedAnswer {
    /** Whether nothing more is to be read: the answer is complete, full or failed. */
    val done: Boolean

    /** Reads one event; a visible text delta is returned to be sent on. */
    fun accept(data: String): AiEvent.Delta?

    /** The last event, once the stream ended or [done]. */
    fun finish(): AiEvent
}

/**
 * The chat answer of a REST provider: [provider]'s key, the [Call] [start] makes with it, its SSE stream read on [io]
 * by a new [answer]; an unsuccessful response is classified by [errorOf]. Cancelling the collection cancels the call;
 * nothing is thrown, every failure ends the flow as [AiEvent.Failed].
 */
internal fun streamedAnswer(
    secretStore: SecretStore,
    provider: AiProvider,
    io: CoroutineDispatcher,
    start: (ApiKey) -> Call,
    answer: () -> StreamedAnswer,
    errorOf: (Response) -> AiError,
): Flow<AiEvent> =
    callbackFlow {
        var call: Call? = null
        try {
            val key = secretStore.apiKey(provider)
            if (key == null) {
                send(AiEvent.Failed(AiError.MissingKey))
            } else {
                val started = start(key)
                call = started
                launch(io) { stream(started, answer(), errorOf) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Keystore and request building may fail in many ways; the port never throws.
            send(AiEvent.Failed(if (e is IOException) AiError.Offline else AiError.Unknown))
        }
        if (call == null) close()
        awaitClose { call?.cancel() }
    }

/** Reads the event stream of [call], sends its events and closes the channel after the last one. */
private suspend fun ProducerScope<AiEvent>.stream(
    call: Call,
    answer: StreamedAnswer,
    errorOf: (Response) -> AiError,
) {
    val last =
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    AiEvent.Failed(errorOf(response))
                } else {
                    val events = SseEvents(checkNotNull(response.body).source())
                    while (!answer.done) {
                        val data = events.next() ?: break
                        answer.accept(data)?.let { send(it) }
                    }
                    answer.finish()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AiEvent.Failed(e.toRestError())
        }
    send(last)
    close()
}

/**
 * Checks a key with [this] authenticated call that costs no tokens: null if it succeeds, else the error [errorOf]
 * finds; no connection is [AiError.Offline]. Interrupted when the caller is cancelled.
 */
internal suspend fun Call.checkKey(
    io: CoroutineDispatcher,
    errorOf: (Response) -> AiError,
): AiError? =
    runInterruptible(io) {
        try {
            execute().use { response -> if (response.isSuccessful) null else errorOf(response) }
        } catch (_: IOException) {
            AiError.Offline
        }
    }
