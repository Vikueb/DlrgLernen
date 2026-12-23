package de.vikueb.dlrglernen.ui.decks

/** How a deck is started from the deck list. */
sealed interface DeckStart {
    /** Regular study with the schedule; [multipleChoiceOnly] is the filter „Nur Multiple Choice“. */
    data class Study(
        val multipleChoiceOnly: Boolean = false,
    ) : DeckStart

    /** Free practice („Trotzdem üben“), which does not change the schedule. */
    data class Practice(
        val multipleChoiceOnly: Boolean = false,
    ) : DeckStart

    /** The exam simulation with [questions] random multiple-choice cards, passed with [passPercent] percent. */
    data class Exam(
        val questions: Int,
        val passPercent: Int,
    ) : DeckStart
}
