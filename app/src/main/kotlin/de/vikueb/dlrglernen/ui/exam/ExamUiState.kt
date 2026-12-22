package de.vikueb.dlrglernen.ui.exam

import de.vikueb.dlrglernen.domain.exam.ExamResult
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.MultipleChoice

sealed interface ExamUiState {
    data object Loading : ExamUiState

    data object NotFound : ExamUiState

    data object LoadFailed : ExamUiState

    /** The deck has no active multiple-choice cards. */
    data object NoQuestions : ExamUiState

    /** Question [index] (0-based) of [total], with what is [selected] so far; [unanswered] counts the whole exam. */
    data class Answering(
        val deckTitle: String,
        val card: Card,
        val index: Int,
        val total: Int,
        val selected: Set<Int>,
        val unanswered: Int,
    ) : ExamUiState {
        val content: MultipleChoice get() = card.content as MultipleChoice

        val isLast: Boolean get() = index == total - 1
    }

    data class Result(
        val deckTitle: String,
        val result: ExamResult,
    ) : ExamUiState
}
