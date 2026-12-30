package de.vikueb.dlrglernen.ui.chat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.ai.ModelPricing
import de.vikueb.dlrglernen.data.di.ApplicationScope
import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiEvent
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.AiSelection
import de.vikueb.dlrglernen.domain.ai.AiSettings
import de.vikueb.dlrglernen.domain.ai.CardTutor
import de.vikueb.dlrglernen.domain.ai.ChatLimits
import de.vikueb.dlrglernen.domain.ai.GeminiConsent
import de.vikueb.dlrglernen.domain.ai.TutorRequest
import de.vikueb.dlrglernen.domain.ai.UntrustedText
import de.vikueb.dlrglernen.domain.ai.selection
import de.vikueb.dlrglernen.domain.document.DocumentSearch
import de.vikueb.dlrglernen.domain.document.PassageRef
import de.vikueb.dlrglernen.domain.document.SourcePassage
import de.vikueb.dlrglernen.domain.document.WholeDocument
import de.vikueb.dlrglernen.domain.document.passageQuery
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.repository.ChatRepository
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import de.vikueb.dlrglernen.domain.repository.ReviewRepository
import de.vikueb.dlrglernen.domain.repository.SourceDocumentRepository
import de.vikueb.dlrglernen.domain.repository.summary
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import de.vikueb.dlrglernen.ui.ai.AiAccess
import de.vikueb.dlrglernen.ui.ai.AiReadiness
import de.vikueb.dlrglernen.ui.chat.CardChatUiState.Content
import de.vikueb.dlrglernen.ui.decks.DeckDocuments
import de.vikueb.dlrglernen.ui.decks.DeckMessage
import de.vikueb.dlrglernen.ui.retryOnRefresh
import de.vikueb.dlrglernen.ui.settings.text
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.time.Instant

/** What the card chat can ask its view model to do. */
interface CardChatActions {
    fun editInput(text: String)

    /** Sends the typed question and clears the input. */
    fun sendInput()

    /** Sends [question] (e.g. a suggestion) without touching the input. */
    fun send(question: String)

    fun stop()

    /** Asks the failed question again, replacing its partial answer. */
    fun retry()

    fun clearHistory()

    fun retryLoading()

    /** The [CardChatUiState.Content.notice] was shown. */
    fun noticeShown()

    /**
     * What of the deck's document goes with the next questions. [DocumentScope.WHOLE] first asks (with the cost);
     * the choice changes only once that is accepted.
     */
    fun selectDocumentScope(scope: DocumentScope)

    /** Closes the offer to add a document after a document scope was chosen without one. */
    fun dismissDocumentNeeded()

    /** Reads the picked [uri] and keeps it as a document of the card's deck, as from the deck menu. */
    fun addDocument(uri: String)

    /** The [CardChatUiState.Content.documentResult] was shown. */
    fun documentResultShown()

    fun acceptWholeDocument()

    fun dismissWholeDocumentOffer()

    /** Puts the last question back into the input; sending it replaces the last question and its answer. */
    fun editLastQuestion()

    /** Ends the edit: the input gets back what it held before, nothing is deleted. */
    fun cancelEdit()

    /** Records the confirmation of Google's Gemini terms ([CardChatUiState.Content.termsRequired]). */
    fun confirmTerms()
}

/**
 * The chat about one card. An exchange is stored only once its answer is complete (or truncated) or stopped by the
 * user with some text; failed answers stay visible but unstored, a refused one is discarded. Answer text is published
 * at most every [PUBLISH_INTERVAL_MILLIS], so long answers render smoothly. Leaving while an answer streams stops it
 * like [stop]. Every write runs on [appScope], which outlives this view model: leaving or asking the next question
 * never cancels a store in flight.
 */
@OptIn(ExperimentalCoroutinesApi::class) // flatMapLatest
@HiltViewModel(assistedFactory = CardChatViewModel.Factory::class)
class CardChatViewModel
    @AssistedInject
    constructor(
        @Assisted("deckId") deckId: String,
        @Assisted("cardId") cardId: String,
        private val decks: DeckRepository,
        private val reviews: ReviewRepository,
        private val chats: ChatRepository,
        private val tutor: CardTutor,
        private val aiSettings: AiSettings,
        aiAccess: AiAccess,
        @param:ApplicationScope private val appScope: CoroutineScope,
        private val sourceDocuments: SourceDocumentRepository,
        private val documentSearch: DocumentSearch,
        private val geminiConsent: GeminiConsent,
        private val deckDocuments: DeckDocuments,
    ) : ViewModel(),
        CardChatActions {
        /** Takes the route's raw ids; validated here. */
        @AssistedFactory
        interface Factory {
            fun create(
                @Assisted("deckId") deckId: String,
                @Assisted("cardId") cardId: String,
            ): CardChatViewModel
        }

        private val deckId = DeckId.parseOrNull(deckId)
        private val cardId = CardId.parseOrNull(cardId)

        /** The typed question; Compose state, so the field never lags. */
        var input: String by mutableStateOf("")
            private set

        private val session = MutableStateFlow(Session())
        private val retries = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        private val provider = aiSettings.provider.catch { emit(AiProvider.DEFAULT) }

        /** The active provider, whether it can answer now and whether its terms still need confirming. */
        private val access =
            provider.flatMapLatest { provider ->
                combine(aiAccess.readiness(provider), termsConfirmed(provider)) { readiness, confirmed ->
                    Access(provider, readiness, !confirmed)
                }
            }
        private val documentMode = MutableStateFlow(DocumentMode())

        /** The last question being edited, or null. */
        private val edit = MutableStateFlow<Edit?>(null)
        private val hasDocument =
            flowOf(this.deckId).flatMapLatest { deck ->
                deck?.let { sourceDocuments.observeDocuments(it).map(List<*>::isNotEmpty).catch { emit(false) } } ?: flowOf(false)
            }
        private var loaded: Loaded? = null

        init {
            // A removed document ends the consent: a document added later must be confirmed again.
            viewModelScope.launch { hasDocument.collect { has -> if (!has) documentMode.update { it.copy(offer = null, consent = null) } } }
        }

        private var answerJob: Job? = null
        private var publishJob: Job? = null
        private var retryTimer: Job? = null
        private var stopNoteTimer: Job? = null
        private var streamed = StringBuilder()

        val state: StateFlow<CardChatUiState> =
            flow { emit(load()) }
                .flatMapLatest { loaded -> loaded?.let(::content) ?: flowOf(CardChatUiState.NotFound) }
                .retryOnRefresh(retries, CardChatUiState.LoadFailed, CardChatUiState.Loading, "Cannot load the chat")
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), CardChatUiState.Loading)

        override fun editInput(text: String) {
            input = text.take(ChatLimits.MAX_QUESTION_CHARS)
        }

        override fun sendInput() {
            // Cleared first: a question that cannot be sent yet (consent, failed edit) comes back into the input.
            val text = input
            input = ""
            if (!ask(text, edit.value?.question)) input = text
        }

        override fun editLastQuestion() {
            val content = state.value as? Content ?: return
            if (!content.canEditLastQuestion) return
            val question = content.messages[content.messages.size - 2].text
            edit.value = Edit(question, input)
            input = question
        }

        override fun cancelEdit() {
            val current = edit.value ?: return
            edit.value = null
            input = current.previousInput
        }

        override fun send(question: String) {
            ask(question)
        }

        override fun stop() {
            val pending = streamingPending() ?: return
            cancelAnswer()
            val text = streamed.toString()
            if (UntrustedText.isBlank(text)) {
                session.value = Session(status = ChatStatus.STOPPED, stopNote = StopNote.QUESTION_RETURNED)
                if (input.isBlank()) input = pending.question
            } else {
                session.value =
                    Session(
                        pending.copy(answer = text, state = AnswerState.STOPPED),
                        status = ChatStatus.STOPPED,
                        stopNote = StopNote.ANSWER_KEPT,
                    )
                store(pending.question, text, ChatMessage.Status.STOPPED, pending.passages)
            }
            stopNoteTimer?.cancel()
            stopNoteTimer =
                viewModelScope.launch {
                    delay(STOP_NOTE_MILLIS)
                    session.update { it.copy(stopNote = null) }
                }
        }

        override fun retry() {
            val current = session.value
            if (current.error?.retryEnabled != true) return
            current.pending?.let { start(it.question) }
        }

        override fun clearHistory() {
            val (deck, card) = loaded ?: return
            if (streamingPending() != null) return
            edit.value = null
            viewModelScope.launch {
                val cleared =
                    suspendRunCatching { onAppScope { chats.clear(deck, card.id) } }
                        .onFailure { Timber.e(it, "Cannot clear the chat") }
                        .isSuccess
                session.value =
                    if (cleared) Session(notice = ChatNotice.HISTORY_CLEARED) else session.value.copy(notice = ChatNotice.CLEAR_FAILED)
            }
        }

        override fun noticeShown() = session.update { it.copy(notice = null) }

        override fun confirmTerms() {
            viewModelScope.launch {
                suspendRunCatching { onAppScope { geminiConsent.confirm() } }.onFailure {
                    Timber.e(
                        it,
                        "Cannot store the terms confirmation",
                    )
                }
            }
        }

        /** Only Gemini's terms are confirmed in the app; a failure to read them counts as not confirmed. */
        private fun termsConfirmed(provider: AiProvider): Flow<Boolean> =
            if (provider == AiProvider.GEMINI) geminiConsent.confirmed.catch { emit(false) } else flowOf(true)

        override fun selectDocumentScope(scope: DocumentScope) {
            if (scope != DocumentScope.CARD && (state.value as? Content)?.hasDocument == false) {
                session.update { it.copy(documentNeeded = true) }
                return
            }
            when (scope) {
                DocumentScope.CARD -> documentMode.update { it.copy(use = false, consent = null) }
                DocumentScope.PASSAGES -> documentMode.update { it.copy(use = true, consent = null) }
                DocumentScope.WHOLE -> if (state.value.wholeDocumentAvailable) offerWholeDocument()
            }
        }

        override fun dismissDocumentNeeded() = session.update { it.copy(documentNeeded = false) }

        override fun addDocument(uri: String) {
            val deck = loaded?.deck ?: return
            if (session.value.addingDocument) return
            session.update { it.copy(documentNeeded = false, addingDocument = true) }
            viewModelScope.launch {
                try {
                    val result = deckDocuments.add(deck, uri)
                    session.update { it.copy(documentResult = result) }
                } finally {
                    session.update { it.copy(addingDocument = false) }
                }
            }
        }

        override fun documentResultShown() = session.update { it.copy(documentResult = null) }

        private fun offerWholeDocument() {
            val content = state.value as? Content ?: return
            if (!content.hasDocument) return
            viewModelScope.launch {
                val passages = loadDocument()?.takeIf { it.isNotEmpty() } ?: return@launch
                val offer = offer(passages, currentSelection())
                documentMode.update { it.copy(offer = offer) }
            }
        }

        /** What sending [passages] whole with [selection] means: its cost, or that it is too large. */
        private fun offer(
            passages: List<SourcePassage>,
            selection: AiSelection,
        ): WholeDocumentOffer {
            val chars = passages.sumOf { it.text.length.toLong() }
            if (!WholeDocument.fits(chars)) return WholeDocumentOffer.TooLarge(WholeDocument.tokens(chars), WholeDocument.MAX_TOKENS)
            val cached = selection.provider.text.cacheWindow != null

            fun cost(followUp: Boolean) = ModelPricing.euroRange(WholeDocument.estimate(chars, cached, followUp), selection)
            return WholeDocumentOffer.Ready(chars, passages.distinctBy { it.documentId }.size, selection, cost(false), cost(true))
        }

        override fun acceptWholeDocument() = documentMode.update { it.copy(consent = it.offer as? WholeDocumentOffer.Ready, offer = null) }

        override fun dismissWholeDocumentOffer() = documentMode.update { it.copy(offer = null) }

        /** All passages of the deck's documents, or null (reported) if they cannot be loaded. */
        private suspend fun loadDocument(): List<SourcePassage>? {
            val deck = loaded?.deck ?: return null
            return suspendRunCatching { sourceDocuments.passages(deck) }
                .onFailure {
                    Timber.e(it, "Cannot load the documents")
                    session.update { session -> session.copy(notice = ChatNotice.DOCUMENT_FAILED) }
                }.getOrNull()
        }

        private suspend fun currentSelection() =
            suspendRunCatching { aiSettings.selection().first() }.getOrDefault(AiSelection(AiProvider.DEFAULT, AiModelChoice.DEFAULT))

        override fun retryLoading() {
            retries.tryEmit(Unit)
        }

        /** Leaving the screen stops a streaming answer like [stop]; its text so far is stored on [appScope]. */
        override fun onCleared() {
            stop()
            documentSearch.release()
        }

        private suspend fun load(): Loaded? {
            val summary = decks.summary(deckId) ?: return null
            val card = reviews.studyItems(summary.id).find { it.card.id == cardId }?.card ?: return null
            return Loaded(summary.id, card, summary.title).also { loaded = it }
        }

        private fun content(loaded: Loaded): Flow<CardChatUiState> =
            combine(
                chats.observe(loaded.deck, loaded.card.id),
                access,
                session,
                // Without a document (also one removed meanwhile) nothing of it is used.
                combine(hasDocument, documentMode) { has, mode -> (if (has) mode else DocumentMode()) to has },
                edit,
            ) { messages, (provider, readiness, termsRequired), session, (mode, hasDocument), edit ->
                Content(
                    loaded.card,
                    messages,
                    readiness,
                    session.pending,
                    session.error,
                    session.status,
                    session.notice,
                    provider,
                    session.stopNote,
                    hasDocument,
                    // A provider that reads no whole documents (on the device) gets the passages instead.
                    mode.scope.takeUnless { it == DocumentScope.WHOLE && !provider.capabilities.wholeDocument } ?: DocumentScope.PASSAGES,
                    mode.consent?.let { WholeDocument.tokens(it.chars) },
                    mode.offer,
                    edit != null,
                    termsRequired,
                    session.documentNeeded,
                    session.addingDocument,
                    session.documentResult,
                )
            }

        /**
         * Starts answering [text], replacing the last exchange if it asked [replacing]; false if it was not sent
         * (blank, no key, unconfirmed terms, or an answer is running).
         */
        private fun ask(
            text: String,
            replacing: String? = null,
        ): Boolean {
            val content = state.value as? Content ?: return false
            if (!content.readiness.ready || content.termsRequired || streamingPending() != null) return false
            val question = UntrustedText.sanitize(text.trim(), ChatLimits.MAX_QUESTION_CHARS)
            if (UntrustedText.isBlank(question)) return false
            start(question, replacing)
            return true
        }

        private fun start(
            question: String,
            replacing: String? = null,
        ) {
            val loaded = loaded ?: return
            val history = history().let { if (replacing != null && it.endsWith(replacing)) it.dropLast(2) else it }
            val content = state.value as? Content
            val whole = content?.scope == DocumentScope.WHOLE
            val searchDocument = content?.scope == DocumentScope.PASSAGES
            cancelAnswer()
            retryTimer?.cancel()
            stopNoteTimer?.cancel()
            streamed = StringBuilder()
            session.value = Session(PendingExchange(question), status = ChatStatus.TYPING)
            answerJob =
                viewModelScope.launch {
                    val selection = currentSelection()
                    val passages =
                        when {
                            whole -> wholeDocument(selection) ?: return@launch returnQuestion(question)
                            searchDocument -> search(loaded, question, history)
                            else -> null
                        }
                    if (replacing != null && !removeLastExchange(loaded, replacing)) return@launch editFailed(question)
                    val refs = if (whole) passages?.let(WholeDocument::refs) else passages?.map(PassageRef::of)
                    session.update { it.copy(pending = it.pending?.copy(passages = refs)) }
                    val request =
                        runCatching { TutorRequest(loaded.card, loaded.deckTitle, history, question, selection, passages.orEmpty(), whole) }
                            .getOrElse {
                                Timber.e(it, "Invalid chat request")
                                return@launch fail(question, AiError.InvalidRequest)
                            }
                    tutor.ask(request).collect { event ->
                        when (event) {
                            is AiEvent.Delta -> {
                                streamed.append(event.text)
                                schedulePublish()
                            }

                            is AiEvent.Completed -> {
                                complete(question, event, refs)
                            }

                            is AiEvent.Failed -> {
                                fail(question, event.error)
                            }
                        }
                    }
                }
        }

        /**
         * The whole document to send with [selection], or null: if it cannot be loaded, or if selection or document
         * changed since the consent (or it no longer fits), which ends the consent and asks again.
         */
        private suspend fun wholeDocument(selection: AiSelection): List<SourcePassage>? {
            val passages = loadDocument()?.takeIf { it.isNotEmpty() } ?: return null
            val consent = documentMode.value.consent
            val chars = passages.sumOf { it.text.length.toLong() }
            if (consent != null && consent.selection == selection && consent.chars == chars && WholeDocument.fits(chars)) return passages
            val offer = offer(passages, selection)
            documentMode.update { it.copy(consent = null, offer = offer) }
            return null
        }

        /** Removes the exchange being edited; false (logged) if it cannot be removed. Ends the edit on success. */
        private suspend fun removeLastExchange(
            loaded: Loaded,
            question: String,
        ): Boolean {
            val removed =
                suspendRunCatching { onAppScope { chats.removeLastExchange(loaded.deck, loaded.card.id, question) } }
                    .onFailure { Timber.e(it, "Cannot remove the edited exchange") }
                    .getOrDefault(false)
            if (removed) edit.value = null
            return removed
        }

        /** The edited question could not replace the old one: nothing is sent, the edit goes on. */
        private fun editFailed(question: String) {
            session.update { it.copy(notice = ChatNotice.EDIT_FAILED) }
            returnQuestion(question)
        }

        /** The question could not be sent (the document did not load or needs a new consent): back to the input. */
        private fun returnQuestion(question: String) {
            session.update { Session(status = ChatStatus.IDLE, notice = it.notice) }
            if (input.isBlank()) input = question
        }

        /** Passages for [question], or null (sent without) if the search fails. */
        private suspend fun search(
            loaded: Loaded,
            question: String,
            history: List<ChatMessage>,
        ): List<SourcePassage>? {
            val previous = history.lastOrNull { it.role == ChatMessage.Role.USER }?.text
            return suspendRunCatching { documentSearch.search(loaded.deck, passageQuery(loaded.card, question, previous)) }
                .onFailure { Timber.e(it, "Cannot search the documents") }
                .getOrNull()
        }

        private fun schedulePublish() {
            if (publishJob?.isActive == true) return
            publishJob =
                viewModelScope.launch {
                    delay(PUBLISH_INTERVAL_MILLIS)
                    val text = streamed.toString()
                    session.update { session ->
                        val pending = session.pending?.takeIf { it.state == AnswerState.STREAMING }
                        pending?.let { session.copy(pending = it.copy(answer = text)) } ?: session
                    }
                }
        }

        private fun complete(
            question: String,
            event: AiEvent.Completed,
            passages: List<PassageRef>?,
        ) {
            publishJob?.cancel()
            if (UntrustedText.isBlank(event.text)) return fail(question, AiError.EmptyAnswer)
            val state = if (event.truncated) AnswerState.TRUNCATED else AnswerState.DONE
            session.value = Session(PendingExchange(question, event.text, state, passages), status = ChatStatus.DONE)
            val status = if (event.truncated) ChatMessage.Status.TRUNCATED else ChatMessage.Status.COMPLETE
            store(question, event.text, status, passages)
        }

        private fun fail(
            question: String,
            error: AiError,
        ) {
            publishJob?.cancel()
            val text = streamed.toString()
            val pending =
                when {
                    // A refused answer must not be shown, not even in part; the question goes back to the input.
                    error == AiError.Refused -> null

                    UntrustedText.isBlank(text) -> PendingExchange(question, "", AnswerState.FAILED)

                    else -> PendingExchange(question, text, AnswerState.INCOMPLETE, session.value.pending?.passages)
                }
            if (pending == null && input.isBlank()) input = question
            val wait = error.retryWaitSeconds
            session.value = Session(pending, ChatError(error, wait), ChatStatus.FAILED)
            retryTimer?.cancel()
            if (wait > 0) {
                retryTimer =
                    viewModelScope.launch {
                        for (left in wait - 1 downTo 0) {
                            delay(SECOND_MILLIS)
                            session.update { if (it.error?.error == error) it.copy(error = it.error.copy(retryInSeconds = left)) else it }
                        }
                    }
            }
        }

        /**
         * Stores the exchange on [appScope] (it survives leaving and the next question) and keeps it pending until
         * the stored messages show it, so it never flickers. If storing fails, the answer stays visible as pending.
         */
        private fun store(
            question: String,
            answer: String,
            status: ChatMessage.Status,
            passages: List<PassageRef>?,
        ) {
            val (deck, card) = loaded ?: return
            val write =
                appScope.async {
                    suspendRunCatching { chats.appendExchange(deck, card.id, question, answer, status, passages) }
                        .onFailure { Timber.e(it, "Cannot store the chat") }
                        .isSuccess
                }
            viewModelScope.launch {
                if (!write.await()) return@launch
                suspendRunCatching {
                    withTimeoutOrNull(STORE_WAIT_MILLIS) { chats.observe(deck, card.id).first { it.lastOrNull()?.text == answer } }
                }
                session.update { if (it.pending?.question == question && it.pending.answer == answer) it.copy(pending = null) else it }
            }
        }

        /**
         * Runs a write on [appScope]: cancelling the caller (leaving, the next question) does not cancel the write,
         * so a Room transaction is never rolled back half way.
         */
        private suspend fun <T> onAppScope(write: suspend () -> T): T = appScope.async { write() }.await()

        /**
         * The stored messages plus a finished exchange that is still being stored, so the next question keeps its
         * context.
         */
        private fun history(): List<ChatMessage> {
            val content = state.value as? Content ?: return emptyList()
            val pending = content.pending ?: return content.messages
            val status =
                when (pending.state) {
                    AnswerState.DONE -> ChatMessage.Status.COMPLETE
                    AnswerState.TRUNCATED -> ChatMessage.Status.TRUNCATED
                    AnswerState.STOPPED -> ChatMessage.Status.STOPPED
                    else -> return content.messages
                }
            if (content.messages.lastOrNull()?.text == pending.answer) return content.messages
            // Only role, text and status reach the API; the time is not used.
            return content.messages +
                ChatMessage(ChatMessage.Role.USER, pending.question, Instant.EPOCH) +
                ChatMessage(ChatMessage.Role.ASSISTANT, pending.answer, Instant.EPOCH, status)
        }

        /** Whether the chat ends with [question] and its answer. */
        private fun List<ChatMessage>.endsWith(question: String) =
            size >= 2 && this[size - 2].role == ChatMessage.Role.USER && this[size - 2].text == question

        private fun streamingPending() = session.value.pending?.takeIf { it.state == AnswerState.STREAMING }

        private fun cancelAnswer() {
            publishJob?.cancel()
            answerJob?.cancel()
        }

        private data class Edit(
            val question: String,
            val previousInput: String,
        )

        private data class Loaded(
            val deck: DeckId,
            val card: Card,
            val deckTitle: String,
        )

        /**
         * Passages chosen ([use]), the open [offer] to send the whole document and the [consent] to it, which holds
         * for its selection and document size only; without it the choice falls back to [use].
         */
        private data class DocumentMode(
            val use: Boolean = false,
            val offer: WholeDocumentOffer? = null,
            val consent: WholeDocumentOffer.Ready? = null,
        ) {
            val scope: DocumentScope
                get() =
                    when {
                        consent != null -> DocumentScope.WHOLE
                        use -> DocumentScope.PASSAGES
                        else -> DocumentScope.CARD
                    }
        }

        private data class Session(
            val pending: PendingExchange? = null,
            val error: ChatError? = null,
            val status: ChatStatus = ChatStatus.IDLE,
            val notice: ChatNotice? = null,
            val stopNote: StopNote? = null,
            val documentNeeded: Boolean = false,
            val addingDocument: Boolean = false,
            val documentResult: DeckMessage? = null,
        )

        private companion object {
            const val STOP_TIMEOUT_MILLIS = 5_000L
            const val PUBLISH_INTERVAL_MILLIS = 50L
            const val STORE_WAIT_MILLIS = 2_000L
            const val SECOND_MILLIS = 1_000L
        }
    }

private data class Access(
    val provider: AiProvider,
    val readiness: AiReadiness,
    val termsRequired: Boolean,
)

/** Whether the shown provider can take the whole document along (not the on-device model). */
private val CardChatUiState.wholeDocumentAvailable get() = (this as? Content)?.provider?.capabilities?.wholeDocument == true
