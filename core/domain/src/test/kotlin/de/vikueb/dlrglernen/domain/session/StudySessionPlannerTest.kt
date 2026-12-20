package de.vikueb.dlrglernen.domain.session

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.Provenance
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
    fun selectsDueCardsOrderedByDueThenNewCardsInDeckOrder() {
        val newA = item("newA")
        val dueLater = item("dueLater", due(minutesAgo = 60))
        val notDue = item("notDue", due(minutesAgo = -60))
        val newB = item("newB")
        val dueEarlier = item("dueEarlier", due(minutesAgo = 1800, phase = Phase.LEARNING))

        val session = planStudySession(listOf(newA, dueLater, notDue, newB, dueEarlier), now)

        assertThat(session.due).containsExactly(dueEarlier, dueLater).inOrder()
        assertThat(session.newCards).containsExactly(newA, newB).inOrder()
        assertThat(session.items).containsExactly(dueEarlier, dueLater, newA, newB).inOrder()
        assertThat(session.nextDue).isEqualTo(now + Duration.ofMinutes(60))
    }

    @Test
    fun cardsDueExactlyNowAreIncludedAndTiesKeepInputOrder() {
        val first = item("first", due(minutesAgo = 0))
        val second = item("second", due(minutesAgo = 0))
        assertThat(planStudySession(listOf(first, second), now).due).containsExactly(first, second).inOrder()
    }

    @Test
    fun excludesArchivedCards() {
        val archivedNew = item("a", archived = true)
        val archivedDue = item("b", due(minutesAgo = 120), archived = true)
        val archivedUpcoming = item("c", due(minutesAgo = -120), archived = true)
        val session = planStudySession(listOf(archivedNew, archivedDue, archivedUpcoming), now)
        assertThat(session.items).isEmpty()
        assertThat(session.nextDue).isNull()
    }

    @Test
    fun appliesDailyLimitsMinusWhatWasAlreadyStudiedToday() {
        val news = (1..5).map { item("n$it") }
        val dues = (1..5).map { item("d$it", due(minutesAgo = it * 60L)) }

        val session =
            planStudySession(
                items = news + dues,
                now = now,
                limits = DailyLimits(newCards = 3, reviews = 4),
                studiedToday = DailyCounts(newCards = 1, reviews = 1),
            )

        assertThat(session.newCards).containsExactlyElementsIn(news.take(2)).inOrder()
        assertThat(session.due).containsExactlyElementsIn(dues.reversed().take(3)).inOrder()
    }

    @Test
    fun learningAndRelearningCardsAreExemptFromTheReviewCap() {
        val learning = item("l", due(minutesAgo = 5, phase = Phase.LEARNING))
        val relearning = item("r", due(minutesAgo = 3, phase = Phase.RELEARNING))
        val review = item("v", due(minutesAgo = 10))

        val session =
            planStudySession(
                items = listOf(learning, relearning, review, item("n")),
                now = now,
                limits = DailyLimits(newCards = 1, reviews = 1),
                studiedToday = DailyCounts(newCards = 2, reviews = 5),
            )

        assertThat(session.due).containsExactly(learning, relearning).inOrder()
        assertThat(session.newCards).isEmpty()
    }

    @Test
    fun stepCardsAreLearnedAheadWithinTheWindowButReviewCardsAreNot() {
        val soon = item("soon", due(minutesAgo = -15, phase = Phase.LEARNING))
        val later = item("later", due(minutesAgo = -25, phase = Phase.RELEARNING))
        val reviewSoon = item("reviewSoon", due(minutesAgo = -5))

        val session = planStudySession(listOf(soon, later, reviewSoon), now)

        assertThat(session.due).containsExactly(soon)
        assertThat(session.nextDue).isEqualTo(now + Duration.ofMinutes(5))
        assertThat(planStudySession(listOf(soon), now, learnAhead = Duration.ZERO).due).isEmpty()
    }

    @Test
    fun nextShowsCardsDueNowThenNewCardsAndLearnsAheadOnlyWhenNothingElseIsLeft() {
        val ahead = item("ahead", due(minutesAgo = -5, phase = Phase.LEARNING))
        val dueNow = item("dueNow", due(minutesAgo = 0))
        val new = item("new")

        assertThat(planStudySession(listOf(ahead, dueNow, new), now).next(now)).isEqualTo(dueNow)
        assertThat(planStudySession(listOf(ahead, new), now).next(now)).isEqualTo(new)
        assertThat(planStudySession(listOf(ahead), now).next(now)).isEqualTo(ahead)
        assertThat(planStudySession(emptyList(), now).next(now)).isNull()
    }

    @Test
    fun newCardsLeftOverByTheDailyLimitAreDueTomorrow() {
        val tomorrow = now + Duration.ofHours(16)
        val news = (1..434).map { item("n$it") }
        val inEightDays = item("r", due(minutesAgo = -8 * 24 * 60L))

        val session = planStudySession(news + inEightDays, now, studiedToday = DailyCounts(newCards = 20), startOfNextDay = tomorrow)

        assertThat(session.items).isEmpty()
        assertThat(session.nextDue).isEqualTo(tomorrow)
        assertThat(
            countStudyCards(
                (news + inEightDays).map {
                    it.review
                },
                now,
                studiedToday = DailyCounts(newCards = 20),
                startOfNextDay = tomorrow,
            ).nextDue,
        ).isEqualTo(tomorrow)
    }

    @Test
    fun reviewsLeftOverByTheDailyLimitAreDueTomorrow() {
        val tomorrow = now + Duration.ofHours(16)
        val dues = (1..3).map { item("d$it", due(minutesAgo = it * 60L)) }

        val session = planStudySession(dues, now, DailyLimits(reviews = 2), DailyCounts(reviews = 1), startOfNextDay = tomorrow)

        assertThat(session.due).hasSize(1)
        assertThat(session.nextDue).isEqualTo(tomorrow)
    }

    @Test
    fun anEarlierCardStaysTheNextDueAndWithoutLeftoversTomorrowIsIgnored() {
        val tomorrow = now + Duration.ofHours(16)
        val stepDue = due(minutesAgo = -60, phase = Phase.LEARNING)
        val step = item("s", stepDue)
        val news = (1..3).map { item("n$it") }

        assertThat(planStudySession(news + step, now, DailyLimits(newCards = 1), startOfNextDay = tomorrow).nextDue)
            .isEqualTo(stepDue.due)
        assertThat(planStudySession(listOf(step), now, startOfNextDay = tomorrow).nextDue).isEqualTo(stepDue.due)
        assertThat(planStudySession(news, now, startOfNextDay = tomorrow).nextDue).isNull()
    }

    @Test
    fun limitsAndCountsMustNotBeNegative() {
        assertThat(DailyCounts()).isEqualTo(DailyCounts(newCards = 0, reviews = 0))
        assertThat(DailyLimits()).isEqualTo(DailyLimits(newCards = 20, reviews = 200))
        assertThrows(IllegalArgumentException::class.java) { DailyLimits(newCards = -1) }
        assertThrows(IllegalArgumentException::class.java) { DailyLimits(reviews = -1) }
        assertThrows(IllegalArgumentException::class.java) { DailyCounts(newCards = -1) }
        assertThrows(IllegalArgumentException::class.java) { DailyCounts(reviews = -1) }
    }

    private fun due(
        minutesAgo: Long,
        phase: Phase = Phase.REVIEW,
    ) = ReviewState(phase, 1.0, 5.0, now - Duration.ofMinutes(minutesAgo), now - Duration.ofDays(1), 1, 0, 0)

    private fun item(
        id: String,
        review: ReviewState? = null,
        archived: Boolean = false,
    ) = StudyItem(Card(CardId(id), QuestionAnswer("Frage $id", "Antwort"), Provenance.AUTHOR, archived = archived), review)
}
