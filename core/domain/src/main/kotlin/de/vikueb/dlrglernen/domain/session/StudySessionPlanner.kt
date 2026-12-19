package de.vikueb.dlrglernen.domain.session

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
): StudySession {
    val (newCards, seen) = items.filterNot { it.card.archived }.partition { it.review == null }
    val (stepCards, reviewCards) = seen.partition { it.state.phase != Phase.REVIEW }
    val (dueSteps, laterSteps) = stepCards.partition { it.state.due <= now + learnAhead }
    val (dueReviews, laterReviews) = reviewCards.partition { it.state.due <= now }
    return StudySession(
        due =
            (
                dueSteps +
                    dueReviews.sortedBy { it.state.due }.take(
                        remaining(limits.reviews, studiedToday.reviews),
                    )
            ).sortedBy { it.state.due },
        newCards = newCards.take(remaining(limits.newCards, studiedToday.newCards)),
        nextDue = (laterSteps + laterReviews).minOfOrNull { it.state.due },
    )
}

private val StudyItem.state get() = checkNotNull(review)

private fun remaining(
    limit: Int,
    used: Int,
) = (limit - used).coerceAtLeast(0)
