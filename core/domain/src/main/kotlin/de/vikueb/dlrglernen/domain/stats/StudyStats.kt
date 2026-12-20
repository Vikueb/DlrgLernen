package de.vikueb.dlrglernen.domain.stats

import de.vikueb.dlrglernen.domain.model.Rating
import de.vikueb.dlrglernen.domain.model.ReviewLog
import de.vikueb.dlrglernen.domain.model.ReviewState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/** Days of review history the statistics show, today included. */
const val HISTORY_DAYS = 30

/** Days of the due forecast, today included. */
const val FORECAST_DAYS = 7

private const val PERCENT = 100.0

/** A number per calendar day. */
data class DayCount(
    val date: LocalDate,
    val count: Int,
)

/**
 * The learner's statistics on one day. [knownPercentToday] is the share of today's reviews not rated AGAIN (null
 * without reviews today). [streakDays] counts consecutive days with reviews ending today, or yesterday if
 * [studiedToday] is false. [history] holds the last [HISTORY_DAYS] days oldest first, [forecast] the next
 * [FORECAST_DAYS] days starting today (overdue cards count today).
 */
data class StudyStats(
    val reviewedToday: Int,
    val newToday: Int,
    val knownPercentToday: Int?,
    val streakDays: Int,
    val studiedToday: Boolean,
    val history: List<DayCount>,
    val forecast: List<DayCount>,
    val scheduledCards: Int,
) {
    /** Nothing reviewed in the history window and no card scheduled. */
    val isEmpty: Boolean get() = scheduledCards == 0 && history.all { it.count == 0 }
}

/** Local midnight at the start of the history window: the earliest review [summarizeStats] needs. */
fun statsSince(
    now: Instant,
    zone: ZoneId,
): Instant =
    now
        .atZone(zone)
        .toLocalDate()
        .minusDays(HISTORY_DAYS - 1L)
        .atStartOfDay(zone)
        .toInstant()

/**
 * Summarizes [logs] (at least since [statsSince]) and the [schedules] of the reviewed cards at [now]. The streak
 * comes from [studyDays], the days with reviews over the whole history, so it can be longer than the window. Days
 * are calendar days in [zone], so they change at local midnight and keep together over daylight saving changes.
 */
fun summarizeStats(
    logs: List<ReviewLog>,
    schedules: Collection<ReviewState>,
    studyDays: Set<LocalDate>,
    now: Instant,
    zone: ZoneId,
): StudyStats {
    val today = now.atZone(zone).toLocalDate()
    val logsByDay = logs.groupBy { it.reviewedAt.atZone(zone).toLocalDate() }
    val todays = logsByDay[today].orEmpty()
    val studiedToday = todays.isNotEmpty()
    val dueDays = schedules.map { maxOf(it.due.atZone(zone).toLocalDate(), today) }.groupingBy { it }.eachCount()
    return StudyStats(
        reviewedToday = todays.size,
        newToday = todays.count { it.previousPhase == null },
        knownPercentToday =
            if (studiedToday) (todays.count { it.rating != Rating.AGAIN } * PERCENT / todays.size).roundToInt() else null,
        streakDays =
            generateSequence(if (studiedToday) today else today.minusDays(1)) { it.minusDays(1) }
                .takeWhile { it in studyDays }
                .count(),
        studiedToday = studiedToday,
        history = (HISTORY_DAYS - 1L downTo 0L).map { today.minusDays(it) }.map { DayCount(it, logsByDay[it].orEmpty().size) },
        forecast = (0L until FORECAST_DAYS).map { today.plusDays(it) }.map { DayCount(it, dueDays[it] ?: 0) },
        scheduledCards = schedules.size,
    )
}
