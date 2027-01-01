package de.vikueb.dlrglernen.domain.settings

import kotlinx.coroutines.flow.Flow

/** How a card is revealed (swiping up) and answered (swiping it away): by swiping, with the buttons, or either. */
enum class AnswerInput(
    val swipe: Boolean,
    val buttons: Boolean,
) {
    BOTH(swipe = true, buttons = true),
    SWIPE(swipe = true, buttons = false),
    BUTTONS(swipe = false, buttons = true),
    ;

    companion object {
        val DEFAULT = BOTH

        /** The choice stored as [stored]; null if there is none or it is unknown. */
        fun fromStored(stored: String?): AnswerInput? = entries.firstOrNull { it.name == stored }
    }
}

/** How the learner answers cards; stored on the device. */
interface AnswerSettings {
    /** Null until the learner chose (they are asked once); then [AnswerInput.DEFAULT] applies. */
    val answerInput: Flow<AnswerInput?>

    suspend fun setAnswerInput(input: AnswerInput)
}
