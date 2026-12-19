package de.vikueb.dlrglernen.domain.session

import java.time.Instant

/**
 * Selects what to study at [now]. Archived cards are skipped. Due cards are ordered by due time (ties keep input
 * order), new cards keep input (deck) order. Each group is capped by its daily limit minus [studiedToday].
 */
fun planStudySession(
    items: List<StudyItem>,
    now: Instant,
    limits: DailyCounts = DailyCounts(),
    studiedToday: DailyCounts = DailyCounts(newCards = 0, reviews = 0),
): StudySession {
    val (newCards, seen) = items.filterNot { it.card.archived }.partition { it.review == null }
    return StudySession(
        reviews =
            seen
                .filter { it.dueAt() <= now }
                .sortedBy { it.dueAt() }
                .take(remaining(limits.reviews, studiedToday.reviews)),
        newCards = newCards.take(remaining(limits.newCards, studiedToday.newCards)),
    )
}

private fun remaining(
    limit: Int,
    used: Int,
) = (limit - used).coerceAtLeast(0)

private fun StudyItem.dueAt() = checkNotNull(review).due
