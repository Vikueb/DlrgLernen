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

    /** Turns the card over, or checks a non-empty multiple-choice selection. */
    fun reveal(): StudyPhase =
        when (this) {
            Question -> Answer
            is Choosing -> if (selected.isEmpty()) this else Checked(selected)
            else -> this
        }

    /** Selects an option: replaces the choice when [multiple] is false, toggles it otherwise; locked once checked. */
    fun toggle(
        option: Int,
        multiple: Boolean,
    ): StudyPhase =
        when {
            this !is Choosing -> this
            !multiple -> Choosing(setOf(option))
            option in selected -> Choosing(selected - option)
            else -> Choosing(selected + option)
        }

    companion object {
        fun start(content: CardContent): StudyPhase =
            when (content) {
                is QuestionAnswer -> Question
                is MultipleChoice -> Choosing()
            }
    }
}

/** More than one option is correct, so options are checkboxes instead of radio buttons. */
val MultipleChoice.hasSeveralAnswers: Boolean get() = correctIndices.size > 1
