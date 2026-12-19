package de.vikueb.dlrglernen.domain.merge

import de.vikueb.dlrglernen.domain.model.Card

/** Pairs each imported card with at most one existing card; explicit id matches are claimed before question matches. */
internal class CardMatching(
    existing: List<Card>,
    imported: List<Card>,
) {
    private val existingKeys = existing.map(CardKey::of)
    private val claimed = BooleanArray(existing.size)
    private val indicesByQuestion = existingKeys.indices.groupBy { existingKeys[it].normalizedQuestion }

    /** For each imported card (same order), its matching existing card or null. */
    val matches: List<Card?>

    /** Existing cards no imported card matched, in their original order. */
    val unmatched: List<Card>

    init {
        val indexById = existingKeys.withIndex().filter { it.value.id != null }.associate { it.value.id to it.index }
        val byId = imported.map { card -> card.id?.let(indexById::get)?.also { claimed[it] = true } }
        matches = imported.mapIndexed { i, card -> (byId[i] ?: claimByQuestion(CardKey.of(card)))?.let(existing::get) }
        unmatched = existing.filterIndexed { i, _ -> !claimed[i] }
    }

    private fun claimByQuestion(key: CardKey): Int? =
        indicesByQuestion[key.normalizedQuestion]
            .orEmpty()
            .firstOrNull { !claimed[it] && key.matches(existingKeys[it]) }
            ?.also { claimed[it] = true }
}
