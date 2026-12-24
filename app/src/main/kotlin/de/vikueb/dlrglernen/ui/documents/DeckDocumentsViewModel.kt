package de.vikueb.dlrglernen.ui.documents

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.domain.document.DocumentLimits
import de.vikueb.dlrglernen.domain.document.SourceDocumentInfo
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import de.vikueb.dlrglernen.ui.decks.DeckDocuments
import de.vikueb.dlrglernen.ui.decks.DeckMessage
import de.vikueb.dlrglernen.ui.retryOnRefresh
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface DeckDocumentsUiState {
    data object Loading : DeckDocumentsUiState

    data object LoadFailed : DeckDocumentsUiState

    /** The deck does not exist (any more) or the route's id is invalid. */
    data object Missing : DeckDocumentsUiState

    /**
     * The deck's [documents]; [full] at the most a deck may keep, [adding] while a picked one is read and stored.
     * [message] is a one-off result to show.
     */
    data class Content(
        val deckTitle: String,
        val documents: List<SourceDocumentInfo>,
        val full: Boolean,
        val adding: Boolean,
        val message: DeckMessage? = null,
    ) : DeckDocumentsUiState
}

interface DeckDocumentsActions {
    /** Reads the picked document [uri] and keeps it for the deck's chat. */
    fun add(uri: String)

    fun remove(documentId: Long)

    fun messageShown()

    fun retry()
}

/** „Unterlagen verwalten“ (F.21): the documents of the deck [deckId] (an untrusted route value). */
@HiltViewModel(assistedFactory = DeckDocumentsViewModel.Factory::class)
class DeckDocumentsViewModel
    @AssistedInject
    constructor(
        @Assisted deckId: String,
        private val documents: DeckDocuments,
        decks: DeckRepository,
    ) : ViewModel(),
        DeckDocumentsActions {
        private val deck = DeckId.parseOrNull(deckId)
        private val retries = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        private val adding = MutableStateFlow(false)
        private val message = MutableStateFlow<DeckMessage?>(null)

        val state: StateFlow<DeckDocumentsUiState> =
            (
                deck?.let { id ->
                    combine(
                        decks.observeSummaries().map { all -> all.find { it.id == id }?.title },
                        documents.observe(id),
                        adding,
                        message,
                    ) { title, list, adding, message ->
                        title?.let { DeckDocumentsUiState.Content(it, list, list.size >= LIMITS.maxDocuments, adding, message) }
                            ?: DeckDocumentsUiState.Missing
                    }.retryOnRefresh(retries, DeckDocumentsUiState.LoadFailed, DeckDocumentsUiState.Loading, "Cannot load the documents")
                } ?: flowOf(DeckDocumentsUiState.Missing)
            ).stateIn(viewModelScope, SharingStarted.Eagerly, DeckDocumentsUiState.Loading)

        override fun add(uri: String) {
            val id = deck ?: return
            if (!adding.compareAndSet(expect = false, update = true)) return
            viewModelScope.launch {
                try {
                    message.value = documents.add(id, uri)
                } finally {
                    adding.value = false
                }
            }
        }

        override fun remove(documentId: Long) {
            val id = deck ?: return
            viewModelScope.launch { message.value = documents.remove(id, documentId) }
        }

        override fun messageShown() {
            message.value = null
        }

        override fun retry() {
            retries.tryEmit(Unit)
        }

        @AssistedFactory
        interface Factory {
            fun create(deckId: String): DeckDocumentsViewModel
        }

        private companion object {
            val LIMITS = DocumentLimits()
        }
    }
