package de.vikueb.dlrglernen.ui.format

import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.DurationUnit

/** A time span rounded to the unit a learner reads it in; rendered short (buttons) or spelled out (TalkBack). */
sealed interface Interval {
    data object LessThanMinute : Interval

    data class Minutes(
        val count: Int,
    ) : Interval

    data class Hours(
        val count: Int,
    ) : Interval

    data class Days(
        val count: Int,
    ) : Interval

    data class Months(
        val count: Int,
    ) : Interval

    /** Years in tenths, shown with one decimal place. */
    data class Years(
        val tenths: Long,
    ) : Interval {
        /** German decimal comma, ",0" dropped. */
        val text: String get() = if (tenths % 10 == 0L) "${tenths / 10}" else "${tenths / 10},${tenths % 10}"

        val isOne: Boolean get() = tenths == 10L
    }

    companion object {
        private const val MINUTES_PER_HOUR = 60
        private const val HOURS_PER_DAY = 24
        private const val DAYS_PER_MONTH = 30.0
        private const val DAYS_PER_YEAR = 365.0
        private const val TENTHS = 10

        /** Classified after rounding, so 59.5 minutes are "1 Std.", not "60 min". */
        fun of(duration: Duration): Interval {
            val minutes = duration.toDouble(DurationUnit.MINUTES).roundToInt()
            val hours = duration.toDouble(DurationUnit.HOURS).roundToInt()
            val days = duration.toDouble(DurationUnit.DAYS)
            return when {
                duration < 1.minutes -> LessThanMinute
                minutes < MINUTES_PER_HOUR -> Minutes(minutes)
                hours < HOURS_PER_DAY -> Hours(hours)
                days.roundToInt() < DAYS_PER_MONTH -> Days(days.roundToInt())
                days < DAYS_PER_YEAR -> Months((days / DAYS_PER_MONTH).roundToInt())
                else -> Years((days / DAYS_PER_YEAR * TENTHS).roundToLong())
            }
        }
    }
}
