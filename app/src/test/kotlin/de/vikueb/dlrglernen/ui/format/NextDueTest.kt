package de.vikueb.dlrglernen.ui.format

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

class NextDueTest {
    private val berlin = ZoneId.of("Europe/Berlin")

    // 10:00 local time
    private val now = Instant.parse("2026-12-20T09:00:00Z")

    private fun nextDue(after: Duration) = NextDue.of(now + after, now, berlin)

    @Test
    fun noneWithoutAScheduledCard() {
        assertThat(NextDue.of(null, now, berlin)).isEqualTo(NextDue.None)
    }

    @Test
    fun minutesWithinTheHourRoundedAndAtLeastOne() {
        assertThat(nextDue(Duration.ofMinutes(45))).isEqualTo(NextDue.InMinutes(45))
        assertThat(nextDue(Duration.ofSeconds(10))).isEqualTo(NextDue.InMinutes(1))
        assertThat(nextDue(Duration.ofMinutes(-3))).isEqualTo(NextDue.InMinutes(1))
    }

    @Test
    fun hoursLaterTheSameDay() {
        assertThat(nextDue(Duration.ofMinutes(150))).isEqualTo(NextDue.InHours(3))
        assertThat(nextDue(Duration.ofHours(13).plusMinutes(59))).isEqualTo(NextDue.InHours(14))
    }

    @Test
    fun tomorrowForTheNextCalendarDayEvenWithinTwentyFourHours() {
        assertThat(nextDue(Duration.ofHours(14).plusMinutes(1))).isEqualTo(NextDue.Tomorrow)
        assertThat(nextDue(Duration.ofHours(37))).isEqualTo(NextDue.Tomorrow)
    }

    @Test
    fun calendarDaysAfterTomorrow() {
        assertThat(nextDue(Duration.ofHours(38))).isEqualTo(NextDue.InDays(2))
        assertThat(nextDue(Duration.ofDays(10))).isEqualTo(NextDue.InDays(10))
    }
}
