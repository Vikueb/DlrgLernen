package de.vikueb.dlrglernen.domain.model

import java.time.Instant

/**
 * Scheduling state of a card that has been reviewed at least once (a new card has no state).
 * [stability] (days) and [difficulty] (1–10) are the FSRS memory variables; [step] is the current
 * (re)learning step and 0 in [Phase.REVIEW].
 */
data class ReviewState(
    val phase: Phase,
    val stability: Double,
    val difficulty: Double,
    val due: Instant,
    val lastReview: Instant,
    val reps: Int,
    val lapses: Int,
    val step: Int,
) {
    enum class Phase { LEARNING, REVIEW, RELEARNING }
}

/** One review, kept for statistics and streaks. [previousPhase] is null when the card was new. */
data class ReviewLog(
    val rating: Rating,
    val reviewedAt: Instant,
    val previousPhase: ReviewState.Phase?,
    val previousDue: Instant?,
    val elapsedDays: Long?,
)
