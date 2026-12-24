package de.vikueb.dlrglernen.ui.importing

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import dagger.Lazy
import de.vikueb.dlrglernen.data.bundled.BundledDeckSync
import de.vikueb.dlrglernen.domain.bundled.BundledDeckFile
import de.vikueb.dlrglernen.domain.bundled.SyncBundledDecks
import de.vikueb.dlrglernen.domain.format.DeckFormat
import de.vikueb.dlrglernen.domain.importing.ImportTarget
import de.vikueb.dlrglernen.domain.merge.ImportStrategy
import de.vikueb.dlrglernen.domain.merge.MergeSummary
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.domain.model.ValidationCode
import de.vikueb.dlrglernen.testing.FakeDeckRepository
import de.vikueb.dlrglernen.testing.MainDispatcherRule
import de.vikueb.dlrglernen.testing.card
import de.vikueb.dlrglernen.ui.decks.DeckMessage
import de.vikueb.dlrglernen.ui.decks.DeckMessages
import io.mockk.every
import io.mockk.spyk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class ImportViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val decks = FakeDeckRepository()
    private val messages = DeckMessages()
    private val files = mutableMapOf<String, TextDocument>()
    private val reads = mutableListOf<String>()
    private val reader =
        DocumentReader { uri, _ ->
            reads += uri
            files.getValue(uri)
        }

    private suspend fun TestScope.viewModel(
        uri: String = FILE,
        assets: List<BundledDeckFile> = emptyList(),
        startSync: Boolean = true,
        format: DeckFormat = DeckFormat(),
        afterSync: () -> Unit = {},
    ): Pair<ImportViewModel, BundledDeckSync> {
        val sync = BundledDeckSync(Lazy { SyncBundledDecks({ assets }, decks, failOnInvalidFile = true) }, backgroundScope)
        if (startSync) {
            sync.start()
            sync.state.first { it != BundledDeckSync.State.Running }
            afterSync()
        }
        return ImportViewModel(uri, reader, decks, sync, messages, format, main.dispatcher) to sync
    }

    private fun file(
        json: String,
        uri: String = FILE,
    ) {
        files[uri] = TextDocument.Text(json)
    }

    @Test
    fun aFreeIdIsImportedAsAUserDeckWithTheChosenCategory() =
        runTest {
            file(deckJson("eigen", "Eigenes Deck", category = "einsatz", cards = listOf(QA_1, MC_2)))
            val (viewModel) = viewModel()
            viewModel.state.test {
                val preview = awaitItem() as ImportUiState.Preview
                assertThat(preview.target).isEqualTo(ImportTarget.New)
                assertThat(preview.category).isEqualTo(DeckCategory.EINSATZ)
                assertThat(preview.stats).isEqualTo(DeckStats(cards = 2, multipleChoice = 1, flagged = 0, byAi = 1))

                viewModel.selectCategory(DeckCategory.SCHWIMMEN)
                skipItems(1)
                viewModel.confirm()
                assertThat(expectMostRecentItem()).isEqualTo(ImportUiState.Done)
            }
            val saved = decks.decks.getValue(DeckId("eigen"))
            assertThat(saved.origin).isEqualTo(Deck.Origin.USER)
            assertThat(saved.category).isEqualTo(DeckCategory.SCHWIMMEN)
            assertThat(saved.cards).hasSize(2)
            assertThat((messages.message.value as DeckMessage.Imported).title).isEqualTo("Eigenes Deck")
        }

    @Test
    fun aNewDeckKeepsThePassPercentOfItsFile() =
        runTest {
            file(deckJson("eigen", "Eigenes Deck", passPercent = 70))
            val (viewModel) = viewModel()
            viewModel.state.test {
                assertThat(awaitItem()).isInstanceOf(ImportUiState.Preview::class.java)
                viewModel.confirm()
                assertThat(expectMostRecentItem()).isEqualTo(ImportUiState.Done)
            }
            assertThat(decks.decks.getValue(DeckId("eigen")).passPercent).isEqualTo(70)
        }

    @Test
    fun readingProblemsAreShownAsTheirState() =
        runTest {
            files[FILE] = TextDocument.TooLarge
            files["b"] = TextDocument.NotText
            files["c"] = TextDocument.Unreadable
            val (viewModel) = viewModel()
            assertThat(viewModel.state.value).isEqualTo(ImportUiState.TooLarge)
            viewModel.load("b")
            assertThat(viewModel.state.value).isEqualTo(ImportUiState.NotText)
            viewModel.load("c")
            assertThat(viewModel.state.value).isEqualTo(ImportUiState.Unreadable)
            assertThat(reads).containsExactly(FILE, "b", "c").inOrder()
        }

    @Test
    fun anInvalidFileListsItsErrors() =
        runTest {
            file("""{ "formatVersion": 1, "deck": { "id": "x", "title": " ", "version": 1 }, "cards": [] }""")
            val (viewModel) = viewModel()
            val invalid = viewModel.state.value as ImportUiState.Invalid
            assertThat(invalid.errors.map { it.path to it.code }).containsExactly("$.deck.title" to ValidationCode.BLANK)
            assertThat(invalid.atLimit).isFalse()
        }

    @Test
    fun waitsForTheBundledDeckSyncBeforeCheckingIds() =
        runTest {
            file(deckJson("san-a", "San A"))
            val (viewModel, sync) = viewModel(assets = listOf(BundledDeckFile("san-a.json", deckJson("san-a", "San A"))), startSync = false)
            assertThat(viewModel.state.value).isEqualTo(ImportUiState.Reading)

            sync.start()
            sync.state.first { it != BundledDeckSync.State.Running }

            val preview = viewModel.state.first { it != ImportUiState.Reading } as ImportUiState.Preview
            assertThat(preview.target).isInstanceOf(ImportTarget.Copy::class.java)
        }

    @Test
    fun aShippedDeckThatIsNotInstalledStillOnlyGetsACopy() =
        runTest {
            file(deckJson("san-a", "San A"))
            // Shipped but not stored, e.g. its installation failed.
            val notInstalled = {
                decks.decks.clear()
                decks.summaries.value = emptyList()
            }
            val (viewModel) =
                viewModel(
                    assets = listOf(BundledDeckFile("san-a.json", deckJson("san-a", "San A"))),
                    afterSync = notInstalled,
                )

            val preview = viewModel.state.value as ImportUiState.Preview
            assertThat(preview.target).isEqualTo(ImportTarget.Copy(DeckId("san-a-kopie"), "San A"))
        }

    @Test
    fun aFailedBundledSyncRefusesTheImport() =
        runTest {
            file(deckJson("san-a", "San A"))
            val (viewModel, sync) = viewModel(assets = listOf(BundledDeckFile("kaputt.json", "{")))
            assertThat(sync.state.value).isInstanceOf(BundledDeckSync.State.Failed::class.java)

            assertThat(viewModel.state.value).isEqualTo(ImportUiState.BundledUnavailable)
            assertThat(decks.decks).isEmpty()
        }

    @Test
    fun anUnexpectedDecodingFailureIsShownAsUnreadable() =
        runTest {
            file(deckJson("eigen", "Eigenes Deck"))
            val format = spyk(DeckFormat()) { every { decode(any()) } throws IllegalStateException("parser bug") }
            val (viewModel) = viewModel(format = format)
            assertThat(viewModel.state.value).isEqualTo(ImportUiState.Unreadable)
        }

    @Test
    fun aBundledIdIsImportedAsACopyLeavingTheBundledDeckUnchanged() =
        runTest {
            file(deckJson("san-a", "San A", cards = listOf(QA_1)))
            // Added from the catalog before (bundled decks are no longer installed by the sync, F.20).
            val bundled = Deck(DeckId("san-a"), "San A", "", 1, Deck.Origin.BUNDLED, listOf(card("x")))
            decks.store(bundled)
            val (viewModel) = viewModel(assets = listOf(BundledDeckFile("san-a.json", deckJson("san-a", "San A", cards = listOf(MC_2)))))

            val preview = viewModel.state.first { it is ImportUiState.Preview } as ImportUiState.Preview
            assertThat(preview.target).isEqualTo(ImportTarget.Copy(DeckId("san-a-kopie"), "San A (Kopie)"))
            viewModel.confirm()

            assertThat(viewModel.state.value).isEqualTo(ImportUiState.Done)
            assertThat(decks.decks.getValue(DeckId("san-a"))).isEqualTo(bundled)
            val copy = decks.decks.getValue(DeckId("san-a-kopie"))
            assertThat(copy.origin).isEqualTo(Deck.Origin.USER)
            assertThat(copy.title).isEqualTo("San A (Kopie)")
        }

    @Test
    fun aBundledIdStaysReservedWhileTheBundledDeckIsNotAdded() =
        runTest {
            file(deckJson("san-a", "San A", cards = listOf(QA_1)))
            val (viewModel) = viewModel(assets = listOf(BundledDeckFile("san-a.json", deckJson("san-a", "San A", cards = listOf(MC_2)))))

            val preview = viewModel.state.first { it is ImportUiState.Preview } as ImportUiState.Preview
            assertThat(preview.target).isEqualTo(ImportTarget.Copy(DeckId("san-a-kopie"), "San A"))
            assertThat(decks.decks).doesNotContainKey(DeckId("san-a"))
        }

    @Test
    fun aUserDeckCollisionOffersThreeOptionsWithTheirSummariesAndNoPreselection() =
        runTest {
            storeOwnDeck()
            file(deckJson("eigen", "Neuer Titel", version = 3, cards = listOf(QA_1_CHANGED, MC_2, QA_4)))
            val (viewModel) = viewModel()
            val preview = viewModel.state.value as ImportUiState.Preview
            assertThat(preview.category).isEqualTo(DeckCategory.EINSATZ)

            viewModel.confirm()

            val merging = viewModel.state.value as ImportUiState.Merging
            assertThat(merging.selected).isNull()
            assertThat(merging.stored).isEqualTo(StoredDeckInfo("Eigenes Deck", activeCards = 2, version = 2))
            assertThat(merging.options.map { it.strategy })
                .containsExactly(ImportStrategy.EXTEND, ImportStrategy.UPDATE, ImportStrategy.REPLACE)
                .inOrder()
            val summaries = merging.options.associate { it.strategy to it.summary }
            // Stored: 1 (changed in the file), 3 (missing from the file), 5 (archived, missing too).
            assertThat(
                summaries[ImportStrategy.EXTEND],
            ).isEqualTo(MergeSummary(added = 2, updated = 0, unchanged = 2, archived = 0, removed = 0))
            assertThat(
                summaries[ImportStrategy.UPDATE],
            ).isEqualTo(MergeSummary(added = 2, updated = 1, unchanged = 0, archived = 1, removed = 0))
            assertThat(
                summaries[ImportStrategy.REPLACE],
            ).isEqualTo(MergeSummary(added = 3, updated = 0, unchanged = 0, archived = 0, removed = 3))
        }

    @Test
    fun extendKeepsTheTitleAndVersionUpdateTakesThemFromTheFile() =
        runTest {
            storeOwnDeck()
            file(deckJson("eigen", "Neuer Titel", version = 3, cards = listOf(QA_1_CHANGED, MC_2, QA_4)))
            val (extendVm) = viewModel()
            extendVm.selectCategory(DeckCategory.SCHWIMMEN)
            extendVm.confirm()
            extendVm.selectStrategy(ImportStrategy.EXTEND)
            extendVm.merge()
            assertThat(extendVm.state.value).isEqualTo(ImportUiState.Done)
            assertThat(decks.decks.getValue(OWN).title).isEqualTo("Eigenes Deck")
            assertThat(decks.decks.getValue(OWN).version).isEqualTo(2)
            // "Erweitern" promises to leave the deck as it is, the category included.
            assertThat(decks.decks.getValue(OWN).category).isEqualTo(DeckCategory.EINSATZ)
            assertThat((messages.message.value as DeckMessage.Updated).title).isEqualTo("Eigenes Deck")

            val (updateVm) = viewModel()
            updateVm.confirm()
            updateVm.selectStrategy(ImportStrategy.UPDATE)
            updateVm.merge()
            assertThat(decks.decks.getValue(OWN).title).isEqualTo("Neuer Titel")
            assertThat(decks.decks.getValue(OWN).version).isEqualTo(3)
            assertThat(decks.decks.getValue(OWN).category).isEqualTo(DeckCategory.EINSATZ)
        }

    @Test
    fun anOptionWithoutChangesFinishesWithoutWriting() =
        runTest {
            storeOwnDeck()
            file(deckJson("eigen", "Eigenes Deck", version = 2, cards = listOf(QA_1, QA_3)))
            val (viewModel) = viewModel()
            viewModel.confirm()
            val merging = viewModel.state.value as ImportUiState.Merging
            assertThat(merging.options.single { it.strategy == ImportStrategy.EXTEND }.changes).isFalse()

            viewModel.merge()
            assertThat(viewModel.state.value).isInstanceOf(ImportUiState.Merging::class.java)
            viewModel.selectStrategy(ImportStrategy.EXTEND)
            viewModel.merge()

            assertThat(viewModel.state.value).isEqualTo(ImportUiState.Done)
            assertThat(decks.merges).isEmpty()
            assertThat(messages.message.value).isNull()
        }

    @Test
    fun aDeckDeletedMeanwhileIsCreatedAgain() =
        runTest {
            storeOwnDeck()
            file(deckJson("eigen", "Neuer Titel", version = 3, cards = listOf(QA_4)))
            val (viewModel) = viewModel()
            viewModel.confirm()
            viewModel.selectStrategy(ImportStrategy.REPLACE)
            decks.decks.remove(OWN)

            viewModel.merge()

            assertThat(viewModel.state.value).isEqualTo(ImportUiState.Done)
            assertThat(
                decks.decks
                    .getValue(OWN)
                    .cards
                    .map { it.question },
            ).containsExactly("Frage 4?")
        }

    @Test
    fun aMergeNeverWritesIntoABundledDeck() =
        runTest {
            storeOwnDeck()
            file(deckJson("eigen", "Neuer Titel", version = 3, cards = listOf(QA_4)))
            val (viewModel) = viewModel()
            viewModel.confirm()
            viewModel.selectStrategy(ImportStrategy.REPLACE)
            val bundled = decks.decks.getValue(OWN).copy(origin = Deck.Origin.BUNDLED)
            decks.store(bundled)

            viewModel.merge()

            assertThat((viewModel.state.value as ImportUiState.Merging).save).isEqualTo(SaveState.FAILED)
            assertThat(decks.decks.getValue(OWN)).isEqualTo(bundled)
        }

    @Test
    fun backFromTheMergeStepReturnsToThePreview() =
        runTest {
            storeOwnDeck()
            file(deckJson("eigen", "Neuer Titel"))
            val (viewModel) = viewModel()
            val preview = viewModel.state.value
            viewModel.confirm()
            viewModel.backToPreview()
            assertThat(viewModel.state.value).isEqualTo(preview)
        }

    @Test
    fun aFailedSaveKeepsThePreviewAndCanBeRetried() =
        runTest {
            file(deckJson("eigen", "Eigenes Deck"))
            val (viewModel) = viewModel()
            decks.failingWrites = true
            val gate = CompletableDeferred<Unit>()
            decks.writeGate = gate

            viewModel.confirm()
            assertThat((viewModel.state.value as ImportUiState.Preview).save).isEqualTo(SaveState.SAVING)
            viewModel.confirm()
            gate.complete(Unit)
            assertThat((viewModel.state.value as ImportUiState.Preview).save).isEqualTo(SaveState.FAILED)
            assertThat(decks.decks).isEmpty()

            decks.failingWrites = false
            viewModel.confirm()
            assertThat(viewModel.state.value).isEqualTo(ImportUiState.Done)
        }

    private fun storeOwnDeck() =
        decks.store(
            Deck(
                OWN,
                "Eigenes Deck",
                "",
                2,
                Deck.Origin.USER,
                listOf(card("eigen.1", q(1)), card("eigen.3", q(3)), card("eigen.5", q(5)).copy(archived = true)),
                DeckCategory.EINSATZ,
            ),
        )

    private companion object {
        const val FILE = "content://test/deck.json"
        val OWN = DeckId("eigen")

        fun q(n: Int) = QuestionAnswer("Frage $n?", "Antwort $n")

        val QA_1 = """{ "id": "eigen.1", "type": "qa", "question": "Frage 1?", "answer": "Antwort 1", "provenance": "author" }"""
        val QA_1_CHANGED = """{ "id": "eigen.1", "type": "qa", "question": "Frage 1?", "answer": "neu", "provenance": "author" }"""
        val QA_3 = """{ "id": "eigen.3", "type": "qa", "question": "Frage 3?", "answer": "Antwort 3", "provenance": "author" }"""
        val QA_4 = """{ "id": "eigen.4", "type": "qa", "question": "Frage 4?", "answer": "Antwort 4", "provenance": "author" }"""
        val MC_2 =
            """{ "id": "eigen.2", "type": "mc", "question": "Frage 2?", "options": ["a", "b"], "correct": [0], "provenance": "ai" }"""

        fun deckJson(
            id: String,
            title: String,
            version: Int = 1,
            category: String? = null,
            cards: List<String> = listOf(QA_1),
            passPercent: Int? = null,
        ) = """
            { "formatVersion": 1,
              "deck": { "id": "$id", "title": "$title", "version": $version${category?.let { ", \"category\": \"$it\"" } ?: ""}${passPercent?.let { ", \"passPercent\": $it" } ?: ""} },
              "cards": [${cards.joinToString()}] }
            """.trimIndent()
    }
}
