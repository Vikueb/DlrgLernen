package de.vikueb.dlrglernen.domain.fsrs

import java.time.Duration

/**
 * Scheduler settings. Defaults mirror py-fsrs: retention 0.9, learning steps 1m/10m, relearning step 10m,
 * maximum interval 36500 days.
 */
data class FsrsConfig(
    val parameters: FsrsParameters = FsrsParameters.DEFAULT,
    val desiredRetention: Double = 0.9,
    val learningSteps: List<Duration> = listOf(Duration.ofMinutes(1), Duration.ofMinutes(10)),
    val relearningSteps: List<Duration> = listOf(Duration.ofMinutes(10)),
    val maximumIntervalDays: Int = 36500,
) {
    init {
        require(desiredRetention > 0.0 && desiredRetention < 1.0) { "desired retention must be in (0, 1)" }
        require(maximumIntervalDays >= 1) { "maximum interval must be at least 1 day" }
        require((learningSteps + relearningSteps).all { it > Duration.ZERO }) { "steps must be positive" }
    }
}
