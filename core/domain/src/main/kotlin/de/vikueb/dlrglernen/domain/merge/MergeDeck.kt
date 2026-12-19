package de.vikueb.dlrglernen.domain.merge

import de.vikueb.dlrglernen.domain.merge.CardChange.Added
import de.vikueb.dlrglernen.domain.merge.CardChange.Archived
import de.vikueb.dlrglernen.domain.merge.CardChange.Removed
import de.vikueb.dlrglernen.domain.merge.CardChange.Unchanged
import de.vikueb.dlrglernen.domain.merge.CardChange.Updated
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.ImportedDeck

/**
 * Merges [imported] into [existing] according to [strategy]. The result always keeps the id, origin and version of
 * [existing]; REPLACE and UPDATE also take title and description from [imported], EXTEND leaves them untouched.
 */
fun mergeDeck(
    existing: Deck,
    imported: ImportedDeck,
    strategy: ImportStrategy,
): MergeResult {
    val changes =
        when (strategy) {
            ImportStrategy.EXTEND -> extend(existing.cards, imported.cards)
            ImportStrategy.REPLACE -> existing.cards.map(::Removed) + imported.cards.map(::Added)
            ImportStrategy.UPDATE -> update(existing.cards, imported.cards)
        }
    val cards = changes.mapNotNull { it.result }
    val deck =
        if (strategy == ImportStrategy.EXTEND) {
            existing.copy(cards = cards)
        } else {
            existing.copy(title = imported.title, description = imported.description, cards = cards)
        }
    return MergeResult(deck, changes)
}

/** Whether a bundled deck must be installed ([storedVersion] null) or updated from its asset. */
fun needsBundledUpdate(
    storedVersion: Int?,
    assetVersion: Int,
): Boolean = storedVersion == null || assetVersion > storedVersion

private fun extend(
    existing: List<Card>,
    imported: List<Card>,
): List<CardChange> {
    val matching = CardMatching(existing, imported)
    val kept = existing.map { if (it.archived && it.id in matching.claimed) Updated(it, it.copy(archived = false)) else Unchanged(it) }
    return kept + imported.zip(matching.matches).filter { it.second == null }.map { Added(it.first) }
}

private fun update(
    existing: List<Card>,
    imported: List<Card>,
): List<CardChange> {
    val matching = CardMatching(existing, imported)
    val merged = imported.zip(matching.matches) { card, previous -> previous?.let { changeOf(it, card) } ?: Added(card) }
    val missing = existing.filterNot { it.id in matching.claimed }.map { if (it.archived) Unchanged(it) else Archived(it) }
    return merged + missing
}

private fun changeOf(
    previous: Card,
    result: Card,
): CardChange = if (previous == result) Unchanged(previous) else Updated(previous, result)
