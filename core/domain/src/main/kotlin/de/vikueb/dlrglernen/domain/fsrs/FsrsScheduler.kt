package de.vikueb.dlrglernen.domain.fsrs

import de.vikueb.dlrglernen.domain.model.Rating
import de.vikueb.dlrglernen.domain.model.ReviewLog
import de.vikueb.dlrglernen.domain.model.ReviewState
import de.vikueb.dlrglernen.domain.model.ReviewState.Phase
import java.time.Duration
import java.time.Instant

/** The state after a review plus the log entry describing it. */
data class ReviewResult(
    val state: ReviewState,
    val log: ReviewLog,
)

/**
 * FSRS-6 scheduler following the reference implementation py-fsrs, including learning and relearning steps.
 * Deliberate difference: no interval fuzzing, so scheduling is fully deterministic. Time is always passed in.
 */
class FsrsScheduler(
    private val config: FsrsConfig = FsrsConfig(),
) {
    private val model = MemoryModel(config)

    /** Reviews a card; [state] is null for a new card. */
    fun review(
        state: ReviewState?,
        rating: Rating,
        now: Instant,
    ): ReviewResult {
        val elapsed = state?.let { elapsedDays(it.lastReview, now) }
        val (stability, difficulty) = nextMemory(state, elapsed, rating)
        val next =
            when (state?.phase) {
                null -> {
                    stepped(config.learningSteps, 0, rating, Phase.LEARNING, stability)
                }

                Phase.LEARNING -> {
                    stepped(config.learningSteps, state.step, rating, Phase.LEARNING, stability)
                }

                Phase.RELEARNING -> {
                    stepped(config.relearningSteps, state.step, rating, Phase.RELEARNING, stability)
                }

                Phase.REVIEW -> {
                    if (rating == Rating.AGAIN && config.relearningSteps.isNotEmpty()) {
                        Schedule(Phase.RELEARNING, 0, config.relearningSteps.first())
                    } else {
                        graduate(stability)
                    }
                }
            }
        val lapse = state?.phase == Phase.REVIEW && rating == Rating.AGAIN
        return ReviewResult(
            state =
                ReviewState(
                    phase = next.phase,
                    stability = stability,
                    difficulty = difficulty,
                    due = now + next.interval,
                    lastReview = now,
                    reps = (state?.reps ?: 0) + 1,
                    lapses = (state?.lapses ?: 0) + if (lapse) 1 else 0,
                    step = next.step,
                ),
            log = ReviewLog(rating, now, state?.phase, state?.due, elapsed),
        )
    }

    /** Predicted probability of recalling the card at [now]. */
    fun retrievability(
        state: ReviewState,
        now: Instant,
    ): Double = model.retrievability(state.stability, elapsedDays(state.lastReview, now))

    private fun nextMemory(
        state: ReviewState?,
        elapsed: Long?,
        rating: Rating,
    ): Pair<Double, Double> {
        if (state == null || elapsed == null) return model.initialStability(rating) to model.initialDifficulty(rating)
        val stability =
            if (elapsed < 1) {
                model.shortTermStability(state.stability, rating)
            } else {
                model.nextStability(state.difficulty, state.stability, model.retrievability(state.stability, elapsed), rating)
            }
        return stability to model.nextDifficulty(state.difficulty, rating)
    }

    private fun stepped(
        steps: List<Duration>,
        step: Int,
        rating: Rating,
        phase: Phase,
        stability: Double,
    ): Schedule =
        when {
            steps.isEmpty() || (step >= steps.size && rating != Rating.AGAIN) -> graduate(stability)
            rating == Rating.AGAIN -> Schedule(phase, 0, steps.first())
            rating == Rating.HARD -> Schedule(phase, step, hardStep(steps, step))
            rating == Rating.GOOD && step + 1 < steps.size -> Schedule(phase, step + 1, steps[step + 1])
            else -> graduate(stability)
        }

    private fun hardStep(
        steps: List<Duration>,
        step: Int,
    ): Duration =
        when {
            step > 0 -> steps[step]
            steps.size == 1 -> steps[0] + steps[0].dividedBy(2)
            else -> (steps[0] + steps[1]).dividedBy(2)
        }

    private fun graduate(stability: Double) = Schedule(Phase.REVIEW, 0, Duration.ofDays(model.intervalDays(stability)))

    private fun elapsedDays(
        from: Instant,
        to: Instant,
    ) = Math.floorDiv(Duration.between(from, to).seconds, SECONDS_PER_DAY)

    private data class Schedule(
        val phase: Phase,
        val step: Int,
        val interval: Duration,
    )

    private companion object {
        const val SECONDS_PER_DAY = 86_400L
    }
}
