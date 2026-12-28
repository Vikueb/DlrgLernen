package de.vikueb.dlrglernen.ui.generate

import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.ai.EuroRange
import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.generation.CardMix
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.TextField
import de.vikueb.dlrglernen.ui.importing.SaveState
import de.vikueb.dlrglernen.ui.importing.SourceReadResult

/** Why a picked document cannot be used (shown in place of the setup, no request is made). */
enum class SourceProblem { TOO_LARGE, TOO_MANY_PAGES, ENCRYPTED, NOT_SUPPORTED, NOT_UTF8, UNREADABLE, TOO_LONG, JOB_GONE, JOB_UNREADABLE }

/** The explanation of the problem. */
val SourceProblem.text: Int
    get() =
        when (this) {
            SourceProblem.TOO_LARGE -> R.string.generate_too_large
            SourceProblem.TOO_MANY_PAGES -> R.string.generate_too_many_pages
            SourceProblem.ENCRYPTED -> R.string.generate_encrypted
            SourceProblem.NOT_SUPPORTED -> R.string.generate_not_supported
            SourceProblem.NOT_UTF8 -> R.string.generate_not_utf8
            SourceProblem.UNREADABLE -> R.string.file_unreadable_body
            SourceProblem.TOO_LONG -> R.string.generate_too_long
            SourceProblem.JOB_GONE -> R.string.generate_job_gone
            SourceProblem.JOB_UNREADABLE -> R.string.generate_job_unreadable
        }

/** Why a read document cannot be used. */
fun SourceReadResult.problem(): SourceProblem =
    when (this) {
        SourceReadResult.TooLarge -> SourceProblem.TOO_LARGE
        SourceReadResult.TooManyPages -> SourceProblem.TOO_MANY_PAGES
        SourceReadResult.Encrypted -> SourceProblem.ENCRYPTED
        SourceReadResult.NotSupported -> SourceProblem.NOT_SUPPORTED
        SourceReadResult.NotUtf8 -> SourceProblem.NOT_UTF8
        SourceReadResult.Unreadable, is SourceReadResult.Read -> SourceProblem.UNREADABLE
    }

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

    /** Everything is decided locally; nothing has left the device yet. [model] and the key are [provider]'s. */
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
        /** The active provider: it generates the cards, its prices and privacy terms are shown. */
        val provider: AiProvider = AiProvider.DEFAULT,
        /** The card types asked for; only for this run. */
        val cardMix: CardMix = CardMix.DEFAULT,
        /** The provider's terms (Gemini's) must be confirmed first. */
        val termsRequired: Boolean = false,
    ) : GenerateUiState {
        val titleValid: Boolean get() = target != GenerateTarget.NewDeck || TextField.TITLE.violation(title.trim()) == null
        val canStart: Boolean get() = hasKey && titleValid && !termsRequired && provider.capabilities.deckGeneration
    }

    /**
     * A stored job (F.13) can be continued at chunk [nextChunk] (0-based) of [chunks] with the settings it was started
     * with; [cards] were made so far, [cost] is the estimate of the remaining chunks. Nothing was sent yet.
     */
    data class Resume(
        val document: DocumentInfo,
        val deckTitle: String,
        val existingDeck: Boolean,
        val nextChunk: Int,
        val chunks: Int,
        val cards: Int,
        val model: AiModelChoice,
        val provider: AiProvider,
        val cardMix: CardMix,
        val cost: EuroRange,
        val hasKey: Boolean,
        /** The provider's terms (Gemini's) must be confirmed first. */
        val termsRequired: Boolean = false,
    ) : GenerateUiState {
        val canResume: Boolean get() = hasKey && !termsRequired
    }

    data object Uploading : GenerateUiState

    /**
     * Chunk [chunk] (1-based) of [count] is generated; [cards] were made so far. [retry]: the chunk waits for an
     * automatic retry after a transient error.
     */
    data class Running(
        val chunk: Int,
        val count: Int,
        val cards: Int,
        val pages: IntRange?,
        val retry: AutoRetry? = null,
    ) : GenerateUiState

    /**
     * A retryable error of [provider]; retrying continues at [chunk] (0-based) with the cards made so far. With
     * [reupload] the document is uploaded (and cached) again, which costs once more.
     */
    data class Paused(
        val error: AiError,
        val chunk: Int,
        val cards: Int,
        val reupload: Boolean = false,
        val provider: AiProvider = AiProvider.DEFAULT,
    ) : GenerateUiState

    data class Failed(
        val error: AiError,
        val cards: Int,
        val provider: AiProvider = AiProvider.DEFAULT,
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

/** An automatic retry after the transient [error], in [seconds] (rounded up). */
data class AutoRetry(
    val error: AiError,
    val seconds: Long,
)

/** The short confirmation before adding to an existing deck. */
data class AddConfirmation(
    val deckTitle: String,
    val added: Int,
    val existing: Int,
)
