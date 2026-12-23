package de.vikueb.dlrglernen.domain.merge

import de.vikueb.dlrglernen.domain.merge.CardChange.Added
import de.vikueb.dlrglernen.domain.merge.CardChange.Archived
import de.vikueb.dlrglernen.domain.merge.CardChange.Removed
import de.vikueb.dlrglernen.domain.merge.CardChange.Unchanged
import de.vikueb.dlrglernen.domain.merge.CardChange.Updated
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.ImportedDeck

/**
 * Merges [imported] into [existing] according to [strategy]. The result keeps the id and origin of [existing] and
 * gets [version] and [category]; REPLACE and UPDATE also take title and description from [imported], EXTEND leaves them
 * untouched (and by default the category, which REPLACE and UPDATE take from [imported]). The exam pass mark follows
 * [imported] with REPLACE and UPDATE (also when it has none); EXTEND keeps the stored one and takes the imported one
 * only if none is stored.
 * UPDATE archives a stored card missing from the import only if [archivesMissing] allows it (a bundled deck keeps
 * the cards the user added); other missing cards stay unchanged.
 */
fun mergeDeck(
    existing: Deck,
    imported: ImportedDeck,
    strategy: ImportStrategy,
    version: Int = existing.version,
    category: DeckCategory = if (strategy == ImportStrategy.EXTEND) existing.category else imported.category,
    archivesMissing: (Card) -> Boolean = { true },
): MergeResult {
    val changes =
        when (strategy) {
            ImportStrategy.EXTEND -> extend(existing.cards, imported.cards)
            ImportStrategy.REPLACE -> existing.cards.map(::Removed) + imported.cards.map(::Added)
            ImportStrategy.UPDATE -> update(existing.cards, imported.cards, archivesMissing)
        }
    val cards = changes.mapNotNull { it.result }
    val deck =
        if (strategy == ImportStrategy.EXTEND) {
            existing.copy(version = version, cards = cards, category = category, passPercent = existing.passPercent ?: imported.passPercent)
        } else {
            existing.copy(
                title = imported.title,
                description = imported.description,
                version = version,
                cards = cards,
                category = category,
                passPercent = imported.passPercent,
            )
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
    archivesMissing: (Card) -> Boolean,
): List<CardChange> {
    val matching = CardMatching(existing, imported)
    val merged = imported.zip(matching.matches) { card, previous -> previous?.let { changeOf(it, card) } ?: Added(card) }
    val missing =
        existing.filterNot { it.id in matching.claimed }.map {
            if (it.archived ||
                !archivesMissing(it)
            ) {
                Unchanged(it)
            } else {
                Archived(it)
            }
        }
    return merged + missing
}

private fun changeOf(
    previous: Card,
    result: Card,
): CardChange = if (previous == result) Unchanged(previous) else Updated(previous, result)
