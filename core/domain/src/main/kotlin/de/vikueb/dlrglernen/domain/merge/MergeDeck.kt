package de.vikueb.dlrglernen.domain.merge

import de.vikueb.dlrglernen.domain.merge.CardChange.Added
import de.vikueb.dlrglernen.domain.merge.CardChange.Archived
import de.vikueb.dlrglernen.domain.merge.CardChange.Removed
import de.vikueb.dlrglernen.domain.merge.CardChange.Unchanged
import de.vikueb.dlrglernen.domain.merge.CardChange.Updated
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.Deck

/**
 * Merges [imported] into [existing] according to [strategy]. The result always keeps the existing deck id;
 * EXTEND keeps the existing deck metadata, REPLACE and UPDATE take it from the import.
 */
fun mergeDeck(
    existing: Deck,
    imported: Deck,
    strategy: ImportStrategy,
): MergeResult {
    val incoming = imported.cards.map { it.copy(deckId = existing.id) }
    val changes =
        when (strategy) {
            ImportStrategy.EXTEND -> extend(existing.cards, incoming)
            ImportStrategy.REPLACE -> existing.cards.map(::Removed) + incoming.map(::Added)
            ImportStrategy.UPDATE -> update(existing.cards, incoming)
        }
    val meta = if (strategy == ImportStrategy.EXTEND) existing else imported
    return MergeResult(meta.copy(id = existing.id, cards = changes.mapNotNull { it.result }), changes)
}

private fun extend(
    existing: List<Card>,
    incoming: List<Card>,
): List<CardChange> {
    val matching = CardMatching(existing, incoming)
    return existing.map(::Unchanged) + incoming.filterIndexed { i, _ -> matching.matches[i] == null }.map(::Added)
}

private fun update(
    existing: List<Card>,
    incoming: List<Card>,
): List<CardChange> {
    val matching = CardMatching(existing, incoming)
    val merged =
        incoming.zip(matching.matches) { card, previous ->
            if (previous == null) Added(card) else updated(previous, card)
        }
    return merged + matching.unmatched.map { if (it.archived) Unchanged(it) else Archived(it) }
}

private fun updated(
    previous: Card,
    card: Card,
): CardChange {
    val result = card.copy(id = card.id ?: previous.id)
    return if (result == previous) Unchanged(previous) else Updated(previous, result)
}
