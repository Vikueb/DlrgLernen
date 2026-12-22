package de.vikueb.dlrglernen.ui.generate

import de.vikueb.dlrglernen.ai.EuroRange
import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.generation.CardMix
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.TextField
import de.vikueb.dlrglernen.ui.importing.SaveState

/** Why a picked document cannot be used (shown in place of the setup, no request is made). */
enum class SourceProblem { TOO_LARGE, TOO_MANY_PAGES, ENCRYPTED, NOT_SUPPORTED, NOT_UTF8, UNREADABLE, TOO_LONG }

/** The picked document as shown: a PDF with [pages] or text with [chars]. */
data class DocumentInfo(
    val name: String,
    val pages: Int? = null,
    val chars: Int? = null,
)

/** A deck the cards can be added to. */
data class DeckChoice(
    val id: DeckId,
    val title: String,
    val origin: Deck.Origin,
)

/** Where the cards go: a new deck (default) or an existing one (always extended). */
sealed interface GenerateTarget {
    data object NewDeck : GenerateTarget

    data class Existing(
        val deck: DeckChoice,
    ) : GenerateTarget
}

sealed interface GenerateUiState {
    data object Reading : GenerateUiState

    data class Unusable(
        val problem: SourceProblem,
    ) : GenerateUiState

    /** Everything is decided locally; nothing has left the device yet. */
    data class Setup(
        val document: DocumentInfo,
        val title: String,
        val category: DeckCategory,
        val target: GenerateTarget,
        val model: AiModelChoice,
        val cost: EuroRange,
        val chunks: Int,
        val hasKey: Boolean,
        val decks: List<DeckChoice>,
        /** Only Anthropic generates cards so far; with another active provider the start is blocked. */
        val anthropicActive: Boolean = true,
        /** The card types asked for; only for this run. */
        val cardMix: CardMix = CardMix.DEFAULT,
    ) : GenerateUiState {
        val titleValid: Boolean get() = target != GenerateTarget.NewDeck || TextField.TITLE.violation(title.trim()) == null
        val canStart: Boolean get() = anthropicActive && hasKey && titleValid
    }

    data object Uploading : GenerateUiState

    /** Chunk [chunk] (1-based) of [count] is generated; [cards] were made so far. */
    data class Running(
        val chunk: Int,
        val count: Int,
        val cards: Int,
        val pages: IntRange?,
    ) : GenerateUiState

    /**
     * A retryable error; retrying continues at [chunk] (0-based) with the cards made so far. With [reupload] the
     * document is uploaded (and cached) again, which costs once more.
     */
    data class Paused(
        val error: AiError,
        val chunk: Int,
        val cards: Int,
        val reupload: Boolean = false,
    ) : GenerateUiState

    data class Failed(
        val error: AiError,
        val cards: Int,
    ) : GenerateUiState

    data class Review(
        val cards: List<Card>,
        val selected: Set<CardId>,
        val rejected: Int,
        val duplicates: Int,
        val skipped: List<IntRange>,
        val limitReached: Boolean,
        val confirmation: AddConfirmation? = null,
        val save: SaveState = SaveState.IDLE,
        /** Text sections the AI declined (no page range to show). */
        val skippedSections: Int = 0,
        /** 1-based sections of which only a part produced cards (an answer was cut off). */
        val incomplete: List<Int> = emptyList(),
    ) : GenerateUiState {
        val selectedCards: List<Card> get() = cards.filter { it.id in selected }

        /** The real share of the run, whatever [CardMix] asked for (cards of the other type are kept). */
        val multipleChoice: Int get() = cards.count { it.content is MultipleChoice }
    }

    /** Saved or discarded: the screen closes. */
    data object Done : GenerateUiState
}

/** The short confirmation before adding to an existing deck. */
data class AddConfirmation(
    val deckTitle: String,
    val added: Int,
    val existing: Int,
)
