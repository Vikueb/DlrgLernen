package de.vikueb.dlrglernen.domain.model

import java.time.Instant

data class ChatMessage(
    val role: Role,
    val text: String,
    val createdAt: Instant,
    val status: Status = Status.COMPLETE,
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
