package de.vikueb.dlrglernen.ui.browser

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.domain.browse.CardFilter
import de.vikueb.dlrglernen.domain.browse.tagsOf
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import de.vikueb.dlrglernen.domain.repository.ReviewRepository
import de.vikueb.dlrglernen.domain.session.StudyItem
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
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
}

/**
 * The active cards of a deck, searched and filtered. Chips apply right away; the search text after it settled for
 * [SEARCH_DEBOUNCE_MILLIS] (clearing it applies right away).
 */
@OptIn(FlowPreview::class) // debounce with a per-value timeout
@HiltViewModel(assistedFactory = CardBrowserViewModel.Factory::class)
class CardBrowserViewModel
    @AssistedInject
    constructor(
        @Assisted deckId: String,
        private val decks: DeckRepository,
        private val reviews: ReviewRepository,
        private val clock: Clock,
    ) : ViewModel(),
        CardBrowserActions {
        /** Takes the route's raw id; validated here. */
        @AssistedFactory
        interface Factory {
            fun create(deckId: String): CardBrowserViewModel
        }

        private val deckId = DeckId(deckId)
        private val filter = MutableStateFlow(CardFilter())
        private val settledQuery =
            filter
                .map { it.query }
                .distinctUntilChanged()
                .debounce { if (it.isEmpty()) 0L else SEARCH_DEBOUNCE_MILLIS }

        private val deck = flow { emit(load()) }

        val state: StateFlow<CardBrowserUiState> =
            combine(deck, filter, settledQuery) { deck, filter, query ->
                deck?.let { content(it, filter, filter.copy(query = query)) } ?: CardBrowserUiState.NotFound
            }.catch {
                Timber.e(it, "Cannot load the cards")
                emit(CardBrowserUiState.LoadFailed)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), CardBrowserUiState.Loading)

        override fun search(text: String) = filter.update { it.copy(query = text.take(MAX_QUERY_LENGTH)) }

        override fun toggleFlagged() = filter.update { it.copy(flaggedOnly = !it.flaggedOnly) }

        override fun toggleTag(tag: String) = filter.update { it.copy(tags = if (tag in it.tags) it.tags - tag else it.tags + tag) }

        override fun resetFilters() {
            filter.value = CardFilter()
        }

        private suspend fun load(): LoadedDeck? {
            val summary = decks.observeSummaries().first().find { it.id == deckId } ?: return null
            val items = reviews.studyItems(deckId)
            return LoadedDeck(summary.title, items, tagsOf(items.map { it.card }))
        }

        private fun content(
            deck: LoadedDeck,
            filter: CardFilter,
            applied: CardFilter,
        ): CardBrowserUiState.Content {
            val now = clock.instant()
            return CardBrowserUiState.Content(
                deckTitle = deck.title,
                tags = deck.tags,
                filter = filter,
                cards = deck.items.filter { applied.matches(it.card) }.map { CardRow.of(it, now) },
                totalCards = deck.items.size,
            )
        }

        private class LoadedDeck(
            val title: String,
            val items: List<StudyItem>,
            val tags: List<String>,
        )

        private companion object {
            const val SEARCH_DEBOUNCE_MILLIS = 300L
            const val MAX_QUERY_LENGTH = 100
            const val STOP_TIMEOUT_MILLIS = 5_000L
        }
    }
