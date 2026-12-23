package de.vikueb.dlrglernen.domain.exam

import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import kotlin.math.roundToInt
import kotlin.random.Random

/** The fixed exam sizes offered besides „Alle“. */
val EXAM_SIZES: List<Int> = listOf(20, 30, 50)

private const val DEFAULT_EXAM_SIZE = 20
private const val PERCENT = 100

/** The sizes to choose from for [available] questions: the fixed sizes below it, then all of them. */
fun examSizes(available: Int): List<Int> = if (available <= 0) emptyList() else EXAM_SIZES.filter { it < available } + available

/** 20 questions, or all if there are fewer. */
fun defaultExamSize(available: Int): Int = minOf(DEFAULT_EXAM_SIZE, available)

/** [size] (at least 1) distinct random [cards] (all of them if there are fewer), in random order. */
fun sampleExam(
    cards: List<Card>,
    size: Int,
    random: Random,
): List<Card> {
    require(size > 0) { "an exam needs at least one question" }
    return cards.shuffled(random).take(size)
}

/** A multiple-choice [card] with the options the learner [selected] (empty: not answered). */
data class ExamAnswer(
    val card: Card,
    val selected: Set<Int>,
) {
    val content: MultipleChoice = requireNotNull(card.content as? MultipleChoice) { "an exam asks multiple-choice cards only" }

    val answered: Boolean get() = selected.isNotEmpty()

    val correct: Boolean get() = content.isAnsweredBy(selected)
}

/** The outcome of an exam; [wrong] are the wrong or unanswered questions in exam order. */
data class ExamResult(
    val correct: Int,
    val total: Int,
    val wrong: List<ExamAnswer>,
) {
    /** Rounded half up; 0 for an empty exam. */
    val percent: Int get() = if (total == 0) 0 else (correct * PERCENT.toDouble() / total).roundToInt()

    /**
     * Whether at least [passPercent] percent of the questions are correct, compared exactly (not the rounded
     * [percent]); an empty exam never passes.
     */
    fun passes(passPercent: Int): Boolean = total > 0 && correct.toLong() * PERCENT >= passPercent.toLong() * total
}

fun scoreExam(answers: List<ExamAnswer>): ExamResult {
    val wrong = answers.filterNot { it.correct }
    return ExamResult(answers.size - wrong.size, answers.size, wrong)
}
