package de.vikueb.dlrglernen.domain.practice

import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ReviewState.Phase
import de.vikueb.dlrglernen.domain.session.StudyItem

/**
 * The order of free practice („Trotzdem üben“), which never touches the schedule: cards in (re)learning steps
 * first, then cards with lapses, then the other seen cards, each by due time (earliest first); new cards last, in deck
 * order. Archived cards are left out.
 */
fun practiceOrder(items: List<StudyItem>): List<StudyItem> {
    val active = items.filterNot { it.card.archived }
    val (newCards, seen) = active.partition { it.review == null }
    val bySeenPriority =
        compareBy<StudyItem> {
            val review = checkNotNull(it.review)
            when {
                review.phase != Phase.REVIEW -> 0
                review.lapses > 0 -> 1
                else -> 2
            }
        }.thenBy { checkNotNull(it.review).due }
    return seen.sortedWith(bySeenPriority) + newCards
}

/** A card to show in a practice round; [retry] when it was missed earlier in the round. */
data class PracticeTurn(
    val cardId: CardId,
    val retry: Boolean = false,
)

/**
 * Free practice in rounds of [roundLimit] cards from [order]. A missed card comes back once, [RETRY_GAP] cards later
 * (or last); missing it again does not bring it back a second time, nor does missing the last card of the round (it
 * would follow at once). Nothing here is stored.
 */
data class PracticeSession(
    val order: List<CardId>,
    val roundLimit: Int,
    val nextRoundStart: Int,
    val queue: List<PracticeTurn>,
    val answered: Int = 0,
    val firstTries: Int = 0,
    val knownFirstTry: Int = 0,
) {
    init {
        require(roundLimit > 0) { "a practice round needs at least one card" }
    }

    val current: CardId? get() = queue.firstOrNull()?.cardId

    val isRetry: Boolean get() = queue.firstOrNull()?.retry ?: false

    val isRoundOver: Boolean get() = queue.isEmpty()

    /** 1-based position of the current card in the round. */
    val position: Int get() = answered + 1

    /** The cards of this round including repeats so far. */
    val roundSize: Int get() = answered + queue.size

    val hasMoreRounds: Boolean get() = nextRoundStart < order.size

    fun answer(knew: Boolean): PracticeSession {
        val turn = checkNotNull(queue.firstOrNull()) { "the practice round is over" }
        val rest = queue.drop(1)
        val requeued =
            if (knew || turn.retry || rest.isEmpty()) {
                rest
            } else {
                rest.toMutableList().apply { add(minOf(RETRY_GAP, size), PracticeTurn(turn.cardId, retry = true)) }
            }
        val firstTry = !turn.retry
        return copy(
            queue = requeued,
            answered = answered + 1,
            firstTries = firstTries + if (firstTry) 1 else 0,
            knownFirstTry = knownFirstTry + if (firstTry && knew) 1 else 0,
        )
    }

    /** Starts the next round with the following cards of [order]. */
    fun nextRound(): PracticeSession = start(order, roundLimit, nextRoundStart)

    companion object {
        const val ROUND_SIZE = 20
        const val RETRY_GAP = 3

        fun start(
            order: List<CardId>,
            roundSize: Int = ROUND_SIZE,
            from: Int = 0,
        ): PracticeSession {
            require(roundSize > 0) { "a practice round needs at least one card" }
            val round = order.drop(from).take(roundSize)
            return PracticeSession(order, roundSize, from + round.size, round.map { PracticeTurn(it) })
        }
    }
}
