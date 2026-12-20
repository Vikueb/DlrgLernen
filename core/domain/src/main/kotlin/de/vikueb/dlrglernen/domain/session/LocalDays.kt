package de.vikueb.dlrglernen.domain.session

import java.time.Instant
import java.time.ZoneId

/** Local midnight at the start of [now]'s day in [zone]. */
fun startOfDay(
    now: Instant,
    zone: ZoneId,
): Instant =
    now
        .atZone(zone)
        .toLocalDate()
        .atStartOfDay(zone)
        .toInstant()

/** Local midnight at the start of the day after [now]'s day in [zone]; daily limits reset then. */
fun startOfNextDay(
    now: Instant,
    zone: ZoneId,
): Instant =
    now
        .atZone(zone)
        .toLocalDate()
        .plusDays(1)
        .atStartOfDay(zone)
        .toInstant()
