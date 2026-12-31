package de.vikueb.dlrglernen.domain.session

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.Rating
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class AnswerRatingTest {
    private val clock = SettableClock()
    private val timer = AnswerTimer(clock)

    @Test
    fun aMissedCardIsAlwaysAgain() {
        assertThat(answerRating(knew = false, Duration.ZERO)).isEqualTo(Rating.AGAIN)
        assertThat(answerRating(knew = false, Duration.ofMinutes(5))).isEqualTo(Rating.AGAIN)
    }

    @Test
    fun aKnownCardIsGoodAndFromFortySecondsOnHard() {
        assertThat(answerRating(knew = true, Duration.ZERO)).isEqualTo(Rating.GOOD)
        assertThat(answerRating(knew = true, Duration.ofMillis(39_999))).isEqualTo(Rating.GOOD)
        assertThat(answerRating(knew = true, Duration.ofSeconds(40))).isEqualTo(Rating.HARD)
    }

    @Test
    fun theTimerRunsOnlyWhileTheQuestionIsVisible() {
        timer.start()
        clock.pass(5)
        assertThat(timer.elapsed()).isEqualTo(Duration.ZERO)

        timer.resume()
        clock.pass(10)
        timer.pause()
        clock.pass(600)
        timer.resume()
        clock.pass(3)

        assertThat(timer.elapsed()).isEqualTo(Duration.ofSeconds(13))
    }

    @Test
    fun aNewQuestionStartsAtZeroAndKeepsRunning() {
        timer.resume()
        clock.pass(50)
        timer.start()
        assertThat(timer.elapsed()).isEqualTo(Duration.ZERO)
        clock.pass(2)
        assertThat(timer.elapsed()).isEqualTo(Duration.ofSeconds(2))
    }

    @Test
    fun repeatedResumeAndPauseCountNothingTwice() {
        timer.resume()
        clock.pass(2)
        timer.resume()
        clock.pass(2)
        timer.pause()
        timer.pause()
        assertThat(timer.elapsed()).isEqualTo(Duration.ofSeconds(4))
    }

    private class SettableClock : Clock() {
        private var now = Instant.EPOCH

        fun pass(seconds: Long) {
            now += Duration.ofSeconds(seconds)
        }

        override fun instant() = now

        override fun getZone(): ZoneId = ZoneOffset.UTC

        override fun withZone(zone: ZoneId?) = this
    }
}
