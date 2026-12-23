package de.vikueb.dlrglernen.ui.exam

import de.vikueb.dlrglernen.domain.exam.ExamAnswer
import de.vikueb.dlrglernen.domain.exam.ExamResult
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.MultipleChoice

sealed interface ExamUiState {
    data object Loading : ExamUiState

    data object NotFound : ExamUiState

    data object LoadFailed : ExamUiState

    /** The deck has no active multiple-choice cards. */
    data object NoQuestions : ExamUiState

    /** A restored exam whose cards were all deleted meanwhile. */
    data object Gone : ExamUiState

    /** [question] [index] (0-based) of [total] with what is selected so far; [unanswered] counts the whole exam. */
    data class Answering(
        val deckTitle: String,
        val question: ExamAnswer,
        val index: Int,
        val total: Int,
        val unanswered: Int,
    ) : ExamUiState {
        val card: Card get() = question.card

        val content: MultipleChoice get() = question.content

        val selected: Set<Int> get() = question.selected

        val isLast: Boolean get() = index == total - 1
    }

    /** [passPercent]: the pass mark chosen for this exam, which decides [passed]. */
    data class Result(
        val deckTitle: String,
        val result: ExamResult,
        val passPercent: Int,
    ) : ExamUiState {
        val passed: Boolean get() = result.passes(passPercent)
    }
}
