package de.vikueb.dlrglernen.domain.model

import de.vikueb.dlrglernen.domain.document.PassageRef
import java.time.Instant

/**
 * A chat message. [passages] are the document passages an answer was given with: null if the document was not
 * searched, empty if nothing matched.
 */
data class ChatMessage(
    val role: Role,
    val text: String,
    val createdAt: Instant,
    val status: Status = Status.COMPLETE,
    val passages: List<PassageRef>? = null,
) {
    enum class Role { USER, ASSISTANT }

    /** How an answer ended; questions are always [COMPLETE]. */
    enum class Status {
        COMPLETE,

        /** Stopped by the user or cut off by an error after some text had arrived. */
        STOPPED,

        /** Cut off by the output limit. */
        TRUNCATED,
    }
}
