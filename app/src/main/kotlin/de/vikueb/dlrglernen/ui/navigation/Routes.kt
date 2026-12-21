package de.vikueb.dlrglernen.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object DecksRoute

@Serializable
data object StatsRoute

@Serializable
data object SettingsRoute

@Serializable
data object ApiKeyRoute

/** Ids travel as plain strings and are validated again when read ([de.vikueb.dlrglernen.domain.model.DeckId]). */
@Serializable
data class StudyRoute(
    val deckId: String,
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

/** The picked document's URI for the AI generation; untrusted, only `content://` is read. */
@Serializable
data class GenerateRoute(
    val uri: String,
)
