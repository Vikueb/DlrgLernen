package de.vikueb.dlrglernen.ui.browser

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.di.DefaultDispatcher
import de.vikueb.dlrglernen.domain.browse.CardFilter
import de.vikueb.dlrglernen.domain.browse.SearchableCard
import de.vikueb.dlrglernen.domain.browse.tagsOf
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.repository.ChatRepository
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import de.vikueb.dlrglernen.domain.repository.ReviewRepository
import de.vikueb.dlrglernen.domain.session.StudyItem
import de.vikueb.dlrglernen.ui.retryOnRefresh
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import timber.log.Timber
import java.time.Clock

/** What the card browser can ask its view model to do. */
interface CardBrowserActions {
    fun search(text: String)

    fun toggleFlagged()

    fun toggleTag(tag: String)

    fun resetFilters()

    /** Loads the deck again after a failure. */
    fun retry()
}

/**
 * The active cards of a deck, searched and filtered. [query] is the search text as typed (Compose state, updated
 * synchronously so the text field never lags); it applies once it settled for [SEARCH_DEBOUNCE_MILLIS] (clearing
 * it applies right away). Chips apply right away. Filtering runs on [computation] over a search index built once.
 */
@OptIn(FlowPreview::class) // debounce with a per-value timeout
@HiltViewModel(assistedFactory = CardBrowserViewModel.Factory::class)
class CardBrowserViewModel
    @AssistedInject
    constructor(
        @Assisted deckId: String,
        private val decks: DeckRepository,
        private val reviews: ReviewRepository,
        chats: ChatRepository,
        private val clock: Clock,
        @param:DefaultDispatcher private val computation: CoroutineDispatcher,
    ) : ViewModel(),
        CardBrowserActions {
        /** Takes the route's raw id; validated here. */
        @AssistedFactory
        interface Factory {
            fun create(deckId: String): CardBrowserViewModel
        }

        /** Null for an invalid route id: shown as not found. */
        private val deckId = DeckId.parseOrNull(deckId)

        var query: String by mutableStateOf("")
            private set

        private val typedQuery = MutableStateFlow("")
        private val chips = MutableStateFlow(CardFilter())
        private val settledQuery =
            typedQuery
                .debounce { if (it.isEmpty()) 0L else SEARCH_DEBOUNCE_MILLIS }
                .distinctUntilChanged()

        private val deck = flow { emit(load()) }
        private val retries = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

        /** Only a marker: without it the list still works. */
        private val cardsWithChat =
            (this.deckId?.let(chats::observeCardsWithChat) ?: flowOf(emptySet())).catch {
                Timber.e(it, "Cannot read which cards have a chat")
                emit(emptySet())
            }

        val state: StateFlow<CardBrowserUiState> =
            combine(deck, chips, settledQuery, cardsWithChat) { deck, chips, query, withChat ->
                deck?.let { content(it, chips.copy(query = query), withChat) } ?: CardBrowserUiState.NotFound
            }.flowOn(computation)
                .retryOnRefresh(retries, CardBrowserUiState.LoadFailed, CardBrowserUiState.Loading, "Cannot load the cards")
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), CardBrowserUiState.Loading)

        override fun search(text: String) {
            query = text.take(MAX_QUERY_LENGTH)
            typedQuery.value = query
        }

        override fun toggleFlagged() = chips.update { it.copy(flaggedOnly = !it.flaggedOnly) }

        override fun toggleTag(tag: String) = chips.update { it.copy(tags = if (tag in it.tags) it.tags - tag else it.tags + tag) }

        override fun retry() {
            retries.tryEmit(Unit)
        }

        override fun resetFilters() {
            search("")
            chips.value = CardFilter()
        }

        private suspend fun load(): LoadedDeck? {
            val summary = decks.observeSummaries().first().find { it.id == deckId } ?: return null
            val items = reviews.studyItems(summary.id)
            return LoadedDeck(summary.title, items.map { it to SearchableCard(it.card) }, tagsOf(items.map { it.card }))
        }

        private fun content(
            deck: LoadedDeck,
            filter: CardFilter,
            withChat: Set<CardId>,
        ): CardBrowserUiState.Content {
            val now = clock.instant()
            return CardBrowserUiState.Content(
                deckTitle = deck.title,
                tags = deck.tags,
                filter = filter,
                cards = deck.items.filter { filter.matches(it.second) }.map { CardRow.of(it.first, now, it.first.card.id in withChat) },
                totalCards = deck.items.size,
            )
        }

        private class LoadedDeck(
            val title: String,
            val items: List<Pair<StudyItem, SearchableCard>>,
            val tags: List<String>,
        )

        private companion object {
            const val SEARCH_DEBOUNCE_MILLIS = 300L
            const val MAX_QUERY_LENGTH = 100
            const val STOP_TIMEOUT_MILLIS = 5_000L
        }
    }
