package de.vikueb.dlrglernen.domain.ai

import de.vikueb.dlrglernen.domain.document.DocumentLimits
import de.vikueb.dlrglernen.domain.document.MAX_PASSAGE_CHARS
import de.vikueb.dlrglernen.domain.document.PassageBudget
import de.vikueb.dlrglernen.domain.document.SourcePassage
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.ChatMessage
import kotlinx.coroutines.flow.Flow

/** Answers questions about one card with an AI model. */
fun interface CardTutor {
    /**
     * Streams the answer to [request]. The flow is cold: collecting it sends the request, cancelling the collection
     * stops it. Failures are emitted as [AiEvent.Failed], never thrown.
     */
    fun ask(request: TutorRequest): Flow<AiEvent>
}

/**
 * A question about [card] from the deck titled [deckTitle]. [history] is the stored chat (oldest first); only a
 * [promptHistory] window of it is sent. [question] must contain visible text. [selection] says which provider and
 * model answer. [passages] of the deck's documents go with the question: a few selected ones within the
 * [PassageBudget], or all of them if [wholeDocument] (at most the [DocumentLimits] of a deck).
 */
data class TutorRequest(
    val card: Card,
    val deckTitle: String,
    val history: List<ChatMessage>,
    val question: String,
    val selection: AiSelection,
    val passages: List<SourcePassage> = emptyList(),
    val wholeDocument: Boolean = false,
) {
    init {
        require(!UntrustedText.isBlank(question)) { "the question must not be blank" }
        require(passages.none { UntrustedText.isBlank(it.text) }) { "a passage must not be blank" }
        val chars = passages.sumOf { it.text.length.toLong() }
        if (wholeDocument) {
            require(passages.isNotEmpty() && chars <= DocumentLimits().maxDeckChars) { "the whole document must be within the deck limit" }
        } else {
            val budget = PassageBudget()
            require(passages.size <= budget.maxPassages + 1) { "too many passages" }
            require(passages.all { it.text.length <= MAX_PASSAGE_CHARS } && chars <= budget.maxChars) { "the passages exceed the budget" }
        }
    }
}
