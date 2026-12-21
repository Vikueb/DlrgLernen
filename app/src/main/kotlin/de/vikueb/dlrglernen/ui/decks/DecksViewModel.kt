package de.vikueb.dlrglernen.ui.decks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.Lazy
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.data.bundled.BundledDeckSync
import de.vikueb.dlrglernen.di.IoDispatcher
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.TextField
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import de.vikueb.dlrglernen.domain.session.ObserveDeckOverviews
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import de.vikueb.dlrglernen.security.KeyLossSignal
import de.vikueb.dlrglernen.time.Ticker
import de.vikueb.dlrglernen.ui.retryOnRefresh
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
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
        clock: Clock,
        private val messages: DeckMessages,
        private val exporter: DeckExporter,
    ) : ViewModel(),
        DeckManagement {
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
