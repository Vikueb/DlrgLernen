package de.vikueb.dlrglernen.ui.importing

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.document.SourceKind
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.testing.FakeSourceDocumentRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.File

class StoringSourceAttacherTest {
    private val documents = FakeSourceDocumentRepository()
    private val deck = DeckId("eigen")
    private var pdfPages: List<String>? = listOf("Deckblatt", "Sanitätsausbildung A\n2\nDie stabile Seitenlage.", "3\nDer Guedeltubus.")
    private val attacher =
        StoringSourceAttacher(documents, { _, _ -> pdfPages?.let(PdfText::Pages) ?: PdfText.Unsupported }, Dispatchers.Unconfined)
    private val pdf = SourceDocument.Pdf("San A.pdf", File("unused.pdf"), 3)

    @Test
    fun aTextIsStoredAsPassagesWithoutPages() =
        runTest {
            val result = attacher.attach(deck, SourceDocument.Text("Notizen.md", "Absatz eins.\n\nAbsatz zwei."))

            assertThat(result).isEqualTo(AttachResult.ATTACHED)
            val (info, passages) =
                documents.documents.value
                    .getValue(deck)
                    .single()
            assertThat(info.name).isEqualTo("Notizen.md")
            assertThat(info.kind).isEqualTo(SourceKind.TEXT)
            assertThat(passages.single().pageIndex).isNull()
        }

    @Test
    fun aPdfIsStoredWithItsPagesAndPrintedPageNumbers() =
        runTest {
            assertThat(attacher.attach(deck, pdf)).isEqualTo(AttachResult.ATTACHED)

            val (info, passages) =
                documents.documents.value
                    .getValue(deck)
                    .single()
            assertThat(info.kind).isEqualTo(SourceKind.PDF)
            assertThat(info.pageCount).isEqualTo(3)
            assertThat(passages.map { it.pageIndex to it.pageLabel }).containsExactly(0 to null, 1 to "2", 2 to "3").inOrder()
        }

    @Test
    fun withoutPdfTextBelowAndroid15NothingIsStored() =
        runTest {
            pdfPages = null

            assertThat(attacher.attach(deck, pdf)).isEqualTo(AttachResult.NEEDS_ANDROID_15)
            assertThat(documents.documents.value).isEmpty()
        }

    @Test
    fun aScanWithoutTextIsRejected() =
        runTest {
            pdfPages = listOf("", " ", "")

            assertThat(attacher.attach(deck, pdf)).isEqualTo(AttachResult.NO_TEXT)
        }

    @Test
    fun theLimitsOfTheDeckAreReported() =
        runTest {
            repeat(5) { attacher.attach(deck, SourceDocument.Text("Teil $it.md", "Ein Text über die Seitenlage.")) }

            assertThat(attacher.attach(deck, SourceDocument.Text("Teil 6.md", "Noch ein Text."))).isEqualTo(AttachResult.TOO_MANY_DOCUMENTS)
        }

    @Test
    fun keepingTheSameDocumentTwiceKeepsItOnce() =
        runTest {
            attacher.attach(deck, pdf)
            assertThat(attacher.attach(deck, pdf)).isEqualTo(AttachResult.ATTACHED)

            assertThat(documents.documents.value.getValue(deck)).hasSize(1)
        }

    @Test
    fun failuresAreReportedNotThrown() =
        runTest {
            documents.failing = true
            assertThat(attacher.attach(deck, SourceDocument.Text("x.md", "Text"))).isEqualTo(AttachResult.FAILED)

            documents.failing = false
            val broken = StoringSourceAttacher(documents, { _, _ -> error("damaged") }, Dispatchers.Unconfined)
            assertThat(broken.attach(deck, pdf)).isEqualTo(AttachResult.FAILED)
        }

    @Test
    fun aPdfOverTheLimitsIsReportedFromTheReader() =
        runTest {
            fun attacherReading(text: PdfText) = StoringSourceAttacher(documents, { _, _ -> text }, Dispatchers.Unconfined)

            assertThat(attacherReading(PdfText.TooLong).attach(deck, pdf)).isEqualTo(AttachResult.TOO_LONG)
            assertThat(attacherReading(PdfText.TooManyPages).attach(deck, pdf)).isEqualTo(AttachResult.TOO_MANY_PAGES)
            assertThat(attacherReading(PdfText.TooSlow).attach(deck, pdf)).isEqualTo(AttachResult.TOO_SLOW)
            assertThat(documents.documents.value).isEmpty()
        }

    @Test
    fun theReaderGetsTheDocumentLimits() =
        runTest {
            var limits: PdfTextLimits? = null
            val reader =
                PdfTextReader { _, given ->
                    limits = given
                    PdfText.TooLong
                }
            StoringSourceAttacher(documents, reader, Dispatchers.Unconfined).attach(deck, pdf)

            assertThat(limits).isEqualTo(PdfTextLimits(maxPages = 150, maxChars = 1L shl 20, maxMillis = 60_000))
        }

    @Test
    fun readingStopsAtTheFirstLimitReached() {
        val read = mutableListOf<Int>()

        fun page(index: Int) = "x".repeat(400).also { read += index }
        val limits = PdfTextLimits(maxPages = 10, maxChars = 1_000, maxMillis = 1_000)

        assertThat(readPdfText(11, limits, { 0L }, ::page)).isEqualTo(PdfText.TooManyPages)
        assertThat(read).isEmpty()

        assertThat(readPdfText(10, limits, { 0L }, ::page)).isEqualTo(PdfText.TooLong)
        assertThat(read).containsExactly(0, 1, 2).inOrder()

        read.clear()
        var now = 0L
        assertThat(
            readPdfText(2, limits.copy(maxChars = 10_000), { now }, {
                now += 600
                page(it)
            }),
        ).isEqualTo(PdfText.TooSlow)
        assertThat(read).containsExactly(0, 1).inOrder()

        assertThat(readPdfText(2, limits.copy(maxChars = 10_000), { 0L }, { "Seite $it" }))
            .isEqualTo(PdfText.Pages(listOf("Seite 0", "Seite 1")))
    }
}
