package de.vikueb.dlrglernen.ui.navigation

import de.vikueb.dlrglernen.domain.model.CardId
import kotlinx.serialization.Serializable

@Serializable
data object DecksRoute

@Serializable
data object StatsRoute

@Serializable
data object SettingsRoute

@Serializable
data object ApiKeyRoute

@Serializable
data object PrivacyRoute

/** „So installierst du ein Update“ (F.31). */
@Serializable
data object UpdateGuideRoute

/** The tutorial's trial card (F.31). */
@Serializable
data object TrialCardRoute

/** „Modell auf dem Gerät“ (docs/design/phase9-on-device.md §4). */
@Serializable
data object OnDeviceModelRoute

/** „Decks entdecken“ (F.20). */
@Serializable
data object CatalogRoute

/** „Unterlagen verwalten“ of a deck (F.21); the id is validated again when read. */
@Serializable
data class DeckDocumentsRoute(
    val deckId: String,
)

/**
 * Ids travel as plain strings and are validated again when read ([de.vikueb.dlrglernen.domain.model.DeckId]).
 * [multipleChoiceOnly]: the filter „Nur Multiple Choice“.
 */
@Serializable
data class StudyRoute(
    val deckId: String,
    val multipleChoiceOnly: Boolean = false,
)

/** Free practice of the whole deck; [multipleChoiceOnly]: the filter „Nur Multiple Choice“. */
@Serializable
data class PracticeRoute(
    val deckId: String,
    val multipleChoiceOnly: Boolean = false,
)

/** Free practice of exactly these cards in this order (e.g. the wrong answers of an exam); [cardIds] is untrusted. */
@Serializable
data class PracticeCardsRoute(
    val deckId: String,
    val cardIds: String,
) {
    constructor(deckId: String, cards: List<CardId>) : this(deckId, cards.joinToString(",") { it.value })

    /** The valid ids among [cardIds]; invalid ones are dropped. */
    val cards: List<CardId> get() = cardIds.split(',').mapNotNull(CardId::parseOrNull)
}

/**
 * An exam simulation of [questions] random multiple-choice cards (all, if the deck has fewer), passed with
 * [passPercent] percent.
 */
@Serializable
data class ExamRoute(
    val deckId: String,
    val questions: Int,
    val passPercent: Int,
)

@Serializable
data class CardBrowserRoute(
    val deckId: String,
)

@Serializable
data class CardDetailRoute(
    val deckId: String,
    val cardId: String,
)

@Serializable
data class CardChatRoute(
    val deckId: String,
    val cardId: String,
)

/** The picked file's URI; untrusted, only `content://` is read. */
@Serializable
data class ImportRoute(
    val uri: String,
)

/**
 * The picked document's URI for the AI generation; untrusted, only `content://` is read. The fixed
 * `RESUME_JOB_URI` opens the stored, interrupted generation instead.
 */
@Serializable
data class GenerateRoute(
    val uri: String,
)
