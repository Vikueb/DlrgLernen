package de.vikueb.dlrglernen.domain.exam

import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.PASS_PERCENT_RANGE

/** The pass mark of an exam when neither the learner nor the deck file chose one. */
const val DEFAULT_PASS_PERCENT = 90

/** Longest number accepted in the exam fields; longer input cannot be a valid count and would overflow. */
private const val MAX_DIGITS = 4

/** How an exam of one deck is set up: [questions] random questions, passed with at least [passPercent] percent. */
data class ExamSettings(
    val questions: Int,
    val passPercent: Int,
) {
    init {
        require(questions >= 1) { "an exam needs at least one question" }
        require(passPercent in PASS_PERCENT_RANGE) { "the pass mark must be within $PASS_PERCENT_RANGE" }
    }
}

/** The exam settings last used per deck. */
interface ExamSettingsRepository {
    suspend fun get(deckId: DeckId): ExamSettings?

    /** Remembers [settings] for [deckId]; ignored if the deck no longer exists. */
    suspend fun save(
        deckId: DeckId,
        settings: ExamSettings,
    )
}

/**
 * What the exam options start with: the values last used for this deck ([stored]), otherwise [defaultExamSize] and
 * the deck file's [deckPassPercent], otherwise [DEFAULT_PASS_PERCENT]. The count never exceeds [available] (≥ 1).
 */
fun initialExamSettings(
    stored: ExamSettings?,
    deckPassPercent: Int?,
    available: Int,
): ExamSettings =
    ExamSettings(
        questions = (stored?.questions ?: defaultExamSize(available)).coerceAtMost(available),
        passPercent = stored?.passPercent ?: deckPassPercent ?: DEFAULT_PASS_PERCENT,
    )

/** A typed question count: digits only, from 1 to [available]; null otherwise. */
fun parseExamQuestions(
    text: String,
    available: Int,
): Int? = parseNumber(text)?.takeIf { it in 1..available }

/** A typed pass mark: digits only, within [PASS_PERCENT_RANGE]; null otherwise. */
fun parsePassPercent(text: String): Int? = parseNumber(text)?.takeIf { it in PASS_PERCENT_RANGE }

private fun parseNumber(text: String): Int? =
    text.trim().takeIf { it.length in 1..MAX_DIGITS && it.all { c -> c in '0'..'9' } }?.toInt()
