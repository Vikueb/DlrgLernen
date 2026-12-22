package de.vikueb.dlrglernen.domain.document

import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.QuestionAnswer

/**
 * What to search for: the user's [question], the [card] text (question and answer), the [previousQuestion] of the
 * chat (used for short follow-ups) and the card's source reference as [anchor] ("S. 5").
 */
data class PassageQuery(
    val question: String,
    val card: String = "",
    val previousQuestion: String? = null,
    val anchor: String? = null,
)

/** The query for [question] about [card], [previousQuestion] being the user's last question in its chat. */
fun passageQuery(
    card: Card,
    question: String,
    previousQuestion: String?,
): PassageQuery {
    val text =
        when (val content = card.content) {
            is QuestionAnswer -> listOf(content.question, content.answer)
            is MultipleChoice -> listOf(content.question) + content.options + listOfNotNull(content.explanation)
        }
    return PassageQuery(question, text.joinToString("\n"), previousQuestion, card.sourceReference)
}

/** How much document text goes with one question: ≈ 1 600 tokens. */
data class PassageBudget(
    val maxPassages: Int = 4,
    val maxChars: Int = 6_000,
)

/** Weights of the query parts (docs/design/phase8-document-search.md §3). */
private const val QUESTION_WEIGHT = 1.0
private const val PREVIOUS_QUESTION_WEIGHT = 0.5
private const val CARD_WEIGHT = 0.3

/** A question with at most this many terms is a follow-up ("Und bei Kindern?"): the card and previous question help. */
private const val SHORT_QUESTION_TERMS = 2

/** Passages on the anchor page rank this much higher. */
private const val ANCHOR_BONUS = 0.5

/** Below this score a passage does not match (about one weak term). */
private const val MIN_SCORE = 0.5

/**
 * The passages to send with a question: the best [PassageBudget.maxPassages] matches above a minimum score plus the
 * best passage on the anchor page (the page of the card's source), all within [PassageBudget.maxChars], in document
 * order. Words of [synonyms] in the query bring their synonyms at a lower weight. For a longer question only its own
 * terms, their synonyms and the previous question's terms decide whether a passage matches; the card's terms only help
 * to rank. The anchor passage must share a term with question or card. Empty if nothing
 * matches.
 */
fun selectPassages(
    index: Bm25Index,
    query: PassageQuery,
    budget: PassageBudget = PassageBudget(),
    synonyms: SearchSynonyms = SearchSynonyms.DEFAULT,
): List<SourcePassage> {
    val short = GermanTerms.terms(query.question).distinct().size <= SHORT_QUESTION_TERMS
    val parts =
        buildList {
            add(query.question to QUESTION_WEIGHT)
            if (short) query.previousQuestion?.let { add(it to PREVIOUS_QUESTION_WEIGHT) }
            add(query.card to CARD_WEIGHT)
        }
    val weighted = synonyms.weighted(parts)
    val total = index.scores(weighted)
    val deciding = if (short) total else index.scores(weighted.filterValues { it >= PREVIOUS_QUESTION_WEIGHT })
    val anchor = anchorPage(query.anchor)

    fun onAnchor(passage: SourcePassage) =
        anchor != null && (passage.pageLabel == anchor || (passage.pageLabel == null && passage.pageIndex?.plus(1)?.toString() == anchor))

    val ranked =
        total.entries
            .filter { (deciding[it.key] ?: 0.0) >= MIN_SCORE }
            .sortedByDescending { (position, score) -> if (onAnchor(index.passages[position])) score * (1 + ANCHOR_BONUS) else score }
            .map { index.passages[it.key] }
    val anchorPassage =
        index.passages
            .withIndex()
            // Only a page that shares a term with question or card: never an unrelated page of another document.
            .filter { onAnchor(it.value) && (total[it.index] ?: 0.0) > 0.0 }
            .maxByOrNull { total[it.index] ?: 0.0 }
            ?.value

    val selected = mutableListOf<SourcePassage>()
    var chars = 0

    fun take(passage: SourcePassage) {
        if (passage !in selected && chars + passage.text.length <= budget.maxChars) {
            selected += passage
            chars += passage.text.length
        }
    }
    anchorPassage?.let(::take)
    val limit = budget.maxPassages + if (selected.isEmpty() || anchorPassage in ranked.take(budget.maxPassages)) 0 else 1
    for (passage in ranked) {
        if (selected.size >= limit) break
        take(passage)
    }
    return selected.sortedWith(compareBy({ it.documentId }, { it.ordinal }))
}
