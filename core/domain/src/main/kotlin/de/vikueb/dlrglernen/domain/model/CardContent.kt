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
        requireNotBlank(question, "question")
        requireNotBlank(answer, "answer")
    }
}

data class MultipleChoice(
    override val question: String,
    val options: List<String>,
    val correctIndices: Set<Int>,
    val explanation: String? = null,
) : CardContent {
    init {
        requireNotBlank(question, "question")
        require(options.size >= 2) { "multiple choice needs at least 2 options" }
        options.forEach { requireNotBlank(it, "option") }
        require(correctIndices.isNotEmpty()) { "multiple choice needs at least 1 correct option" }
        require(correctIndices.all { it in options.indices }) { "correct option index out of range" }
        requireNotBlankIfPresent(explanation, "explanation")
    }
}
