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
    private val attacher = StoringSourceAttacher(documents, { pdfPages }, Dispatchers.Unconfined)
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
    fun failuresAreReportedNotThrown() =
        runTest {
            documents.failing = true
            assertThat(attacher.attach(deck, SourceDocument.Text("x.md", "Text"))).isEqualTo(AttachResult.FAILED)

            documents.failing = false
            val broken = StoringSourceAttacher(documents, { error("damaged") }, Dispatchers.Unconfined)
            assertThat(broken.attach(deck, pdf)).isEqualTo(AttachResult.FAILED)
        }
}
