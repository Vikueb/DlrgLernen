package de.vikueb.dlrglernen.domain.session

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.domain.model.ReviewState
import de.vikueb.dlrglernen.domain.model.ReviewState.Phase
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Duration
import java.time.Instant

class StudySessionPlannerTest {
    private val now: Instant = Instant.parse("2026-06-01T08:00:00Z")

    @Test
    fun selectsDueReviewsOrderedByDueThenNewCardsInDeckOrder() {
        val newA = item("newA")
        val dueLater = item("dueLater", due(hoursAgo = 1))
        val notDue = item("notDue", due(hoursAgo = -1))
        val newB = item("newB")
        val dueEarlier = item("dueEarlier", due(hoursAgo = 30, phase = Phase.LEARNING))

        val session = planStudySession(listOf(newA, dueLater, notDue, newB, dueEarlier), now)

        assertThat(session.reviews).containsExactly(dueEarlier, dueLater).inOrder()
        assertThat(session.newCards).containsExactly(newA, newB).inOrder()
        assertThat(session.items).containsExactly(dueEarlier, dueLater, newA, newB).inOrder()
    }

    @Test
    fun cardsDueExactlyNowAreIncludedAndTiesKeepInputOrder() {
        val first = item("first", due(hoursAgo = 0))
        val second = item("second", due(hoursAgo = 0))
        assertThat(planStudySession(listOf(first, second), now).reviews).containsExactly(first, second).inOrder()
    }

    @Test
    fun excludesArchivedCards() {
        val archivedNew = item("a").let { it.copy(card = it.card.copy(archived = true)) }
        val archivedDue = item("b", due(hoursAgo = 2)).let { it.copy(card = it.card.copy(archived = true)) }
        assertThat(planStudySession(listOf(archivedNew, archivedDue), now).items).isEmpty()
    }

    @Test
    fun appliesDailyLimitsMinusWhatWasAlreadyStudiedToday() {
        val news = (1..5).map { item("n$it") }
        val dues = (1..5).map { item("d$it", due(hoursAgo = it.toLong())) }

        val session =
            planStudySession(
                items = news + dues,
                now = now,
                limits = DailyCounts(newCards = 3, reviews = 4),
                studiedToday = DailyCounts(newCards = 1, reviews = 1),
            )

        assertThat(session.newCards).containsExactlyElementsIn(news.take(2)).inOrder()
        assertThat(session.reviews).containsExactlyElementsIn(dues.reversed().take(3)).inOrder()
    }

    @Test
    fun exhaustedLimitsYieldEmptySession() {
        val session =
            planStudySession(
                items = listOf(item("n"), item("d", due(hoursAgo = 1))),
                now = now,
                limits = DailyCounts(newCards = 1, reviews = 1),
                studiedToday = DailyCounts(newCards = 2, reviews = 5),
            )
        assertThat(session.items).isEmpty()
    }

    @Test
    fun dailyCountsMustNotBeNegative() {
        assertThrows(IllegalArgumentException::class.java) { DailyCounts(newCards = -1) }
        assertThrows(IllegalArgumentException::class.java) { DailyCounts(reviews = -1) }
    }

    private fun due(
        hoursAgo: Long,
        phase: Phase = Phase.REVIEW,
    ) = ReviewState.NEW.copy(phase = phase, stability = 1.0, difficulty = 5.0, due = now - Duration.ofHours(hoursAgo), reps = 1)

    private fun item(
        id: String,
        review: ReviewState = ReviewState.NEW,
    ) = StudyItem(Card(CardId(id), DeckId("d"), QuestionAnswer("Frage $id", "Antwort")), review)
}
