package de.vikueb.dlrglernen.domain.session

import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.ReviewState

/** A card together with its scheduling state; [review] is null for a new card. */
data class StudyItem(
    val card: Card,
    val review: ReviewState?,
)

/** Per-day card counts, used both for limits and for what was already studied today. */
data class DailyCounts(
    val newCards: Int = 20,
    val reviews: Int = 200,
) {
    init {
        require(newCards >= 0 && reviews >= 0) { "daily counts must not be negative" }
    }
}

/** Cards to study now: due reviews (including (re)learning steps) first, then new cards. */
data class StudySession(
    val reviews: List<StudyItem>,
    val newCards: List<StudyItem>,
) {
    val items: List<StudyItem> get() = reviews + newCards
}
