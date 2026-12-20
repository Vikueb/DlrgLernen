package de.vikueb.dlrglernen.ui.browser

import de.vikueb.dlrglernen.domain.browse.CardFilter
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.ReviewState
import de.vikueb.dlrglernen.domain.session.StudyItem
import de.vikueb.dlrglernen.ui.format.Interval
import java.time.Duration
import java.time.Instant
import kotlin.time.toKotlinDuration

sealed interface CardBrowserUiState {
    data object Loading : CardBrowserUiState

    data object NotFound : CardBrowserUiState

    data object LoadFailed : CardBrowserUiState

    /**
     * [filter] is what [cards] match: the chips and the settled search text (the typed text is the view model's
     * `query`).
     * [tags] are all tags of the deck, [totalCards] counts its active cards.
     */
    data class Content(
        val deckTitle: String,
        val tags: List<String>,
        val filter: CardFilter,
        val cards: List<CardRow>,
        val totalCards: Int,
    ) : CardBrowserUiState
}

/** A card as listed: its question, type, learning status, the most severe content flag and whether it has a chat. */
data class CardRow(
    val id: CardId,
    val question: String,
    val multipleChoice: Boolean,
    val status: CardStatus,
    val flag: ContentFlag.Severity?,
    val hasChat: Boolean = false,
) {
    companion object {
        fun of(
            item: StudyItem,
            now: Instant,
            hasChat: Boolean = false,
        ) = CardRow(
            id = item.card.id,
            question = item.card.question,
            multipleChoice = item.card.content is MultipleChoice,
            status = CardStatus.of(item.review, now),
            flag = item.card.contentFlags.maxOfOrNull { it.severity },
            hasChat = hasChat,
        )
    }
}

sealed interface CardStatus {
    data object New : CardStatus

    data object Due : CardStatus

    data class Scheduled(
        val interval: Interval,
    ) : CardStatus

    companion object {
        fun of(
            review: ReviewState?,
            now: Instant,
        ): CardStatus =
            when {
                review == null -> New
                review.due <= now -> Due
                else -> Scheduled(Interval.of(Duration.between(now, review.due).toKotlinDuration()))
            }
    }
}
