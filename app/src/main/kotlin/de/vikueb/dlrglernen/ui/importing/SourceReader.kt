package de.vikueb.dlrglernen.ui.importing

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.core.net.toUri
import de.vikueb.dlrglernen.domain.ai.UntrustedText
import de.vikueb.dlrglernen.domain.generation.SourceLimits
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

/** A document cards are generated from (5.1b); [name] is the sanitized display name, for display only. */
sealed interface SourceDocument {
    val name: String

    /** A PDF copied to the app's private cache (for the upload); delete [file] when done with it. */
    data class Pdf(
        override val name: String,
        val file: File,
        val pageCount: Int,
    ) : SourceDocument

    data class Text(
        override val name: String,
        val text: String,
    ) : SourceDocument

    companion object {
        const val MAX_NAME_CHARS = 80
        const val DEFAULT_NAME = "Dokument"
    }
}

sealed interface SourceReadResult {
    data class Read(
        val document: SourceDocument,
    ) : SourceReadResult

    data object TooLarge : SourceReadResult

    data object TooManyPages : SourceReadResult

    data object Encrypted : SourceReadResult

    /** Neither a readable PDF nor UTF-8 text. */
    data object NotSupported : SourceReadResult

    data object Unreadable : SourceReadResult
}

/** Reads a document the user picked to generate cards from. */
fun interface SourceReader {
    /** Reads [uri] (untrusted: only `content://` is opened); never throws except for cancellation. */
    suspend fun read(uri: String): SourceReadResult
}

/** Counts the pages of a PDF; throws [SecurityException] if it is encrypted and [IOException] if it is damaged. */
fun interface PdfPageCounter {
    fun pageCount(file: File): Int
}

/** Counts pages with the platform renderer, without rendering any. */
object RendererPageCounter : PdfPageCounter {
    override fun pageCount(file: File): Int =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            // PdfRenderer is only AutoCloseable from API 31; the descriptor is closed with it.
            val renderer = PdfRenderer(descriptor)
            try {
                renderer.pageCount
            } finally {
                renderer.close()
            }
        }
}

/**
 * Reads through the content resolver on [io]. The type is recognised by content, not by MIME type or name: a PDF
 * starts with `%PDF-`, anything else must be strict UTF-8 text without NUL characters. A PDF is copied (at most
 * its cap + 1 bytes) to `cacheDir/import/` so its pages can be counted (a provider's descriptor need not be seekable)
 * and it can be uploaded later even if the picker's permission has lapsed; a new read deletes earlier copies.
 */
class ContentSourceReader(
    private val context: Context,
    private val io: CoroutineDispatcher,
    private val limits: SourceLimits = SourceLimits(),
    private val pages: PdfPageCounter = RendererPageCounter,
) : SourceReader {
    private val importDir get() = File(context.cacheDir, IMPORT_DIR)

    override suspend fun read(uri: String): SourceReadResult =
        withContext(io) {
            val parsed = uri.toUri()
            if (parsed.scheme != CONTENT_SCHEME) return@withContext SourceReadResult.Unreadable
            importDir.listFiles()?.forEach(File::delete)
            val (name, size) = describe(parsed)
            if ((size ?: 0) > limits.maxPdfBytes) return@withContext SourceReadResult.TooLarge
            try {
                context.contentResolver.openInputStream(parsed)?.use { readSource(it, name) } ?: SourceReadResult.Unreadable
            } catch (e: CancellationException) {
                throw e
            } catch (_: IOException) {
                SourceReadResult.Unreadable
            } catch (_: SecurityException) {
                // A revoked permission.
                SourceReadResult.Unreadable
            }
        }

    private fun readSource(
        stream: InputStream,
        name: String,
    ): SourceReadResult {
        val head = readAtMost(stream, PDF_MAGIC.size)
        return if (head.contentEquals(PDF_MAGIC)) {
            readPdf(head, stream, name)
        } else {
            val bytes = head + readAtMost(stream, limits.maxTextBytes + 1 - head.size)
            if (bytes.size > limits.maxTextBytes) {
                SourceReadResult.TooLarge
            } else {
                when (val text = decodeText(bytes)) {
                    is TextDocument.Text -> SourceReadResult.Read(SourceDocument.Text(name, text.text))
                    else -> SourceReadResult.NotSupported
                }
            }
        }
    }

    private fun readPdf(
        head: ByteArray,
        stream: InputStream,
        name: String,
    ): SourceReadResult {
        importDir.mkdirs()
        val file = File(importDir, "${UUID.randomUUID()}.pdf")
        var kept = false
        try {
            val copied =
                file.outputStream().use { out ->
                    out.write(head)
                    head.size + copyAtMost(stream, out, limits.maxPdfBytes + 1 - head.size)
                }
            if (copied > limits.maxPdfBytes) return SourceReadResult.TooLarge
            val count =
                try {
                    pages.pageCount(file)
                } catch (_: SecurityException) {
                    return SourceReadResult.Encrypted
                } catch (_: IOException) {
                    return SourceReadResult.NotSupported
                }
            if (count > limits.maxPdfPages) return SourceReadResult.TooManyPages
            kept = true
            return SourceReadResult.Read(SourceDocument.Pdf(name, file, count))
        } finally {
            if (!kept) file.delete()
        }
    }

    /** Display name (sanitized, shortened) and size as the provider reports them; both untrusted. */
    private fun describe(uri: Uri): Pair<String, Long?> {
        val row =
            runCatching {
                context.contentResolver
                    .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                    ?.use { cursor ->
                        if (!cursor.moveToFirst()) return@use null
                        val name = if (cursor.isNull(0)) null else cursor.getString(0)
                        val size = if (cursor.isNull(1)) null else cursor.getLong(1)
                        name to size
                    }
            }.getOrNull()
        return displayName(row?.first) to row?.second
    }

    private companion object {
        const val CONTENT_SCHEME = "content"
        const val IMPORT_DIR = "import"
        val PDF_MAGIC = "%PDF-".toByteArray(Charsets.US_ASCII)
    }
}

/** The untrusted display name for showing: invisible characters removed, at most 80 characters, never blank. */
internal fun displayName(raw: String?): String =
    raw?.let { UntrustedText.sanitize(it, SourceDocument.MAX_NAME_CHARS).trim() }?.ifEmpty { null } ?: SourceDocument.DEFAULT_NAME

private const val COPY_BUFFER = 8 * 1024

/** Copies until the end of [stream] or [limit] bytes; returns the number copied. */
private fun copyAtMost(
    stream: InputStream,
    out: OutputStream,
    limit: Int,
): Int {
    val buffer = ByteArray(COPY_BUFFER)
    var total = 0
    while (total < limit) {
        val read = stream.read(buffer, 0, minOf(buffer.size, limit - total))
        if (read < 0) break
        out.write(buffer, 0, read)
        total += read
    }
    return total
}
