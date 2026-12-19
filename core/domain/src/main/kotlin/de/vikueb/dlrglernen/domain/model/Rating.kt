package de.vikueb.dlrglernen.domain.model

/** How well a card was recalled; [grade] is the numeric FSRS grade. */
enum class Rating(
    val grade: Int,
) {
    AGAIN(1),
    HARD(2),
    GOOD(3),
    EASY(4),
}
