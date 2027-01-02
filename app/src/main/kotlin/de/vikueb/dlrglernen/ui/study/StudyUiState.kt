package de.vikueb.dlrglernen.ui.study

import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.ui.format.Interval
import de.vikueb.dlrglernen.ui.format.NextDue
import java.time.Duration

sealed interface StudyUiState {
    /** The answer just given, while it can be undone. */
    val lastAnswer: LastAnswer? get() = null

    data object Loading : StudyUiState

    data object NotFound : StudyUiState

    data object LoadFailed : StudyUiState

    /**
     * [remaining] counts the cards still planned including this one. Once revealed, [thinkingTime] is how long that
     * took and [intervals] what each answer would schedule; [answerSeen] stays once it is turned back. While [saving], answers are disabled; [failedSave] is set
     * when saving an answer failed (retry offered). [reviewed] counts answers in this session. [hasChat]: the card has a stored chat.
     * [multipleChoiceOnly]: the filter „Nur Multiple Choice“ is on.
     */
    data class Studying(
        val deckTitle: String,
        val card: Card,
        val phase: StudyPhase,
        val reviewed: Int,
        val remaining: Int,
        val saving: Boolean = false,
        val failedSave: FailedSave? = null,
        val hasChat: Boolean = false,
        val multipleChoiceOnly: Boolean = false,
        val thinkingTime: Duration = Duration.ZERO,
        val intervals: AnswerIntervals? = null,
        val answerSeen: Boolean = false,
        override val lastAnswer: LastAnswer? = null,
    ) : StudyUiState {
        val total: Int get() = reviewed + remaining

        val canBeKnown: Boolean get() = phase.canBeKnown(card.content)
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
        override val lastAnswer: LastAnswer? = null,
    ) : StudyUiState
}

/** When a card would come back, depending on the answer. */
data class AnswerIntervals(
    val notKnown: Interval,
    val known: Interval,
)

/** Saving the answer failed; [attempt] makes every failure a new event, even for the same answer. */
data class FailedSave(
    val knew: Boolean,
    val attempt: Int,
)
