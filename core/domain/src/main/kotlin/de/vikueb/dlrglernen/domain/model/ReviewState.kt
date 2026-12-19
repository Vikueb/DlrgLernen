package de.vikueb.dlrglernen.domain.model

import java.time.Instant

/**
 * Scheduling state of one card. [stability] (days) and [difficulty] (1–10) are FSRS memory variables and
 * meaningless while [phase] is [Phase.NEW]. [step] is the current (re)learning step, 0 otherwise.
 */
data class ReviewState(
    val phase: Phase,
    val stability: Double,
    val difficulty: Double,
    val due: Instant,
    val lastReview: Instant?,
    val reps: Int,
    val lapses: Int,
    val step: Int,
) {
    enum class Phase { NEW, LEARNING, REVIEW, RELEARNING }

    companion object {
        /** A card that has never been reviewed; new cards are always available. */
        val NEW = ReviewState(Phase.NEW, 0.0, 0.0, Instant.EPOCH, null, 0, 0, 0)
    }
}
