package de.vikueb.dlrglernen.domain.bundled

import de.vikueb.dlrglernen.domain.format.DeckFormat
import de.vikueb.dlrglernen.domain.format.DeckParseResult
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.ImportedDeck
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.repository.DeckRepository

/** A deck offered under „Decks entdecken“; its [description] names the source and edition. */
data class CatalogDeck(
    val id: DeckId,
    val title: String,
    val description: String,
    val category: DeckCategory,
    val cards: Int,
    val multipleChoice: Int,
)

/**
 * The decks the user can add. Today the ones shipped with the app ([BundledDeckCatalog]); a remote, signed source can
 * implement this later without touching the screens.
 */
interface DeckCatalog {
    /** Every offered deck, by title. */
    suspend fun entries(): List<CatalogDeck>

    /** The whole deck [id], or null if it is not offered. */
    suspend fun deck(id: DeckId): ImportedDeck?
}

/** The valid decks of [source], checked with the same [format] as an import; invalid files are left out. */
class BundledDeckCatalog(
    private val source: BundledDeckSource,
    private val format: DeckFormat = DeckFormat(),
) : DeckCatalog {
    override suspend fun entries(): List<CatalogDeck> =
        decks()
            .map { deck ->
                CatalogDeck(
                    deck.id,
                    deck.title,
                    deck.description,
                    deck.category,
                    deck.cards.size,
                    deck.cards.count { it.content is MultipleChoice },
                )
            }.sortedBy { it.title }

    override suspend fun deck(id: DeckId): ImportedDeck? = decks().find { it.id == id }

    private suspend fun decks() = source.files().mapNotNull { (format.decode(it.json) as? DeckParseResult.Success)?.deck }
}

/**
 * Adds a catalog deck as a bundled deck (the start-up sync then keeps it up to date). Removing it later deletes it with
 * its progress; adding it again starts fresh. A user deck with the same id is never replaced.
 */
class AddCatalogDeck(
    private val catalog: DeckCatalog,
    private val decks: DeckRepository,
) {
    enum class Result { ADDED, ALREADY_ADDED, BLOCKED_BY_USER_DECK, NOT_FOUND }

    suspend operator fun invoke(id: DeckId): Result {
        decks.deck(id)?.let { stored ->
            return if (stored.origin == Deck.Origin.USER) Result.BLOCKED_BY_USER_DECK else Result.ALREADY_ADDED
        }
        val deck = catalog.deck(id) ?: return Result.NOT_FOUND
        decks.create(
            Deck(deck.id, deck.title, deck.description, deck.version, Deck.Origin.BUNDLED, deck.cards, deck.category, deck.passPercent),
        )
        return Result.ADDED
    }
}
