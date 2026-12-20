package de.vikueb.dlrglernen.ui.browser

import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.ReviewState
import java.time.LocalDate
import java.time.ZoneId

sealed interface CardDetailUiState {
    data object Loading : CardDetailUiState

    data object NotFound : CardDetailUiState

    data object LoadFailed : CardDetailUiState

    /** [chatMessages] counts the stored messages of the card's chat. */
    data class Content(
        val card: Card,
        val learning: LearningState,
        val chatMessages: Int = 0,
    ) : CardDetailUiState
}

/** How far a card is learned; [Learned.nextReview] is a local calendar date. */
sealed interface LearningState {
    data object New : LearningState

    data class Learned(
        val nextReview: LocalDate,
        val reps: Int,
        val lapses: Int,
    ) : LearningState

    companion object {
        fun of(
            review: ReviewState?,
            zone: ZoneId,
        ): LearningState = review?.let { Learned(it.due.atZone(zone).toLocalDate(), it.reps, it.lapses) } ?: New
    }
}
