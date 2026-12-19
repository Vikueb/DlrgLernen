package de.vikueb.dlrglernen.domain.bundled

import de.vikueb.dlrglernen.domain.format.DeckFormat
import de.vikueb.dlrglernen.domain.format.DeckParseResult
import de.vikueb.dlrglernen.domain.merge.ImportStrategy
import de.vikueb.dlrglernen.domain.merge.mergeDeck
import de.vikueb.dlrglernen.domain.merge.needsBundledUpdate
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.ImportedDeck
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.repository.DeckRepository

/** A deck file shipped with the app; [name] identifies it in reports. */
data class BundledDeckFile(
    val name: String,
    val json: String,
)

/** Provides the deck files shipped with the app (the assets in production). */
fun interface BundledDeckSource {
    suspend fun files(): List<BundledDeckFile>
}

/** What [SyncBundledDecks] did; decks that were already up to date are not listed. */
data class BundledDeckSyncReport(
    val installed: List<DeckId> = emptyList(),
    val updated: List<DeckId> = emptyList(),
    val invalidFiles: List<String> = emptyList(),
    val blockedByUserDeck: List<DeckId> = emptyList(),
)

/**
 * Installs bundled decks missing from [decks] and updates stored ones whose bundled version is newer (strategy
 * UPDATE: progress is kept, author cards missing from the asset are archived, cards the user added stay). A USER deck with the same id is never
 * touched. An invalid file is a programming error: with [failOnInvalidFile] (debug builds, tests) it throws before
 * anything is written, otherwise it is skipped and reported.
 */
class SyncBundledDecks(
    private val source: BundledDeckSource,
    private val decks: DeckRepository,
    private val failOnInvalidFile: Boolean,
    private val format: DeckFormat = DeckFormat(),
) {
    suspend operator fun invoke(): BundledDeckSyncReport {
        val parsed = source.files().map { it to format.decode(it.json) }
        val invalid = parsed.mapNotNull { (file, result) -> (result as? DeckParseResult.Failure)?.let { file.name to it.errors } }
        check(!failOnInvalidFile || invalid.isEmpty()) {
            invalid.joinToString("; ") { (name, errors) ->
                "bundled deck $name is invalid: " +
                    errors.joinToString { "${it.path} ${it.message}" }
            }
        }
        val outcomes = parsed.mapNotNull { (it.second as? DeckParseResult.Success)?.deck }.groupBy({ sync(it) }, { it.id })
        return BundledDeckSyncReport(
            installed = outcomes[Outcome.INSTALLED].orEmpty(),
            updated = outcomes[Outcome.UPDATED].orEmpty(),
            invalidFiles = invalid.map { it.first },
            blockedByUserDeck = outcomes[Outcome.BLOCKED_BY_USER_DECK].orEmpty(),
        )
    }

    private suspend fun sync(asset: ImportedDeck): Outcome {
        val stored = decks.deck(asset.id)
        return when {
            stored?.origin == Deck.Origin.USER -> {
                Outcome.BLOCKED_BY_USER_DECK
            }

            !needsBundledUpdate(stored?.version, asset.version) -> {
                Outcome.UP_TO_DATE
            }

            stored == null -> {
                decks.create(Deck(asset.id, asset.title, asset.description, asset.version, Deck.Origin.BUNDLED, asset.cards))
                Outcome.INSTALLED
            }

            else -> {
                val merged = mergeDeck(stored, asset, ImportStrategy.UPDATE, asset.version) { it.provenance == Provenance.AUTHOR }
                decks.applyMerge(stored.id, merged)
                Outcome.UPDATED
            }
        }
    }

    private enum class Outcome { INSTALLED, UPDATED, UP_TO_DATE, BLOCKED_BY_USER_DECK }
}
