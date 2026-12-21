package de.vikueb.dlrglernen.ui.importing

import de.vikueb.dlrglernen.domain.format.DeckFormatLimits
import de.vikueb.dlrglernen.domain.format.ValidationError
import de.vikueb.dlrglernen.domain.importing.ImportTarget
import de.vikueb.dlrglernen.domain.merge.ImportStrategy
import de.vikueb.dlrglernen.domain.merge.MergeSummary
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.ImportedDeck
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.Provenance

/** Whether the confirmed import is being written, or failed (the data is unchanged then). */
enum class SaveState { IDLE, SAVING, FAILED }

sealed interface ImportUiState {
    data object Reading : ImportUiState

    data object TooLarge : ImportUiState

    data object NotText : ImportUiState

    data object Unreadable : ImportUiState

    /** The shipped decks could not be checked, so reserved ids are unknown: importing waits for another start. */
    data object BundledUnavailable : ImportUiState

    /** The file is not a valid deck; [errors] are capped by the reader at [DeckFormatLimits.maxErrors]. */
    data class Invalid(
        val errors: List<ValidationError>,
    ) : ImportUiState {
        val atLimit: Boolean get() = errors.size >= DeckFormatLimits().maxErrors
    }

    /** The valid file before it is saved, with where it goes and the chosen [category]. */
    data class Preview(
        val deck: ImportedDeck,
        val target: ImportTarget,
        val category: DeckCategory,
        val save: SaveState = SaveState.IDLE,
    ) : ImportUiState {
        val stats: DeckStats = DeckStats.of(deck)
    }

    /** Choosing how the file is merged into the user's deck of the same id; nothing is preselected. */
    data class Merging(
        val preview: Preview,
        val stored: StoredDeckInfo,
        val options: List<MergeOption>,
        val selected: ImportStrategy? = null,
        val save: SaveState = SaveState.IDLE,
    ) : ImportUiState {
        val selectedOption: MergeOption? get() = options.find { it.strategy == selected }
    }

    /** Saved (or nothing to do): the screen closes. */
    data object Done : ImportUiState
}

/** What the preview counts in a file. */
data class DeckStats(
    val cards: Int,
    val multipleChoice: Int,
    val flagged: Int,
    val byAi: Int,
) {
    companion object {
        fun of(deck: ImportedDeck) =
            DeckStats(
                cards = deck.cards.size,
                multipleChoice = deck.cards.count { it.content is MultipleChoice },
                flagged = deck.cards.count { it.contentFlags.isNotEmpty() },
                byAi = deck.cards.count { it.provenance == Provenance.AI },
            )
    }
}

/** The user's deck the file collides with, as shown in the merge step. */
data class StoredDeckInfo(
    val title: String,
    val activeCards: Int,
    val version: Int,
)

/** One merge choice with what it would do; [changes] is false if applying it would change nothing. */
data class MergeOption(
    val strategy: ImportStrategy,
    val summary: MergeSummary,
    val changes: Boolean,
)
