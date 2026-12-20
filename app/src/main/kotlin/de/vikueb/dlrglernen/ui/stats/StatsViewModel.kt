package de.vikueb.dlrglernen.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.domain.repository.ReviewRepository
import de.vikueb.dlrglernen.domain.stats.statsSince
import de.vikueb.dlrglernen.domain.stats.summarizeStats
import de.vikueb.dlrglernen.time.Ticker
import de.vikueb.dlrglernen.ui.retryOnRefresh
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import javax.inject.Inject

/**
 * Today's figures, streak, history and forecast; recomputed every tick, after every review (the schedules change)
 * and when the screen resumes ([refresh]).
 */
@HiltViewModel
class StatsViewModel
    @Inject
    constructor(
        reviews: ReviewRepository,
        ticker: Ticker,
        clock: Clock,
    ) : ViewModel() {
        private val refreshes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

        val state: StateFlow<StatsUiState> =
            combine(ticker.ticks(refreshes), reviews.observeSchedules()) { now, schedules ->
                val logs = reviews.reviewLogs(statsSince(now, clock.zone))
                val days = reviews.reviewDays(clock.zone)
                val stats = summarizeStats(logs, schedules.values.flatten().filterNotNull(), days, now, clock.zone)
                if (stats.isEmpty) StatsUiState.Empty else StatsUiState.Content(stats)
            }.retryOnRefresh(refreshes, StatsUiState.LoadFailed, StatsUiState.Loading, "Cannot load the statistics")
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), StatsUiState.Loading)

        /** Recounts now, e.g. when the screen is shown again after midnight; retries after a failure. */
        fun refresh() {
            refreshes.tryEmit(Unit)
        }

        private companion object {
            const val STOP_TIMEOUT_MILLIS = 5_000L
        }
    }
