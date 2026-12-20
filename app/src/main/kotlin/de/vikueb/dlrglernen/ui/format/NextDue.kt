package de.vikueb.dlrglernen.ui.format

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/** When the next card of a deck or session becomes due, relative to now in calendar terms. */
sealed interface NextDue {
    data object None : NextDue

    data class InMinutes(
        val count: Int,
    ) : NextDue

    data class InHours(
        val count: Int,
    ) : NextDue

    data object Tomorrow : NextDue

    data class InDays(
        val count: Int,
    ) : NextDue

    companion object {
        private const val SECONDS_PER_MINUTE = 60.0
        private const val SECONDS_PER_HOUR = 3600.0

        fun of(
            nextDue: Instant?,
            now: Instant,
            zone: ZoneId,
        ): NextDue {
            if (nextDue == null) return None
            val until = Duration.between(now, nextDue)
            val days = ChronoUnit.DAYS.between(now.atZone(zone).toLocalDate(), nextDue.atZone(zone).toLocalDate())
            return when {
                until < Duration.ofHours(1) -> InMinutes((until.seconds / SECONDS_PER_MINUTE).roundToInt().coerceAtLeast(1))
                days <= 0 -> InHours((until.seconds / SECONDS_PER_HOUR).roundToInt())
                days == 1L -> Tomorrow
                else -> InDays(days.toInt())
            }
        }
    }
}
