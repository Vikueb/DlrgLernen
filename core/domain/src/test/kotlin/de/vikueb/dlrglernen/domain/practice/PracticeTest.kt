package de.vikueb.dlrglernen.domain.practice

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ReviewState.Phase
import de.vikueb.dlrglernen.domain.session.StudyItems.multipleChoice
import de.vikueb.dlrglernen.domain.session.StudyItems.questionAnswer
import de.vikueb.dlrglernen.domain.session.StudyItems.state
import org.junit.Assert.assertThrows
import org.junit.Test

class PracticeTest {
    @Test
    fun ordersRelearningThenLapsedThenSeenByDueThenNewInDeckOrder() {
        val newA = questionAnswer("newA")
        val seenLate = questionAnswer("seenLate", state(dueInMinutes = 5000))
        val lapsedLate = multipleChoice("lapsedLate", state(dueInMinutes = 3000, lapses = 2))
        val seenEarly = questionAnswer("seenEarly", state(dueInMinutes = -100))
        val relearning = questionAnswer("relearning", state(dueInMinutes = 10, Phase.RELEARNING, lapses = 1))
        val lapsedEarly = questionAnswer("lapsedEarly", state(dueInMinutes = 2000, lapses = 1))
        val newB = questionAnswer("newB")
        val archived = questionAnswer("archived", state(dueInMinutes = -1000, Phase.RELEARNING, lapses = 3), archived = true)

        val order = practiceOrder(listOf(newA, seenLate, lapsedLate, seenEarly, relearning, lapsedEarly, newB, archived))

        assertThat(order.map { it.card.id.value })
            .containsExactly("relearning", "lapsedEarly", "lapsedLate", "seenEarly", "seenLate", "newA", "newB")
            .inOrder()
    }

    @Test
    fun aRoundHoldsAtMostTheBatchSize() {
        val session = PracticeSession.start(ids(25), roundSize = 20)
        assertThat(session.roundSize).isEqualTo(20)
        assertThat(session.current).isEqualTo(CardId("c1"))
        assertThat(session.position).isEqualTo(1)
        assertThat(session.hasMoreRounds).isTrue()
    }

    @Test
    fun aMissedCardComesBackOnceThreeCardsLater() {
        var session = PracticeSession.start(ids(6), roundSize = 6)
        session = session.answer(knew = false)
        assertThat(order(session)).containsExactly("c2", "c3", "c4", "c1", "c5", "c6").inOrder()
        assertThat(session.roundSize).isEqualTo(7)

        repeat(3) { session = session.answer(knew = true) }
        assertThat(session.current).isEqualTo(CardId("c1"))
        assertThat(session.isRetry).isTrue()
        session = session.answer(knew = false)
        assertThat(order(session)).containsExactly("c5", "c6").inOrder()
    }

    @Test
    fun aMissedCardNearTheEndComesBackLast() {
        var session = PracticeSession.start(ids(2), roundSize = 2)
        session = session.answer(knew = true).answer(knew = false)
        assertThat(order(session)).containsExactly("c2")
        assertThat(session.isRoundOver).isFalse()
    }

    @Test
    fun countsKnownCardsOnTheFirstTry() {
        var session = PracticeSession.start(ids(3), roundSize = 3)
        session =
            session
                .answer(knew = false)
                .answer(knew = true)
                .answer(knew = true)
                .answer(knew = true)
        assertThat(session.isRoundOver).isTrue()
        assertThat(session.current).isNull()
        assertThat(session.knownFirstTry).isEqualTo(2)
        assertThat(session.firstTries).isEqualTo(3)
    }

    @Test
    fun theNextRoundTakesTheFollowingCards() {
        var session = PracticeSession.start(ids(5), roundSize = 3)
        repeat(3) { session = session.answer(knew = true) }
        session = session.nextRound()
        assertThat(order(session)).containsExactly("c4", "c5").inOrder()
        assertThat(session.knownFirstTry).isEqualTo(0)
        assertThat(session.position).isEqualTo(1)
        assertThat(session.hasMoreRounds).isFalse()
    }

    @Test
    fun rejectsAnInvalidRoundSizeAndAnsweringAfterTheRound() {
        assertThrows(IllegalArgumentException::class.java) { PracticeSession.start(ids(3), roundSize = 0) }
        val over = PracticeSession.start(ids(1)).answer(knew = true)
        assertThrows(IllegalStateException::class.java) { over.answer(knew = true) }
    }

    @Test
    fun anEmptyPracticeIsOverAtOnce() {
        val session = PracticeSession.start(emptyList())
        assertThat(session.isRoundOver).isTrue()
        assertThat(session.hasMoreRounds).isFalse()
    }

    private fun ids(count: Int) = (1..count).map { CardId("c$it") }

    private fun order(session: PracticeSession) = session.queue.map { it.cardId.value }
}
