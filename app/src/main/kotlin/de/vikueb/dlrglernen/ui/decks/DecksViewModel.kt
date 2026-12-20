package de.vikueb.dlrglernen.ui.decks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.Lazy
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.data.bundled.BundledDeckSync
import de.vikueb.dlrglernen.di.IoDispatcher
import de.vikueb.dlrglernen.domain.session.ObserveDeckOverviews
import de.vikueb.dlrglernen.security.KeyLossSignal
import de.vikueb.dlrglernen.time.Ticker
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import java.time.Clock
import javax.inject.Inject

/**
 * The deck list, recounted every minute and when the screen resumes ([refresh]). The key-loss signal reads and
 * writes SharedPreferences, so it is resolved and acknowledged on [io].
 */
@HiltViewModel
class DecksViewModel
    @Inject
    constructor(
        observeOverviews: ObserveDeckOverviews,
        ticker: Ticker,
        bundledDeckSync: BundledDeckSync,
        private val keyLoss: Lazy<KeyLossSignal>,
        @param:IoDispatcher private val io: CoroutineDispatcher,
        clock: Clock,
    ) : ViewModel() {
        private val refreshes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        private val ticks = ticker.ticks(refreshes).shareIn(viewModelScope, SharingStarted.WhileSubscribed(), replay = 1)
        private val keyLosses = flow { emitAll(keyLoss.get().losses) }.flowOn(io)

        val state: StateFlow<DecksUiState> =
            combine(ticks, observeOverviews(ticks), bundledDeckSync.state, keyLosses) { now, overviews, sync, losses ->
                decksUiState(overviews, sync, losses, now, clock.zone)
            }.catch {
                Timber.e(it, "Cannot load the deck list")
                emit(DecksUiState.Failed)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), DecksUiState.SettingUp)

        /** Recounts now, e.g. when the screen is shown again after midnight. */
        fun refresh() {
            refreshes.tryEmit(Unit)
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
