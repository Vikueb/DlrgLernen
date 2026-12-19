package de.vikueb.dlrglernen.domain.model

/** A single flashcard; [id] is stable across content edits and re-imports. */
data class Card(
    val id: CardId,
    val content: CardContent,
    val provenance: Provenance,
    val sourceReference: String? = null,
    val tags: List<String> = emptyList(),
    val contentFlags: List<ContentFlag> = emptyList(),
    val archived: Boolean = false,
) {
    init {
        sourceReference?.let(TextField.SOURCE::requireValid)
        require(tags.size <= CardLimits.MAX_TAGS) { "at most ${CardLimits.MAX_TAGS} tags" }
        tags.forEach(TextField.TAG::requireValid)
        require(contentFlags.size <= CardLimits.MAX_FLAGS) { "at most ${CardLimits.MAX_FLAGS} flags" }
    }

    val question: String get() = content.question
}
