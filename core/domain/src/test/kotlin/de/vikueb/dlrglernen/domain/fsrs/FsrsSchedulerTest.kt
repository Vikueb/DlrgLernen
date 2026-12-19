package de.vikueb.dlrglernen.domain.fsrs

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.Rating
import de.vikueb.dlrglernen.domain.model.Rating.AGAIN
import de.vikueb.dlrglernen.domain.model.Rating.EASY
import de.vikueb.dlrglernen.domain.model.Rating.GOOD
import de.vikueb.dlrglernen.domain.model.Rating.HARD
import de.vikueb.dlrglernen.domain.model.ReviewLog
import de.vikueb.dlrglernen.domain.model.ReviewState
import de.vikueb.dlrglernen.domain.model.ReviewState.Phase
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Duration
import java.time.Instant

/**
 * Reference values were produced with py-fsrs (official FSRS-6 implementation,
 * https://github.com/open-spaced-repetition/py-fsrs, commit cb8b14e5, 2026-11-29) using
 * `Scheduler(enable_fuzzing=False)` with default parameters, learning steps (1m, 10m) and relearning step (10m)
 * unless stated otherwise. Each review happens exactly at the previous due time unless stated otherwise.
 */
class FsrsSchedulerTest {
    private val scheduler = FsrsScheduler()
    private val t0: Instant = Instant.parse("2026-01-01T00:00:00Z")

    @Test
    fun firstReviewOfNewCardMatchesReference() {
        assertState(first(AGAIN), Phase.LEARNING, 0, 0.212, 6.4133, "2026-01-01T00:01:00Z")
        assertState(first(HARD), Phase.LEARNING, 0, 1.2931, 5.112170705601056, "2026-01-01T00:05:30Z")
        assertState(first(GOOD), Phase.LEARNING, 1, 2.3065, 2.118103970459016, "2026-01-01T00:10:00Z")
        assertState(first(EASY), Phase.REVIEW, 0, 8.2956, 1.0, "2026-01-09T00:00:00Z")
    }

    @Test
    fun reviewSequenceWithLapseMatchesReference() {
        val states = replayAtDue(scheduler, GOOD, GOOD, GOOD, GOOD, AGAIN, GOOD, HARD, EASY)

        assertState(states[1], Phase.REVIEW, 0, 2.3065, 2.111214235785395, "2026-01-03T00:10:00Z")
        assertState(states[2], Phase.REVIEW, 0, 10.971048263078135, 2.1043313908464483, "2026-01-14T00:10:00Z")
        assertState(states[3], Phase.REVIEW, 0, 46.316858440073425, 2.0974554287524403, "2026-03-01T00:10:00Z")
        assertState(states[4], Phase.RELEARNING, 0, 2.9338452901880046, 7.387715706030851, "2026-03-01T00:20:00Z")
        assertState(states[5], Phase.REVIEW, 0, 2.9338452901880046, 7.375556359621658, "2026-03-04T00:20:00Z")
        assertState(states[6], Phase.REVIEW, 0, 5.85981081282548, 8.243000381740053, "2026-03-10T00:20:00Z")
        assertState(states[7], Phase.REVIEW, 0, 18.20855057710452, 7.641121354796629, "2026-03-28T00:20:00Z")
        assertThat(states.last().reps).isEqualTo(8)
        assertThat(states.last().lapses).isEqualTo(1)
    }

    @Test
    fun lateReviewsAndRelearningMatchReference() {
        var state = first(EASY)
        state = scheduler.review(state, GOOD, state.due + Duration.ofDays(3)).state
        assertState(state, Phase.REVIEW, 0, 46.47643995833903, 1.0, "2026-02-27T00:00:00Z")
        state = scheduler.review(state, AGAIN, state.due + Duration.ofDays(1)).state
        assertState(state, Phase.RELEARNING, 0, 3.0809284231857794, 7.0269895692968385, "2026-02-28T00:10:00Z")
        state = scheduler.review(state, AGAIN, state.due).state
        assertState(state, Phase.RELEARNING, 0, 1.0157901562233207, 9.008020057195637, "2026-02-28T00:20:00Z")
        state = scheduler.review(state, HARD, state.due).state
        assertState(state, Phase.RELEARNING, 0, 1.0157901562233207, 9.326705856997966, "2026-02-28T00:35:00Z")
        state = scheduler.review(state, GOOD, state.due).state
        assertState(state, Phase.REVIEW, 0, 1.0662117160804812, 9.312607520437806, "2026-03-01T00:35:00Z")
        assertThat(state.lapses).isEqualTo(1)
    }

    @Test
    fun multipleRelearningStepsMatchReference() {
        val steps = FsrsScheduler(FsrsConfig(relearningSteps = listOf(Duration.ofMinutes(10), Duration.ofHours(1))))
        val states = replayAtDue(steps, EASY, AGAIN, GOOD, GOOD)
        assertState(states[1], Phase.RELEARNING, 0, 1.3886324609821161, 7.0269895692968385, "2026-01-09T00:10:00Z")
        assertState(states[2], Phase.RELEARNING, 1, 1.427881680763876, 7.0151909490243805, "2026-01-09T01:10:00Z")
        assertState(states[3], Phase.REVIEW, 0, 1.4655499580652358, 7.003404127372194, "2026-01-10T01:10:00Z")
    }

    @Test
    fun sameDayReviewOfReviewCardUsesShortTermStabilityLikeReference() {
        val state = scheduler.review(first(EASY), GOOD, t0 + Duration.ofHours(2)).state
        assertState(state, Phase.REVIEW, 0, 8.2956, 1.0, "2026-01-09T02:00:00Z")
    }

    @Test
    fun againOnStepBeyondConfiguredStepsRestartsLearningLikeReference() {
        val beyond = first(GOOD).copy(step = 5)
        val state = scheduler.review(beyond, AGAIN, t0 + Duration.ofMinutes(10)).state
        assertState(state, Phase.LEARNING, 0, 0.7750839828558984, 7.394502741279718, "2026-01-01T00:11:00Z")
    }

    @Test
    fun cardOnStepBeyondConfiguredStepsGraduatesOnPass() {
        val beyond = first(GOOD).copy(step = 5)
        assertThat(scheduler.review(beyond, HARD, beyond.due).state.phase).isEqualTo(Phase.REVIEW)
    }

    @Test
    fun intervalsRoundHalfToEvenLikePython() {
        // With retention 0.9 the interval equals the stability; py-fsrs gives 2 days for 2.5 and 4 days for 3.5.
        assertThat(graduateWithInitialGoodStability(2.5).due).isEqualTo(Instant.parse("2026-01-03T00:00:00Z"))
        assertThat(graduateWithInitialGoodStability(3.5).due).isEqualTo(Instant.parse("2026-01-05T00:00:00Z"))
    }

    @Test
    fun desiredRetentionAndMaximumIntervalShapeIntervals() {
        val lowRetention = FsrsScheduler(FsrsConfig(desiredRetention = 0.8))
        val low = replayAtDue(lowRetention, EASY, EASY)
        assertThat(low[0].due).isEqualTo(Instant.parse("2026-01-29T00:00:00Z"))
        assertState(low[1], Phase.REVIEW, 0, 131.9638459821354, 1.0, "2027-04-12T00:00:00Z")

        val capped = FsrsScheduler(FsrsConfig(desiredRetention = 0.8, maximumIntervalDays = 5))
        val cappedStates = replayAtDue(capped, EASY, EASY)
        assertThat(cappedStates[0].due).isEqualTo(Instant.parse("2026-01-06T00:00:00Z"))
        assertState(cappedStates[1], Phase.REVIEW, 0, 48.44676834337701, 1.0, "2026-01-11T00:00:00Z")
    }

    @Test
    fun retrievabilityMatchesReference() {
        val state = replayAtDue(scheduler, GOOD, GOOD, GOOD, GOOD, AGAIN, GOOD, HARD, EASY).last()
        assertThat(scheduler.retrievability(state, state.lastReview + Duration.ofDays(10))).isWithin(TOLERANCE).of(0.9357373464295587)
    }

    @Test
    fun reviewReturnsLogForStatistics() {
        val firstResult = scheduler.review(null, GOOD, t0)
        assertThat(firstResult.log).isEqualTo(ReviewLog(GOOD, t0, previousPhase = null, previousDue = null, elapsedDays = null))

        val later = t0 + Duration.ofDays(3)
        val second = scheduler.review(firstResult.state, HARD, later)
        assertThat(second.log).isEqualTo(ReviewLog(HARD, later, Phase.LEARNING, firstResult.state.due, elapsedDays = 3))
    }

    @Test
    fun withoutStepsCardsGraduateImmediately() {
        val noSteps = FsrsScheduler(FsrsConfig(learningSteps = emptyList(), relearningSteps = emptyList()))
        val learned = noSteps.review(null, AGAIN, t0).state
        assertThat(learned.phase).isEqualTo(Phase.REVIEW)
        assertThat(noSteps.review(learned, AGAIN, learned.due).state.phase).isEqualTo(Phase.REVIEW)
    }

    @Test
    fun hardOnFirstOfSingleStepWaitsOneAndAHalfSteps() {
        val singleStep = FsrsScheduler(FsrsConfig(learningSteps = listOf(Duration.ofMinutes(10))))
        assertThat(singleStep.review(null, HARD, t0).state.due).isEqualTo(t0 + Duration.ofMinutes(15))
    }

    @Test
    fun hardOnLaterStepRepeatsThatStep() {
        val steps = FsrsScheduler(FsrsConfig(learningSteps = listOf(1L, 10L, 60L).map(Duration::ofMinutes)))
        val second = steps.review(null, GOOD, t0).state
        assertThat(steps.review(second, HARD, second.due).state.due).isEqualTo(second.due + Duration.ofMinutes(10))
    }

    @Test
    fun configRejectsInvalidValues() {
        assertThrows(IllegalArgumentException::class.java) { FsrsConfig(desiredRetention = 1.0) }
        assertThrows(IllegalArgumentException::class.java) { FsrsConfig(desiredRetention = 0.0) }
        assertThrows(IllegalArgumentException::class.java) { FsrsConfig(maximumIntervalDays = 0) }
        assertThrows(IllegalArgumentException::class.java) { FsrsConfig(learningSteps = listOf(Duration.ZERO)) }
    }

    @Test
    fun parametersAreCheckedAgainstPyFsrsBounds() {
        assertThrows(IllegalArgumentException::class.java) { FsrsParameters(listOf(1.0)) }
        val defaults = FsrsParameters.DEFAULT.weights
        assertThrows(IllegalArgumentException::class.java) {
            FsrsParameters(
                defaults.withIndex().map {
                    if (it.index ==
                        4
                    ) {
                        0.5
                    } else {
                        it.value
                    }
                },
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            FsrsParameters(
                defaults.withIndex().map {
                    if (it.index ==
                        20
                    ) {
                        0.9
                    } else {
                        it.value
                    }
                },
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            FsrsParameters(
                defaults.withIndex().map {
                    if (it.index ==
                        0
                    ) {
                        Double.NaN
                    } else {
                        it.value
                    }
                },
            )
        }
    }

    @Test
    fun ratingsHaveFsrsGrades() {
        assertThat(Rating.entries.map { it.grade }).containsExactly(1, 2, 3, 4).inOrder()
    }

    private fun first(rating: Rating) = scheduler.review(null, rating, t0).state

    private fun graduateWithInitialGoodStability(stability: Double): ReviewState {
        val weights =
            FsrsParameters.DEFAULT.weights
                .toMutableList()
                .apply { set(2, stability) }
        return FsrsScheduler(FsrsConfig(FsrsParameters(weights), learningSteps = emptyList())).review(null, GOOD, t0).state
    }

    private fun replayAtDue(
        scheduler: FsrsScheduler,
        vararg ratings: Rating,
    ): List<ReviewState> {
        val first = scheduler.review(null, ratings.first(), t0).state
        return ratings.drop(1).runningFold(first) { state, rating -> scheduler.review(state, rating, state.due).state }
    }

    private fun assertState(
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
