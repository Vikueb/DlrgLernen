package de.vikueb.dlrglernen.ui.practice

import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.ui.study.LastAnswer
import de.vikueb.dlrglernen.ui.study.StudyPhase

sealed interface PracticeUiState {
    /** The answer just given, while it can be undone. */
    val lastAnswer: LastAnswer? get() = null

    data object Loading : PracticeUiState

    data object NotFound : PracticeUiState

    data object LoadFailed : PracticeUiState

    /**
     * [position] of [roundSize] cards in this round (repeats included); [retry] when the card was missed earlier in
     * the round. [hasChat]: the card has a stored chat.
     */
    data class Practicing(
        val deckTitle: String,
        val card: Card,
        val phase: StudyPhase,
        val position: Int,
        val roundSize: Int,
        val retry: Boolean = false,
        val hasChat: Boolean = false,
        override val lastAnswer: LastAnswer? = null,
    ) : PracticeUiState

    /** [known] of [total] cards were known on the first try; [hasMore]: a further round can follow. */
    data class RoundFinished(
        val deckTitle: String,
        val known: Int,
        val total: Int,
        val hasMore: Boolean,
        override val lastAnswer: LastAnswer? = null,
    ) : PracticeUiState
}
