package de.vikueb.dlrglernen.domain.session

import de.vikueb.dlrglernen.domain.model.ReviewState
import de.vikueb.dlrglernen.domain.model.ReviewState.Phase
import java.time.Duration
import java.time.Instant

/** How far ahead (re)learning step cards may be shown early, so short steps don't end a session. */
val DEFAULT_LEARN_AHEAD: Duration = Duration.ofMinutes(20)

/**
 * Selects what to study at [now]; archived cards are skipped.
 * - Review cards due at [now] are capped by the daily review limit minus [studiedToday].
 * - (Re)learning step cards due within [learnAhead] are always included (exempt from the cap).
 * - Due cards are ordered by due time (ties keep step cards first, then input order); new cards keep input
 *   (deck) order and are capped by the daily new-card limit minus [studiedToday].
 */
fun planStudySession(
    items: List<StudyItem>,
    now: Instant,
    limits: DailyLimits = DailyLimits(),
    studiedToday: DailyCounts = DailyCounts(),
    learnAhead: Duration = DEFAULT_LEARN_AHEAD,
): StudySession =
    plan(items.filterNot { it.card.archived }, StudyItem::review, now, limits, studiedToday, learnAhead).let {
        StudySession(it.due, it.new, it.nextDue)
    }

/** How many cards a deck offers to study at a point in time. */
data class StudyCounts(
    val due: Int,
    val new: Int,
    val nextDue: Instant?,
)

/**
 * The counts [planStudySession] would yield for active cards with these [states] (null for new cards), without
 * needing the cards themselves.
 */
fun countStudyCards(
    states: List<ReviewState?>,
    now: Instant,
    limits: DailyLimits = DailyLimits(),
    studiedToday: DailyCounts = DailyCounts(),
    learnAhead: Duration = DEFAULT_LEARN_AHEAD,
): StudyCounts = plan(states, { it }, now, limits, studiedToday, learnAhead).let { StudyCounts(it.due.size, it.new.size, it.nextDue) }

private class Plan<T>(
    val due: List<T>,
    val new: List<T>,
    val nextDue: Instant?,
)

private fun <T> plan(
    items: List<T>,
    reviewOf: (T) -> ReviewState?,
    now: Instant,
    limits: DailyLimits,
    studiedToday: DailyCounts,
    learnAhead: Duration,
): Plan<T> {
    fun T.state() = checkNotNull(reviewOf(this))
    val (newCards, seen) = items.partition { reviewOf(it) == null }
    val (stepCards, reviewCards) = seen.partition { it.state().phase != Phase.REVIEW }
    val (dueSteps, laterSteps) = stepCards.partition { it.state().due <= now + learnAhead }
    val (dueReviews, laterReviews) = reviewCards.partition { it.state().due <= now }
    val cappedReviews = dueReviews.sortedBy { it.state().due }.take(remaining(limits.reviews, studiedToday.reviews))
    return Plan(
        due = (dueSteps + cappedReviews).sortedBy { it.state().due },
        new = newCards.take(remaining(limits.newCards, studiedToday.newCards)),
        nextDue = (laterSteps + laterReviews).minOfOrNull { it.state().due },
    )
}

private fun remaining(
    limit: Int,
    used: Int,
) = (limit - used).coerceAtLeast(0)
