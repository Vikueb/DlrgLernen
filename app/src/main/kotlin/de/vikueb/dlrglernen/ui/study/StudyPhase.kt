package de.vikueb.dlrglernen.ui.study

import de.vikueb.dlrglernen.domain.model.CardContent
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.QuestionAnswer

/** Where the learner is on the current card: before or after revealing the solution. */
sealed interface StudyPhase {
    /** The solution is shown, so the card can be rated. */
    val revealed: Boolean

    data object Question : StudyPhase {
        override val revealed = false
    }

    data object Answer : StudyPhase {
        override val revealed = true
    }

    data class Choosing(
        val selected: Set<Int> = emptySet(),
    ) : StudyPhase {
        override val revealed = false
    }

    data class Checked(
        val selected: Set<Int>,
    ) : StudyPhase {
        override val revealed = true
    }

    /** Whether [reveal] leads on: not before something is selected. */
    val canReveal: Boolean get() = !revealed && (this as? Choosing)?.selected?.isEmpty() != true

    /** Turns the card over, or checks a non-empty multiple-choice selection. */
    fun reveal(): StudyPhase =
        when (this) {
            Question -> Answer
            is Choosing -> if (selected.isEmpty()) this else Checked(selected)
            else -> this
        }

    /** Whether [hide] turns the card back: only a turned question card, a checked choice stays. */
    val canHide: Boolean get() = this == Answer

    /** Turns a question card back to its question, for an accidental reveal. */
    fun hide(): StudyPhase = if (canHide) Question else this

    /** Selects an option of a multiple-choice [content] (see [MultipleChoice.toggle]); locked once checked. */
    fun toggle(
        option: Int,
        content: CardContent,
    ): StudyPhase = if (this is Choosing && content is MultipleChoice) Choosing(content.toggle(selected, option)) else this

    /** Whether the learner may say they knew [content]: once it is revealed, unless their choice was wrong. */
    fun canBeKnown(content: CardContent): Boolean =
        when (this) {
            Answer -> true
            is Checked -> content is MultipleChoice && content.isAnsweredBy(selected)
            else -> false
        }

    companion object {
        fun start(content: CardContent): StudyPhase =
            when (content) {
                is QuestionAnswer -> Question
                is MultipleChoice -> Choosing()
            }
    }
}
