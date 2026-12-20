package de.vikueb.dlrglernen.ui.chat

import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.data.di.ApplicationScope
import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiEvent
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiSettings
import de.vikueb.dlrglernen.domain.ai.CardTutor
import de.vikueb.dlrglernen.domain.ai.ChatLimits
import de.vikueb.dlrglernen.domain.ai.TutorRequest
import de.vikueb.dlrglernen.domain.ai.UntrustedText
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.repository.ChatRepository
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import de.vikueb.dlrglernen.domain.repository.ReviewRepository
import de.vikueb.dlrglernen.security.SecretStore
import de.vikueb.dlrglernen.ui.chat.CardChatUiState.Content
import de.vikueb.dlrglernen.ui.retryOnRefresh
import de.vikueb.dlrglernen.util.suspendRunCatching
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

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
}

/**
 * The chat about one card. An exchange is stored only once its answer is complete (or truncated) or stopped by the
 * user with some text; failed answers stay visible but unstored, a refused one is discarded. Answer text is published
 * at most every [PUBLISH_INTERVAL_MILLIS], so long answers render smoothly. Leaving while an answer streams stops it
 * like [stop]; the text so far is then stored on [appScope], which outlives this view model.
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
        secretStore: SecretStore,
        @param:ApplicationScope private val appScope: CoroutineScope,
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
        private val hasKey = secretStore.hasApiKey.catch { emit(false) }
        private var loaded: Loaded? = null
        private var answerJob: Job? = null
        private var publishJob: Job? = null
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
            if (ask(input)) input = ""
        }

        override fun send(question: String) {
            ask(question)
        }

        override fun stop() {
            val pending = session.value.pending?.takeIf { it.state == AnswerState.STREAMING } ?: return
            cancelAnswer()
            val text = streamed.toString()
            if (UntrustedText.isBlank(text)) {
                session.value = Session(status = ChatStatus.STOPPED)
                if (input.isBlank()) input = pending.question
            } else {
                session.value = Session(pending.copy(answer = text, state = AnswerState.STOPPED), status = ChatStatus.STOPPED)
                viewModelScope.launch { store(pending.question, text, ChatMessage.Status.STOPPED) }
            }
        }

        override fun retry() {
            val current = session.value
            if (current.error?.retryEnabled != true) return
            current.pending?.let { start(it.question) }
        }

        override fun clearHistory() {
            val (deck, card) = loaded ?: return
            if (session.value.pending?.state == AnswerState.STREAMING) return
            session.value = Session()
            viewModelScope.launch {
                suspendRunCatching { chats.clear(deck, card.id) }.onFailure { Timber.e(it, "Cannot clear the chat") }
            }
        }

        override fun retryLoading() {
            retries.tryEmit(Unit)
        }

        override fun onCleared() = leave()

        /** Leaving the screen: a streaming answer stops, and its text so far is stored. */
        @VisibleForTesting
        internal fun leave() {
            val pending = session.value.pending?.takeIf { it.state == AnswerState.STREAMING } ?: return
            cancelAnswer()
            val text = streamed.toString()
            if (!UntrustedText.isBlank(text)) appScope.launch { append(pending.question, text, ChatMessage.Status.STOPPED) }
        }

        private suspend fun load(): Loaded? {
            val summary = decks.observeSummaries().first().find { it.id == deckId } ?: return null
            val card = reviews.studyItems(summary.id).find { it.card.id == cardId }?.card ?: return null
            return Loaded(summary.id, card, summary.title).also { loaded = it }
        }

        private fun content(loaded: Loaded): Flow<CardChatUiState> =
            combine(chats.observe(loaded.deck, loaded.card.id), hasKey, session) { messages, hasKey, session ->
                Content(loaded.card, messages, hasKey, session.pending, session.error, session.status)
            }

        /** Starts answering [text]; false if it was not sent (blank, no key, or an answer is running). */
        private fun ask(text: String): Boolean {
            val content = state.value as? Content ?: return false
            if (!content.hasKey || content.streaming) return false
            val question = UntrustedText.sanitize(text.trim(), ChatLimits.MAX_QUESTION_CHARS)
            if (UntrustedText.isBlank(question)) return false
            start(question)
            return true
        }

        private fun start(question: String) {
            val loaded = loaded ?: return
            val history = (state.value as? Content)?.messages.orEmpty()
            cancelAnswer()
            streamed = StringBuilder()
            session.value = Session(PendingExchange(question), status = ChatStatus.TYPING)
            answerJob =
                viewModelScope.launch {
                    val model = suspendRunCatching { aiSettings.model.first() }.getOrDefault(AiModelChoice.DEFAULT)
                    tutor.ask(TutorRequest(loaded.card, loaded.deckTitle, history, question, model)).collect { event ->
                        when (event) {
                            is AiEvent.Delta -> {
                                streamed.append(event.text)
                                schedulePublish()
                            }

                            is AiEvent.Completed -> {
                                complete(question, event)
                            }

                            is AiEvent.Failed -> {
                                fail(question, event.error)
                            }
                        }
                    }
                }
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

        private suspend fun complete(
            question: String,
            event: AiEvent.Completed,
        ) {
            publishJob?.cancel()
            if (UntrustedText.isBlank(event.text)) return fail(question, AiError.EmptyAnswer)
            val state = if (event.truncated) AnswerState.TRUNCATED else AnswerState.DONE
            session.value = Session(PendingExchange(question, event.text, state), status = ChatStatus.DONE)
            val status = if (event.truncated) ChatMessage.Status.TRUNCATED else ChatMessage.Status.COMPLETE
            store(question, event.text, status)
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

                    else -> PendingExchange(question, text, AnswerState.INCOMPLETE)
                }
            if (pending == null && input.isBlank()) input = question
            val wait = (error as? AiError.RateLimited)?.retryAfter?.takeIf { !it.isNegative && !it.isZero }
            session.value = Session(pending, ChatError(error, retryEnabled = wait == null), ChatStatus.FAILED)
            if (wait != null) {
                viewModelScope.launch {
                    delay(wait.toMillis())
                    session.update { if (it.error?.error == error) it.copy(error = it.error.copy(retryEnabled = true)) else it }
                }
            }
        }

        /** Stores the exchange and keeps it pending until the stored messages show it, so it never flickers. */
        private suspend fun store(
            question: String,
            answer: String,
            status: ChatMessage.Status,
        ) {
            val (deck, card) = loaded ?: return
            // Not stored: the answer stays visible as pending (it is lost when leaving).
            if (!append(question, answer, status)) return
            suspendRunCatching {
                withTimeoutOrNull(STORE_WAIT_MILLIS) { chats.observe(deck, card.id).first { it.lastOrNull()?.text == answer } }
            }
            session.update { if (it.pending?.question == question && it.pending.answer == answer) it.copy(pending = null) else it }
        }

        /** Whether the exchange was stored; failures are logged, never thrown (this also runs on [appScope]). */
        private suspend fun append(
            question: String,
            answer: String,
            status: ChatMessage.Status,
        ): Boolean {
            val (deck, card) = loaded ?: return false
            return suspendRunCatching { chats.appendExchange(deck, card.id, question, answer, status) }
                .onFailure { Timber.e(it, "Cannot store the chat") }
                .isSuccess
        }

        private fun cancelAnswer() {
            publishJob?.cancel()
            answerJob?.cancel()
        }

        private data class Loaded(
            val deck: DeckId,
            val card: Card,
            val deckTitle: String,
        )

        private data class Session(
            val pending: PendingExchange? = null,
            val error: ChatError? = null,
            val status: ChatStatus = ChatStatus.IDLE,
        )

        private companion object {
            const val STOP_TIMEOUT_MILLIS = 5_000L
            const val PUBLISH_INTERVAL_MILLIS = 50L
            const val STORE_WAIT_MILLIS = 2_000L
        }
    }
