package de.vikueb.dlrglernen.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object DecksRoute

@Serializable
data object StatsRoute

@Serializable
data object SettingsRoute

/** Ids travel as plain strings and are validated again when read ([de.vikueb.dlrglernen.domain.model.DeckId]). */
@Serializable
data class StudyRoute(
    val deckId: String,
)
