package de.vikueb.dlrglernen.ui.decks

import de.vikueb.dlrglernen.domain.session.StudyOptions

/** The sheet „Lernoptionen“ of one [deck]: its counts are loaded when it opens. */
sealed interface DeckOptionsState {
    val deck: DeckItem

    data class Loading(
        override val deck: DeckItem,
    ) : DeckOptionsState

    data class Loaded(
        override val deck: DeckItem,
        val options: StudyOptions,
    ) : DeckOptionsState

    data class Failed(
        override val deck: DeckItem,
    ) : DeckOptionsState
}

/** Opens and closes the sheet „Lernoptionen“. */
interface DeckOptionsActions {
    fun openOptions(deck: DeckItem)

    fun closeOptions()
}
