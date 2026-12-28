package de.vikueb.dlrglernen.ui.incoming

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.document.SourceKind
import de.vikueb.dlrglernen.domain.generation.JobSummary
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.DeckSummary
import de.vikueb.dlrglernen.testing.FakeDeckRepository
import de.vikueb.dlrglernen.testing.FakeGenerationJobStore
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import java.io.IOException

class IncomingFileViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val uri = "content://files.example/document/7"
    private var kind = IncomingKind.DOCUMENT
    private val classified = mutableListOf<String>()
    private val classifier =
        IncomingFileClassifier {
            classified += it
            kind
        }
    private var job: JobSummary? = null
    private var jobsUnreadable = false
    private val discarded = mutableListOf<Unit>()
    private var discardFails = false
    private val jobs =
        object : FakeGenerationJobStore() {
            override fun observe(): Flow<JobSummary?> =
                if (jobsUnreadable) flow { throw IOException("locked") } else flowOf(job)

            override suspend fun discard() {
                if (discardFails) throw IOException("disk")
                discarded += Unit
                job = null
            }
        }
    private val decks =
        FakeDeckRepository(
            DeckSummary(DeckId("san-a"), "San A", "", Deck.Origin.BUNDLED, 1, 434),
            DeckSummary(DeckId("eigen"), "Eigenes", "", Deck.Origin.USER, 1, 3),
        )
    private val sourceDocuments = FakeSourceDocumentRepository()
    private var read: SourceReadResult = SourceReadResult.Read(SourceDocument.Text("Skript.md", "Die stabile Seitenlage."))
    private val reads = mutableListOf<String>()
    private val documents =
        DeckDocuments(
            {
                reads += it
                read
            },
            StoringSourceAttacher(sourceDocuments, { _, _ -> PdfText.Unsupported }, Dispatchers.Unconfined),
            sourceDocuments,
        )
    private val saved = SavedStateHandle()

    private fun viewModel() = IncomingFileViewModel(saved, classifier, jobs, decks, documents)

    @Test
    fun nothingHappensWithoutAFile() {
        val viewModel = viewModel()
        viewModel.receive(IncomingIntent.None)
        assertThat(viewModel.state.value).isNull()
    }

    @Test
    fun aRejectedIntentSaysTheFileCannotBeOpened() {
        val viewModel = viewModel()
        viewModel.receive(IncomingIntent.Rejected)
        assertThat(viewModel.state.value).isEqualTo(IncomingUiState.Problem(IncomingProblem.NOT_SUPPORTED))
        assertThat(classified).isEmpty()
    }

    @Test
    fun aDeckFileOpensTheImport() {
        kind = IncomingKind.DECK_FILE
        val viewModel = viewModel()
        viewModel.receive(IncomingIntent.File(uri))
        assertThat(viewModel.state.value).isEqualTo(IncomingUiState.OpenDeckFile(uri))

        viewModel.dismiss()
        assertThat(viewModel.state.value).isNull()
    }

    @Test
    fun aDocumentAsksWhatToDo() {
        val viewModel = viewModel()
        viewModel.receive(IncomingIntent.File(uri))
        assertThat(viewModel.state.value).isEqualTo(IncomingUiState.ChooseAction(uri, PendingJob.None))
        assertThat(reads).isEmpty()
    }

    @Test
    fun anInterruptedGenerationIsDescribedSoItIsNotReplacedUnasked() {
        job = JobSummary("San A", 2, 5, 12)
        val viewModel = viewModel()
        viewModel.receive(IncomingIntent.File(uri))
        assertThat(viewModel.state.value).isEqualTo(IncomingUiState.ChooseAction(uri, PendingJob.Interrupted(job!!)))
    }

    @Test
    fun anUnreadableJobStoreCountsAsAnUnknownJob() {
        jobsUnreadable = true
        val viewModel = viewModel()
        viewModel.receive(IncomingIntent.File(uri))
        assertThat(viewModel.state.value).isEqualTo(IncomingUiState.ChooseAction(uri, PendingJob.Unknown))
    }

    @Test
    fun resumingOpensTheInterruptedGenerationWithoutTheFile() {
        job = JobSummary("San A", 2, 5, 12)
        val viewModel = viewModel()
        viewModel.receive(IncomingIntent.File(uri))
        viewModel.resumeJob()
        assertThat(viewModel.state.value).isEqualTo(IncomingUiState.OpenResume)
        assertThat(discarded).isEmpty()
    }

    @Test
    fun discardingAsksFirstThenOpensTheGenerationWithTheFile() {
        job = JobSummary("San A", 2, 5, 12)
        val viewModel = viewModel()
        viewModel.receive(IncomingIntent.File(uri))

        viewModel.askDiscard()
        assertThat(viewModel.state.value).isEqualTo(IncomingUiState.ConfirmDiscard)
        assertThat(discarded).isEmpty()

        viewModel.cancelDiscard()
        assertThat(viewModel.state.value).isEqualTo(IncomingUiState.ChooseAction(uri, PendingJob.Interrupted(job!!)))

        viewModel.askDiscard()
        viewModel.discardAndCreate()
        assertThat(discarded).hasSize(1)
        assertThat(viewModel.state.value).isEqualTo(IncomingUiState.OpenGenerate(uri))
    }

    @Test
    fun aFailedDiscardOpensNothing() {
        job = JobSummary("San A", 2, 5, 12)
        discardFails = true
        val viewModel = viewModel()
        viewModel.receive(IncomingIntent.File(uri))
        viewModel.askDiscard()
        viewModel.discardAndCreate()
        assertThat(viewModel.state.value).isEqualTo(IncomingUiState.Problem(IncomingProblem.DISCARD_FAILED))
    }

    @Test
    fun theDiscardQuestionSurvivesTheProcess() {
        job = JobSummary("San A", 2, 5, 12)
        val first = viewModel()
        first.receive(IncomingIntent.File(uri))
        first.askDiscard()

        val restored = viewModel()
        assertThat(restored.state.value).isEqualTo(IncomingUiState.ConfirmDiscard)
        assertThat(discarded).isEmpty()
    }

    @Test
    fun afterDiscardingTheProcessMayDieBeforeTheGenerationOpens() {
        job = JobSummary("San A", 2, 5, 12)
        val first = viewModel()
        first.receive(IncomingIntent.File(uri))
        first.askDiscard()
        first.discardAndCreate()

        // The root had not navigated yet: the restored view model opens the generation with the file, once.
        val restored = viewModel()
        assertThat(restored.state.value).isEqualTo(IncomingUiState.OpenGenerate(uri))
        restored.dismiss()
        assertThat(viewModel().state.value).isNull()
        assertThat(discarded).hasSize(1)
    }

    @Test
    fun unsupportedAndUnreadableFilesAreExplained() {
        kind = IncomingKind.UNSUPPORTED
        val viewModel = viewModel()
        viewModel.receive(IncomingIntent.File(uri))
        assertThat(viewModel.state.value).isEqualTo(IncomingUiState.Problem(IncomingProblem.NOT_SUPPORTED))

        kind = IncomingKind.UNREADABLE
        viewModel.receive(IncomingIntent.File(uri))
        assertThat(viewModel.state.value).isEqualTo(IncomingUiState.Problem(IncomingProblem.UNREADABLE))
    }

    @Test
    fun aDocumentIsAddedToTheChosenDeckWithTheExistingFlow() {
        val viewModel = viewModel()
        viewModel.receive(IncomingIntent.File(uri))
        viewModel.chooseDeck()
        assertThat(viewModel.state.value)
            .isEqualTo(IncomingUiState.ChooseDeck(listOf(IncomingDeck(DeckId("san-a"), "San A"), IncomingDeck(DeckId("eigen"), "Eigenes"))))

        viewModel.attach(DeckId("eigen"))

        assertThat(reads).containsExactly(uri)
        val added = (viewModel.state.value as IncomingUiState.Done).message as DeckMessage.DocumentAdded
        assertThat(added.result).isEqualTo(AttachResult.ATTACHED)
        assertThat(
            sourceDocuments.documents.value[DeckId("eigen")]!!
                .single()
                .first.kind,
        ).isEqualTo(SourceKind.TEXT)
    }

    @Test
    fun anUnusableDocumentIsReportedWithTheDeckListsText() {
        read = SourceReadResult.TooLarge
        val viewModel = viewModel()
        viewModel.receive(IncomingIntent.File(uri))
        viewModel.chooseDeck()
        viewModel.attach(DeckId("eigen"))
        val unusable = (viewModel.state.value as IncomingUiState.Done).message as DeckMessage.DocumentUnusable
        assertThat(unusable.problem).isEqualTo(SourceProblem.TOO_LARGE)
    }

    @Test
    fun aNewFileReplacesAnOpenQuestion() {
        val viewModel = viewModel()
        viewModel.receive(IncomingIntent.File(uri))
        kind = IncomingKind.DECK_FILE
        viewModel.receive(IncomingIntent.File("content://files.example/deck/2"))
        assertThat(viewModel.state.value).isEqualTo(IncomingUiState.OpenDeckFile("content://files.example/deck/2"))
    }

    @Test
    fun theQuestionSurvivesTheProcess() {
        viewModel().receive(IncomingIntent.File(uri))

        val restored = viewModel()
        assertThat(restored.state.value).isEqualTo(IncomingUiState.ChooseAction(uri, PendingJob.None))

        restored.chooseDeck()
        assertThat(viewModel().state.value).isInstanceOf(IncomingUiState.ChooseDeck::class.java)

        viewModel().dismiss()
        assertThat(viewModel().state.value).isNull()
    }
}
