package de.vikueb.dlrglernen.domain.stats

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.Rating
import de.vikueb.dlrglernen.domain.model.ReviewLog
import de.vikueb.dlrglernen.domain.model.ReviewState
import de.vikueb.dlrglernen.domain.model.ReviewState.Phase
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class SummarizeStatsTest {
    private val berlin = ZoneId.of("Europe/Berlin")
    private val now = at("2026-12-20T15:00")
    private val today = LocalDate.parse("2026-12-20")

    private fun at(local: String): Instant = LocalDateTime.parse(local).atZone(berlin).toInstant()

    private fun log(
        local: String,
        rating: Rating = Rating.GOOD,
        previousPhase: Phase? = Phase.REVIEW,
    ) = ReviewLog(rating, at(local), previousPhase, null, null)

    private fun due(local: String) = ReviewState(Phase.REVIEW, 3.0, 5.0, at(local), at("2026-12-01T10:00"), 1, 0, 0)

    private fun summarize(
        logs: List<ReviewLog> = emptyList(),
        schedules: List<ReviewState> = emptyList(),
        at: Instant = now,
        studyDays: Set<LocalDate> = logs.map { it.reviewedAt.atZone(berlin).toLocalDate() }.toSet(),
    ) = summarizeStats(logs, schedules, studyDays, at, berlin)

    @Test
    fun countsTodaysReviewsNewCardsAndRecall() {
        val logs =
            listOf(
                log("2026-12-19T20:00", Rating.AGAIN),
                log("2026-12-20T08:00", previousPhase = null),
                log("2026-12-20T08:01", previousPhase = null),
                log("2026-12-20T09:00", Rating.AGAIN),
                log("2026-12-20T10:00", Rating.HARD),
                log("2026-12-20T11:00", Rating.EASY),
            )

        val stats = summarize(logs)

        assertThat(stats.reviewedToday).isEqualTo(5)
        assertThat(stats.newToday).isEqualTo(2)
        assertThat(stats.knownPercentToday).isEqualTo(80)
    }

    @Test
    fun withoutReviewsTodayThereIsNoRecallValue() {
        val stats = summarize(listOf(log("2026-12-19T20:00")))

        assertThat(stats.reviewedToday).isEqualTo(0)
        assertThat(stats.knownPercentToday).isNull()
    }

    @Test
    fun recallIsRounded() {
        val logs = listOf(log("2026-12-20T08:00", Rating.AGAIN), log("2026-12-20T08:01"), log("2026-12-20T08:02"))

        assertThat(summarize(logs).knownPercentToday).isEqualTo(67)
    }

    @Test
    fun streakWithoutReviewTodayEndsYesterday() {
        val stats = summarize(listOf(log("2026-12-18T10:00"), log("2026-12-19T22:00")))

        assertThat(stats.streakDays).isEqualTo(2)
        assertThat(stats.studiedToday).isFalse()
    }

    @Test
    fun streakIncludesTodayAndStopsAtAGap() {
        val logs = listOf(log("2026-12-17T10:00"), log("2026-12-19T10:00"), log("2026-12-20T10:00"), log("2026-12-20T11:00"))

        val stats = summarize(logs)

        assertThat(stats.streakDays).isEqualTo(2)
        assertThat(stats.studiedToday).isTrue()
    }

    @Test
    fun streakIsZeroWhenNeitherTodayNorYesterdayWasStudied() {
        assertThat(summarize(listOf(log("2026-12-18T10:00"))).streakDays).isEqualTo(0)
        assertThat(summarize().streakDays).isEqualTo(0)
    }

    @Test
    fun streakReachesBeyondTheHistoryWindow() {
        val logs =
            (0L until HISTORY_DAYS).map {
                log("2026-12-20T10:00").let { l ->
                    l.copy(
                        reviewedAt =
                            l.reviewedAt.minusSeconds(it * 86_400),
                    )
                }
            }
        val studyDays = (0L until 40L).map { today.minusDays(it) }.toSet()

        assertThat(summarize(logs, studyDays = studyDays).streakDays).isEqualTo(40)
    }

    @Test
    fun daysChangeAtLocalMidnight() {
        val justAfterMidnight = at("2026-12-20T00:30")
        val logs = listOf(log("2026-12-19T23:59"), log("2026-12-20T00:05"))

        val stats = summarize(logs, at = justAfterMidnight)

        assertThat(stats.reviewedToday).isEqualTo(1)
        assertThat(stats.history.takeLast(2)).containsExactly(DayCount(today.minusDays(1), 1), DayCount(today, 1)).inOrder()
    }

    @Test
    fun historyCoversThirtyDaysEndingToday() {
        val logs =
            listOf(
                log("2026-11-20T12:00"), // 30 days ago: outside the window
                log("2026-11-21T00:00"),
                log("2026-12-20T08:00"),
                log("2026-12-20T09:00"),
            )

        val history = summarize(logs).history

        assertThat(history).hasSize(30)
        assertThat(history.first()).isEqualTo(DayCount(LocalDate.parse("2026-11-21"), 1))
        assertThat(history.last()).isEqualTo(DayCount(today, 2))
        assertThat(history.sumOf { it.count }).isEqualTo(3)
    }

    @Test
    fun windowStartsAtLocalMidnightTwentyNineDaysAgo() {
        assertThat(statsSince(now, berlin)).isEqualTo(at("2026-11-21T00:00"))
    }

    @Test
    fun daylightSavingTimeKeepsCalendarDays() {
        // Summer time starts on 29 March 2026 at 02:00: that day has 23 hours.
        val springNow = at("2026-03-29T23:30")
        val logs = listOf(log("2026-03-28T23:30"), log("2026-03-29T00:30"), log("2026-03-29T23:00"))

        val stats = summarize(logs, at = springNow)

        assertThat(stats.reviewedToday).isEqualTo(2)
        assertThat(stats.streakDays).isEqualTo(2)
        assertThat(
            stats.history
                .map { it.date }
                .zipWithNext()
                .all { (a, b) -> b == a.plusDays(1) },
        ).isTrue()
        assertThat(stats.history.last().date).isEqualTo(LocalDate.parse("2026-03-29"))
        assertThat(statsSince(springNow, berlin)).isEqualTo(at("2026-02-28T00:00"))
    }

    @Test
    fun daylightSavingTimeEndKeepsTheLongDayTogether() {
        // Winter time starts on 25 October 2026 at 03:00: that day has 25 hours.
        val autumnNow = at("2026-10-25T23:30")
        val logs = listOf(log("2026-10-25T00:10"), log("2026-10-25T23:50"))

        assertThat(summarize(logs, at = autumnNow).reviewedToday).isEqualTo(2)
    }

    @Test
    fun forecastCoversSevenDaysAndCountsOverdueCardsToday() {
        val schedules =
            listOf(
                due("2026-12-01T10:00"), // overdue
                due("2026-12-20T23:59"),
                due("2026-12-21T00:00"),
                due("2026-12-26T23:59"),
                due("2026-12-27T00:00"), // beyond the week
            )

        val forecast = summarize(schedules = schedules).forecast

        assertThat(forecast.map { it.date }).containsExactlyElementsIn((0L..6L).map { today.plusDays(it) }).inOrder()
        assertThat(forecast.map { it.count }).containsExactly(2, 1, 0, 0, 0, 0, 1).inOrder()
    }

    @Test
    fun emptyWithoutReviewsAndScheduledCards() {
        assertThat(summarize().isEmpty).isTrue()
        assertThat(summarize(schedules = listOf(due("2027-06-01T10:00"))).isEmpty).isFalse()
        assertThat(summarize(listOf(log("2026-11-30T10:00"))).isEmpty).isFalse()
    }
}
