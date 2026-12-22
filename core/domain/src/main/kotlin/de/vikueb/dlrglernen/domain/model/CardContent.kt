package de.vikueb.dlrglernen.domain.model

/** What a card asks and how it is answered. */
sealed interface CardContent {
    val question: String
}

data class QuestionAnswer(
    override val question: String,
    val answer: String,
) : CardContent {
    init {
        TextField.QUESTION.requireValid(question)
        TextField.ANSWER.requireValid(answer)
    }
}

data class MultipleChoice(
    override val question: String,
    val options: List<String>,
    val correctIndices: Set<Int>,
    val explanation: String? = null,
) : CardContent {
    init {
        TextField.QUESTION.requireValid(question)
        require(options.size in CardLimits.MIN_OPTIONS..CardLimits.MAX_OPTIONS) {
            "multiple choice needs ${CardLimits.MIN_OPTIONS} to ${CardLimits.MAX_OPTIONS} options"
        }
        options.forEach(TextField.OPTION::requireValid)
        require(correctIndices.isNotEmpty()) { "multiple choice needs at least 1 correct option" }
        require(correctIndices.all { it in options.indices }) { "correct option index out of range" }
        explanation?.let(TextField.EXPLANATION::requireValid)
    }

    /** More than one option is correct, so options are checkboxes instead of radio buttons. */
    val hasSeveralAnswers: Boolean get() = correctIndices.size > 1

    /** Correct only when exactly the correct options are [selected] (also for several correct answers). */
    fun isAnsweredBy(selected: Set<Int>): Boolean = selected == correctIndices

    /** The selection after choosing [option]: it replaces a single choice and is flipped among several. */
    fun toggle(
        selected: Set<Int>,
        option: Int,
    ): Set<Int> =
        when {
            !hasSeveralAnswers -> setOf(option)
            option in selected -> selected - option
            else -> selected + option
        }
}
