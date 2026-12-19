package de.vikueb.dlrglernen.domain.model

import java.time.Instant

data class ChatMessage(
    val role: Role,
    val text: String,
    val createdAt: Instant,
) {
    enum class Role { USER, ASSISTANT }
}
