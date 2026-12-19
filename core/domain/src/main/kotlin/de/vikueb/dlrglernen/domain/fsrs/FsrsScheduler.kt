package de.vikueb.dlrglernen.domain.fsrs

import de.vikueb.dlrglernen.domain.model.Rating
import de.vikueb.dlrglernen.domain.model.ReviewState
import de.vikueb.dlrglernen.domain.model.ReviewState.Phase
import java.time.Duration
import java.time.Instant

/**
 * FSRS-6 scheduler following the reference implementation py-fsrs, including learning and relearning steps.
 * Deliberate difference: no interval fuzzing, so scheduling is fully deterministic. Time is always passed in.
 */
class FsrsScheduler(
    private val config: FsrsConfig = FsrsConfig(),
) {
    private val model = MemoryModel(config)

    fun review(
        state: ReviewState,
        rating: Rating,
        now: Instant,
    ): ReviewState {
        val reviewed = updateMemory(state, rating, now)
        val next =
            when (state.phase) {
                Phase.NEW -> {
                    stepped(config.learningSteps, 0, rating, Phase.LEARNING, reviewed.stability)
                }

                Phase.LEARNING -> {
                    stepped(config.learningSteps, state.step, rating, Phase.LEARNING, reviewed.stability)
                }

                Phase.RELEARNING -> {
                    stepped(config.relearningSteps, state.step, rating, Phase.RELEARNING, reviewed.stability)
                }

                Phase.REVIEW -> {
                    if (rating == Rating.AGAIN && config.relearningSteps.isNotEmpty()) {
                        Schedule(Phase.RELEARNING, 0, config.relearningSteps.first())
                    } else {
                        graduate(reviewed.stability)
                    }
                }
            }
        return reviewed.copy(
            phase = next.phase,
            step = next.step,
            due = now + next.interval,
            lastReview = now,
            reps = state.reps + 1,
            lapses = state.lapses + if (state.phase == Phase.REVIEW && rating == Rating.AGAIN) 1 else 0,
        )
    }

    /** Predicted probability of recalling the card at [now]; 0 for cards never reviewed. */
    fun retrievability(
        state: ReviewState,
        now: Instant,
    ): Double = state.lastReview?.let { model.retrievability(state.stability, elapsedDays(it, now)) } ?: 0.0

    private fun updateMemory(
        state: ReviewState,
        rating: Rating,
        now: Instant,
    ): ReviewState {
        val lastReview = state.lastReview
        if (state.phase == Phase.NEW || lastReview == null) {
            return state.copy(stability = model.initialStability(rating), difficulty = model.initialDifficulty(rating))
        }
        val elapsed = elapsedDays(lastReview, now)
        val stability =
            if (elapsed < 1) {
                model.shortTermStability(state.stability, rating)
            } else {
                val retrievability = model.retrievability(state.stability, elapsed)
                model.nextStability(state.difficulty, state.stability, retrievability, rating)
            }
        return state.copy(stability = stability, difficulty = model.nextDifficulty(state.difficulty, rating))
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
