package de.vikueb.dlrglernen.ui.stats

import de.vikueb.dlrglernen.domain.stats.StudyStats

sealed interface StatsUiState {
    data object Loading : StatsUiState

    data object LoadFailed : StatsUiState

    /** Nothing reviewed in the last 30 days and no card scheduled. */
    data object Empty : StatsUiState

    data class Content(
        val stats: StudyStats,
    ) : StatsUiState
}
