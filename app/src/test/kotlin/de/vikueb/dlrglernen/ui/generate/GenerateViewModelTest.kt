package de.vikueb.dlrglernen.ui.generate

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.ai.ModelPricing
import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.AiSelection
import de.vikueb.dlrglernen.domain.generation.CardMix
import de.vikueb.dlrglernen.domain.generation.DeckGenerator
import de.vikueb.dlrglernen.domain.generation.GenerationEvent
import de.vikueb.dlrglernen.domain.generation.GenerationJob
import de.vikueb.dlrglernen.domain.generation.GenerationRequest
import de.vikueb.dlrglernen.domain.generation.JobDocument
import de.vikueb.dlrglernen.domain.generation.JobProgress
import de.vikueb.dlrglernen.domain.generation.MAX_GENERATED_CARDS
import de.vikueb.dlrglernen.domain.generation.SourceSize
import de.vikueb.dlrglernen.domain.generation.chunkText
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.testing.FakeAiSettings
import de.vikueb.dlrglernen.testing.FakeDeckRepository
import de.vikueb.dlrglernen.testing.FakeGeminiConsent
import de.vikueb.dlrglernen.testing.FakeGenerationJobStore
import de.vikueb.dlrglernen.testing.FakeSecretStore
import de.vikueb.dlrglernen.testing.MainDispatcherRule
import de.vikueb.dlrglernen.testing.MutableClock
import de.vikueb.dlrglernen.testing.TEST_GEMINI_KEY
import de.vikueb.dlrglernen.testing.TEST_KEY
import de.vikueb.dlrglernen.ui.decks.DeckMessage
import de.vikueb.dlrglernen.ui.decks.DeckMessages
import de.vikueb.dlrglernen.ui.importing.AttachResult
import de.vikueb.dlrglernen.ui.importing.SaveState
import de.vikueb.dlrglernen.ui.importing.SourceDocument
import de.vikueb.dlrglernen.ui.importing.SourceReadResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.onCompletion
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Duration
import java.time.Instant

class GenerateViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val decks = FakeDeckRepository()
    private val generator = FakeGenerator()
    private val secrets = FakeSecretStore(TEST_KEY)
    private val consent = FakeGeminiConsent(confirmed = true)
    private val settings = FakeAiSettings(AiModelChoice.BALANCED)
    private val messages = DeckMessages()
    private var read: SourceReadResult = SourceReadResult.Read(SourceDocument.Pdf("San A Skript.pdf", File("unused.pdf"), 82))
    private val attached = mutableListOf<Pair<DeckId, String>>()
    private var attachResult = AttachResult.ATTACHED

    private val jobs = FakeGenerationJobStore()

    /** While set, reading the stored document fails (e.g. no space for the PDF copy). */
    private var restoreFails = false

    /** Bytes are the document's name (or text); a PDF comes back with a fresh copy. */
    private val files =
        object : JobDocumentFiles {
            override fun write(
                document: SourceDocument,
                out: OutputStream,
            ) = out.write(
                when (document) {
                    is SourceDocument.Pdf -> "pdf:${document.name}".toByteArray()
                    is SourceDocument.Text -> document.text.toByteArray()
                },
            )

            override fun restore(
                info: JobDocument,
                input: InputStream,
            ): SourceDocument {
                if (restoreFails) throw IOException("no space left")
                return info.pages?.let { SourceDocument.Pdf(info.name, File("restored.pdf"), it) }
                    ?: SourceDocument.Text(info.name, input.readBytes().decodeToString())
            }
        }

    private fun viewModel(uri: String = "content://docs/1") =
        GenerateViewModel(
            uri,
            { read },
            generator,
            decks,
            settings,
            secrets,
            messages,
            { name, date -> "Aus $name am $date" },
            MutableClock(Instant.parse("2026-12-21T10:00:00Z")),
            { id, document -> attachResult.also { attached += id to document.name } },
            jobs,
            files,
            consent,
        )

    private val GenerateViewModel.setup get() = state.value as GenerateUiState.Setup
    private val GenerateViewModel.review get() = state.value as GenerateUiState.Review

    private fun qa(
        question: String,
        deck: String = "x",
    ) = Card(CardId("$deck.$question".filter { it.isLetterOrDigit() || it == '.' }), QuestionAnswer(question, "Antwort"), Provenance.AI)

    @Test
    fun theSetupIsEstimatedLocallyWithoutAnyRequest() {
        val viewModel = viewModel()
        val setup = viewModel.setup
        assertThat(setup.document).isEqualTo(DocumentInfo("San A Skript.pdf", pages = 82))
        assertThat(setup.title).isEqualTo("San A Skript")
        assertThat(setup.chunks).isEqualTo(5)
        assertThat(setup.cost.minCents).isGreaterThan(0)
        assertThat(setup.canStart).isTrue()
        assertThat(generator.requests).isEmpty()

        viewModel.setModel(AiModelChoice.THOROUGH)
        assertThat(viewModel.setup.cost.maxCents).isGreaterThan(setup.cost.maxCents)
    }

    @Test
    fun aTextIsEstimatedWithTheChunksItIsActuallySplitInto() {
        val text = "Ein Absatz über Rettungsgriffe.\n\n".repeat(2_500)
        read = SourceReadResult.Read(SourceDocument.Text("Skript.md", text))
        val viewModel = viewModel()
        assertThat(viewModel.setup.chunks).isEqualTo(chunkText(text)!!.size)
        viewModel.setModel(AiModelChoice.FAST)
        assertThat(viewModel.setup.chunks).isEqualTo(chunkText(text)!!.size)
    }

    @Test
    fun withGeminiActiveGeminisKeyModelAndPricesAreUsed() {
        settings.provider.value = AiProvider.GEMINI
        settings.models.value = mapOf(AiProvider.ANTHROPIC to AiModelChoice.FAST, AiProvider.GEMINI to AiModelChoice.THOROUGH)
        val viewModel = viewModel()

        // Only an Anthropic key: Gemini's is missing.
        assertThat(viewModel.setup.provider).isEqualTo(AiProvider.GEMINI)
        assertThat(viewModel.setup.model).isEqualTo(AiModelChoice.THOROUGH)
        assertThat(viewModel.setup.hasKey).isFalse()
        assertThat(viewModel.setup.canStart).isFalse()

        secrets.key(AiProvider.GEMINI).value = TEST_GEMINI_KEY
        val withKey = viewModel()
        val neon = AiSelection(AiProvider.GEMINI, AiModelChoice.THOROUGH)
        assertThat(withKey.setup.cost).isEqualTo(ModelPricing.generationRange(SourceSize.Pdf(82), neon))
        assertThat(withKey.setup.canStart).isTrue()
        withKey.setModel(AiModelChoice.FAST)
        assertThat(withKey.setup.cost)
            .isEqualTo(ModelPricing.generationRange(SourceSize.Pdf(82), AiSelection(AiProvider.GEMINI, AiModelChoice.FAST)))
        withKey.start()
        assertThat(generator.requests.single().selection).isEqualTo(AiSelection(AiProvider.GEMINI, AiModelChoice.FAST))

        generator.send(GenerationEvent.ChunkFailed(0, AiError.Overloaded))
        assertThat((withKey.state.value as GenerateUiState.Paused).provider).isEqualTo(AiProvider.GEMINI)
    }

    @Test
    fun geminiWithUnconfirmedTermsCannotStartUntilConfirmed() {
        consent.confirmed.value = false
        settings.provider.value = AiProvider.GEMINI
        secrets.key(AiProvider.GEMINI).value = TEST_GEMINI_KEY
        val viewModel = viewModel()
        assertThat(viewModel.setup.termsRequired).isTrue()
        assertThat(viewModel.setup.canStart).isFalse()

        viewModel.start()
        assertThat(generator.requests).isEmpty()

        viewModel.confirmTerms()
        assertThat(consent.confirmations).isEqualTo(1)
        assertThat(viewModel.setup.termsRequired).isFalse()
        viewModel.start()
        assertThat(generator.requests).hasSize(1)
    }

    @Test
    fun anthropicNeedsNoGeminiConfirmation() {
        consent.confirmed.value = false
        assertThat(viewModel().setup.termsRequired).isFalse()
    }

    @Test
    fun resumingWithGeminiAlsoNeedsTheTermsConfirmed() {
        consent.confirmed.value = false
        secrets.key(AiProvider.GEMINI).value = TEST_GEMINI_KEY
        storedJob()
        val viewModel = viewModel(RESUME_JOB_URI)
        assertThat((viewModel.state.value as GenerateUiState.Resume).termsRequired).isTrue()

        viewModel.resume()
        assertThat(generator.requests).isEmpty()

        viewModel.confirmTerms()
        assertThat((viewModel.state.value as GenerateUiState.Resume).termsRequired).isFalse()
        viewModel.resume()
        assertThat(generator.requests).hasSize(1)
    }

    @Test
    fun unusableDocumentsAndAMissingKeyStopBeforeAnyRequest() {
        read = SourceReadResult.TooManyPages
        assertThat(viewModel().state.value).isEqualTo(GenerateUiState.Unusable(SourceProblem.TOO_MANY_PAGES))
        read = SourceReadResult.NotUtf8
        assertThat(viewModel().state.value).isEqualTo(GenerateUiState.Unusable(SourceProblem.NOT_UTF8))
        read = SourceReadResult.Read(SourceDocument.Text("x.md", "a".repeat(31 * 40_000)))
        assertThat(viewModel().state.value).isEqualTo(GenerateUiState.Unusable(SourceProblem.TOO_LONG))

        read = SourceReadResult.Read(SourceDocument.Text("x.md", "Text"))
        secrets.key.value = null
        val viewModel = viewModel()
        assertThat(viewModel.setup.canStart).isFalse()
        viewModel.start()
        assertThat(generator.requests).isEmpty()
    }

    @Test
    fun anotherDocumentCanBeChosenBeforeTheRun() {
        read = SourceReadResult.NotSupported
        val viewModel = viewModel()
        read = SourceReadResult.Read(SourceDocument.Text("Notizen.md", "Text"))

        viewModel.load("content://docs/2")

        assertThat(viewModel.setup.document).isEqualTo(DocumentInfo("Notizen.md", chars = 4))
        viewModel.start()
        read = SourceReadResult.NotSupported
        viewModel.load("content://docs/3")
        assertThat(viewModel.state.value).isNotEqualTo(GenerateUiState.Unusable(SourceProblem.NOT_SUPPORTED))
    }

    @Test
    fun aBlankTitleCannotStartANewDeck() {
        val viewModel = viewModel()
        viewModel.setTitle("   ")
        assertThat(viewModel.setup.canStart).isFalse()
        viewModel.setTarget(GenerateTarget.Existing(DeckChoice(DeckId("san-a"), "San A", Deck.Origin.BUNDLED)))
        assertThat(viewModel.setup.canStart).isTrue()
    }

    @Test
    fun theCardMixStartsMixedAndEveryRequestOfTheRunAsksForTheChosenOne() {
        val viewModel = viewModel()
        assertThat(viewModel.setup.cardMix).isEqualTo(CardMix.MIXED)
        val cost = viewModel.setup.cost

        viewModel.setCardMix(CardMix.ONLY_MC)

        assertThat(viewModel.setup.cardMix).isEqualTo(CardMix.ONLY_MC)
        // No measured difference in output length between the card types: the estimate stays.
        assertThat(viewModel.setup.cost).isEqualTo(cost)
        viewModel.start()
        generator.send(GenerationEvent.ChunkFailed(0, AiError.Overloaded))
        viewModel.retry()
        assertThat(generator.requests.map { it.cardMix }).containsExactly(CardMix.ONLY_MC, CardMix.ONLY_MC)
        viewModel.setCardMix(CardMix.ONLY_QA)
        assertThat(generator.requests.map { it.cardMix }).containsExactly(CardMix.ONLY_MC, CardMix.ONLY_MC)
    }

    @Test
    fun theReviewCountsTheMultipleChoiceCardsAndKeepsCardsOfTheOtherType() {
        val mc = Card(CardId("m"), MultipleChoice("M?", listOf("a", "b"), setOf(0), null), Provenance.AI)
        val viewModel = viewModel()
        viewModel.setCardMix(CardMix.ONLY_MC)
        viewModel.start()
        generator.send(GenerationEvent.ChunkDone(0, listOf(qa("A?"), mc), 0, 0), GenerationEvent.Finished())

        assertThat(viewModel.review.cards).hasSize(2)
        assertThat(viewModel.review.multipleChoice).isEqualTo(1)
        viewModel.selectAll(false)
        assertThat(viewModel.review.multipleChoice).isEqualTo(1)
    }

    @Test
    fun aRunShowsProgressAndEndsInTheReviewWithAllCardsSelected() {
        val viewModel = viewModel()
        viewModel.start()
        val request = generator.requests.single()
        assertThat(request.deckId.value).startsWith("san-a-skript-")
        assertThat(request.selection.model).isEqualTo(AiModelChoice.BALANCED)

        generator.send(GenerationEvent.Uploading)
        assertThat(viewModel.state.value).isEqualTo(GenerateUiState.Uploading)
        generator.send(GenerationEvent.ChunkStarted(0, 5, 1..20), GenerationEvent.ChunkDone(0, listOf(qa("A?"), qa("B?")), 1, 2))
        assertThat(viewModel.state.value).isEqualTo(GenerateUiState.Running(1, 5, 2, 1..20))
        generator.send(GenerationEvent.ChunkSkipped(1, 21..40), GenerationEvent.Finished())

        val review = viewModel.review
        assertThat(review.cards.map { it.question }).containsExactly("A?", "B?")
        assertThat(review.selected).hasSize(2)
        assertThat(review.rejected).isEqualTo(1)
        assertThat(review.duplicates).isEqualTo(2)
        assertThat(review.skipped).containsExactly(21..40)
    }

    @Test
    fun aRetryableErrorPausesAndRetryContinuesAtTheChunkWithTheCardsSoFar() {
        val viewModel = viewModel()
        viewModel.start()
        generator.send(
            GenerationEvent.ChunkDone(0, listOf(qa("A?")), 0, 0),
            GenerationEvent.ChunkFailed(1, AiError.RateLimited(Duration.ofSeconds(30))),
        )
        assertThat(
            viewModel.state.value,
        ).isEqualTo(GenerateUiState.Paused(AiError.RateLimited(Duration.ofSeconds(30)), 1, 1, reupload = true))

        viewModel.retry()

        val retry = generator.requests.last()
        assertThat(retry.firstChunk).isEqualTo(1)
        assertThat(retry.known.map { it.question }).containsExactly("A?")
        assertThat(retry.deckId).isEqualTo(generator.requests.first().deckId)
    }

    @Test
    fun partlySkippedAndSkippedTextSectionsAreShownInTheReview() {
        read = SourceReadResult.Read(SourceDocument.Text("x.md", "Text"))
        val viewModel = viewModel()
        viewModel.start()
        generator.send(
            GenerationEvent.ChunkDone(0, listOf(qa("A?")), 0, 0),
            GenerationEvent.ChunkDone(1, listOf(qa("B?")), 0, 0, incomplete = true),
            GenerationEvent.ChunkSkipped(2, null),
            GenerationEvent.Finished(),
        )

        assertThat(viewModel.review.incomplete).containsExactly(2)
        assertThat(viewModel.review.skippedSections).isEqualTo(1)
        assertThat(viewModel.review.skipped).isEmpty()
    }

    @Test
    fun aPausedPdfRunSaysThatRetryingUploadsAgain() {
        val viewModel = viewModel()
        viewModel.start()
        generator.send(GenerationEvent.ChunkFailed(0, AiError.Overloaded))
        assertThat((viewModel.state.value as GenerateUiState.Paused).reupload).isTrue()
    }

    @Test
    fun aChunkIsRetriedAtMostThreeTimes() {
        val viewModel = viewModel()
        viewModel.start()
        generator.send(GenerationEvent.ChunkDone(0, listOf(qa("A?")), 0, 0), GenerationEvent.ChunkFailed(1, AiError.EmptyAnswer))
        repeat(3) {
            assertThat(viewModel.state.value).isInstanceOf(GenerateUiState.Paused::class.java)
            viewModel.retry()
            generator.send(GenerationEvent.ChunkFailed(1, AiError.EmptyAnswer))
        }
        assertThat(viewModel.state.value).isEqualTo(GenerateUiState.Failed(AiError.EmptyAnswer, 1))
        assertThat(generator.requests).hasSize(4)
    }

    @Test
    fun anAutomaticRetryShowsTheWaitInTheProgressUntilTheChunkStartsAgain() {
        val viewModel = viewModel()
        viewModel.start()
        generator.send(
            GenerationEvent.ChunkStarted(1, 5, 21..40),
            GenerationEvent.ChunkRetrying(1, AiError.RateLimited(null), Duration.ofMillis(5_400)),
        )
        assertThat(viewModel.state.value)
            .isEqualTo(GenerateUiState.Running(2, 5, 0, 21..40, AutoRetry(AiError.RateLimited(null), seconds = 6)))

        generator.send(GenerationEvent.ChunkStarted(1, 5, 21..40))
        assertThat(viewModel.state.value).isEqualTo(GenerateUiState.Running(2, 5, 0, 21..40))
    }

    @Test
    fun rateLimitsOverloadAndOfflineStayRetryableHoweverOftenTheyRecur() {
        // Live test 12/2026: the fourth "zu viele Anfragen" of a chunk ended the run without a retry.
        val viewModel = viewModel()
        viewModel.start()
        val transient = listOf(AiError.RateLimited(null), AiError.Overloaded, AiError.Offline)
        generator.send(GenerationEvent.ChunkFailed(1, transient[0]))
        repeat(9) {
            assertThat(viewModel.state.value).isInstanceOf(GenerateUiState.Paused::class.java)
            viewModel.retry()
            generator.send(GenerationEvent.ChunkFailed(1, transient[it % 3]))
        }
        assertThat(viewModel.state.value).isInstanceOf(GenerateUiState.Paused::class.java)

        // A failure before the first chunk (the upload) pauses too, and does not use up the chunk's retries.
        viewModel.retry()
        generator.send(GenerationEvent.Failed(AiError.Overloaded))
        assertThat((viewModel.state.value as GenerateUiState.Paused).chunk).isEqualTo(1)
        viewModel.retry()
        assertThat(generator.requests.last().firstChunk).isEqualTo(1)
    }

    @Test
    fun aRetryAtTheCardLimitGoesToTheReviewWithoutARequest() {
        val viewModel = viewModel()
        viewModel.start()
        val full = List(MAX_GENERATED_CARDS) { qa("Frage $it?") }
        generator.send(GenerationEvent.ChunkDone(0, full, 0, 0), GenerationEvent.ChunkFailed(1, AiError.Offline))

        viewModel.retry()

        assertThat(generator.requests).hasSize(1)
        assertThat(viewModel.review.limitReached).isTrue()
    }

    @Test
    fun aNewDocumentReplacesOneStillBeingRead() {
        val first = CompletableDeferred<SourceReadResult>()
        var reads = 0
        val viewModel =
            GenerateViewModel(
                "content://docs/1",
                { if (reads++ == 0) first.await() else SourceReadResult.Read(SourceDocument.Text("Neu.md", "Text")) },
                generator,
                decks,
                FakeAiSettings(AiModelChoice.BALANCED),
                secrets,
                messages,
                { name, date -> "Aus $name am $date" },
                MutableClock(Instant.parse("2026-12-21T10:00:00Z")),
                { _, _ -> AttachResult.ATTACHED },
                jobs,
                files,
                consent,
            )

        viewModel.load("content://docs/2")
        first.complete(SourceReadResult.Read(SourceDocument.Text("Alt.md", "Text")))

        assertThat(viewModel.setup.document.name).isEqualTo("Neu.md")
    }

    @Test
    fun aKeyErrorFailsAndTheCardsSoFarCanStillBeReviewed() {
        val viewModel = viewModel()
        viewModel.start()
        generator.send(GenerationEvent.ChunkDone(0, listOf(qa("A?")), 0, 0), GenerationEvent.ChunkFailed(1, AiError.Unauthorized))
        assertThat(viewModel.state.value).isEqualTo(GenerateUiState.Failed(AiError.Unauthorized, 1))

        viewModel.reviewSoFar()
        assertThat(viewModel.review.cards).hasSize(1)
    }

    @Test
    fun cancellingStopsTheRunAndReviewsOrDiscards() {
        val viewModel = viewModel()
        viewModel.start()
        generator.send(GenerationEvent.ChunkDone(0, listOf(qa("A?")), 0, 0))
        viewModel.reviewSoFar()
        assertThat(generator.cancelled).isEqualTo(1)
        assertThat(viewModel.review.cards).hasSize(1)

        val empty = viewModel()
        empty.start()
        empty.discard()
        assertThat(empty.state.value).isEqualTo(GenerateUiState.Done)
    }

    @Test
    fun cardsCanBeDeselectedAndEditedWithValidTextsOnly() {
        val viewModel = reviewing(qa("A?"), Card(CardId("m"), MultipleChoice("M?", listOf("a", "b"), setOf(0), "weil"), Provenance.AI))
        viewModel.toggle(CardId("m"))
        assertThat(viewModel.review.selected).containsExactly(qa("A?").id)
        viewModel.selectAll(false)
        assertThat(viewModel.review.selected).isEmpty()
        viewModel.selectAll(true)

        viewModel.edit(qa("A?").id, " Neu? ", "Neue Antwort")
        viewModel.edit(CardId("m"), "", "ignoriert")
        viewModel.edit(CardId("m"), "M2?", "")

        val (edited, mc) = viewModel.review.cards
        assertThat(edited.id).isEqualTo(qa("A?").id)
        assertThat(edited.content).isEqualTo(QuestionAnswer("Neu?", "Neue Antwort"))
        assertThat(edited.provenance).isEqualTo(Provenance.AI)
        assertThat(mc.content).isEqualTo(MultipleChoice("M2?", listOf("a", "b"), setOf(0), null))
    }

    @Test
    fun savingCreatesAUserDeckWithTheSelectedCards() {
        val viewModel = reviewing(qa("A?"), qa("B?"))
        viewModel.toggle(qa("B?").id)

        viewModel.save()

        val deck = decks.decks.values.single()
        assertThat(deck.id).isEqualTo(generator.requests.single().deckId)
        assertThat(deck.title).isEqualTo("San A Skript")
        assertThat(deck.origin).isEqualTo(Deck.Origin.USER)
        assertThat(deck.category).isEqualTo(DeckCategory.SANITAETSWESEN)
        assertThat(deck.description).isEqualTo("Aus San A Skript.pdf am 2026-12-21")
        assertThat(deck.cards.map { it.question }).containsExactly("A?")
        assertThat((messages.message.value as DeckMessage.Generated).count).isEqualTo(1)
        assertThat(viewModel.state.value).isEqualTo(GenerateUiState.Done)
    }

    @Test
    fun addingToABundledDeckIsConfirmedAndExtendsItWithAiCards() {
        val bundled = Deck(DeckId("san-a"), "San A", "", 2, Deck.Origin.BUNDLED, listOf(qa("Alt?", "san-a")))
        decks.store(bundled)
        val viewModel = viewModel()
        viewModel.setTarget(GenerateTarget.Existing(DeckChoice(bundled.id, "San A", Deck.Origin.BUNDLED)))
        viewModel.start()
        assertThat(generator.requests.single().deckId).isEqualTo(bundled.id)
        generator.send(GenerationEvent.ChunkDone(0, listOf(qa("Neu?", "san-a"), qa("alt ?", "x")), 0, 0), GenerationEvent.Finished())

        viewModel.save()
        assertThat(viewModel.review.confirmation).isEqualTo(AddConfirmation("San A", added = 1, existing = 1))
        assertThat(decks.writes).isEqualTo(0)

        viewModel.confirmAdd()
        val stored = decks.decks.getValue(bundled.id)
        assertThat(stored.origin).isEqualTo(Deck.Origin.BUNDLED)
        assertThat(stored.cards.map { it.question }).containsExactly("Alt?", "Neu?").inOrder()
        assertThat(stored.cards.last().provenance).isEqualTo(Provenance.AI)
        assertThat(viewModel.state.value).isEqualTo(GenerateUiState.Done)
    }

    @Test
    fun aTargetDeletedBeforeSavingBecomesANewOwnDeck() {
        val gone = DeckChoice(DeckId("eigen"), "Mein Deck", Deck.Origin.USER)
        val viewModel = viewModel()
        viewModel.setTarget(GenerateTarget.Existing(gone))
        viewModel.start()
        generator.send(GenerationEvent.ChunkDone(0, listOf(qa("A?")), 0, 0), GenerationEvent.Finished())

        viewModel.save()

        val deck = decks.decks.values.single()
        assertThat(deck.id).isNotEqualTo(gone.id)
        assertThat(deck.id.value).startsWith("mein-deck-")
        assertThat(deck.title).isEqualTo("Mein Deck")
        assertThat(deck.origin).isEqualTo(Deck.Origin.USER)
        assertThat(viewModel.state.value).isEqualTo(GenerateUiState.Done)
    }

    @Test
    fun aTargetDeletedAfterTheConfirmationBecomesANewOwnDeck() {
        val own = Deck(DeckId("eigen"), "Mein Deck", "", 1, Deck.Origin.USER, listOf(qa("Alt?")))
        decks.store(own)
        val viewModel = viewModel()
        viewModel.setTarget(GenerateTarget.Existing(DeckChoice(own.id, own.title, own.origin)))
        viewModel.start()
        generator.send(GenerationEvent.ChunkDone(0, listOf(qa("A?")), 0, 0), GenerationEvent.Finished())
        viewModel.save()
        decks.decks.remove(own.id)

        viewModel.confirmAdd()

        val deck = decks.decks.values.single()
        assertThat(deck.title).isEqualTo("Mein Deck")
        assertThat(deck.cards.map { it.question }).containsExactly("A?")
        assertThat(viewModel.state.value).isEqualTo(GenerateUiState.Done)
    }

    @Test
    fun savingKeepsTheDocumentForTheChatOfTheNewDeck() {
        val viewModel = reviewing(qa("A?"))

        viewModel.save()

        val deck = decks.decks.values.single()
        assertThat(attached).containsExactly(deck.id to "San A Skript.pdf")
        assertThat((messages.message.value as DeckMessage.Generated).document).isEqualTo(AttachResult.ATTACHED)
    }

    @Test
    fun addingToADeckKeepsTheDocumentThere() {
        val own = Deck(DeckId("eigen"), "Mein Deck", "", 1, Deck.Origin.USER, listOf(qa("Alt?")))
        decks.store(own)
        val viewModel = viewModel()
        viewModel.setTarget(GenerateTarget.Existing(DeckChoice(own.id, own.title, own.origin)))
        viewModel.start()
        generator.send(GenerationEvent.ChunkDone(0, listOf(qa("A?")), 0, 0), GenerationEvent.Finished())
        viewModel.save()

        viewModel.confirmAdd()

        assertThat(attached).containsExactly(own.id to "San A Skript.pdf")
    }

    @Test
    fun aDocumentThatCannotBeKeptStillSavesTheCards() {
        attachResult = AttachResult.NEEDS_ANDROID_15
        val viewModel = reviewing(qa("A?"))

        viewModel.save()

        assertThat(
            decks.decks.values
                .single()
                .cards,
        ).hasSize(1)
        val message = messages.message.value as DeckMessage.Generated
        assertThat(message.count).isEqualTo(1)
        assertThat(message.document).isEqualTo(AttachResult.NEEDS_ANDROID_15)
        assertThat(viewModel.state.value).isEqualTo(GenerateUiState.Done)
    }

    @Test
    fun aFailedSaveKeepsTheReview() {
        val viewModel = reviewing(qa("A?"))
        decks.failingWrites = true
        viewModel.save()
        assertThat(viewModel.review.save).isEqualTo(SaveState.FAILED)
    }

    /** A view model in the review with [cards], generated for a new deck. */
    private fun reviewing(vararg cards: Card): GenerateViewModel {
        val viewModel = viewModel()
        viewModel.setCategory(DeckCategory.SANITAETSWESEN)
        viewModel.start()
        generator.send(GenerationEvent.ChunkDone(0, cards.toList(), 0, 0), GenerationEvent.Finished())
        return viewModel
    }

    @Test
    fun startingStoresAResumableJobThatEachChunkExtends() {
        settings.provider.value = AiProvider.GEMINI
        secrets.key(AiProvider.GEMINI).value = TEST_GEMINI_KEY
        val viewModel = viewModel()
        viewModel.setCategory(DeckCategory.SANITAETSWESEN)
        viewModel.setCardMix(CardMix.MOSTLY_MC)
        viewModel.start()

        val job = jobs.stored.value!!
        assertThat(job.deckId).isEqualTo(generator.requests.single().deckId)
        assertThat(job.title).isEqualTo("San A Skript")
        assertThat(job.category).isEqualTo(DeckCategory.SANITAETSWESEN)
        assertThat(job.existing).isNull()
        assertThat(job.selection).isEqualTo(AiSelection(AiProvider.GEMINI, AiModelChoice.BALANCED))
        assertThat(job.cardMix).isEqualTo(CardMix.MOSTLY_MC)
        assertThat(job.document).isEqualTo(JobDocument("San A Skript.pdf", pages = 82))
        assertThat(job.chunks).isEqualTo(5)
        assertThat(job.createdAt).isEqualTo(Instant.parse("2026-12-21T10:00:00Z"))
        assertThat(jobs.document!!.decodeToString()).isEqualTo("pdf:San A Skript.pdf")

        generator.send(
            GenerationEvent.ChunkDone(0, listOf(qa("A?")), 1, 0, incomplete = true),
            GenerationEvent.ChunkSkipped(1, 21..40),
            GenerationEvent.ChunkFailed(2, AiError.Unauthorized),
        )

        assertThat(jobs.stored.value!!.progress)
            .isEqualTo(JobProgress(2, listOf(qa("A?")), rejected = 1, skipped = listOf(21..40), incomplete = listOf(1)))
        // A final error keeps the job: it can be continued once the key works again.
        assertThat(jobs.stored.value).isNotNull()
    }

    @Test
    fun savingOrDiscardingDeletesTheJob() {
        val saved = reviewing(qa("A?"))
        assertThat(
            jobs.stored.value!!
                .progress.nextChunk,
        ).isEqualTo(5)
        saved.save()
        assertThat(jobs.stored.value).isNull()

        val discarded = viewModel()
        discarded.start()
        assertThat(jobs.stored.value).isNotNull()
        discarded.discard()
        assertThat(jobs.stored.value).isNull()
    }

    @Test
    fun aDiscardWhileTheJobIsStillBeingStoredDeletesItOnceStored() {
        val gate = CompletableDeferred<Unit>()
        jobs.startGate = gate
        val viewModel = viewModel()
        viewModel.start()

        viewModel.discard()
        gate.complete(Unit)

        assertThat(jobs.stored.value).isNull()
        assertThat(jobs.document).isNull()
    }

    @Test
    fun theRunDoesNotWaitForTheJobToBeStoredAndItsProgressIsRecordedAfterwards() {
        val gate = CompletableDeferred<Unit>()
        jobs.startGate = gate
        val viewModel = viewModel()
        viewModel.start()
        assertThat(generator.requests).hasSize(1)
        generator.send(GenerationEvent.ChunkDone(0, listOf(qa("A?")), 0, 0))

        gate.complete(Unit)

        assertThat(
            jobs.stored.value!!
                .progress.cards
                .map { it.question },
        ).containsExactly("A?")
    }

    @Test
    fun aJobThatCannotBeStoredDoesNotStopTheRun() {
        jobs.failing = true
        val viewModel = viewModel()
        viewModel.start()
        generator.send(GenerationEvent.ChunkDone(0, listOf(qa("A?")), 0, 0))
        assertThat(generator.requests).hasSize(1)
        assertThat((viewModel.state.value as GenerateUiState.Running).cards).isEqualTo(1)
    }

    private fun storedJob(
        nextChunk: Int = 2,
        existing: DeckId? = null,
    ) = GenerationJob(
        DeckId("san-a-skript"),
        "San A Skript",
        DeckCategory.SANITAETSWESEN,
        existing,
        existing?.let { "San A" },
        AiSelection(AiProvider.GEMINI, AiModelChoice.FAST),
        CardMix.ONLY_MC,
        JobDocument("San A Skript.pdf", pages = 82),
        chunks = 5,
        JobProgress(nextChunk, listOf(qa("A?", "san-a-skript")), rejected = 1, skipped = listOf(21..40)),
        Instant.parse("2026-12-20T10:00:00Z"),
    ).also {
        jobs.stored.value = it
        jobs.document = "pdf".toByteArray()
    }

    @Test
    fun aStoredJobIsOfferedWithItsSettingsAndTheCostOfTheRemainingChunksOnly() {
        secrets.key(AiProvider.GEMINI).value = TEST_GEMINI_KEY
        storedJob()

        val viewModel = viewModel(RESUME_JOB_URI)

        val fast = AiSelection(AiProvider.GEMINI, AiModelChoice.FAST)
        assertThat(viewModel.state.value).isEqualTo(
            GenerateUiState.Resume(
                DocumentInfo("San A Skript.pdf", pages = 82),
                deckTitle = "San A Skript",
                existingDeck = false,
                nextChunk = 2,
                chunks = 5,
                cards = 1,
                model = AiModelChoice.FAST,
                provider = AiProvider.GEMINI,
                cardMix = CardMix.ONLY_MC,
                cost = ModelPricing.generationRange(SourceSize.Pdf(82), fast, fromChunk = 2),
                hasKey = true,
            ),
        )
        assertThat(generator.requests).isEmpty()
    }

    @Test
    fun resumingContinuesAtTheStoredChunkWithTheCardsSoFar() {
        secrets.key(AiProvider.GEMINI).value = TEST_GEMINI_KEY
        storedJob(existing = DeckId("san-a"))
        val viewModel = viewModel(RESUME_JOB_URI)

        viewModel.resume()

        val request = generator.requests.single()
        assertThat(request.firstChunk).isEqualTo(2)
        assertThat(request.deckId).isEqualTo(DeckId("san-a-skript"))
        assertThat(request.known.map { it.question }).containsExactly("A?")
        assertThat(request.selection).isEqualTo(AiSelection(AiProvider.GEMINI, AiModelChoice.FAST))
        assertThat(request.cardMix).isEqualTo(CardMix.ONLY_MC)

        generator.send(GenerationEvent.ChunkDone(2, listOf(qa("B?")), 0, 0))
        assertThat(
            jobs.stored.value!!
                .progress.nextChunk,
        ).isEqualTo(3)
        assertThat(
            jobs.stored.value!!
                .progress.cards
                .map { it.question },
        ).containsExactly("A?", "B?").inOrder()
        generator.send(GenerationEvent.Finished())
        assertThat(viewModel.review.cards.map { it.question }).containsExactly("A?", "B?").inOrder()
        assertThat(viewModel.review.rejected).isEqualTo(1)
        assertThat(viewModel.review.skipped).containsExactly(21..40)
    }

    @Test
    fun aResumedJobForAnExistingDeckIsAddedToIt() {
        secrets.key(AiProvider.GEMINI).value = TEST_GEMINI_KEY
        decks.decks[DeckId("san-a")] = Deck(DeckId("san-a"), "San A", "", 1, Deck.Origin.BUNDLED, listOf(qa("Alt?", "san-a")))
        storedJob(nextChunk = 5, existing = DeckId("san-a"))

        val viewModel = viewModel(RESUME_JOB_URI)
        viewModel.save()
        assertThat((viewModel.state.value as GenerateUiState.Review).confirmation?.deckTitle).isEqualTo("San A")
    }

    @Test
    fun aNewDeckThatWasAlreadySavedBeforeTheAppClosedIsAddedToInsteadOfFailing() {
        // Saved, but the app was closed before the job was deleted.
        val saved = Deck(DeckId("san-a-skript"), "San A Skript", "", 1, Deck.Origin.USER, listOf(qa("A?", "san-a-skript")))
        decks.decks[saved.id] = saved
        storedJob(nextChunk = 5)
        val viewModel = viewModel(RESUME_JOB_URI)

        viewModel.save()
        assertThat(viewModel.review.confirmation).isEqualTo(AddConfirmation("San A Skript", added = 0, existing = 1))
        viewModel.confirmAdd()

        assertThat(
            decks.decks.values
                .single()
                .cards
                .map { it.question },
        ).containsExactly("A?")
        assertThat(viewModel.state.value).isEqualTo(GenerateUiState.Done)
        assertThat(jobs.stored.value).isNull()
    }

    @Test
    fun aCompleteJobGoesStraightToTheReviewAndReviewingWorksBeforeResuming() {
        storedJob(nextChunk = 5)
        assertThat(viewModel(RESUME_JOB_URI).review.cards.map { it.question }).containsExactly("A?")

        storedJob(nextChunk = 2)
        val early = viewModel(RESUME_JOB_URI)
        early.reviewSoFar()
        assertThat(early.review.cards.map { it.question }).containsExactly("A?")
    }

    @Test
    fun withoutTheProvidersKeyAResumeCannotStartAndDiscardingDeletesTheJob() {
        storedJob()
        val viewModel = viewModel(RESUME_JOB_URI)
        assertThat((viewModel.state.value as GenerateUiState.Resume).hasKey).isFalse()
        viewModel.resume()
        assertThat(generator.requests).isEmpty()

        viewModel.discard()
        assertThat(jobs.stored.value).isNull()
        assertThat(viewModel.state.value).isEqualTo(GenerateUiState.Done)
    }

    @Test
    fun aJobThatIsGoneSaysSo() {
        assertThat(viewModel(RESUME_JOB_URI).state.value).isEqualTo(GenerateUiState.Unusable(SourceProblem.JOB_GONE))
        storedJob()
        jobs.document = null
        assertThat(viewModel(RESUME_JOB_URI).state.value).isEqualTo(GenerateUiState.Unusable(SourceProblem.JOB_GONE))
    }

    @Test
    fun aJobThatCannotBeReadRightNowIsKept() {
        val job = storedJob()
        restoreFails = true

        assertThat(viewModel(RESUME_JOB_URI).state.value).isEqualTo(GenerateUiState.Unusable(SourceProblem.JOB_UNREADABLE))
        assertThat(jobs.stored.value).isEqualTo(job)
    }

    @Test
    fun aJobWhoseDocumentIsChunkedDifferentlyNowIsDropped() {
        // E.g. an update changed the chunk size: the stored progress would point into other pages.
        jobs.stored.value = storedJob().copy(chunks = 4)
        assertThat(viewModel(RESUME_JOB_URI).state.value).isEqualTo(GenerateUiState.Unusable(SourceProblem.JOB_GONE))
        assertThat(jobs.stored.value).isNull()

        jobs.stored.value = storedJob().copy(document = JobDocument("Notiz.md", chars = 4), chunks = 2)
        jobs.document = "Kurz".toByteArray()
        assertThat(viewModel(RESUME_JOB_URI).state.value).isEqualTo(GenerateUiState.Unusable(SourceProblem.JOB_GONE))
        assertThat(jobs.stored.value).isNull()
    }

    private class FakeGenerator : DeckGenerator {
        val requests = mutableListOf<GenerationRequest>()
        var cancelled = 0
        private var channel = Channel<GenerationEvent>(Channel.UNLIMITED)

        override fun generate(request: GenerationRequest): Flow<GenerationEvent> {
            requests += request
            val events = Channel<GenerationEvent>(Channel.UNLIMITED).also { channel = it }
            return events.consumeAsFlow().onCompletion { if (it is CancellationException) cancelled++ }
        }

        fun send(vararg events: GenerationEvent) = events.forEach { channel.trySend(it) }
    }
}
