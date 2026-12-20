package de.vikueb.dlrglernen.ui.study

import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.Rating
import de.vikueb.dlrglernen.ui.format.Interval
import de.vikueb.dlrglernen.ui.format.NextDue

sealed interface StudyUiState {
    data object Loading : StudyUiState

    data object NotFound : StudyUiState

    data object LoadFailed : StudyUiState

    /**
     * [remaining] counts the cards still planned including this one; [intervals] is what each rating would
     * schedule. While [saving], ratings are disabled; [failedRating] is set when saving it failed (retry offered).
     */
    data class Studying(
        val deckTitle: String,
        val card: Card,
        val phase: StudyPhase,
        val intervals: Map<Rating, Interval>,
        val reviewed: Int,
        val remaining: Int,
        val saving: Boolean = false,
        val failedRating: Rating? = null,
    ) : StudyUiState {
        val total: Int get() = reviewed + remaining
    }

    data class Finished(
        val deckTitle: String,
        val reviewed: Int,
        val nextDue: NextDue,
    ) : StudyUiState
}
