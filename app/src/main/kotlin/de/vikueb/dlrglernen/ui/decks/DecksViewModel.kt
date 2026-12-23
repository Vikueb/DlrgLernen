package de.vikueb.dlrglernen.ui.decks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.Lazy
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.data.bundled.BundledDeckSync
import de.vikueb.dlrglernen.di.IoDispatcher
import de.vikueb.dlrglernen.domain.document.SourceDocumentInfo
import de.vikueb.dlrglernen.domain.exam.ExamSettingsRepository
import de.vikueb.dlrglernen.domain.exam.initialExamSettings
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.TextField
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import de.vikueb.dlrglernen.domain.repository.ReviewRepository
import de.vikueb.dlrglernen.domain.repository.summary
import de.vikueb.dlrglernen.domain.session.ObserveDeckOverviews
import de.vikueb.dlrglernen.domain.session.startOfDay
import de.vikueb.dlrglernen.domain.session.startOfNextDay
import de.vikueb.dlrglernen.domain.session.studyOptions
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import de.vikueb.dlrglernen.security.KeyLossSignal
import de.vikueb.dlrglernen.time.Ticker
import de.vikueb.dlrglernen.ui.retryOnRefresh
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import java.time.Clock
import javax.inject.Inject

/** Managing decks from the list: the user's own (5.5a) and exporting any (5.5b). */
interface DeckManagement {
    /** Renames [deck] to the trimmed [title]; an invalid title is ignored (the dialog prevents it). */
    fun rename(
        deck: DeckItem,
        title: String,
    )

    fun changeCategory(
        deck: DeckItem,
        category: DeckCategory,
    )

    /** Deletes [deck] with its cards, progress and chats (the statistics keep its reviews). */
    fun delete(deck: DeckItem)

    /** Writes the deck [id] (also a bundled one) as a deck file to the document [uri] the user created. */
    fun export(
        id: DeckId,
        uri: String,
    )
}

/** The documents ("Unterlagen") of a deck, from its menu. */
interface DeckDocumentActions {
    /** Reads the document [uri] the user picked and keeps it for the chat of deck [id]. */
    fun addDocument(
        id: DeckId,
        uri: String,
    )

    /** Opens the list of [deck]'s documents („Unterlage entfernen“). */
    fun openDocuments(deck: DeckItem)

    /** Removes a document of the open deck. */
    fun removeDocument(documentId: Long)

    fun closeDocuments()
}

/** The open list of a deck's documents. */
data class DeckDocumentsState(
    val deck: DeckItem,
    val documents: List<SourceDocumentInfo>,
)

/**
 * The deck list, recounted every minute and when the screen resumes ([refresh]). The key-loss signal reads and
 * writes SharedPreferences, so it is resolved and acknowledged on [io].
 */
@HiltViewModel
class DecksViewModel
    @Inject
    constructor(
        observeOverviews: ObserveDeckOverviews,
        private val decks: DeckRepository,
        ticker: Ticker,
        bundledDeckSync: BundledDeckSync,
        private val keyLoss: Lazy<KeyLossSignal>,
        @param:IoDispatcher private val io: CoroutineDispatcher,
        private val clock: Clock,
        private val reviews: ReviewRepository,
        private val messages: DeckMessages,
        private val exporter: DeckExporter,
        private val deckDocuments: DeckDocuments,
        private val examSettings: ExamSettingsRepository,
    ) : ViewModel(),
        DeckManagement,
        DeckOptionsActions,
        DeckDocumentActions {
        /** A confirmation to show once (e.g. after an import). */
        val message: StateFlow<DeckMessage?> = messages.message

        private val refreshes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        private val ticks = ticker.ticks(refreshes)
        private val keyLosses =
            flow { emitAll(keyLoss.get().losses) }
                .catch {
                    // Without the signal the decks are still usable; only the key-loss banner is missing.
                    Timber.e(it, "Cannot read the key-loss signal")
                    emit(emptySet())
                }.flowOn(io)

        val state: StateFlow<DecksUiState> =
            // The overviews are recounted on every tick, so the clock is read when they arrive.
            combine(observeOverviews(ticks), bundledDeckSync.state, keyLosses) { overviews, sync, losses ->
                decksUiState(overviews, sync, losses, clock.instant(), clock.zone)
            }.retryOnRefresh(refreshes, DecksUiState.LoadFailed, DecksUiState.SettingUp, "Cannot load the deck list")
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), DecksUiState.SettingUp)

        private val mutableOptions = MutableStateFlow<DeckOptionsState?>(null)

        /** The open sheet „Lernoptionen“, or null. */
        val options: StateFlow<DeckOptionsState?> = mutableOptions.asStateFlow()
        private var optionsJob: Job? = null

        /** Opens the sheet for [deck] and counts what it offers now, with the same plan as studying. */
        override fun openOptions(deck: DeckItem) {
            optionsJob?.cancel()
            mutableOptions.value = DeckOptionsState.Loading(deck)
            optionsJob =
                viewModelScope.launch {
                    mutableOptions.value =
                        suspendRunCatching {
                            val now = clock.instant()
                            val studied = reviews.studiedSince(deck.id, startOfDay(now, clock.zone))
                            val options =
                                studyOptions(
                                    reviews.studyItems(deck.id),
                                    now,
                                    studiedToday = studied,
                                    startOfNextDay = startOfNextDay(now, clock.zone),
                                )
                            val exam =
                                options.multipleChoiceCards.takeIf { it > 0 }?.let { available ->
                                    initialExamSettings(examSettings.get(deck.id), decks.summary(deck.id)?.passPercent, available)
                                }
                            DeckOptionsState.Loaded(deck, options, exam)
                        }.getOrElse {
                            Timber.e(it, "Cannot load the study options")
                            DeckOptionsState.Failed(deck)
                        }
                }
        }

        override fun closeOptions() {
            optionsJob?.cancel()
            mutableOptions.value = null
        }

        private val openedDocuments = MutableStateFlow<DeckItem?>(null)

        /** The open list of a deck's documents, or null. */
        @OptIn(ExperimentalCoroutinesApi::class) // flatMapLatest
        val documents: StateFlow<DeckDocumentsState?> =
            openedDocuments
                .flatMapLatest { deck ->
                    deck?.let {
                        deckDocuments
                            .observe(it.id)
                            .catch { error ->
                                Timber.e(error, "Cannot load the documents")
                                emit(emptyList())
                            }.map { list -> DeckDocumentsState(it, list) }
                    } ?: flowOf(null)
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

        private val mutableAddingDocument = MutableStateFlow(false)

        /** Whether a document is being read and stored; another one is not started meanwhile. */
        val addingDocument: StateFlow<Boolean> = mutableAddingDocument.asStateFlow()

        override fun addDocument(
            id: DeckId,
            uri: String,
        ) {
            if (!mutableAddingDocument.compareAndSet(expect = false, update = true)) return
            viewModelScope.launch {
                try {
                    messages.post(deckDocuments.add(id, uri))
                } finally {
                    mutableAddingDocument.value = false
                }
            }
        }

        override fun openDocuments(deck: DeckItem) {
            openedDocuments.value = deck
        }

        override fun removeDocument(documentId: Long) {
            val deck = openedDocuments.value ?: return
            viewModelScope.launch { messages.post(deckDocuments.remove(deck.id, documentId)) }
        }

        override fun closeDocuments() {
            openedDocuments.value = null
        }

        /** Recounts now, e.g. when the screen is shown again after midnight; retries after a failure. */
        fun refresh() {
            refreshes.tryEmit(Unit)
        }

        fun messageShown(message: DeckMessage) = messages.shown(message)

        override fun rename(
            deck: DeckItem,
            title: String,
        ) {
            val trimmed = title.trim()
            if (TextField.TITLE.violation(trimmed) == null) change { decks.rename(deck.id, trimmed) }
        }

        override fun changeCategory(
            deck: DeckItem,
            category: DeckCategory,
        ) = change { decks.changeCategory(deck.id, category) }

        override fun delete(deck: DeckItem) {
            viewModelScope.launch {
                suspendRunCatching { decks.delete(deck.id) }
                    .onSuccess { messages.post(DeckMessage.Deleted()) }
                    .onFailure {
                        Timber.e(it, "Cannot delete the deck")
                        messages.post(DeckMessage.DeleteFailed())
                    }
            }
        }

        override fun export(
            id: DeckId,
            uri: String,
        ) {
            viewModelScope.launch {
                val message =
                    when (exporter.export(id, uri)) {
                        ExportResult.Exported -> DeckMessage.Exported()
                        ExportResult.TooLarge -> DeckMessage.ExportTooLarge()
                        ExportResult.Failed -> DeckMessage.ExportFailed()
                    }
                messages.post(message)
            }
        }

        /** Title and category are written separately, so neither overwrites a change of the other. */
        private fun change(write: suspend () -> Unit) {
            viewModelScope.launch {
                suspendRunCatching { write() }.onFailure {
                    Timber.e(it, "Cannot change the deck")
                    messages.post(DeckMessage.ChangeFailed())
                }
            }
        }

        fun acknowledgeKeyLoss() {
            viewModelScope.launch(io) {
                // Not persisted: the banner stays until the next acknowledgement, nothing is lost.
                runCatching { keyLoss.get().acknowledge() }.onFailure { Timber.e(it, "Cannot acknowledge the key loss") }
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MILLIS = 5_000L
        }
    }
