package de.vikueb.dlrglernen.domain.browse

import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.domain.model.normalizeForSearch
import java.text.Collator
import java.util.Locale

/**
 * Which cards of a deck to list: [query] is a substring of question, answer, options, explanation or a tag, both
 * compared after [normalizeForSearch] (so case, punctuation and soft hyphens do not matter); [flaggedOnly] keeps
 * cards with a content flag; several [tags] match any of them. All parts must match.
 */
data class CardFilter(
    val query: String = "",
    val flaggedOnly: Boolean = false,
    val tags: Set<String> = emptySet(),
) {
    private val needle = normalizeForSearch(query)

    val isActive: Boolean get() = needle.isNotEmpty() || flaggedOnly || tags.isNotEmpty()

    fun matches(card: Card): Boolean = matches(SearchableCard(card))

    fun matches(card: SearchableCard): Boolean =
        (!flaggedOnly || card.card.contentFlags.isNotEmpty()) &&
            (tags.isEmpty() || card.card.tags.any { it in tags }) &&
            (needle.isEmpty() || card.searchText.contains(needle))
}

/** A [card] with its search text normalized once, so filtering does not normalize the deck on every keystroke. */
class SearchableCard(
    val card: Card,
) {
    /** One normalized line per searchable text, so a query never matches across two of them. */
    internal val searchText: String = card.searchableTexts().joinToString("\n", transform = ::normalizeForSearch)

    private companion object {
        fun Card.searchableTexts(): List<String> =
            tags +
                when (val content = content) {
                    is QuestionAnswer -> listOf(content.question, content.answer)
                    is MultipleChoice -> listOf(content.question) + content.options + listOfNotNull(content.explanation)
                }
    }
}

/** The distinct tags of [cards] in German alphabetical order, e.g. for filter chips. */
fun tagsOf(cards: List<Card>): List<String> = cards.flatMap { it.tags }.distinct().sortedWith(Collator.getInstance(Locale.GERMAN))
