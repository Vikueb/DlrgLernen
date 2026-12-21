package de.vikueb.dlrglernen.domain.importing

import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.DeckSummary
import de.vikueb.dlrglernen.domain.model.ImportedDeck
import de.vikueb.dlrglernen.domain.model.TextField

/** Where an imported deck file goes, decided by its deck id. */
sealed interface ImportTarget {
    /** The id is free: a new user deck with the file's id. */
    data object New : ImportTarget

    /** The id is the user's own deck: the user chooses how to merge. */
    data class Merge(
        val stored: DeckSummary,
    ) : ImportTarget

    /** The id belongs to a bundled deck (stored or only shipped): a new user deck with another id. */
    data class Copy(
        val id: DeckId,
        val title: String,
    ) : ImportTarget
}

/**
 * The target for [imported] given the [stored] decks and the ids of all shipped decks ([assetIds], installed or not:
 * a user deck must never block a bundled deck). A file is never imported into a bundled deck; those are updated from
 * the assets only.
 */
fun importTarget(
    imported: ImportedDeck,
    stored: List<DeckSummary>,
    assetIds: Collection<DeckId>,
): ImportTarget {
    val existing = stored.find { it.id == imported.id }
    return when {
        existing?.origin == Deck.Origin.USER -> {
            ImportTarget.Merge(existing)
        }

        existing != null || imported.id in assetIds -> {
            val title = if (existing?.title == imported.title) copyTitle(imported.title) else imported.title
            ImportTarget.Copy(copyDeckId(imported.id, stored.map { it.id }.toSet() + assetIds), title)
        }

        else -> {
            ImportTarget.New
        }
    }
}

/** `{id}-kopie`, then `{id}-kopie-2`, …: the first id not in [reserved], shortened to stay a valid [DeckId]. */
fun copyDeckId(
    id: DeckId,
    reserved: Set<DeckId>,
): DeckId =
    generateSequence(1) { it + 1 }
        .map { n ->
            val suffix = if (n == 1) COPY_ID_SUFFIX else "$COPY_ID_SUFFIX-$n"
            DeckId(id.value.take(MAX_DECK_ID_LENGTH - suffix.length) + suffix)
        }.first { it !in reserved }

/**
 * The title of a copy, marked so it can be told apart from the original in the deck list. It is stored deck data
 * (like a title from a file), not UI text, so it lives here.
 */
fun copyTitle(title: String): String = title.take(TextField.TITLE.maxLength - COPY_TITLE_SUFFIX.length) + COPY_TITLE_SUFFIX

private const val COPY_ID_SUFFIX = "-kopie"
private const val COPY_TITLE_SUFFIX = " (Kopie)"
private const val MAX_DECK_ID_LENGTH = 64
