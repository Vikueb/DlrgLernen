package de.vikueb.dlrglernen.ui.chat

import de.vikueb.dlrglernen.ai.EuroRange
import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.AiSelection
import de.vikueb.dlrglernen.domain.document.PassageRef
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.ui.ai.AiReadiness
import de.vikueb.dlrglernen.ui.decks.DeckMessage

sealed interface CardChatUiState {
    data object Loading : CardChatUiState

    data object NotFound : CardChatUiState

    data object LoadFailed : CardChatUiState

    /**
     * The card with its stored [messages] (oldest first). [pending] is the question being answered, or one whose
     * answer failed or is not stored yet; [error] explains the last failure. [status] is announced to TalkBack;
     * [notice] is a one-off message for the snackbar; [stopNote] briefly confirms a stopped answer at the input.
     * [provider] answers the next question; [readiness] says whether it can (a stored key, an installed model). [hasDocument] says whether
     * the deck has a document; [scope] says what of it goes with the next question ([wholeDocumentTokens]: the
     * document's rough size in whole mode). [wholeDocumentOffer] asks before the whole document is used.
     * [termsRequired]: the provider's terms (Gemini's) must be confirmed before anything is sent.
     * [documentNeeded]: a document scope was chosen without a document, so the chat offers to add one;
     * [addingDocument]: a picked document is being read; [documentResult]: its outcome, shown once.
     */
    data class Content(
        val card: Card,
        val messages: List<ChatMessage>,
        val readiness: AiReadiness,
        val pending: PendingExchange? = null,
        val error: ChatError? = null,
        val status: ChatStatus = ChatStatus.IDLE,
        val notice: ChatNotice? = null,
        val provider: AiProvider = AiProvider.DEFAULT,
        val stopNote: StopNote? = null,
        val hasDocument: Boolean = false,
        val scope: DocumentScope = DocumentScope.CARD,
        val wholeDocumentTokens: Long? = null,
        val wholeDocumentOffer: WholeDocumentOffer? = null,
        val editing: Boolean = false,
        val termsRequired: Boolean = false,
        val documentNeeded: Boolean = false,
        val addingDocument: Boolean = false,
        val documentResult: DeckMessage? = null,
    ) : CardChatUiState {
        val streaming: Boolean get() = pending?.state == AnswerState.STREAMING

        /** Whether the last question can be edited: the chat ends with a stored question and answer, nothing runs. */
        val canEditLastQuestion: Boolean
            get() =
                !editing && pending == null && messages.size >= 2 &&
                    messages[messages.size - 2].role == ChatMessage.Role.USER && messages.last().role == ChatMessage.Role.ASSISTANT
    }
}

/**
 * A question and the answer so far, not (yet) stored. [passages] went with the question: null if the document was not
 * searched, empty if nothing matched.
 */
data class PendingExchange(
    val question: String,
    val answer: String = "",
    val state: AnswerState = AnswerState.STREAMING,
    val passages: List<PassageRef>? = null,
)

enum class AnswerState {
    /** The answer is arriving (empty until the first text). */
    STREAMING,

    /** Complete; shown until it appears among the stored messages. */
    DONE,

    /** Complete but cut off by the output limit. */
    TRUNCATED,

    /** Stopped by the user; the text so far is stored. */
    STOPPED,

    /** Broke off with an error after some text; not stored. */
    INCOMPLETE,

    /** Failed before any text; only the question is shown. */
    FAILED,
}

/** Why the last question failed; [retryInSeconds] counts down a rate limit's wait, retry is possible at 0. */
data class ChatError(
    val error: AiError,
    val retryInSeconds: Long = 0,
) {
    val retryEnabled: Boolean get() = retryInSeconds <= 0
}

/** What the hidden status line tells TalkBack. */
enum class ChatStatus { IDLE, TYPING, DONE, STOPPED, FAILED }

/** What of the deck's document goes with a question; [CARD] (nothing of it) for every new chat. */
enum class DocumentScope { CARD, PASSAGES, WHOLE }

/** One-off messages, shown once as a snackbar. */
enum class ChatNotice { HISTORY_CLEARED, CLEAR_FAILED, DOCUMENT_FAILED, EDIT_FAILED }

/** The confirmation before every question takes the whole document along. */
sealed interface WholeDocumentOffer {
    /**
     * The deck's [documents] with [chars] characters go to the provider and model of [selection] with each question;
     * the [first] question costs about that much, each [followUp] (from the prompt cache, if the provider has one)
     * that much. The consent holds only for this selection and these characters.
     */
    data class Ready(
        val chars: Long,
        val documents: Int,
        val selection: AiSelection,
        val first: EuroRange,
        val followUp: EuroRange,
    ) : WholeDocumentOffer

    /** About [tokens] are more than one request takes ([maxTokens]). */
    data class TooLarge(
        val tokens: Long,
        val maxTokens: Long,
    ) : WholeDocumentOffer
}

/** What the confirmation of a stopped answer adds: where its text or question went. */
enum class StopNote { ANSWER_KEPT, QUESTION_RETURNED }

/** How long the confirmation of a stopped answer stays at the input. */
internal const val STOP_NOTE_MILLIS = 4_000L
