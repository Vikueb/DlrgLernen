package de.vikueb.dlrglernen.ui.decks

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import dagger.Lazy
import de.vikueb.dlrglernen.data.bundled.BundledDeckSync
import de.vikueb.dlrglernen.domain.bundled.SyncBundledDecks
import de.vikueb.dlrglernen.domain.exam.ExamSettings
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.DeckSummary
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.session.DailyCounts
import de.vikueb.dlrglernen.domain.session.ObserveDeckOverviews
import de.vikueb.dlrglernen.domain.session.StudyItem
import de.vikueb.dlrglernen.security.KeyLoss
import de.vikueb.dlrglernen.testing.FakeDeckRepository
import de.vikueb.dlrglernen.testing.FakeExamSettingsRepository
import de.vikueb.dlrglernen.testing.FakeKeyLossSignal
import de.vikueb.dlrglernen.testing.FakeReviewRepository
import de.vikueb.dlrglernen.testing.FakeSourceDocumentRepository
import de.vikueb.dlrglernen.testing.MainDispatcherRule
import de.vikueb.dlrglernen.testing.MutableClock
import de.vikueb.dlrglernen.testing.card
import de.vikueb.dlrglernen.time.Ticker
import de.vikueb.dlrglernen.ui.format.NextDue
import de.vikueb.dlrglernen.ui.generate.SourceProblem
import de.vikueb.dlrglernen.ui.importing.AttachResult
import de.vikueb.dlrglernen.ui.importing.PdfText
import de.vikueb.dlrglernen.ui.importing.SourceDocument
import de.vikueb.dlrglernen.ui.importing.SourceReadResult
import de.vikueb.dlrglernen.ui.importing.StoringSourceAttacher
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.Instant

class DecksViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-20T09:00:00Z"))
    private val decks = FakeDeckRepository()
    private val reviews = FakeReviewRepository(listOf(StudyItem(card("a"), null)))
    private val keyLoss = FakeKeyLossSignal(KeyLoss.KEYSET)
    private val messages = DeckMessages()
    private val own = DeckId("eigen")
    private val exports = mutableListOf<Pair<DeckId, String>>()
    private var exportResult = ExportResult.Exported
    private val exporter = DeckExporter { id, uri -> exportResult.also { exports += id to uri } }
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

    private fun userDeck() = Deck(own, "Eigenes", "", 1, Deck.Origin.USER, listOf(card("e1")), DeckCategory.EINSATZ)

    private fun item() =
        DeckItem(own, "Eigenes", "", 0, 1, 0, 1, NextDue.None, DeckCategory.EINSATZ, Deck.Origin.USER)

    private val ticker = Ticker { refreshes -> refreshes.onStart { emit(Unit) }.map { clock.instant() } }

    private val examSettings = FakeExamSettingsRepository()

    private fun viewModel() =
        DecksViewModel(
            ObserveDeckOverviews(decks, reviews, clock.zone),
            decks,
            ticker,
            BundledDeckSync(Lazy<SyncBundledDecks> { error("not started") }, TestScope()),
            { keyLoss },
            main.dispatcher,
            clock,
            reviews,
            messages,
            exporter,
            documents,
            examSettings,
        )

    @Test
    fun showsSettingUpUntilDecksArrive() =
        runTest {
            viewModel().state.test {
                assertThat(awaitItem()).isEqualTo(DecksUiState.SettingUp)
                decks.summaries.value = listOf(summary())
                val content = awaitItem() as DecksUiState.Content
                assertThat(content.decks.single().new).isEqualTo(1)
                assertThat(content.keyLosses).containsExactly(KeyLoss.KEYSET)
                assertThat(content.syncing).isTrue()
            }
        }

    @Test
    fun theStudyOptionsCountAllCardsAndMultipleChoiceOnly() {
        val multipleChoice = card("mc", MultipleChoice("Welche?", listOf("x", "y"), setOf(0)))
        reviews.items.value = listOf(StudyItem(card("a"), null), StudyItem(multipleChoice, null))
        reviews.studied = DailyCounts(newCards = 19)
        val viewModel = viewModel()
        assertThat(viewModel.options.value).isNull()

        viewModel.openOptions(item())

        val loaded = viewModel.options.value as DeckOptionsState.Loaded
        assertThat(loaded.deck).isEqualTo(item())
        assertThat(loaded.options.all.new).isEqualTo(1)
        assertThat(loaded.options.multipleChoice.new).isEqualTo(1)
        assertThat(loaded.options.multipleChoiceCards).isEqualTo(1)
        assertThat(loaded.options.activeCards).isEqualTo(2)
        assertThat(reviews.studiedSinceCalls).contains(Instant.parse("2026-12-19T23:00:00Z"))

        viewModel.closeOptions()
        assertThat(viewModel.options.value).isNull()
    }

    @Test
    fun theExamStartsWithTheDeckFilesPassMarkAndTwentyQuestions() {
        decks.summaries.value = listOf(DeckSummary(own, "Eigenes", "", Deck.Origin.USER, 1, 30, passPercent = 70))
        reviews.items.value = (1..30).map { StudyItem(card("mc$it", MultipleChoice("Welche?", listOf("x", "y"), setOf(0))), null) }
        val viewModel = viewModel()

        viewModel.openOptions(item())

        assertThat((viewModel.options.value as DeckOptionsState.Loaded).exam).isEqualTo(ExamSettings(20, 70))
    }

    @Test
    fun theExamStartsWithTheLastSettingsOfThisDeckCappedByItsQuestions() {
        decks.summaries.value = listOf(DeckSummary(own, "Eigenes", "", Deck.Origin.USER, 1, 3, passPercent = 70))
        reviews.items.value = (1..3).map { StudyItem(card("mc$it", MultipleChoice("Welche?", listOf("x", "y"), setOf(0))), null) }
        examSettings.stored[own] = ExamSettings(45, 80)
        val viewModel = viewModel()

        viewModel.openOptions(item())

        assertThat((viewModel.options.value as DeckOptionsState.Loaded).exam).isEqualTo(ExamSettings(3, 80))
    }

    @Test
    fun aDeckWithoutMultipleChoiceOffersNoExamSettings() {
        reviews.items.value = listOf(StudyItem(card("a"), null))
        val viewModel = viewModel()

        viewModel.openOptions(item())

        assertThat((viewModel.options.value as DeckOptionsState.Loaded).exam).isNull()
    }

    @Test
    fun studyOptionsThatCannotBeLoadedSaySo() {
        reviews.failLoading = true
        val viewModel = viewModel()
        viewModel.openOptions(item())
        assertThat(viewModel.options.value).isEqualTo(DeckOptionsState.Failed(item()))
    }

    @Test
    fun passesMessagesOnUntilShown() {
        val viewModel = viewModel()
        val deleted = DeckMessage.Deleted()
        messages.post(deleted)
        assertThat(viewModel.message.value).isEqualTo(deleted)
        viewModel.messageShown(deleted)
        assertThat(viewModel.message.value).isNull()
    }

    @Test
    fun renamingTrimsTheTitleAndKeepsTheCategory() =
        runTest {
            decks.store(userDeck())
            val viewModel = viewModel()

            viewModel.rename(item(), "  Neuer Name ")
            viewModel.rename(item(), "   ")

            assertThat(decks.decks.getValue(own).title).isEqualTo("Neuer Name")
            assertThat(decks.decks.getValue(own).category).isEqualTo(DeckCategory.EINSATZ)
        }

    @Test
    fun changingTheCategoryKeepsTheTitle() =
        runTest {
            decks.store(userDeck())
            viewModel().changeCategory(item(), DeckCategory.VERWALTUNG)
            assertThat(decks.decks.getValue(own).title).isEqualTo("Eigenes")
            assertThat(decks.decks.getValue(own).category).isEqualTo(DeckCategory.VERWALTUNG)
        }

    @Test
    fun deletingRemovesTheDeckAndConfirmsIt() =
        runTest {
            decks.store(userDeck())
            viewModel().delete(item())
            assertThat(decks.deleted).containsExactly(own)
            assertThat(messages.message.value).isInstanceOf(DeckMessage.Deleted::class.java)
        }

    @Test
    fun aFailedDeletionIsReported() =
        runTest {
            decks.store(userDeck())
            decks.failingWrites = true
            viewModel().delete(item())
            assertThat(decks.decks).containsKey(own)
            assertThat(messages.message.value).isInstanceOf(DeckMessage.DeleteFailed::class.java)
        }

    @Test
    fun aFailedChangeIsReported() =
        runTest {
            decks.store(userDeck())
            decks.failingWrites = true
            val viewModel = viewModel()
            viewModel.rename(item(), "Neu")
            val renameFailed = messages.message.value
            assertThat(renameFailed).isInstanceOf(DeckMessage.ChangeFailed::class.java)
            viewModel.changeCategory(item(), DeckCategory.VERWALTUNG)
            assertThat(messages.message.value).isInstanceOf(DeckMessage.ChangeFailed::class.java)
            // A second failure is a new message, so it shows again.
            assertThat(messages.message.value).isNotSameInstanceAs(renameFailed)
            assertThat(decks.decks.getValue(own)).isEqualTo(userDeck())
        }

    @Test
    fun renamingAnOutdatedItemKeepsTheStoredCategory() =
        runTest {
            decks.store(userDeck())
            val viewModel = viewModel()
            val shown = item()
            viewModel.changeCategory(shown, DeckCategory.VERWALTUNG)
            viewModel.rename(shown, "Neu")
            assertThat(decks.decks.getValue(own).category).isEqualTo(DeckCategory.VERWALTUNG)
            assertThat(decks.decks.getValue(own).title).isEqualTo("Neu")
        }

    @Test
    fun exportingWritesTheDeckAndReportsTheOutcome() =
        runTest {
            val viewModel = viewModel()
            viewModel.export(own, "content://docs/1")
            assertThat(exports).containsExactly(own to "content://docs/1")
            assertThat(messages.message.value).isInstanceOf(DeckMessage.Exported::class.java)

            exportResult = ExportResult.TooLarge
            viewModel.export(own, "content://docs/2")
            assertThat(messages.message.value).isInstanceOf(DeckMessage.ExportTooLarge::class.java)

            exportResult = ExportResult.Failed
            viewModel.export(own, "content://docs/3")
            assertThat(messages.message.value).isInstanceOf(DeckMessage.ExportFailed::class.java)
        }

    @Test
    fun aDocumentAddedFromTheMenuIsKeptForTheChat() =
        runTest {
            val viewModel = viewModel()

            viewModel.addDocument(own, "content://docs/1")

            assertThat(
                sourceDocuments.documents.value
                    .getValue(own)
                    .single()
                    .first.name,
            ).isEqualTo("Skript.md")
            assertThat((messages.message.value as DeckMessage.DocumentAdded).result).isEqualTo(AttachResult.ATTACHED)
        }

    @Test
    fun addingADocumentShowsProgressAndIgnoresAnotherTapMeanwhile() =
        runTest {
            val viewModel = viewModel()
            readGate = CompletableDeferred()

            viewModel.addDocument(own, "content://docs/1")
            assertThat(viewModel.addingDocument.value).isTrue()
            viewModel.addDocument(own, "content://docs/2")
            readGate?.complete(Unit)

            assertThat(reads).isEqualTo(1)
            assertThat(viewModel.addingDocument.value).isFalse()
            assertThat(sourceDocuments.documents.value.getValue(own)).hasSize(1)
        }

    @Test
    fun aDocumentThatCannotBeReadOrKeptIsReported() =
        runTest {
            val viewModel = viewModel()
            read = SourceReadResult.Encrypted
            viewModel.addDocument(own, "content://docs/1")
            assertThat((messages.message.value as DeckMessage.DocumentUnusable).problem).isEqualTo(SourceProblem.ENCRYPTED)

            val copy = File.createTempFile("san-a", ".pdf")
            read = SourceReadResult.Read(SourceDocument.Pdf("San A.pdf", copy, 82))
            viewModel.addDocument(own, "content://docs/2")
            assertThat((messages.message.value as DeckMessage.DocumentAdded).result).isEqualTo(AttachResult.NEEDS_ANDROID_15)
            assertThat(copy.exists()).isFalse()
            assertThat(sourceDocuments.documents.value).isEmpty()
        }

    @Test
    fun theDocumentsOfADeckCanBeListedAndRemoved() =
        runTest {
            sourceDocuments.put(own, "Teilnehmerunterlage", "Seite eins mit genug Text.")
            sourceDocuments.put(own, "Notizen", "Eigene Notizen mit genug Text.")
            val viewModel = viewModel()

            viewModel.documents.test {
                assertThat(awaitItem()).isNull()
                viewModel.openDocuments(item())
                val opened = checkNotNull(awaitItem())
                assertThat(opened.deck).isEqualTo(item())
                assertThat(opened.documents.map { it.name }).containsExactly("Teilnehmerunterlage", "Notizen").inOrder()

                viewModel.removeDocument(opened.documents.first().id)
                assertThat(awaitItem()?.documents?.map { it.name }).containsExactly("Notizen")
                assertThat(messages.message.value).isInstanceOf(DeckMessage.DocumentRemoved::class.java)

                viewModel.closeDocuments()
                assertThat(awaitItem()).isNull()
            }
        }

    @Test
    fun aFailedRemovalIsReported() =
        runTest {
            sourceDocuments.put(own, "Notizen", "Eigene Notizen mit genug Text.")
            val viewModel = viewModel()
            viewModel.openDocuments(item())
            sourceDocuments.failing = true

            viewModel.removeDocument(1)

            assertThat(messages.message.value).isInstanceOf(DeckMessage.DocumentRemoveFailed::class.java)
        }

    @Test
    fun acknowledgingHidesTheKeyLoss() =
        runTest {
            decks.summaries.value = listOf(summary())
            val viewModel = viewModel()
            viewModel.state.test {
                assertThat((awaitItem() as DecksUiState.Content).keyLosses).isNotEmpty()
                viewModel.acknowledgeKeyLoss()
                assertThat((awaitItem() as DecksUiState.Content).keyLosses).isEmpty()
            }
        }

    @Test
    fun refreshRecountsWithTheCurrentTime() =
        runTest {
            decks.summaries.value = listOf(summary())
            reviews.studied = DailyCounts(newCards = 20)
            val viewModel = viewModel()
            viewModel.state.test {
                assertThat((awaitItem() as DecksUiState.Content).decks.single().canStudy).isFalse()
                reviews.studied = DailyCounts()
                clock.now = clock.now.plusSeconds(86_400)
                viewModel.refresh()
                assertThat((awaitItem() as DecksUiState.Content).decks.single().canStudy).isTrue()
            }
        }

    @Test
    fun failingDeckListShowsTheErrorAndRecoversOnRefresh() =
        runTest {
            decks.failing = true
            decks.summaries.value = listOf(summary())
            val viewModel = viewModel()
            viewModel.state.test {
                assertThat(awaitItem()).isEqualTo(DecksUiState.LoadFailed)
                viewModel.refresh()
                assertThat(awaitItem()).isEqualTo(DecksUiState.SettingUp)
                assertThat(awaitItem()).isEqualTo(DecksUiState.LoadFailed)
                decks.failing = false
                viewModel.refresh()
                assertThat(awaitItem()).isEqualTo(DecksUiState.SettingUp)
                assertThat(awaitItem()).isInstanceOf(DecksUiState.Content::class.java)
            }
        }

    @Test
    fun unreadableKeyLossSignalStillShowsTheDecks() =
        runTest {
            decks.summaries.value = listOf(summary())
            val viewModel =
                DecksViewModel(
                    ObserveDeckOverviews(decks, reviews, clock.zone),
                    decks,
                    ticker,
                    BundledDeckSync(Lazy<SyncBundledDecks> { error("not started") }, TestScope()),
                    { error("keystore unavailable") },
                    main.dispatcher,
                    clock,
                    reviews,
                    messages,
                    exporter,
                    documents,
                    examSettings,
                )
            viewModel.state.test {
                assertThat((awaitItem() as DecksUiState.Content).keyLosses).isEmpty()
            }
        }

    private fun summary() = DeckSummary(FakeReviewRepository.DECK_ID, "San A", "", Deck.Origin.BUNDLED, 1, 1)
}
