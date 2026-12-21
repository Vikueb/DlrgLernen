package de.vikueb.dlrglernen.ui.importing

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import de.vikueb.dlrglernen.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/** A text file picked by the user, or why it cannot be used. */
sealed interface TextDocument {
    data class Text(
        val text: String,
    ) : TextDocument

    data object TooLarge : TextDocument

    data object NotText : TextDocument

    data object Unreadable : TextDocument
}

/** Reads documents the user picked with the Storage Access Framework. */
fun interface DocumentReader {
    /** Reads the document at [uri] (untrusted: only `content://` is opened) as UTF-8 text of at most [maxBytes]. */
    suspend fun readText(
        uri: String,
        maxBytes: Int,
    ): TextDocument
}

/**
 * Reads through the content resolver on [io]. The type is recognised by content (strict UTF-8 without NUL
 * characters), not by MIME type or name; at most [maxBytes] + 1 bytes are read, so a huge file is never loaded.
 */
class ContentDocumentReader
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        @param:IoDispatcher private val io: CoroutineDispatcher,
    ) : DocumentReader {
        override suspend fun readText(
            uri: String,
            maxBytes: Int,
        ): TextDocument =
            withContext(io) {
                val parsed = uri.toUri()
                if (parsed.scheme != CONTENT_SCHEME) return@withContext TextDocument.Unreadable
                if ((declaredSize(parsed) ?: 0) > maxBytes) return@withContext TextDocument.TooLarge
                val bytes =
                    try {
                        context.contentResolver.openInputStream(parsed)?.use { readAtMost(it, maxBytes + 1) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Revoked permission, deleted file, failing provider: all mean "pick it again".
                        null
                    } ?: return@withContext TextDocument.Unreadable
                if (bytes.size > maxBytes) TextDocument.TooLarge else decodeText(bytes)
            }

        /** The size the provider reports; untrusted, only used to reject a file early. */
        private fun declaredSize(uri: Uri): Long? =
            runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
                }
            }.getOrNull()

        private companion object {
            const val CONTENT_SCHEME = "content"
        }
    }

private const val BUFFER_SIZE = 8 * 1024
private const val BYTE_ORDER_MARK = '\uFEFF'

/** Reads until the end of [stream] or [limit] bytes, whichever comes first. */
internal fun readAtMost(
    stream: InputStream,
    limit: Int,
): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(BUFFER_SIZE)
    while (out.size() < limit) {
        val read = stream.read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (read < 0) break
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

/** Strict UTF-8 without NUL characters, a leading byte order mark removed. */
internal fun decodeText(bytes: ByteArray): TextDocument {
    val decoder =
        Charsets.UTF_8
            .newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
    val text =
        try {
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            return TextDocument.NotText
        }
    return if ('\u0000' in text) TextDocument.NotText else TextDocument.Text(text.removePrefix(BYTE_ORDER_MARK.toString()))
}
