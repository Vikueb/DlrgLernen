package de.vikueb.dlrglernen.ui.format

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.ui.format.Interval.Days
import de.vikueb.dlrglernen.ui.format.Interval.Hours
import de.vikueb.dlrglernen.ui.format.Interval.LessThanMinute
import de.vikueb.dlrglernen.ui.format.Interval.Minutes
import de.vikueb.dlrglernen.ui.format.Interval.Months
import de.vikueb.dlrglernen.ui.format.Interval.Years
import org.junit.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class IntervalTest {
    @Test
    fun classifiesByTheSpecifiedBoundaries() {
        val cases =
            mapOf<Duration, Interval>(
                Duration.ZERO to LessThanMinute,
                59.seconds to LessThanMinute,
                1.minutes to Minutes(1),
                (10.minutes + 29.seconds) to Minutes(10),
                (59.minutes + 29.seconds) to Minutes(59),
                // Classified after rounding: never "60 min" or "24 Std.".
                (59.minutes + 30.seconds) to Hours(1),
                1.hours to Hours(1),
                (23.hours + 29.minutes) to Hours(23),
                (23.hours + 30.minutes) to Days(1),
                1.days to Days(1),
                (2.days + 13.hours) to Days(3),
                29.days to Days(29),
                (29.days + 12.hours) to Months(1),
                30.days to Months(1),
                75.days to Months(3),
                364.days to Months(12),
                365.days to Years(10),
                548.days to Years(15),
                (3650 + 20).days to Years(101),
            )
        cases.forEach { (duration, expected) -> assertThat(Interval.of(duration)).isEqualTo(expected) }
    }

    @Test
    fun negativeDurationsCountAsLessThanAMinute() {
        assertThat(Interval.of((-5).minutes)).isEqualTo(LessThanMinute)
    }

    @Test
    fun yearsAreFormattedWithAGermanDecimalCommaWithoutATrailingZero() {
        assertThat(Years(10).text).isEqualTo("1")
        assertThat(Years(15).text).isEqualTo("1,5")
        assertThat(Years(101).text).isEqualTo("10,1")
        assertThat(Years(10).isOne).isTrue()
        assertThat(Years(15).isOne).isFalse()
    }
}
