package de.vikueb.dlrglernen.ui.chat

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.ai.ModelPricing
import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiEvent
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.AiSelection
import de.vikueb.dlrglernen.domain.ai.ChatLimits
import de.vikueb.dlrglernen.domain.ai.OnDeviceModel
import de.vikueb.dlrglernen.domain.ai.OnDeviceModelState
import de.vikueb.dlrglernen.domain.document.Bm25Index
import de.vikueb.dlrglernen.domain.document.DocumentSearch
import de.vikueb.dlrglernen.domain.document.PassageQuery
import de.vikueb.dlrglernen.domain.document.SourcePassage
import de.vikueb.dlrglernen.domain.document.WholeDocument
import de.vikueb.dlrglernen.domain.document.selectPassages
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.ChatMessage.Role
import de.vikueb.dlrglernen.domain.model.ChatMessage.Status
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.DeckSummary
import de.vikueb.dlrglernen.domain.session.StudyItem
import de.vikueb.dlrglernen.testing.FakeAiSettings
import de.vikueb.dlrglernen.testing.FakeCardTutor
import de.vikueb.dlrglernen.testing.FakeChatRepository
import de.vikueb.dlrglernen.testing.FakeDeckRepository
import de.vikueb.dlrglernen.testing.FakeGeminiConsent
import de.vikueb.dlrglernen.testing.FakeOnDeviceModels
import de.vikueb.dlrglernen.testing.FakeReviewRepository
import de.vikueb.dlrglernen.testing.FakeSecretStore
import de.vikueb.dlrglernen.testing.FakeSourceDocumentRepository
import de.vikueb.dlrglernen.testing.MainDispatcherRule
import de.vikueb.dlrglernen.testing.TEST_GEMINI_KEY
import de.vikueb.dlrglernen.testing.TEST_KEY
import de.vikueb.dlrglernen.testing.TEST_OPENAI_KEY
import de.vikueb.dlrglernen.testing.card
import de.vikueb.dlrglernen.ui.ai.AiAccess
import de.vikueb.dlrglernen.ui.ai.AiReadiness
import de.vikueb.dlrglernen.ui.chat.CardChatUiState.Content
import de.vikueb.dlrglernen.ui.decks.DeckDocuments
import de.vikueb.dlrglernen.ui.decks.DeckMessage
import de.vikueb.dlrglernen.ui.generate.SourceProblem
import de.vikueb.dlrglernen.ui.importing.AttachResult
import de.vikueb.dlrglernen.ui.importing.PdfText
import de.vikueb.dlrglernen.ui.importing.SourceDocument
import de.vikueb.dlrglernen.ui.importing.SourceReadResult
import de.vikueb.dlrglernen.ui.importing.StoringSourceAttacher
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.Duration
import java.time.Instant

// runCurrent/advanceTimeBy are still experimental; they drive the answer stream and its 50 ms rendering throttle.
@OptIn(ExperimentalCoroutinesApi::class)
class CardChatViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val deck = FakeReviewRepository.DECK_ID
    private val cardA = card("a")
    private val decks = FakeDeckRepository(DeckSummary(deck, "San A", "", Deck.Origin.BUNDLED, 1, 1))
    private val reviews = FakeReviewRepository(listOf(StudyItem(cardA, null)))
    private val chats = FakeChatRepository()
    private val tutor = FakeCardTutor()
    private val settings = FakeAiSettings(AiModelChoice.FAST)
    private val secrets = FakeSecretStore(TEST_KEY)
    private val onDevice = FakeOnDeviceModels()
    private val consent = FakeGeminiConsent(confirmed = true)
    private val appJob = Job()
    private val sourceDocuments = FakeSourceDocumentRepository()
    private var search = DocumentSearch { deckId, query -> selectPassages(Bm25Index(sourceDocuments.passages(deckId)), query) }

    private var read: SourceReadResult =
        SourceReadResult.Read(
            SourceDocument.Text("Skript.md", "Die stabile Seitenlage bei Bewusstlosigkeit."),
        )
    private var readGate: CompletableDeferred<Unit>? = null
    private val reads = mutableListOf<String>()
    private val deckDocuments =
        DeckDocuments(
            {
                reads += it
                readGate?.await()
                read
            },
            StoringSourceAttacher(sourceDocuments, { _, _ -> PdfText.Unsupported }, Dispatchers.Unconfined),
            sourceDocuments,
        )

    private val owner = ViewModelStore()

    /** Owned by [owner], so [leave] clears it like leaving the screen does (cancelling its scope). */
    private fun TestScope.viewModel(cardId: String = "a") =
        ViewModelProvider
            .create(
                owner,
                viewModelFactory {
                    initializer {
                        CardChatViewModel(
                            deck.value,
                            cardId,
                            decks,
                            reviews,
                            chats,
                            tutor,
                            settings,
                            AiAccess(secrets, onDevice),
                            CoroutineScope(appJob + main.dispatcher),
                            sourceDocuments,
                            search,
                            consent,
                            deckDocuments,
                        )
                    }
                },
            )[cardId, CardChatViewModel::class]
            .also { viewModel -> backgroundScope.launch(main.dispatcher) { viewModel.state.collect {} } }

    private fun leave() = owner.clear()

    private val CardChatViewModel.content get() = state.value as Content

    private fun stored() = chats.chats.value[deck to CardId("a")].orEmpty()

    @Test
    fun leavingReleasesTheSearchIndex() =
        runTest {
            var releases = 0
            search =
                object : DocumentSearch {
                    override suspend fun search(
                        deckId: DeckId,
                        query: PassageQuery,
                    ) = emptyList<SourcePassage>()

                    override fun release() {
                        releases++
                    }
                }
            viewModel()
            assertThat(releases).isEqualTo(0)

            leave()

            assertThat(releases).isEqualTo(1)
        }

    @Test
    fun loadsTheCardItsChatAndWhetherAKeyExists() =
        runTest {
            chats.put(
                deck,
                CardId("a"),
                ChatMessage(Role.USER, "Frage?", Instant.EPOCH),
                ChatMessage(Role.ASSISTANT, "Antwort", Instant.EPOCH),
            )
            val content = viewModel().content

            assertThat(content.card).isEqualTo(cardA)
            assertThat(content.messages.map { it.text }).containsExactly("Frage?", "Antwort").inOrder()
            assertThat(content.readiness).isEqualTo(AiReadiness.READY)
            assertThat(content.pending).isNull()
        }

    @Test
    fun geminiWithUnconfirmedTermsAsksFirstAndSendsNothing() =
        runTest {
            consent.confirmed.value = false
            secrets.key(AiProvider.GEMINI).value = TEST_GEMINI_KEY
            settings.setProvider(AiProvider.GEMINI)
            val viewModel = viewModel()
            assertThat(viewModel.content.termsRequired).isTrue()

            viewModel.send("Wie tief drücken?")
            viewModel.editInput("Wie schnell drücken?")
            viewModel.sendInput()
            assertThat(tutor.requests).isEmpty()
            assertThat(viewModel.input).isEqualTo("Wie schnell drücken?")

            viewModel.confirmTerms()
            assertThat(consent.confirmations).isEqualTo(1)
            assertThat(viewModel.content.termsRequired).isFalse()
            viewModel.sendInput()
            assertThat(tutor.requests.single().question).isEqualTo("Wie schnell drücken?")
        }

    @Test
    fun otherProvidersNeedNoGeminiConfirmation() =
        runTest {
            consent.confirmed.value = false
            val viewModel = viewModel()
            assertThat(viewModel.content.termsRequired).isFalse()
            viewModel.send("Wie tief drücken?")
            assertThat(tutor.requests).hasSize(1)
        }

    @Test
    fun withoutADocumentADocumentScopeOffersToAddOne() =
        runTest {
            val viewModel = viewModel()
            viewModel.selectDocumentScope(DocumentScope.WHOLE)
            assertThat(viewModel.content.documentNeeded).isTrue()
            assertThat(viewModel.content.scope).isEqualTo(DocumentScope.CARD)

            viewModel.dismissDocumentNeeded()
            assertThat(viewModel.content.documentNeeded).isFalse()

            viewModel.selectDocumentScope(DocumentScope.CARD)
            assertThat(viewModel.content.documentNeeded).isFalse()
        }

    @Test
    fun aDocumentAddedInTheChatJoinsThisDeckAndIsUsableAtOnceWithTheDraftKept() =
        runTest {
            val viewModel = viewModel()
            viewModel.editInput("Wie lagere ich?")
            readGate = CompletableDeferred()

            viewModel.addDocument("content://docs/skript")
            runCurrent()
            assertThat(viewModel.content.addingDocument).isTrue()
            viewModel.addDocument("content://docs/again")
            readGate!!.complete(Unit)
            runCurrent()

            assertThat(reads).containsExactly("content://docs/skript")
            assertThat(viewModel.content.addingDocument).isFalse()
            assertThat((viewModel.content.documentResult as DeckMessage.DocumentAdded).result).isEqualTo(AttachResult.ATTACHED)
            assertThat(viewModel.content.hasDocument).isTrue()
            assertThat(sourceDocuments.documents.value.keys).containsExactly(deck)
            assertThat(viewModel.input).isEqualTo("Wie lagere ich?")
            assertThat(tutor.requests).isEmpty()

            viewModel.documentResultShown()
            assertThat(viewModel.content.documentResult).isNull()
            viewModel.selectDocumentScope(DocumentScope.PASSAGES)
            assertThat(viewModel.content.scope).isEqualTo(DocumentScope.PASSAGES)
        }

    @Test
    fun anUnusableDocumentIsReportedLikeInTheDeckList() =
        runTest {
            read = SourceReadResult.NotSupported
            val viewModel = viewModel()
            viewModel.addDocument("content://docs/bild")
            runCurrent()
            assertThat((viewModel.content.documentResult as DeckMessage.DocumentUnusable).problem).isEqualTo(SourceProblem.NOT_SUPPORTED)
            assertThat(viewModel.content.hasDocument).isFalse()
        }

    @Test
    fun withoutADocumentTheDocumentChipIsOffAndCannotBeTurnedOn() =
        runTest {
            val viewModel = viewModel()
            assertThat(viewModel.content.hasDocument).isFalse()

            viewModel.selectDocumentScope(DocumentScope.PASSAGES)
            viewModel.send("Wie groß ist der Guedeltubus?")

            assertThat(viewModel.content.scope).isNotEqualTo(DocumentScope.PASSAGES)
            assertThat(tutor.requests.single().passages).isEmpty()
        }

    @Test
    fun theDocumentIsOnlyUsedOnRequest() =
        runTest {
            sourceDocuments.put(deck, "San A", "Die stabile Seitenlage bei Bewusstlosigkeit.", "Der Guedeltubus hält die Atemwege frei.")
            val viewModel = viewModel()
            assertThat(viewModel.content.hasDocument).isTrue()
            assertThat(viewModel.content.scope).isEqualTo(DocumentScope.CARD)

            viewModel.send("Wofür ist der Guedeltubus?")
            tutor.send(AiEvent.Completed("Für freie Atemwege.", truncated = false))

            assertThat(tutor.requests.single().passages).isEmpty()
            assertThat(stored().last().passages).isNull()
        }

    @Test
    fun withTheChipOnMatchingPassagesGoWithTheQuestionAndStayWithTheAnswer() =
        runTest {
            sourceDocuments.put(deck, "San A", "Die stabile Seitenlage bei Bewusstlosigkeit.", "Der Guedeltubus hält die Atemwege frei.")
            val viewModel = viewModel()
            viewModel.selectDocumentScope(DocumentScope.PASSAGES)

            viewModel.send("Wofür ist der Guedeltubus?")

            val sent = tutor.requests.single().passages
            assertThat(sent.map { it.text }).containsExactly("Der Guedeltubus hält die Atemwege frei.")
            assertThat(
                viewModel.content.pending
                    ?.passages
                    ?.map { it.citation },
            ).containsExactly("S. 2")
            tutor.send(AiEvent.Completed("Für freie Atemwege (S. 2).", truncated = false))
            assertThat(stored().last().passages?.map { it.citation }).containsExactly("S. 2")
            assertThat(stored().first().passages).isNull()

            viewModel.send("Und die Seitenlage?")
            assertThat(viewModel.content.scope).isEqualTo(DocumentScope.PASSAGES)
            assertThat(
                tutor.requests
                    .last()
                    .passages
                    .map { it.pageLabel },
            ).containsExactly("1")
        }

    @Test
    fun aQuestionWithoutMatchingPassageIsAnsweredWithoutAndSaysSo() =
        runTest {
            sourceDocuments.put(deck, "San A", "Die stabile Seitenlage bei Bewusstlosigkeit.")
            val viewModel = viewModel()
            viewModel.selectDocumentScope(DocumentScope.PASSAGES)

            viewModel.send("Wie funktioniert ein Vergaser?")
            tutor.send(AiEvent.Completed("Das steht nicht in der Unterlage.", truncated = false))

            assertThat(tutor.requests.single().passages).isEmpty()
            assertThat(stored().last().passages).isEmpty()
        }

    @Test
    fun aFailingSearchSendsTheQuestionWithoutPassages() =
        runTest {
            sourceDocuments.put(deck, "San A", "Die stabile Seitenlage bei Bewusstlosigkeit.")
            val viewModel = viewModel()
            viewModel.selectDocumentScope(DocumentScope.PASSAGES)
            sourceDocuments.failing = true

            viewModel.send("Seitenlage?")

            assertThat(tutor.requests.single().passages).isEmpty()
            assertThat(viewModel.content.pending?.passages).isNull()
        }

    @Test
    fun theChipCanBeTurnedOffAgain() =
        runTest {
            sourceDocuments.put(deck, "San A", "Die stabile Seitenlage bei Bewusstlosigkeit.")
            val viewModel = viewModel()
            viewModel.selectDocumentScope(DocumentScope.PASSAGES)
            viewModel.selectDocumentScope(DocumentScope.CARD)

            viewModel.send("Seitenlage?")

            assertThat(tutor.requests.single().passages).isEmpty()
        }

    @Test
    fun askingTheWholeDocumentShowsItsCostFirst() =
        runTest {
            sourceDocuments.put(deck, "San A", "a".repeat(300_000))
            val viewModel = viewModel()

            viewModel.selectDocumentScope(DocumentScope.WHOLE)

            val offer = viewModel.content.wholeDocumentOffer as WholeDocumentOffer.Ready
            assertThat(offer.chars).isEqualTo(300_000)
            assertThat(offer.documents).isEqualTo(1)
            assertThat(offer.selection).isEqualTo(AiSelection(AiProvider.ANTHROPIC, AiModelChoice.FAST))
            val haiku = AiSelection(AiProvider.ANTHROPIC, AiModelChoice.FAST)
            assertThat(
                offer.first,
            ).isEqualTo(ModelPricing.euroRange(WholeDocument.estimate(300_000, cached = true, followUp = false), haiku))
            assertThat(
                offer.followUp,
            ).isEqualTo(ModelPricing.euroRange(WholeDocument.estimate(300_000, cached = true, followUp = true), haiku))
            assertThat(viewModel.content.scope).isNotEqualTo(DocumentScope.WHOLE)

            viewModel.dismissWholeDocumentOffer()
            assertThat(viewModel.content.wholeDocumentOffer).isNull()
            viewModel.send("Was steht drin?")
            assertThat(tutor.requests.single().wholeDocument).isFalse()
        }

    @Test
    fun withGeminiEveryQuestionCostsTheSame() =
        runTest {
            secrets.key(AiProvider.GEMINI).value = TEST_GEMINI_KEY
            settings.setProvider(AiProvider.GEMINI)
            sourceDocuments.put(deck, "San A", "a".repeat(300_000))
            val viewModel = viewModel()

            viewModel.selectDocumentScope(DocumentScope.WHOLE)

            val offer = viewModel.content.wholeDocumentOffer as WholeDocumentOffer.Ready
            assertThat(offer.selection.provider).isEqualTo(AiProvider.GEMINI)
            assertThat(offer.first).isEqualTo(offer.followUp)
        }

    @Test
    fun withOpenAiFollowUpsReadTheCache() =
        runTest {
            secrets.key(AiProvider.OPENAI).value = TEST_OPENAI_KEY
            settings.setProvider(AiProvider.OPENAI)
            settings.setModel(AiProvider.OPENAI, AiModelChoice.THOROUGH)
            sourceDocuments.put(deck, "San A", "a".repeat(300_000))
            val viewModel = viewModel()

            viewModel.selectDocumentScope(DocumentScope.WHOLE)

            val offer = viewModel.content.wholeDocumentOffer as WholeDocumentOffer.Ready
            val astra = AiSelection(AiProvider.OPENAI, AiModelChoice.THOROUGH)
            assertThat(offer.selection).isEqualTo(astra)
            assertThat(
                offer.first,
            ).isEqualTo(ModelPricing.euroRange(WholeDocument.estimate(300_000, cached = true, followUp = false), astra))
            assertThat(
                offer.followUp,
            ).isEqualTo(ModelPricing.euroRange(WholeDocument.estimate(300_000, cached = true, followUp = true), astra))
            assertThat(offer.first).isNotEqualTo(offer.followUp)
        }

    @Test
    fun afterConfirmingEveryQuestionTakesTheWholeDocumentUntilTurnedOff() =
        runTest {
            sourceDocuments.put(deck, "San A", "Seite eins.", "Seite zwei.")
            sourceDocuments.put(deck, "Notizen", "Eigene Notiz.")
            val viewModel = viewModel()
            viewModel.selectDocumentScope(DocumentScope.WHOLE)
            assertThat((viewModel.content.wholeDocumentOffer as WholeDocumentOffer.Ready).documents).isEqualTo(2)

            viewModel.acceptWholeDocument()
            assertThat(viewModel.content.scope).isEqualTo(DocumentScope.WHOLE)
            assertThat(viewModel.content.wholeDocumentOffer).isNull()
            viewModel.send("Fasse zusammen.")
            tutor.send(AiEvent.Completed("Zusammenfassung.", truncated = false))

            val request = tutor.requests.single()
            assertThat(request.wholeDocument).isTrue()
            assertThat(request.passages.map { it.text }).containsExactly("Seite eins.", "Seite zwei.", "Eigene Notiz.").inOrder()
            assertThat(stored().last().passages?.map { it.documentName }).containsExactly("San A", "Notizen").inOrder()

            viewModel.selectDocumentScope(DocumentScope.CARD)
            viewModel.send("Und sonst?")
            assertThat(tutor.requests.last().wholeDocument).isFalse()
            assertThat(tutor.requests.last().passages).isEmpty()
        }

    @Test
    fun theOnDeviceModelAnswersOnceItIsInstalled() =
        runTest {
            settings.setProvider(AiProvider.ON_DEVICE)
            val viewModel = viewModel()
            assertThat(viewModel.content.readiness).isEqualTo(AiReadiness.NEEDS_MODEL)
            viewModel.send("Warum?")
            assertThat(tutor.requests).isEmpty()

            onDevice.current.value = OnDeviceModelState.Installed(OnDeviceModel.E4B)
            assertThat(viewModel.content.readiness).isEqualTo(AiReadiness.READY)
            viewModel.send("Warum?")
            assertThat(
                tutor.requests
                    .single()
                    .selection.provider,
            ).isEqualTo(AiProvider.ON_DEVICE)
        }

    @Test
    fun anUnsuitedDeviceIsReported() =
        runTest {
            settings.setProvider(AiProvider.ON_DEVICE)
            onDevice.current.value = OnDeviceModelState.Unsupported

            assertThat(viewModel().content.readiness).isEqualTo(AiReadiness.UNSUPPORTED)
        }

    @Test
    fun theOnDeviceModelTakesPassagesInsteadOfTheWholeDocument() =
        runTest {
            val viewModel = consentedToTheWholeDocument()
            settings.setProvider(AiProvider.ON_DEVICE)
            onDevice.current.value = OnDeviceModelState.Installed(OnDeviceModel.E2B)
            assertThat(viewModel.content.scope).isEqualTo(DocumentScope.PASSAGES)

            viewModel.send("Seite eins?")
            assertThat(tutor.requests.single().wholeDocument).isFalse()
            assertThat(
                tutor.requests
                    .single()
                    .passages
                    .map { it.text },
            ).contains("Seite eins.")

            viewModel.selectDocumentScope(DocumentScope.CARD)
            viewModel.selectDocumentScope(DocumentScope.WHOLE)
            assertThat(viewModel.content.wholeDocumentOffer).isNull()
            assertThat(viewModel.content.scope).isEqualTo(DocumentScope.CARD)
        }

    private fun TestScope.consentedToTheWholeDocument(): CardChatViewModel {
        sourceDocuments.put(deck, "San A", "Seite eins.", "Seite zwei.")
        secrets.key(AiProvider.GEMINI).value = TEST_GEMINI_KEY
        return viewModel().apply {
            selectDocumentScope(DocumentScope.WHOLE)
            acceptWholeDocument()
        }
    }

    @Test
    fun cancellingTheWholeDocumentKeepsThePreviousChoice() =
        runTest {
            sourceDocuments.put(deck, "San A", "Seite eins.")
            val viewModel = viewModel()
            viewModel.selectDocumentScope(DocumentScope.PASSAGES)

            viewModel.selectDocumentScope(DocumentScope.WHOLE)
            assertThat(viewModel.content.wholeDocumentOffer).isNotNull()
            assertThat(viewModel.content.scope).isEqualTo(DocumentScope.PASSAGES)
            viewModel.dismissWholeDocumentOffer()

            assertThat(viewModel.content.scope).isEqualTo(DocumentScope.PASSAGES)
        }

    @Test
    fun theWholeDocumentModeKnowsItsTokens() =
        runTest {
            sourceDocuments.put(deck, "San A", "a".repeat(1_000))
            val viewModel = viewModel()
            assertThat(viewModel.content.wholeDocumentTokens).isNull()

            viewModel.selectDocumentScope(DocumentScope.WHOLE)
            viewModel.acceptWholeDocument()

            assertThat(viewModel.content.scope).isEqualTo(DocumentScope.WHOLE)
            assertThat(viewModel.content.wholeDocumentTokens).isEqualTo(400)
        }

    @Test
    fun aDroppedConsentFallsBackToThePreviousChoice() =
        runTest {
            sourceDocuments.put(deck, "San A", "Die stabile Seitenlage.")
            secrets.key(AiProvider.GEMINI).value = TEST_GEMINI_KEY
            val viewModel = viewModel()
            viewModel.selectDocumentScope(DocumentScope.PASSAGES)
            viewModel.selectDocumentScope(DocumentScope.WHOLE)
            viewModel.acceptWholeDocument()

            settings.setProvider(AiProvider.GEMINI)
            viewModel.send("Seitenlage?")

            assertThat(tutor.requests).isEmpty()
            assertThat(viewModel.content.scope).isEqualTo(DocumentScope.PASSAGES)
            assertThat(viewModel.content.wholeDocumentOffer).isNotNull()
        }

    @Test
    fun aSwitchToAnotherProviderAsksAgainInsteadOfSending() =
        runTest {
            val viewModel = consentedToTheWholeDocument()

            settings.setProvider(AiProvider.GEMINI)
            viewModel.send("Fasse zusammen.")

            assertThat(tutor.requests).isEmpty()
            assertThat(viewModel.content.scope).isNotEqualTo(DocumentScope.WHOLE)
            val offer = viewModel.content.wholeDocumentOffer as WholeDocumentOffer.Ready
            assertThat(offer.selection.provider).isEqualTo(AiProvider.GEMINI)
            assertThat(viewModel.input).isEqualTo("Fasse zusammen.")

            viewModel.acceptWholeDocument()
            viewModel.send("Fasse zusammen.")
            assertThat(tutor.requests.single().wholeDocument).isTrue()
        }

    @Test
    fun anotherModelAsksAgainToo() =
        runTest {
            val viewModel = consentedToTheWholeDocument()

            settings.setModel(AiProvider.ANTHROPIC, AiModelChoice.THOROUGH)
            viewModel.send("Fasse zusammen.")

            assertThat(tutor.requests).isEmpty()
            assertThat((viewModel.content.wholeDocumentOffer as WholeDocumentOffer.Ready).selection.model).isEqualTo(AiModelChoice.THOROUGH)
        }

    @Test
    fun aChangedDocumentAsksAgain() =
        runTest {
            val viewModel = consentedToTheWholeDocument()

            sourceDocuments.put(deck, "Notizen", "Noch viel mehr Text.")
            viewModel.send("Fasse zusammen.")

            assertThat(tutor.requests).isEmpty()
            assertThat((viewModel.content.wholeDocumentOffer as WholeDocumentOffer.Ready).documents).isEqualTo(2)
        }

    @Test
    fun removingTheDocumentEndsTheWholeDocumentMode() =
        runTest {
            val viewModel = consentedToTheWholeDocument()
            val stored = sourceDocuments.documents.value.getValue(deck)

            sourceDocuments.documents.value = emptyMap()
            assertThat(viewModel.content.scope).isNotEqualTo(DocumentScope.WHOLE)
            sourceDocuments.documents.value = mapOf(deck to stored)

            assertThat(viewModel.content.scope).isNotEqualTo(DocumentScope.WHOLE)
        }

    @Test
    fun aRequestThatFailsValidationBecomesAnErrorNotACrash() =
        runTest {
            sourceDocuments.put(deck, "San A", "Seitenlage.")
            search = DocumentSearch { deckId, _ -> List(9) { sourceDocuments.passages(deckId).single() } }
            val viewModel = viewModel()
            viewModel.selectDocumentScope(DocumentScope.PASSAGES)

            viewModel.send("Seitenlage?")

            assertThat(tutor.requests).isEmpty()
            assertThat(viewModel.content.error?.error).isEqualTo(AiError.InvalidRequest)
        }

    @Test
    fun aDocumentTooLargeForOneRequestIsRefused() =
        runTest {
            val page = "a".repeat(1_000_000)
            sourceDocuments.put(deck, "Riesig", page, page, page)
            val viewModel = viewModel()

            viewModel.selectDocumentScope(DocumentScope.WHOLE)

            val offer = viewModel.content.wholeDocumentOffer as WholeDocumentOffer.TooLarge
            assertThat(offer.tokens).isEqualTo(1_200_000)
            assertThat(offer.maxTokens).isEqualTo(WholeDocument.MAX_TOKENS)
            viewModel.acceptWholeDocument()
            assertThat(viewModel.content.scope).isNotEqualTo(DocumentScope.WHOLE)
        }

    @Test
    fun withoutADocumentThereIsNothingToOfferAndAFailedLoadIsReported() =
        runTest {
            val viewModel = viewModel()
            viewModel.selectDocumentScope(DocumentScope.WHOLE)
            assertThat(viewModel.content.wholeDocumentOffer).isNull()

            sourceDocuments.put(deck, "San A", "Text.")
            sourceDocuments.failing = true
            viewModel.selectDocumentScope(DocumentScope.WHOLE)
            assertThat(viewModel.content.wholeDocumentOffer).isNull()
            assertThat(viewModel.content.notice).isEqualTo(ChatNotice.DOCUMENT_FAILED)
        }

    @Test
    fun aDocumentThatCannotBeLoadedWhenAskingReturnsTheQuestion() =
        runTest {
            sourceDocuments.put(deck, "San A", "Text.")
            val viewModel = viewModel()
            viewModel.selectDocumentScope(DocumentScope.WHOLE)
            viewModel.acceptWholeDocument()
            sourceDocuments.failing = true

            viewModel.send("Fasse zusammen.")

            assertThat(tutor.requests).isEmpty()
            assertThat(viewModel.content.notice).isEqualTo(ChatNotice.DOCUMENT_FAILED)
            assertThat(viewModel.content.pending).isNull()
            assertThat(viewModel.input).isEqualTo("Fasse zusammen.")
        }

    @Test
    fun unknownOrInvalidCardsAreNotFound() =
        runTest {
            assertThat(viewModel("zzz").state.value).isEqualTo(CardChatUiState.NotFound)
            assertThat(viewModel("a b").state.value).isEqualTo(CardChatUiState.NotFound)
        }

    @Test
    fun aFailingDatabaseCanBeRetried() =
        runTest {
            reviews.failLoading = true
            val viewModel = viewModel()
            assertThat(viewModel.state.value).isEqualTo(CardChatUiState.LoadFailed)

            reviews.failLoading = false
            viewModel.retryLoading()
            assertThat(viewModel.state.value).isInstanceOf(Content::class.java)
        }

    @Test
    fun withoutAKeyNothingIsSent() =
        runTest {
            secrets.key.value = null
            val viewModel = viewModel()
            assertThat(viewModel.content.readiness).isEqualTo(AiReadiness.NEEDS_KEY)

            viewModel.send("Warum?")
            assertThat(tutor.requests).isEmpty()
        }

    @Test
    fun sendingAsksTheTutorWithCardDeckHistoryAndModel() =
        runTest {
            chats.put(deck, CardId("a"), ChatMessage(Role.USER, "Alt?", Instant.EPOCH), ChatMessage(Role.ASSISTANT, "Alt.", Instant.EPOCH))
            val viewModel = viewModel()
            viewModel.editInput("  Warum ist das so?  ")
            viewModel.sendInput()

            val request = tutor.requests.single()
            assertThat(request.question).isEqualTo("Warum ist das so?")
            assertThat(request.card).isEqualTo(cardA)
            assertThat(request.deckTitle).isEqualTo("San A")
            assertThat(request.history.map { it.text }).containsExactly("Alt?", "Alt.").inOrder()
            assertThat(request.selection).isEqualTo(AiSelection(AiProvider.ANTHROPIC, AiModelChoice.FAST))
            assertThat(viewModel.input).isEmpty()
            assertThat(viewModel.content.pending).isEqualTo(PendingExchange("Warum ist das so?"))
            assertThat(viewModel.content.status).isEqualTo(ChatStatus.TYPING)
        }

    @Test
    fun whetherAKeyExistsDependsOnTheActiveProvider() =
        runTest {
            val viewModel = viewModel()
            settings.setProvider(AiProvider.GEMINI)
            assertThat(viewModel.content.provider).isEqualTo(AiProvider.GEMINI)
            assertThat(viewModel.content.readiness).isEqualTo(AiReadiness.NEEDS_KEY)

            viewModel.send("Warum?")
            assertThat(tutor.requests).isEmpty()

            secrets.key(AiProvider.GEMINI).value = TEST_GEMINI_KEY
            assertThat(viewModel.content.readiness).isEqualTo(AiReadiness.READY)
        }

    @Test
    fun theNextQuestionGoesToTheActiveProviderWithItsModel() =
        runTest {
            secrets.key(AiProvider.GEMINI).value = TEST_GEMINI_KEY
            val viewModel = viewModel()
            settings.setModel(AiProvider.GEMINI, AiModelChoice.THOROUGH)
            settings.setProvider(AiProvider.GEMINI)

            viewModel.send("Warum?")

            assertThat(tutor.requests.single().selection).isEqualTo(AiSelection(AiProvider.GEMINI, AiModelChoice.THOROUGH))
        }

    @Test
    fun blankQuestionsAreNotSentAndLongOnesAreCut() =
        runTest {
            val viewModel = viewModel()
            viewModel.editInput(" \n ")
            viewModel.sendInput()
            assertThat(tutor.requests).isEmpty()

            viewModel.editInput("x".repeat(1200))
            assertThat(viewModel.input).hasLength(ChatLimits.MAX_QUESTION_CHARS)
        }

    @Test
    fun deltasAreShownAtMostEvery50Milliseconds() =
        runTest {
            val viewModel = viewModel()
            viewModel.send("Warum?")
            tutor.send(AiEvent.Delta("Weil "))
            tutor.send(AiEvent.Delta("es "))
            assertThat(viewModel.content.pending?.answer).isEmpty()

            advanceTimeBy(51)
            assertThat(viewModel.content.pending?.answer).isEqualTo("Weil es ")
            tutor.send(AiEvent.Delta("so ist."))
            assertThat(viewModel.content.pending?.answer).isEqualTo("Weil es ")
            advanceTimeBy(51)
            assertThat(viewModel.content.pending?.answer).isEqualTo("Weil es so ist.")
        }

    @Test
    fun aCompletedAnswerIsStoredOnce() =
        runTest {
            val viewModel = viewModel()
            viewModel.send("Warum?")
            tutor.send(AiEvent.Delta("Weil."), AiEvent.Completed("Weil.", truncated = false))
            runCurrent()

            assertThat(stored().map { Triple(it.role, it.text, it.status) })
                .containsExactly(Triple(Role.USER, "Warum?", Status.COMPLETE), Triple(Role.ASSISTANT, "Weil.", Status.COMPLETE))
                .inOrder()
            assertThat(viewModel.content.pending).isNull()
            assertThat(viewModel.content.messages).hasSize(2)
            assertThat(viewModel.content.status).isEqualTo(ChatStatus.DONE)
        }

    @Test
    fun aTruncatedAnswerIsStoredAsTruncated() =
        runTest {
            val viewModel = viewModel()
            viewModel.send("Warum?")
            tutor.send(AiEvent.Completed("Weil", truncated = true))
            runCurrent()

            assertThat(stored().last().status).isEqualTo(Status.TRUNCATED)
        }

    @Test
    fun stoppingKeepsAndStoresTheTextSoFar() =
        runTest {
            val viewModel = viewModel()
            viewModel.send("Warum?")
            tutor.send(AiEvent.Delta("Weil"))
            viewModel.stop()
            runCurrent()

            assertThat(tutor.cancelled).isEqualTo(1)
            assertThat(stored().last().let { it.text to it.status }).isEqualTo("Weil" to Status.STOPPED)
            assertThat(viewModel.content.status).isEqualTo(ChatStatus.STOPPED)
        }

    @Test
    fun stoppingBeforeAnyTextStoresNothingAndReturnsTheQuestion() =
        runTest {
            val viewModel = viewModel()
            viewModel.send("Warum?")
            viewModel.stop()
            runCurrent()

            assertThat(stored()).isEmpty()
            assertThat(viewModel.content.pending).isNull()
            assertThat(viewModel.input).isEqualTo("Warum?")
        }

    @Test
    fun stoppingConfirmsItBrieflyAtTheInput() =
        runTest {
            val viewModel = viewModel()
            viewModel.send("Warum?")
            viewModel.stop()
            runCurrent()
            assertThat(viewModel.content.stopNote).isEqualTo(StopNote.QUESTION_RETURNED)

            advanceTimeBy(STOP_NOTE_MILLIS - 1)
            assertThat(viewModel.content.stopNote).isEqualTo(StopNote.QUESTION_RETURNED)
            advanceTimeBy(2)
            assertThat(viewModel.content.stopNote).isNull()
        }

    @Test
    fun stoppingWithTextConfirmsThatTheTextIsKeptAndTheNextQuestionHidesTheNote() =
        runTest {
            val viewModel = viewModel()
            viewModel.send("Warum?")
            tutor.send(AiEvent.Delta("Weil"))
            viewModel.stop()
            runCurrent()
            assertThat(viewModel.content.stopNote).isEqualTo(StopNote.ANSWER_KEPT)

            viewModel.send("Und?")
            runCurrent()
            assertThat(viewModel.content.stopNote).isNull()
        }

    @Test
    fun aRefusalDiscardsThePartialTextAndReturnsTheQuestion() =
        runTest {
            val viewModel = viewModel()
            viewModel.send("Warum?")
            tutor.send(AiEvent.Delta("Teil"), AiEvent.Failed(AiError.Refused))
            runCurrent()

            assertThat(stored()).isEmpty()
            assertThat(viewModel.content.pending).isNull()
            assertThat(viewModel.content.error).isEqualTo(ChatError(AiError.Refused))
            assertThat(viewModel.input).isEqualTo("Warum?")
        }

    @Test
    fun aFailureMidStreamKeepsThePartialTextUnstoredAndCanBeRetried() =
        runTest {
            val viewModel = viewModel()
            viewModel.send("Warum?")
            tutor.send(AiEvent.Delta("Teil"), AiEvent.Failed(AiError.Offline))
            runCurrent()

            assertThat(stored()).isEmpty()
            assertThat(viewModel.content.pending).isEqualTo(PendingExchange("Warum?", "Teil", AnswerState.INCOMPLETE))
            assertThat(viewModel.content.error).isEqualTo(ChatError(AiError.Offline))
            assertThat(viewModel.content.status).isEqualTo(ChatStatus.FAILED)

            viewModel.retry()
            assertThat(tutor.requests.map { it.question }).containsExactly("Warum?", "Warum?")
            assertThat(viewModel.content.pending).isEqualTo(PendingExchange("Warum?"))
            assertThat(viewModel.content.error).isNull()
        }

    @Test
    fun aFailureBeforeAnyTextKeepsTheQuestion() =
        runTest {
            val viewModel = viewModel()
            viewModel.send("Warum?")
            tutor.send(AiEvent.Failed(AiError.Unauthorized))
            runCurrent()

            assertThat(viewModel.content.pending).isEqualTo(PendingExchange("Warum?", "", AnswerState.FAILED))
        }

    @Test
    fun aBlankCompletedAnswerCountsAsEmpty() =
        runTest {
            val viewModel = viewModel()
            viewModel.send("Warum?")
            tutor.send(AiEvent.Completed(" ", truncated = false))
            runCurrent()

            assertThat(stored()).isEmpty()
            assertThat(viewModel.content.error).isEqualTo(ChatError(AiError.EmptyAnswer))
        }

    @Test
    fun rateLimitsDisableRetryUntilTheWaitIsOver() =
        runTest {
            val viewModel = viewModel()
            viewModel.send("Warum?")
            tutor.send(AiEvent.Failed(AiError.RateLimited(Duration.ofSeconds(3))))
            runCurrent()
            assertThat(viewModel.content.error?.retryEnabled).isFalse()

            viewModel.retry()
            assertThat(tutor.requests).hasSize(1)
            advanceTimeBy(1_001)
            assertThat(viewModel.content.error?.retryInSeconds).isEqualTo(2)
            advanceTimeBy(2_000)
            assertThat(viewModel.content.error?.retryEnabled).isTrue()
        }

    @Test
    fun aRateLimitWithoutAWaitAllowsRetryAtOnce() =
        runTest {
            val viewModel = viewModel()
            viewModel.send("Warum?")
            tutor.send(AiEvent.Failed(AiError.RateLimited(null)))
            runCurrent()

            assertThat(viewModel.content.error?.retryEnabled).isTrue()
        }

    @Test
    fun onlyOneQuestionAtATime() =
        runTest {
            val viewModel = viewModel()
            viewModel.send("Eins?")
            viewModel.send("Zwei?")

            assertThat(tutor.requests.map { it.question }).containsExactly("Eins?")
        }

    @Test
    fun clearingTheHistoryDeletesTheCardsChat() =
        runTest {
            chats.put(deck, CardId("a"), ChatMessage(Role.USER, "Frage?", Instant.EPOCH), ChatMessage(Role.ASSISTANT, "A", Instant.EPOCH))
            val viewModel = viewModel()
            viewModel.clearHistory()

            assertThat(viewModel.content.messages).isEmpty()
        }

    @Test
    fun aFailedStoreKeepsTheAnswerVisible() =
        runTest {
            val viewModel = viewModel()
            viewModel.send("Warum?")
            chats.failing = true
            tutor.send(AiEvent.Completed("Weil.", truncated = false))
            runCurrent()

            assertThat(viewModel.state.value).isInstanceOf(Content::class.java)
        }

    @Test
    fun leavingWhileStreamingStoresTheTextSoFar() =
        runTest {
            val viewModel = viewModel()
            viewModel.send("Warum?")
            tutor.send(AiEvent.Delta("Weil"))
            leave()
            runCurrent()

            assertThat(tutor.cancelled).isEqualTo(1)
            assertThat(stored().last().let { it.text to it.status }).isEqualTo("Weil" to Status.STOPPED)
        }

    @Test
    fun leavingRightAfterStoppingStillStores() =
        runTest {
            val gate = CompletableDeferred<Unit>().also { chats.appendGate = it }
            val viewModel = viewModel()
            viewModel.send("Warum?")
            tutor.send(AiEvent.Delta("Weil"))
            viewModel.stop()
            leave()
            gate.complete(Unit)
            runCurrent()

            assertThat(stored().map { it.text }).containsExactly("Warum?", "Weil").inOrder()
        }

    @Test
    fun leavingBeforeACompletedAnswerIsStoredStillStoresIt() =
        runTest {
            val gate = CompletableDeferred<Unit>().also { chats.appendGate = it }
            val viewModel = viewModel()
            viewModel.send("Warum?")
            tutor.send(AiEvent.Completed("Weil.", truncated = false))
            runCurrent()
            leave()
            gate.complete(Unit)
            runCurrent()

            assertThat(stored().map { it.text }).containsExactly("Warum?", "Weil.").inOrder()
        }

    @Test
    fun aNextQuestionNeitherCancelsTheStoreNorLosesTheContext() =
        runTest {
            val gate = CompletableDeferred<Unit>().also { chats.appendGate = it }
            val viewModel = viewModel()
            viewModel.send("Eins?")
            tutor.send(AiEvent.Completed("Eins.", truncated = true))
            runCurrent()
            viewModel.send("Zwei?")

            val history = tutor.requests.last().history
            assertThat(history.map { it.role to it.text }).containsExactly(Role.USER to "Eins?", Role.ASSISTANT to "Eins.").inOrder()
            assertThat(history.last().status).isEqualTo(Status.TRUNCATED)
            gate.complete(Unit)
            runCurrent()
            assertThat(stored().map { it.text }).containsExactly("Eins?", "Eins.").inOrder()
        }

    @Test
    fun clearingTheHistoryIsReportedOnceItIsDone() =
        runTest {
            chats.put(deck, CardId("a"), ChatMessage(Role.USER, "Frage?", Instant.EPOCH), ChatMessage(Role.ASSISTANT, "A", Instant.EPOCH))
            val viewModel = viewModel()
            viewModel.clearHistory()

            assertThat(viewModel.content.notice).isEqualTo(ChatNotice.HISTORY_CLEARED)
            viewModel.noticeShown()
            assertThat(viewModel.content.notice).isNull()
        }

    @Test
    fun aFailedClearIsReportedAndKeepsTheHistory() =
        runTest {
            chats.put(deck, CardId("a"), ChatMessage(Role.USER, "Frage?", Instant.EPOCH), ChatMessage(Role.ASSISTANT, "A", Instant.EPOCH))
            chats.failingClear = true
            val viewModel = viewModel()
            viewModel.clearHistory()

            assertThat(viewModel.content.notice).isEqualTo(ChatNotice.CLEAR_FAILED)
            assertThat(viewModel.content.messages).hasSize(2)
        }

    @Test
    fun aNewRateLimitRestartsTheWait() =
        runTest {
            val viewModel = viewModel()
            viewModel.send("Eins?")
            tutor.send(AiEvent.Failed(AiError.RateLimited(Duration.ofSeconds(3))))
            advanceTimeBy(2_000)
            viewModel.send("Zwei?")
            tutor.send(AiEvent.Failed(AiError.RateLimited(Duration.ofSeconds(3))))
            runCurrent()

            advanceTimeBy(1_500)
            assertThat(viewModel.content.error?.retryEnabled).isFalse()
            advanceTimeBy(1_501)
            assertThat(viewModel.content.error?.retryEnabled).isTrue()
        }

    @Test
    fun anAbsurdRateLimitWaitIsCapped() =
        runTest {
            val viewModel = viewModel()
            viewModel.send("Warum?")
            tutor.send(AiEvent.Failed(AiError.RateLimited(Duration.ofHours(5))))
            runCurrent()
            assertThat(viewModel.content.error?.retryInSeconds).isEqualTo(60)

            advanceTimeBy(MAX_RETRY_WAIT.toMillis() + 1)
            assertThat(viewModel.content.error?.retryEnabled).isTrue()
        }

    private fun twoExchanges() =
        chats.put(
            deck,
            CardId("a"),
            ChatMessage(Role.USER, "Erste?", Instant.EPOCH),
            ChatMessage(Role.ASSISTANT, "Eins.", Instant.EPOCH),
            ChatMessage(Role.USER, "Zweite?", Instant.EPOCH),
            ChatMessage(Role.ASSISTANT, "Zwei.", Instant.EPOCH, passages = emptyList()),
        )

    @Test
    fun theLastQuestionCanBeEditedAndGoesBackToTheInput() =
        runTest {
            twoExchanges()
            val viewModel = viewModel()
            viewModel.editInput("halb getippt")
            assertThat(viewModel.content.canEditLastQuestion).isTrue()

            viewModel.editLastQuestion()

            assertThat(viewModel.input).isEqualTo("Zweite?")
            assertThat(viewModel.content.editing).isTrue()
            assertThat(viewModel.content.canEditLastQuestion).isFalse()
            assertThat(stored()).hasSize(4)
        }

    @Test
    fun cancellingTheEditRestoresTheInputAndDeletesNothing() =
        runTest {
            twoExchanges()
            val viewModel = viewModel()
            viewModel.editInput("halb getippt")
            viewModel.editLastQuestion()
            viewModel.editInput("Zweite, anders?")

            viewModel.cancelEdit()

            assertThat(viewModel.input).isEqualTo("halb getippt")
            assertThat(viewModel.content.editing).isFalse()
            assertThat(stored()).hasSize(4)
            assertThat(tutor.requests).isEmpty()
        }

    @Test
    fun sendingTheEditReplacesTheLastExchange() =
        runTest {
            twoExchanges()
            val viewModel = viewModel()
            viewModel.editLastQuestion()
            viewModel.editInput("Zweite, genauer?")

            viewModel.sendInput()

            assertThat(stored().map { it.text }).containsExactly("Erste?", "Eins.").inOrder()
            val request = tutor.requests.single()
            assertThat(request.question).isEqualTo("Zweite, genauer?")
            assertThat(request.history.map { it.text }).containsExactly("Erste?", "Eins.").inOrder()
            assertThat(viewModel.content.editing).isFalse()

            tutor.send(AiEvent.Completed("Genauer: zwei.", truncated = false))
            assertThat(stored().map { it.text }).containsExactly("Erste?", "Eins.", "Zweite, genauer?", "Genauer: zwei.").inOrder()
        }

    @Test
    fun anEditUsesTheChosenScope() =
        runTest {
            sourceDocuments.put(deck, "San A", "Die stabile Seitenlage bei Bewusstlosigkeit.")
            twoExchanges()
            val viewModel = viewModel()
            viewModel.selectDocumentScope(DocumentScope.PASSAGES)
            viewModel.editLastQuestion()
            viewModel.editInput("Wann stabile Seitenlage?")

            viewModel.sendInput()

            assertThat(tutor.requests.single().passages).isNotEmpty()
        }

    @Test
    fun anEditWaitingForConsentDeletesNothingAndStaysAnEdit() =
        runTest {
            twoExchanges()
            val viewModel = consentedToTheWholeDocument()
            settings.setProvider(AiProvider.GEMINI)
            viewModel.editLastQuestion()
            viewModel.editInput("Zweite, ganz?")

            viewModel.sendInput()

            assertThat(tutor.requests).isEmpty()
            assertThat(stored()).hasSize(4)
            assertThat(viewModel.input).isEqualTo("Zweite, ganz?")
            assertThat(viewModel.content.editing).isTrue()
        }

    @Test
    fun ifTheOldExchangeCannotBeRemovedNothingIsSent() =
        runTest {
            twoExchanges()
            val viewModel = viewModel()
            viewModel.editLastQuestion()
            viewModel.editInput("Zweite, genauer?")
            chats.failingRemove = true

            viewModel.sendInput()

            assertThat(tutor.requests).isEmpty()
            assertThat(stored()).hasSize(4)
            assertThat(viewModel.input).isEqualTo("Zweite, genauer?")
            assertThat(viewModel.content.editing).isTrue()
            assertThat(viewModel.content.notice).isEqualTo(ChatNotice.EDIT_FAILED)
        }

    @Test
    fun nothingCanBeEditedWhileAnAnswerIsRunningOrWithoutAnAnswer() =
        runTest {
            chats.put(
                deck,
                CardId("a"),
                ChatMessage(Role.USER, "Erste?", Instant.EPOCH),
                ChatMessage(Role.ASSISTANT, "Eins.", Instant.EPOCH),
            )
            val viewModel = viewModel()
            viewModel.send("Läuft?")

            assertThat(viewModel.content.canEditLastQuestion).isFalse()
            viewModel.editLastQuestion()
            assertThat(viewModel.content.editing).isFalse()
            assertThat(viewModel.input).isEmpty()
        }

    @Test
    fun anEmptyChatHasNothingToEdit() =
        runTest {
            assertThat(viewModel().content.canEditLastQuestion).isFalse()
        }

    @Test
    fun clearingTheHistoryEndsTheEdit() =
        runTest {
            twoExchanges()
            val viewModel = viewModel()
            viewModel.editLastQuestion()

            viewModel.clearHistory()

            assertThat(viewModel.content.editing).isFalse()
        }
}
