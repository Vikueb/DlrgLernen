package de.vikueb.dlrglernen.ui.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.domain.bundled.AddCatalogDeck
import de.vikueb.dlrglernen.domain.bundled.CatalogDeck
import de.vikueb.dlrglernen.domain.bundled.DeckCatalog
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import de.vikueb.dlrglernen.ui.retryOnRefresh
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/** A catalog deck and whether it is already in the deck list. */
data class CatalogItem(
    val deck: CatalogDeck,
    val added: Boolean,
)

/** A one-off result of adding a deck. */
sealed interface CatalogMessage {
    data class Added(
        val title: String,
    ) : CatalogMessage

    /** An own deck already uses the id (only possible with very old imports). */
    data object BlockedByOwnDeck : CatalogMessage

    data object Failed : CatalogMessage
}

sealed interface CatalogUiState {
    data object Loading : CatalogUiState

    data object LoadFailed : CatalogUiState

    data class Content(
        val items: List<CatalogItem>,
        val adding: DeckId? = null,
        val message: CatalogMessage? = null,
    ) : CatalogUiState
}

interface CatalogActions {
    fun add(id: DeckId)

    fun messageShown()

    fun retry()
}

/** „Decks entdecken“: the [catalog] with what the deck list already holds; adding goes through [addDeck]. */
@OptIn(ExperimentalCoroutinesApi::class) // flatMapLatest
@HiltViewModel
class CatalogViewModel
    @Inject
    constructor(
        private val catalog: DeckCatalog,
        private val addDeck: AddCatalogDeck,
        decks: DeckRepository,
    ) : ViewModel(),
        CatalogActions {
        private val retries = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        private val adding = MutableStateFlow<DeckId?>(null)
        private val message = MutableStateFlow<CatalogMessage?>(null)

        val state: StateFlow<CatalogUiState> =
            flow { emit(catalog.entries()) }
                .flatMapLatest { entries ->
                    combine(decks.observeSummaries(), adding, message) { stored, adding, message ->
                        val ids = stored.map { it.id }.toSet()
                        CatalogUiState.Content(entries.map { CatalogItem(it, it.id in ids) }, adding, message)
                    }
                }.retryOnRefresh(retries, CatalogUiState.LoadFailed, CatalogUiState.Loading, "Cannot load the deck catalog")
                .stateIn(viewModelScope, SharingStarted.Eagerly, CatalogUiState.Loading)

        override fun add(id: DeckId) {
            if (!adding.compareAndSet(null, id)) return
            viewModelScope.launch {
                try {
                    message.value =
                        suspendRunCatching { addDeck(id) }
                            .onFailure { Timber.e(it, "Cannot add a catalog deck") }
                            .fold({ result -> result.message(id) }, { CatalogMessage.Failed })
                } finally {
                    adding.value = null
                }
            }
        }

        private fun AddCatalogDeck.Result.message(id: DeckId): CatalogMessage? {
            val title =
                (state.value as? CatalogUiState.Content)
                    ?.items
                    ?.find { it.deck.id == id }
                    ?.deck
                    ?.title
            return when (this) {
                AddCatalogDeck.Result.ADDED, AddCatalogDeck.Result.ALREADY_ADDED -> title?.let(CatalogMessage::Added)
                AddCatalogDeck.Result.BLOCKED_BY_USER_DECK -> CatalogMessage.BlockedByOwnDeck
                AddCatalogDeck.Result.NOT_FOUND -> CatalogMessage.Failed
            }
        }

        override fun messageShown() {
            message.value = null
        }

        override fun retry() {
            retries.tryEmit(Unit)
        }
    }
