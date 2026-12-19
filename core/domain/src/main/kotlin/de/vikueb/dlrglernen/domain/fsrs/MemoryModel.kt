package de.vikueb.dlrglernen.domain.fsrs

import de.vikueb.dlrglernen.domain.model.Rating
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

/** The FSRS-6 formulas (stability, difficulty, retrievability, interval) as in py-fsrs `Scheduler`. */
internal class MemoryModel(
    private val config: FsrsConfig,
) {
    private val w = config.parameters
    private val decay = -w[20]
    private val factor = 0.9.pow(1 / decay) - 1

    fun initialStability(rating: Rating) = clampStability(w[rating.grade - 1])

    fun initialDifficulty(rating: Rating) = clampDifficulty(rawInitialDifficulty(rating))

    fun nextDifficulty(
        difficulty: Double,
        rating: Rating,
    ): Double {
        val delta = -w[6] * (rating.grade - 3)
        val damped = difficulty + (10.0 - difficulty) * delta / 9.0
        return clampDifficulty(w[7] * rawInitialDifficulty(Rating.EASY) + (1 - w[7]) * damped)
    }

    fun shortTermStability(
        stability: Double,
        rating: Rating,
    ): Double {
        val increase = exp(w[17] * (rating.grade - 3 + w[18])) * stability.pow(-w[19])
        return clampStability(stability * if (rating == Rating.AGAIN) increase else max(increase, 1.0))
    }

    fun nextStability(
        difficulty: Double,
        stability: Double,
        retrievability: Double,
        rating: Rating,
    ) = clampStability(
        if (rating == Rating.AGAIN) {
            forgetStability(difficulty, stability, retrievability)
        } else {
            recallStability(difficulty, stability, retrievability, rating)
        },
    )

    fun retrievability(
        stability: Double,
        elapsedDays: Long,
    ) = (1 + factor * max(elapsedDays, 0) / stability).pow(decay)

    /** Whole days until the next review, rounded half-to-even like Python's `round`. */
    fun intervalDays(stability: Double): Long {
        val days = Math.rint(stability / factor * (config.desiredRetention.pow(1 / decay) - 1)).roundToLong()
        return days.coerceIn(1L, config.maximumIntervalDays.toLong())
    }

    private fun rawInitialDifficulty(rating: Rating) = w[4] - exp(w[5] * (rating.grade - 1)) + 1

    private fun forgetStability(
        difficulty: Double,
        stability: Double,
        retrievability: Double,
    ): Double {
        val longTerm = w[11] * difficulty.pow(-w[12]) * ((stability + 1).pow(w[13]) - 1) * exp((1 - retrievability) * w[14])
        val shortTerm = stability / exp(w[17] * w[18])
        return min(longTerm, shortTerm)
    }

    private fun recallStability(
        difficulty: Double,
        stability: Double,
        retrievability: Double,
        rating: Rating,
    ): Double {
        val hardPenalty = if (rating == Rating.HARD) w[15] else 1.0
        val easyBonus = if (rating == Rating.EASY) w[16] else 1.0
        val growth = exp(w[8]) * (11 - difficulty) * stability.pow(-w[9]) * (exp((1 - retrievability) * w[10]) - 1)
        return stability * (1 + growth * hardPenalty * easyBonus)
    }

    private fun clampStability(stability: Double) = max(stability, MIN_STABILITY)

    private fun clampDifficulty(difficulty: Double) = difficulty.coerceIn(MIN_DIFFICULTY, MAX_DIFFICULTY)

    private companion object {
        const val MIN_STABILITY = 0.001
        const val MIN_DIFFICULTY = 1.0
        const val MAX_DIFFICULTY = 10.0
    }
}
