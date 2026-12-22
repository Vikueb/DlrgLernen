package de.vikueb.dlrglernen.domain.session

import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.domain.model.ReviewState
import de.vikueb.dlrglernen.domain.model.ReviewState.Phase
import java.time.Duration
import java.time.Instant

/** Test cards with scheduling states, shared by the session, practice and exam tests. */
object StudyItems {
    val now: Instant = Instant.parse("2026-06-01T08:00:00Z")

    fun state(
        dueInMinutes: Long,
        phase: Phase = Phase.REVIEW,
        lapses: Int = 0,
    ) = ReviewState(phase, 1.0, 5.0, now + Duration.ofMinutes(dueInMinutes), now - Duration.ofDays(1), 1, lapses, 0)

    fun questionAnswer(
        id: String,
        review: ReviewState? = null,
        archived: Boolean = false,
    ) = StudyItem(Card(CardId(id), QuestionAnswer("Frage $id", "Antwort"), Provenance.AUTHOR, archived = archived), review)

    fun multipleChoice(
        id: String,
        review: ReviewState? = null,
        correct: Set<Int> = setOf(0),
        archived: Boolean = false,
    ) = StudyItem(
        Card(CardId(id), MultipleChoice("Frage $id", listOf("A", "B", "C"), correct), Provenance.AUTHOR, archived = archived),
        review,
    )
}
