package de.vikueb.dlrglernen.domain.session

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class LocalDaysTest {
    private val berlin = ZoneId.of("Europe/Berlin")

    @Test
    fun daysStartAtLocalMidnight() {
        val now = Instant.parse("2026-12-19T23:30:00Z") // 00:30 on 20 December in Berlin
        assertThat(startOfDay(now, berlin)).isEqualTo(Instant.parse("2026-12-19T23:00:00Z"))
        assertThat(startOfNextDay(now, berlin)).isEqualTo(Instant.parse("2026-12-20T23:00:00Z"))
    }

    @Test
    fun nextDayAfterTheSwitchToSummerTimeIsTwentyThreeHoursLater() {
        val now = Instant.parse("2026-03-29T10:00:00Z")
        assertThat(startOfDay(now, berlin)).isEqualTo(Instant.parse("2026-03-28T23:00:00Z"))
        assertThat(startOfNextDay(now, berlin)).isEqualTo(Instant.parse("2026-03-29T22:00:00Z"))
    }
}
