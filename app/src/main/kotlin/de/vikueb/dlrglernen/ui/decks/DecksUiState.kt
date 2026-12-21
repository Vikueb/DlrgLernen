package de.vikueb.dlrglernen.ui.decks

import de.vikueb.dlrglernen.data.bundled.BundledDeckSync
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.session.DeckOverview
import de.vikueb.dlrglernen.security.KeyLoss
import de.vikueb.dlrglernen.ui.format.NextDue
import java.time.Instant
import java.time.ZoneId

sealed interface DecksUiState {
    /** No decks yet while the bundled decks are installed. */
    data object SettingUp : DecksUiState

    /** No decks because installing the bundled decks failed. */
    data object Failed : DecksUiState

    /** Reading the deck list failed; it is tried again on refresh. */
    data object LoadFailed : DecksUiState

    data object Empty : DecksUiState

    data class Content(
        val decks: List<DeckItem>,
        val keyLosses: Set<KeyLoss> = emptySet(),
        val syncing: Boolean = false,
        val syncPartiallyFailed: Boolean = false,
    ) : DecksUiState {
        /** The non-empty categories in their fixed order ("Sonstiges" last), each with its decks in list order. */
        val sections: List<DeckSection>
            get() = decks.groupBy { it.category }.toSortedMap().map { (category, decks) -> DeckSection(category, decks) }
    }
}

/** The decks of one category, listed under its heading. */
data class DeckSection(
    val category: DeckCategory,
    val decks: List<DeckItem>,
)

/** A deck as listed: what can be studied today and how much of it was learned. */
data class DeckItem(
    val id: DeckId,
    val title: String,
    val description: String,
    val due: Int,
    val new: Int,
    val seen: Int,
    val cardCount: Int,
    val nextDue: NextDue,
    val category: DeckCategory,
    val origin: Deck.Origin,
) {
    val canStudy: Boolean get() = due + new > 0
}

/** The deck list state; decks win over the sync state, which only matters while there are none. */
fun decksUiState(
    overviews: List<DeckOverview>,
    sync: BundledDeckSync.State,
    keyLosses: Set<KeyLoss>,
    now: Instant,
    zone: ZoneId,
): DecksUiState =
    when {
        overviews.isNotEmpty() -> {
            DecksUiState.Content(
                decks = overviews.map { it.toItem(now, zone) },
                keyLosses = keyLosses,
                syncing = sync is BundledDeckSync.State.Running,
                syncPartiallyFailed = sync.partiallyFailed,
            )
        }

        sync is BundledDeckSync.State.Running -> {
            DecksUiState.SettingUp
        }

        sync is BundledDeckSync.State.Failed -> {
            DecksUiState.Failed
        }

        else -> {
            DecksUiState.Empty
        }
    }

private val BundledDeckSync.State.partiallyFailed: Boolean
    get() =
        when (this) {
            BundledDeckSync.State.Running -> false
            is BundledDeckSync.State.Failed -> true
            is BundledDeckSync.State.Done -> report.failed.isNotEmpty() || report.invalidFiles.isNotEmpty()
        }

private fun DeckOverview.toItem(
    now: Instant,
    zone: ZoneId,
) = DeckItem(
    id = summary.id,
    title = summary.title,
    description = summary.description,
    due = dueToday,
    new = newToday,
    seen = seenCount,
    cardCount = summary.cardCount,
    nextDue = NextDue.of(nextDue, now, zone),
    category = summary.category,
    origin = summary.origin,
)
