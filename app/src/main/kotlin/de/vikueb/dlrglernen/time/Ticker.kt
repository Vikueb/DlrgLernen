package de.vikueb.dlrglernen.time

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import java.time.Clock
import java.time.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** The current time for screens that count "due now" and "today": periodically and whenever [ticks]' refreshes emit. */
fun interface Ticker {
    fun ticks(refreshes: Flow<Unit>): Flow<Instant>
}

/** Ticks right away, then every [period] (once a minute: the deck list shows minutes at most) and on refresh. */
class ClockTicker(
    private val clock: Clock,
    private val period: Duration = 1.minutes,
) : Ticker {
    override fun ticks(refreshes: Flow<Unit>): Flow<Instant> =
        merge(
            flow {
                while (true) {
                    emit(Unit)
                    delay(period)
                }
            },
            refreshes,
        ).map { clock.instant() }
}
