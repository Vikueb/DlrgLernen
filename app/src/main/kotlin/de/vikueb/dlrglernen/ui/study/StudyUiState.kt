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
     * schedule. While [saving], ratings are disabled; [failedSave] is set when saving a rating failed (retry
     * offered). [reviewed] counts ratings in this session. [hasChat]: the card has a stored chat.
     * [multipleChoiceOnly]: the filter „Nur Multiple Choice“ is on.
     */
    data class Studying(
        val deckTitle: String,
        val card: Card,
        val phase: StudyPhase,
        val intervals: Map<Rating, Interval>,
        val reviewed: Int,
        val remaining: Int,
        val saving: Boolean = false,
        val failedSave: FailedSave? = null,
        val hasChat: Boolean = false,
        val multipleChoiceOnly: Boolean = false,
    ) : StudyUiState {
        val total: Int get() = reviewed + remaining
    }

    /**
     * [reviewed] counts the distinct cards rated in this session. With the filter [multipleChoiceOnly], [othersDue]
     * tells that cards of other types could still be studied now.
     */
    data class Finished(
        val deckTitle: String,
        val reviewed: Int,
        val nextDue: NextDue,
        val multipleChoiceOnly: Boolean = false,
        val othersDue: Boolean = false,
    ) : StudyUiState
}

/** Saving [rating] failed; [attempt] makes every failure a new event, even for the same rating. */
data class FailedSave(
    val rating: Rating,
    val attempt: Int,
)
