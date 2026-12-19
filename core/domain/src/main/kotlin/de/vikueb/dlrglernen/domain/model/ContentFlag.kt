package de.vikueb.dlrglernen.domain.model

/**
 * Annotates content that may no longer match current medical or professional knowledge.
 * The source material stays ground truth; a flag never alters the card content.
 */
data class ContentFlag(
    val severity: Severity,
    val note: String,
    val provenance: Provenance,
    val reference: String? = null,
) {
    init {
        TextField.FLAG_NOTE.requireValid(note)
        reference?.let(TextField.FLAG_REFERENCE::requireValid)
    }

    enum class Severity { INFO, WARNING }
}
