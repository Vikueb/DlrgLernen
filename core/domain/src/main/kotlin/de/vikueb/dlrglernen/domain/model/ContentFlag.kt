package de.vikueb.dlrglernen.domain.model

/**
 * Annotates content that may no longer match current medical or professional knowledge.
 * The source material stays ground truth; a flag never alters the card content. [reference] names the newer
 * source, [links] lead to it so readers can check it themselves.
 */
data class ContentFlag(
    val severity: Severity,
    val note: String,
    val provenance: Provenance,
    val reference: String? = null,
    val links: List<SourceLink> = emptyList(),
) {
    init {
        TextField.FLAG_NOTE.requireValid(note)
        reference?.let(TextField.FLAG_REFERENCE::requireValid)
        require(links.size <= CardLimits.MAX_FLAG_LINKS) { "at most ${CardLimits.MAX_FLAG_LINKS} links per flag" }
    }

    enum class Severity { INFO, WARNING }
}
