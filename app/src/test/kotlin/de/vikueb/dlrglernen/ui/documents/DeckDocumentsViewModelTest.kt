package de.vikueb.dlrglernen.ui.documents

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.DeckSummary
import de.vikueb.dlrglernen.testing.FakeDeckRepository
import de.vikueb.dlrglernen.testing.FakeSourceDocumentRepository
import de.vikueb.dlrglernen.testing.MainDispatcherRule
import de.vikueb.dlrglernen.ui.decks.DeckDocuments
import de.vikueb.dlrglernen.ui.decks.DeckMessage
import de.vikueb.dlrglernen.ui.generate.SourceProblem
import de.vikueb.dlrglernen.ui.importing.AttachResult
import de.vikueb.dlrglernen.ui.importing.PdfText
import de.vikueb.dlrglernen.ui.importing.SourceDocument
import de.vikueb.dlrglernen.ui.importing.SourceReadResult
import de.vikueb.dlrglernen.ui.importing.StoringSourceAttacher
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import java.io.File

class DeckDocumentsViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val own = DeckId("eigen")
    private val decks = FakeDeckRepository(DeckSummary(own, "Eigenes Deck", "", Deck.Origin.USER, 1, 1))
    private val sourceDocuments = FakeSourceDocumentRepository()
    private var read: SourceReadResult = SourceReadResult.Read(SourceDocument.Text("Skript.md", "Die stabile Seitenlage."))
    private var readGate: CompletableDeferred<Unit>? = null
    private var reads = 0
    private val documents =
        DeckDocuments(
            {
                reads++
                readGate?.await()
                read
            },
            StoringSourceAttacher(sourceDocuments, { _, _ -> PdfText.Unsupported }, Dispatchers.Unconfined),
            sourceDocuments,
        )

    private fun viewModel(deckId: String = own.value) = DeckDocumentsViewModel(deckId, documents, decks)

    private val DeckDocumentsViewModel.content get() = state.value as DeckDocumentsUiState.Content

    @Test
    fun listsTheDecksDocumentsUnderItsTitle() {
        sourceDocuments.put(own, "Teilnehmerunterlage", "Seite eins mit genug Text.")
        sourceDocuments.put(own, "Notizen", "Eigene Notizen mit genug Text.")
        val viewModel = viewModel()
        assertThat(viewModel.content.deckTitle).isEqualTo("Eigenes Deck")
        assertThat(viewModel.content.documents.map { it.name }).containsExactly("Teilnehmerunterlage", "Notizen").inOrder()
        assertThat(viewModel.content.full).isFalse()
    }

    @Test
    fun fiveDocumentsFillTheDeck() {
        repeat(5) { sourceDocuments.put(own, "Teil $it", "Genug Text für eine Unterlage.") }
        assertThat(viewModel().content.full).isTrue()
    }

    @Test
    fun anUnknownOrInvalidDeckIsMissing() {
        assertThat(viewModel("fremd").state.value).isEqualTo(DeckDocumentsUiState.Missing)
        assertThat(viewModel("../x").state.value).isEqualTo(DeckDocumentsUiState.Missing)
    }

    @Test
    fun unreadableDocumentsCanBeRetried() {
        sourceDocuments.failing = true
        val viewModel = viewModel()
        assertThat(viewModel.state.value).isEqualTo(DeckDocumentsUiState.LoadFailed)
        sourceDocuments.failing = false
        viewModel.retry()
        assertThat(viewModel.content.documents).isEmpty()
    }

    @Test
    fun anAddedDocumentIsListedAndConfirmed() {
        val viewModel = viewModel()
        viewModel.add("content://docs/1")
        assertThat(viewModel.content.documents.map { it.name }).containsExactly("Skript.md")
        assertThat((viewModel.content.message as DeckMessage.DocumentAdded).result).isEqualTo(AttachResult.ATTACHED)

        viewModel.messageShown()
        assertThat(viewModel.content.message).isNull()
    }

    @Test
    fun addingShowsProgressAndIgnoresAnotherPickMeanwhile() {
        val viewModel = viewModel()
        readGate = CompletableDeferred()

        viewModel.add("content://docs/1")
        assertThat(viewModel.content.adding).isTrue()
        viewModel.add("content://docs/2")
        readGate?.complete(Unit)

        assertThat(reads).isEqualTo(1)
        assertThat(viewModel.content.adding).isFalse()
        assertThat(viewModel.content.documents).hasSize(1)
    }

    @Test
    fun aDocumentThatCannotBeReadOrKeptIsExplained() {
        val viewModel = viewModel()
        read = SourceReadResult.Encrypted
        viewModel.add("content://docs/1")
        assertThat((viewModel.content.message as DeckMessage.DocumentUnusable).problem).isEqualTo(SourceProblem.ENCRYPTED)

        val copy = File.createTempFile("san-a", ".pdf")
        read = SourceReadResult.Read(SourceDocument.Pdf("San A.pdf", copy, 82))
        viewModel.add("content://docs/2")
        assertThat((viewModel.content.message as DeckMessage.DocumentAdded).result).isEqualTo(AttachResult.NEEDS_ANDROID_15)
        assertThat(copy.exists()).isFalse()
        assertThat(viewModel.content.documents).isEmpty()
    }

    @Test
    fun aRemovedDocumentLeavesTheList() {
        sourceDocuments.put(own, "Teilnehmerunterlage", "Seite eins mit genug Text.")
        sourceDocuments.put(own, "Notizen", "Eigene Notizen mit genug Text.")
        val viewModel = viewModel()

        viewModel.remove(
            viewModel.content.documents
                .first()
                .id,
        )

        assertThat(viewModel.content.documents.map { it.name }).containsExactly("Notizen")
        assertThat(viewModel.content.message).isInstanceOf(DeckMessage.DocumentRemoved::class.java)
    }

    @Test
    fun aFailedRemovalIsExplained() {
        sourceDocuments.put(own, "Notizen", "Eigene Notizen mit genug Text.")
        val viewModel = viewModel()
        sourceDocuments.failing = true

        viewModel.remove(
            viewModel.content.documents
                .single()
                .id,
        )

        assertThat(viewModel.content.message).isInstanceOf(DeckMessage.DocumentRemoveFailed::class.java)
        assertThat(viewModel.content.documents).hasSize(1)
    }
}
