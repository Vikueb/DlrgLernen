package de.vikueb.dlrglernen.time

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.time.Duration.Companion.minutes

class ClockTickerTest {
    private var now = Instant.parse("2026-12-20T09:00:00Z")
    private val clock =
        object : Clock() {
            override fun getZone() = ZoneOffset.UTC

            override fun withZone(zone: java.time.ZoneId?) = this

            override fun instant() = now
        }

    @Test
    fun emitsTheTimeNowEveryPeriodAndOnEveryRefresh() =
        runTest {
            val refreshes = MutableSharedFlow<Unit>()
            ClockTicker(clock, period = 1.minutes).ticks(refreshes).test {
                assertThat(awaitItem()).isEqualTo(now)

                now = now.plusSeconds(10)
                refreshes.emit(Unit)
                assertThat(awaitItem()).isEqualTo(now)

                now = now.plusSeconds(60)
                assertThat(awaitItem()).isEqualTo(now)
                cancelAndIgnoreRemainingEvents()
            }
        }
}
