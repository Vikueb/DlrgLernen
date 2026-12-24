package de.vikueb.dlrglernen.ui.incoming

import android.content.Context
import androidx.core.net.toUri
import de.vikueb.dlrglernen.ui.importing.CONTENT_SCHEME
import de.vikueb.dlrglernen.ui.importing.PDF_MAGIC
import de.vikueb.dlrglernen.ui.importing.readAtMost
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

/** What a received file is, decided by its first bytes. */
enum class IncomingKind { DECK_FILE, DOCUMENT, UNSUPPORTED, UNREADABLE }

/** Tells deck files from documents; the readers of the import and the generation check everything else. */
fun interface IncomingFileClassifier {
    /** [uri] is untrusted: only `content://` is opened. Never throws except for cancellation. */
    suspend fun classify(uri: String): IncomingKind
}

/** Bytes looked at: enough for a PDF header or the start of a JSON object after a BOM and blanks. */
private const val HEAD_BYTES = 1024
private val BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())

/**
 * Reads at most [HEAD_BYTES] through the content resolver on [io]: `%PDF-` is a document; NUL bytes or nothing are not
 * supported; a `{` as the first character after a BOM and blanks is a deck file; other text is a document.
 */
class ContentIncomingFileClassifier(
    private val context: Context,
    private val io: CoroutineDispatcher,
) : IncomingFileClassifier {
    override suspend fun classify(uri: String): IncomingKind =
        withContext(io) {
            val parsed = uri.toUri()
            if (parsed.scheme != CONTENT_SCHEME) return@withContext IncomingKind.UNREADABLE
            val head =
                try {
                    context.contentResolver.openInputStream(parsed)?.use { readAtMost(it, HEAD_BYTES) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Revoked permission, deleted file, failing provider.
                    null
                } ?: return@withContext IncomingKind.UNREADABLE
            kindOf(head)
        }

    private fun kindOf(head: ByteArray): IncomingKind {
        val text = if (head.take(BOM.size) == BOM.toList()) head.copyOfRange(BOM.size, head.size) else head
        return when {
            head.take(PDF_MAGIC.size) == PDF_MAGIC.toList() -> IncomingKind.DOCUMENT
            text.isEmpty() || head.any { it == 0.toByte() } -> IncomingKind.UNSUPPORTED
            text.firstOrNull { it.toInt().toChar() !in " \t\r\n" } == '{'.code.toByte() -> IncomingKind.DECK_FILE
            else -> IncomingKind.DOCUMENT
        }
    }
}
