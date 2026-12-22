package de.vikueb.dlrglernen.ui.importing

import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.annotation.RequiresApi
import de.vikueb.dlrglernen.domain.document.DocumentLimits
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

/** How much PDF text is read at most: pages, characters and time. */
data class PdfTextLimits(
    val maxPages: Int,
    val maxChars: Long,
    val maxMillis: Long,
) {
    companion object {
        /** A big handbook reads in well under a second (San A: 0.3 s); a minute means a document to split. */
        private const val MAX_MILLIS = 60_000L

        fun of(limits: DocumentLimits) = PdfTextLimits(limits.maxPages, limits.maxDocumentChars.toLong(), MAX_MILLIS)
    }
}

/** The text of a PDF, or why it was not read (completely). */
sealed interface PdfText {
    data class Pages(
        val pages: List<String>,
    ) : PdfText

    /** Below Android 15 there is no text extraction. */
    data object Unsupported : PdfText

    data object TooManyPages : PdfText

    data object TooLong : PdfText

    data object TooSlow : PdfText
}

/** Reads the text of a PDF page by page, within [PdfTextLimits]. */
fun interface PdfTextReader {
    fun read(
        file: File,
        limits: PdfTextLimits,
    ): PdfText
}

/**
 * Reads [pageCount] pages with [page], stopping as soon as a limit is exceeded: too many pages before reading any,
 * too much text or time ([now] in milliseconds) after the page that exceeded it.
 */
internal fun readPdfText(
    pageCount: Int,
    limits: PdfTextLimits,
    now: () -> Long,
    page: (Int) -> String,
): PdfText {
    if (pageCount > limits.maxPages) return PdfText.TooManyPages
    val started = now()
    var chars = 0L
    val pages = ArrayList<String>(pageCount)
    for (index in 0 until pageCount) {
        val text = page(index)
        chars += text.length
        if (chars > limits.maxChars) return PdfText.TooLong
        if (now() - started > limits.maxMillis) return PdfText.TooSlow
        pages += text
    }
    return PdfText.Pages(pages)
}

/**
 * Reads PDF text with `PdfRenderer.Page.getTextContents()` (Android 15, API 35); older devices have no text
 * extraction (docs/design/phase8-document-search.md §7: no extra PDF library). Like the page counter, a crash in
 * the renderer's native code cannot be caught.
 */
object RendererPdfTextReader : PdfTextReader {
    override fun read(
        file: File,
        limits: PdfTextLimits,
    ): PdfText = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) PdfText.Unsupported else readPages(file, limits)

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun readPages(
        file: File,
        limits: PdfTextLimits,
    ): PdfText =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                readPdfText(renderer.pageCount, limits, SystemClock::elapsedRealtime) { index ->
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

    /** Reading the PDF's text took longer than [PdfTextLimits.maxMillis]. */
    TOO_SLOW,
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
    private val limits: DocumentLimits = DocumentLimits(),
) : SourceAttacher {
    override suspend fun attach(
        deckId: DeckId,
        document: SourceDocument,
    ): AttachResult =
        suspendRunCatching {
            val pages = withContext(io) { pages(document) }
            pages.fold(
                onSuccess = { documents.add(deckId, newDocument(document, it), limits).toResult() },
                onFailure = { (it as Refused).result },
            )
        }.getOrElse {
            Timber.e(it, "Cannot keep the document")
            AttachResult.FAILED
        }

    /** A document's pages: one without page numbers for text; failing with [Refused] if a PDF cannot be read. */
    private fun pages(document: SourceDocument): Result<List<SourcePage>> =
        when (document) {
            is SourceDocument.Text -> {
                Result.success(listOf(SourcePage(null, null, document.text)))
            }

            is SourceDocument.Pdf -> {
                when (val text = pdfText.read(document.file, PdfTextLimits.of(limits))) {
                    is PdfText.Pages -> {
                        val labels = printedPageLabels(text.pages)
                        Result.success(text.pages.mapIndexed { index, page -> SourcePage(index, labels[index], page) })
                    }

                    PdfText.Unsupported -> {
                        refused(AttachResult.NEEDS_ANDROID_15)
                    }

                    PdfText.TooManyPages -> {
                        refused(AttachResult.TOO_MANY_PAGES)
                    }

                    PdfText.TooLong -> {
                        refused(AttachResult.TOO_LONG)
                    }

                    PdfText.TooSlow -> {
                        refused(AttachResult.TOO_SLOW)
                    }
                }
            }
        }

    private fun newDocument(
        document: SourceDocument,
        pages: List<SourcePage>,
    ) = when (document) {
        is SourceDocument.Text -> NewSourceDocument(document.name, SourceKind.TEXT, null, splitPassages(pages))
        is SourceDocument.Pdf -> NewSourceDocument(document.name, SourceKind.PDF, pages.size, splitPassages(pages, pdf = true))
    }

    private fun refused(result: AttachResult) = Result.failure<List<SourcePage>>(Refused(result))

    /** A PDF that is not stored, and why; not an error. */
    private class Refused(
        val result: AttachResult,
    ) : Exception()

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
