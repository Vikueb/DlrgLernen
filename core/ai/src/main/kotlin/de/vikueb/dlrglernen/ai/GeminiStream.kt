package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiError
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Call
import okhttp3.Response
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.Source
import okio.buffer
import java.io.EOFException
import java.io.IOException

/**
 * The `data:` events of a server-sent event stream, one at a time. Limits bound the memory a broken or hostile
 * stream can take (real answers stay far below them): a line or event over 1 MiB, or more than 16 MiB in all, throws
 * [MalformedStream].
 */
internal class SseEvents(
    source: Source,
) {
    private val source = CappedSource(source, MAX_RESPONSE_BYTES).buffer()
    private val data = StringBuilder()

    /** The next event's data, or null at the end of the stream (an unterminated last event still counts). */
    fun next(): String? {
        while (true) {
            val line = nextLine() ?: return take()
            when {
                line.isEmpty() && data.isNotEmpty() -> {
                    return take()
                }

                line.startsWith("data:") -> {
                    if (data.isNotEmpty()) data.append('\n')
                    data.append(line.removePrefix("data:").removePrefix(" "))
                    if (data.length > MAX_EVENT_CHARS) throw MalformedStream()
                }
            }
        }
    }

    private fun take(): String? = data.takeIf { it.isNotEmpty() }?.toString().also { data.clear() }

    /** The next line without its line break, or null at the end; a line that is too long or cut off is malformed. */
    private fun nextLine(): String? =
        if (source.exhausted()) {
            null
        } else {
            try {
                source.readUtf8LineStrict(MAX_LINE_BYTES)
            } catch (_: EOFException) {
                throw MalformedStream()
            }
        }

    private companion object {
        const val MAX_LINE_BYTES = 1024L * 1024
        const val MAX_EVENT_CHARS = 1024 * 1024
        const val MAX_RESPONSE_BYTES = 16L * 1024 * 1024
    }
}

/** The stream breaks the limits of [SseEvents]: not Google's format, so not read further. */
internal class MalformedStream : IOException()

/** Fails with [MalformedStream] once more than [max] bytes were read. */
private class CappedSource(
    delegate: Source,
    private val max: Long,
) : ForwardingSource(delegate) {
    private var total = 0L

    override fun read(
        sink: Buffer,
        byteCount: Long,
    ): Long =
        super.read(sink, byteCount).also { read ->
            if (read > 0) total += read
            if (total > max) throw MalformedStream()
        }
}

/** The parts of one `GenerateContentResponse` chunk the app uses. */
internal class GeminiChunk(
    /** An `error` object, unreadable JSON, or a blocked prompt ([AiError.Refused]). */
    val failure: AiError?,
    val finishReason: String?,
    /** The visible text of the first candidate; thoughts are skipped. */
    val text: String,
    /** Sent with the finish reason `CONTINUATION`: passed back, it resumes the answer. */
    val continuationToken: String? = null,
) {
    companion object {
        fun parse(data: String): GeminiChunk {
            val chunk = parseJsonObject(data)
            val error = chunk?.obj("error")
            val failure =
                when {
                    chunk == null -> AiError.Unknown
                    error != null -> geminiError((error["code"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0, error)
                    chunk.obj("promptFeedback")?.string("blockReason") != null -> AiError.Refused
                    else -> null
                }
            val candidate = chunk?.array("candidates")?.firstOrNull() as? JsonObject
            if (failure != null || candidate == null) return GeminiChunk(failure, null, "")
            val visible =
                candidate
                    .obj("content")
                    ?.array("parts")
                    .orEmpty()
                    .mapNotNull { it as? JsonObject }
                    .filterNot { (it["thought"] as? JsonPrimitive)?.content == "true" }
                    .mapNotNull { it.string("text") }
                    .joinToString("")
            return GeminiChunk(null, candidate.string("finishReason"), visible, candidate.string("continuationToken"))
        }

        /** Finish reasons of Google's filters: the answer is withheld, like an Anthropic refusal. */
        val REFUSED = setOf("SAFETY", "RECITATION", "LANGUAGE", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII")
    }
}

/** A failure already classified as [error]; thrown inside a request and caught by the run. */
internal class GeminiFailure(
    val error: AiError,
) : Exception()

/** The [AiError] for any failure of a Gemini request. */
internal fun Exception.toGeminiError(): AiError =
    when (this) {
        is GeminiFailure -> error
        is MalformedStream -> AiError.Unknown
        is IOException -> AiError.Offline
        else -> AiError.Unknown
    }

/**
 * Executes this call on [io] and [read]s the response; cancelling the coroutine cancels the call at once (a blocked
 * read would otherwise wait for its timeout). Run it in `NonCancellable` to let it finish regardless.
 */
internal suspend fun <T> Call.await(
    io: CoroutineDispatcher,
    read: (Response) -> T,
): T =
    coroutineScope {
        val call = this@await
        val canceller =
            launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    awaitCancellation()
                } finally {
                    call.cancel()
                }
            }
        try {
            withContext(io) { call.execute().use(read) }
        } finally {
            canceller.cancel()
        }
    }

/** Reads [this] body as JSON if it is smaller than 64 KiB (Google's errors and file metadata are far smaller). */
internal fun BufferedSource.smallJsonObject(): JsonObject? = if (request(MAX_SMALL_BODY_BYTES)) null else parseJsonObject(readUtf8())

private const val MAX_SMALL_BODY_BYTES = 64L * 1024
