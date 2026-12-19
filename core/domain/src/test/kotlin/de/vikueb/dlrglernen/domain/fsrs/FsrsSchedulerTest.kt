package de.vikueb.dlrglernen.domain.fsrs

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.Rating
import de.vikueb.dlrglernen.domain.model.Rating.AGAIN
import de.vikueb.dlrglernen.domain.model.Rating.EASY
import de.vikueb.dlrglernen.domain.model.Rating.GOOD
import de.vikueb.dlrglernen.domain.model.Rating.HARD
import de.vikueb.dlrglernen.domain.model.ReviewState
import de.vikueb.dlrglernen.domain.model.ReviewState.Phase
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Duration
import java.time.Instant

/**
 * Reference values were produced with py-fsrs (official FSRS-6 implementation,
 * https://github.com/open-spaced-repetition/py-fsrs, commit cb8b14e5, 2026-11-29) using
 * `Scheduler(enable_fuzzing=False)` with default parameters, learning steps (1m, 10m) and relearning step (10m).
 * Each review happens exactly at the previous due time unless stated otherwise.
 */
class FsrsSchedulerTest {
    private val scheduler = FsrsScheduler()
    private val t0: Instant = Instant.parse("2026-01-01T00:00:00Z")

    @Test
    fun firstReviewOfNewCardMatchesReference() {
        assertReviewed(scheduler.review(ReviewState.NEW, AGAIN, t0), Phase.LEARNING, 0, 0.212, 6.4133, "2026-01-01T00:01:00Z")
        assertReviewed(scheduler.review(ReviewState.NEW, HARD, t0), Phase.LEARNING, 0, 1.2931, 5.112170705601056, "2026-01-01T00:05:30Z")
        assertReviewed(scheduler.review(ReviewState.NEW, GOOD, t0), Phase.LEARNING, 1, 2.3065, 2.118103970459016, "2026-01-01T00:10:00Z")
        assertReviewed(scheduler.review(ReviewState.NEW, EASY, t0), Phase.REVIEW, 0, 8.2956, 1.0, "2026-01-09T00:00:00Z")
    }

    @Test
    fun reviewSequenceWithLapseMatchesReference() {
        val states = replayAtDue(GOOD, GOOD, GOOD, GOOD, AGAIN, GOOD, HARD, EASY)

        assertReviewed(states[1], Phase.REVIEW, 0, 2.3065, 2.111214235785395, "2026-01-03T00:10:00Z")
        assertReviewed(states[2], Phase.REVIEW, 0, 10.971048263078135, 2.1043313908464483, "2026-01-14T00:10:00Z")
        assertReviewed(states[3], Phase.REVIEW, 0, 46.316858440073425, 2.0974554287524403, "2026-03-01T00:10:00Z")
        assertReviewed(states[4], Phase.RELEARNING, 0, 2.9338452901880046, 7.387715706030851, "2026-03-01T00:20:00Z")
        assertReviewed(states[5], Phase.REVIEW, 0, 2.9338452901880046, 7.375556359621658, "2026-03-04T00:20:00Z")
        assertReviewed(states[6], Phase.REVIEW, 0, 5.85981081282548, 8.243000381740053, "2026-03-10T00:20:00Z")
        assertReviewed(states[7], Phase.REVIEW, 0, 18.20855057710452, 7.641121354796629, "2026-03-28T00:20:00Z")
        assertThat(states.last().reps).isEqualTo(8)
        assertThat(states.last().lapses).isEqualTo(1)
    }

    @Test
    fun lateReviewsAndRelearningMatchReference() {
        var state = scheduler.review(ReviewState.NEW, EASY, t0)
        state = scheduler.review(state, GOOD, state.due + Duration.ofDays(3))
        assertReviewed(state, Phase.REVIEW, 0, 46.47643995833903, 1.0, "2026-02-27T00:00:00Z")
        state = scheduler.review(state, AGAIN, state.due + Duration.ofDays(1))
        assertReviewed(state, Phase.RELEARNING, 0, 3.0809284231857794, 7.0269895692968385, "2026-02-28T00:10:00Z")
        state = scheduler.review(state, AGAIN, state.due)
        assertReviewed(state, Phase.RELEARNING, 0, 1.0157901562233207, 9.008020057195637, "2026-02-28T00:20:00Z")
        state = scheduler.review(state, HARD, state.due)
        assertReviewed(state, Phase.RELEARNING, 0, 1.0157901562233207, 9.326705856997966, "2026-02-28T00:35:00Z")
        state = scheduler.review(state, GOOD, state.due)
        assertReviewed(state, Phase.REVIEW, 0, 1.0662117160804812, 9.312607520437806, "2026-03-01T00:35:00Z")
        assertThat(state.lapses).isEqualTo(1)
    }

    @Test
    fun desiredRetentionAndMaximumIntervalShapeIntervals() {
        val lowRetention = FsrsScheduler(FsrsConfig(desiredRetention = 0.8))
        var state = lowRetention.review(ReviewState.NEW, EASY, t0)
        assertThat(state.due).isEqualTo(Instant.parse("2026-01-29T00:00:00Z"))
        state = lowRetention.review(state, EASY, state.due)
        assertReviewed(state, Phase.REVIEW, 0, 131.9638459821354, 1.0, "2027-04-12T00:00:00Z")

        val capped = FsrsScheduler(FsrsConfig(desiredRetention = 0.8, maximumIntervalDays = 5))
        state = capped.review(ReviewState.NEW, EASY, t0)
        assertThat(state.due).isEqualTo(Instant.parse("2026-01-06T00:00:00Z"))
        state = capped.review(state, EASY, state.due)
        assertReviewed(state, Phase.REVIEW, 0, 48.44676834337701, 1.0, "2026-01-11T00:00:00Z")
    }

    @Test
    fun retrievabilityMatchesReference() {
        val state = replayAtDue(GOOD, GOOD, GOOD, GOOD, AGAIN, GOOD, HARD, EASY).last()
        val lastReview = checkNotNull(state.lastReview)
        assertThat(scheduler.retrievability(state, lastReview + Duration.ofDays(10))).isWithin(TOLERANCE).of(0.9357373464295587)
        assertThat(scheduler.retrievability(ReviewState.NEW, t0)).isEqualTo(0.0)
    }

    @Test
    fun withoutStepsCardsGraduateImmediately() {
        val noSteps = FsrsScheduler(FsrsConfig(learningSteps = emptyList(), relearningSteps = emptyList()))
        val learned = noSteps.review(ReviewState.NEW, AGAIN, t0)
        assertThat(learned.phase).isEqualTo(Phase.REVIEW)
        assertThat(noSteps.review(learned, AGAIN, learned.due).phase).isEqualTo(Phase.REVIEW)
    }

    @Test
    fun hardOnFirstOfSingleStepWaitsOneAndAHalfSteps() {
        val singleStep = FsrsScheduler(FsrsConfig(learningSteps = listOf(Duration.ofMinutes(10))))
        assertThat(singleStep.review(ReviewState.NEW, HARD, t0).due).isEqualTo(t0 + Duration.ofMinutes(15))
    }

    @Test
    fun hardOnLaterStepRepeatsThatStep() {
        val steps = FsrsScheduler(FsrsConfig(learningSteps = listOf(1L, 10L, 60L).map(Duration::ofMinutes)))
        val second = steps.review(ReviewState.NEW, GOOD, t0)
        assertThat(steps.review(second, HARD, second.due).due).isEqualTo(second.due + Duration.ofMinutes(10))
    }

    @Test
    fun cardOnStepBeyondConfiguredStepsGraduates() {
        val state = scheduler.review(ReviewState.NEW, GOOD, t0).copy(step = 5)
        assertThat(scheduler.review(state, HARD, state.due).phase).isEqualTo(Phase.REVIEW)
    }

    @Test
    fun configRejectsInvalidValues() {
        assertThrows(IllegalArgumentException::class.java) { FsrsConfig(desiredRetention = 1.0) }
        assertThrows(IllegalArgumentException::class.java) { FsrsConfig(desiredRetention = 0.0) }
        assertThrows(IllegalArgumentException::class.java) { FsrsConfig(maximumIntervalDays = 0) }
        assertThrows(IllegalArgumentException::class.java) { FsrsConfig(learningSteps = listOf(Duration.ZERO)) }
        assertThrows(IllegalArgumentException::class.java) { FsrsParameters(listOf(1.0)) }
    }

    @Test
    fun ratingsHaveFsrsGrades() {
        assertThat(Rating.entries.map { it.grade }).containsExactly(1, 2, 3, 4).inOrder()
    }

    private fun replayAtDue(vararg ratings: Rating): List<ReviewState> =
        ratings.runningFold(ReviewState.NEW.copy(due = t0)) { state, rating -> scheduler.review(state, rating, state.due) }.drop(1)

    private fun assertReviewed(
        state: ReviewState,
        phase: Phase,
        step: Int,
        stability: Double,
        difficulty: Double,
        due: String,
    ) {
        assertThat(state.phase).isEqualTo(phase)
        assertThat(state.step).isEqualTo(step)
        assertThat(state.stability).isWithin(TOLERANCE).of(stability)
        assertThat(state.difficulty).isWithin(TOLERANCE).of(difficulty)
        assertThat(state.due).isEqualTo(Instant.parse(due))
    }

    private companion object {
        const val TOLERANCE = 1e-9
    }
}
