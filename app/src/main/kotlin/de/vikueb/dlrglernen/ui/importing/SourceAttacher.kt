package de.vikueb.dlrglernen.ui.importing

import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.annotation.RequiresApi
import de.vikueb.dlrglernen.domain.document.DocumentRejection
import de.vikueb.dlrglernen.domain.document.NewSourceDocument
import de.vikueb.dlrglernen.domain.document.SourceKind
import de.vikueb.dlrglernen.domain.document.SourcePage
import de.vikueb.dlrglernen.domain.document.printedPageLabels
import de.vikueb.dlrglernen.domain.document.splitPassages
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.repository.SourceDocumentRepository
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File

/** Reads the text of a PDF page by page; null where the platform cannot (below Android 15). */
fun interface PdfTextReader {
    fun pages(file: File): List<String>?
}

/**
 * Reads PDF text with `PdfRenderer.Page.getTextContents()` (Android 15, API 35); older devices have no text
 * extraction (docs/design/phase8-document-search.md §7: no extra PDF library). Like the page counter, a crash in
 * the renderer's native code cannot be caught.
 */
object RendererPdfTextReader : PdfTextReader {
    override fun pages(file: File): List<String>? =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) null else readPages(file)

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun readPages(file: File): List<String> =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                (0 until renderer.pageCount).map { index ->
                    renderer.openPage(index).use { page -> page.textContents.joinToString("\n") { it.text } }
                }
            }
        }
}

/** What became of a document that was to be kept for the chat of a deck. */
enum class AttachResult {
    ATTACHED,

    /** A PDF on a device below Android 15, which cannot read PDF text. */
    NEEDS_ANDROID_15,

    /** No text layer (a scan). */
    NO_TEXT,
    TOO_LONG,
    TOO_MANY_PAGES,
    TOO_MANY_DOCUMENTS,
    DECK_FULL,
    FAILED,
}

/** Keeps a document's text as a searchable "Unterlage" of a deck. */
fun interface SourceAttacher {
    /** Never throws except for cancellation. */
    suspend fun attach(
        deckId: DeckId,
        document: SourceDocument,
    ): AttachResult
}

/**
 * Splits the document into passages on [io] (a PDF page by page, with its printed page numbers) and stores them;
 * a PDF must still have its private copy.
 */
class StoringSourceAttacher(
    private val documents: SourceDocumentRepository,
    private val pdfText: PdfTextReader,
    private val io: CoroutineDispatcher,
) : SourceAttacher {
    override suspend fun attach(
        deckId: DeckId,
        document: SourceDocument,
    ): AttachResult =
        suspendRunCatching {
            val source = withContext(io) { newDocument(document) } ?: return AttachResult.NEEDS_ANDROID_15
            documents.add(deckId, source).toResult()
        }.getOrElse {
            Timber.e(it, "Cannot keep the document")
            AttachResult.FAILED
        }

    private fun newDocument(document: SourceDocument): NewSourceDocument? =
        when (document) {
            is SourceDocument.Text -> {
                NewSourceDocument(document.name, SourceKind.TEXT, null, splitPassages(listOf(SourcePage(null, null, document.text))))
            }

            is SourceDocument.Pdf -> {
                val pages = pdfText.pages(document.file) ?: return null
                val labels = printedPageLabels(pages)
                val passages = splitPassages(pages.mapIndexed { index, text -> SourcePage(index, labels[index], text) }, pdf = true)
                NewSourceDocument(document.name, SourceKind.PDF, pages.size, passages)
            }
        }

    private fun DocumentRejection?.toResult() =
        when (this) {
            null -> AttachResult.ATTACHED
            DocumentRejection.NO_TEXT -> AttachResult.NO_TEXT
            DocumentRejection.TOO_LONG -> AttachResult.TOO_LONG
            DocumentRejection.TOO_MANY_PAGES -> AttachResult.TOO_MANY_PAGES
            DocumentRejection.TOO_MANY_DOCUMENTS -> AttachResult.TOO_MANY_DOCUMENTS
            DocumentRejection.DECK_FULL -> AttachResult.DECK_FULL
        }
}
