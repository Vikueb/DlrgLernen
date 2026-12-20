package de.vikueb.dlrglernen.domain.session

import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.ReviewState
import java.time.Instant

/** A card together with its scheduling state; [review] is null for a new card. */
data class StudyItem(
    val card: Card,
    val review: ReviewState?,
)

/** How many new cards and reviews (cards in [ReviewState.Phase.REVIEW]) may be studied per day. */
data class DailyLimits(
    val newCards: Int = 20,
    val reviews: Int = 200,
) {
    init {
        require(newCards >= 0 && reviews >= 0) { "daily limits must not be negative" }
    }
}

/** How many new cards and reviews were already studied today. */
data class DailyCounts(
    val newCards: Int = 0,
    val reviews: Int = 0,
) {
    init {
        require(newCards >= 0 && reviews >= 0) { "daily counts must not be negative" }
    }
}

/**
 * Cards to study now: [due] cards (reviews and (re)learning steps) first, then [newCards].
 * [nextDue] is the earliest time a further card becomes due, or null if none is scheduled.
 */
data class StudySession(
    val due: List<StudyItem>,
    val newCards: List<StudyItem>,
    val nextDue: Instant?,
) {
    val items: List<StudyItem> get() = due + newCards

    /**
     * The card to show at [now]: cards already due first, then new cards; step cards learned ahead come last, so
     * a card just failed does not reappear before the remaining cards.
     */
    fun next(now: Instant): StudyItem? =
        due.firstOrNull { checkNotNull(it.review).due <= now } ?: newCards.firstOrNull() ?: due.firstOrNull()
}
