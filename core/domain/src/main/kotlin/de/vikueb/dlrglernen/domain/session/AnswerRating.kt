package de.vikueb.dlrglernen.domain.session

import de.vikueb.dlrglernen.domain.model.Rating
import java.time.Clock
import java.time.Duration
import java.time.Instant

/** From this thinking time on, a known card counts as recalled with effort. */
private val SLOW_ANSWER = Duration.ofSeconds(40)

/**
 * The FSRS rating of a card the learner [knew] or not. A missed card is always [Rating.AGAIN]: for FSRS,
 * [Rating.HARD] means recalled with effort. [Rating.EASY] is never given, because a quick answer may just as well
 * mean a short question.
 */
fun answerRating(
    knew: Boolean,
    thinkingTime: Duration,
): Rating =
    when {
        !knew -> Rating.AGAIN
        thinkingTime >= SLOW_ANSWER -> Rating.HARD
        else -> Rating.GOOD
    }

/** Measures the thinking time on a question, only while it is visible (between [resume] and [pause]). */
class AnswerTimer(
    private val clock: Clock,
) {
    private var counted = Duration.ZERO
    private var visibleSince: Instant? = null

    /** A new question: starts at zero, running if visible. */
    fun start() {
        counted = Duration.ZERO
        visibleSince = visibleSince?.let { clock.instant() }
    }

    fun resume() {
        if (visibleSince == null) visibleSince = clock.instant()
    }

    fun pause() {
        counted = elapsed()
        visibleSince = null
    }

    fun elapsed(): Duration = counted + (visibleSince?.let { Duration.between(it, clock.instant()) } ?: Duration.ZERO)
}
