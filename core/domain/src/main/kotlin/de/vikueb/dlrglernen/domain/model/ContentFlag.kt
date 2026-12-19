package de.vikueb.dlrglernen.domain.model

/**
 * Annotates content that may no longer match current medical or professional knowledge.
 * The source material stays ground truth; a flag never alters the card content.
 */
data class ContentFlag(
    val severity: Severity,
    val note: String,
    val reference: String? = null,
) {
    init {
        requireNotBlank(note, "flag note")
        requireNotBlankIfPresent(reference, "flag reference")
    }

    enum class Severity { INFO, WARNING }
}
