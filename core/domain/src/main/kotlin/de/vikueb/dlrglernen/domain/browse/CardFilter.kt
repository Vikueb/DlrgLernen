package de.vikueb.dlrglernen.domain.browse

import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import java.text.Collator
import java.util.Locale

/**
 * Which cards of a deck to list: [query] is a case-insensitive substring of question, answer, options, explanation
 * or tags; [flaggedOnly] keeps cards with a content flag; several [tags] match any of them. All parts must match.
 */
data class CardFilter(
    val query: String = "",
    val flaggedOnly: Boolean = false,
    val tags: Set<String> = emptySet(),
) {
    private val needle = query.trim().lowercase(Locale.ROOT)

    val isActive: Boolean get() = needle.isNotEmpty() || flaggedOnly || tags.isNotEmpty()

    fun matches(card: Card): Boolean =
        (!flaggedOnly || card.contentFlags.isNotEmpty()) &&
            (tags.isEmpty() || card.tags.any { it in tags }) &&
            (needle.isEmpty() || card.searchableTexts().any { it.lowercase(Locale.ROOT).contains(needle) })

    private fun Card.searchableTexts(): List<String> =
        tags +
            when (val content = content) {
                is QuestionAnswer -> listOf(content.question, content.answer)
                is MultipleChoice -> listOf(content.question) + content.options + listOfNotNull(content.explanation)
            }
}

/** The distinct tags of [cards] in German alphabetical order, e.g. for filter chips. */
fun tagsOf(cards: List<Card>): List<String> = cards.flatMap { it.tags }.distinct().sortedWith(Collator.getInstance(Locale.GERMAN))
