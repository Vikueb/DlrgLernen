package de.vikueb.dlrglernen.domain.merge

import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.CardKey

/**
 * Pairs each imported card with at most one existing card in two passes: first by exact id, then by
 * normalized question among the existing cards not claimed yet.
 */
internal class CardMatching(
    existing: List<Card>,
    imported: List<Card>,
) {
    /** For each imported card (same order), its matching existing card or null. */
    val matches: List<Card?>

    /** Ids of the existing cards some imported card matched. */
    val claimed: Set<CardId>

    init {
        val claimedIds = HashSet<CardId>()
        val byId = existing.associateBy { it.id }
        val idMatches = imported.map { card -> byId[card.id]?.also { claimedIds += it.id } }
        val byQuestion = existing.groupBy(CardKey::of)
        matches =
            imported.zip(idMatches) { card, idMatch ->
                idMatch ?: byQuestion[CardKey.of(card)].orEmpty().firstOrNull { it.id !in claimedIds }?.also { claimedIds += it.id }
            }
        claimed = claimedIds
    }
}
