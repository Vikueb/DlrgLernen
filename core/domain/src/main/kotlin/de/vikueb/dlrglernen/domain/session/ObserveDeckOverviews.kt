package de.vikueb.dlrglernen.domain.session

import de.vikueb.dlrglernen.domain.model.DeckSummary
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import de.vikueb.dlrglernen.domain.repository.ReviewRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * A deck with what can be studied in it now, today ([dueToday] includes learning steps within the learn-ahead);
 * [seenCount] counts the active cards that were reviewed at least once.
 */
data class DeckOverview(
    val summary: DeckSummary,
    val dueToday: Int,
    val newToday: Int,
    val nextDue: Instant?,
    val seenCount: Int,
)

/**
 * The deck list with "due today / new today" counts that match the session [planStudySession] would plan: the same
 * limits, learn-ahead and what was already studied since local midnight in [zone]. Recounts on every tick of the
 * ticker (provided by the app layer) and whenever decks or review states change; it works on scheduling states
 * only, so it stays cheap for a few decks of several hundred cards.
 */
class ObserveDeckOverviews(
    private val decks: DeckRepository,
    private val reviews: ReviewRepository,
    private val zone: ZoneId,
    private val limits: DailyLimits = DailyLimits(),
    private val learnAhead: Duration = DEFAULT_LEARN_AHEAD,
) {
    operator fun invoke(ticker: Flow<Instant>): Flow<List<DeckOverview>> =
        combine(ticker, decks.observeSummaries(), reviews.observeSchedules()) { now, summaries, schedules ->
            val startOfDay = startOfDay(now, zone)
            val startOfNextDay = startOfNextDay(now, zone)
            summaries.map { summary ->
                val studied = reviews.studiedSince(summary.id, startOfDay)
                val states = schedules[summary.id].orEmpty()
                val counts = countStudyCards(states, now, limits, studied, learnAhead, startOfNextDay)
                DeckOverview(summary, counts.due, counts.new, counts.nextDue, seenCount = states.count { it != null })
            }
        }
}
