package de.vikueb.dlrglernen.domain.ai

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
 * model answer.
 */
data class TutorRequest(
    val card: Card,
    val deckTitle: String,
    val history: List<ChatMessage>,
    val question: String,
    val selection: AiSelection,
) {
    init {
        require(!UntrustedText.isBlank(question)) { "the question must not be blank" }
    }
}
