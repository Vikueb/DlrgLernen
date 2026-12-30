package de.vikueb.dlrglernen.domain.bundled

import de.vikueb.dlrglernen.domain.format.DeckFormat
import de.vikueb.dlrglernen.domain.format.DeckParseResult
import de.vikueb.dlrglernen.domain.merge.CardChange
import de.vikueb.dlrglernen.domain.merge.ImportStrategy
import de.vikueb.dlrglernen.domain.merge.MergeResult
import de.vikueb.dlrglernen.domain.merge.mergeDeck
import de.vikueb.dlrglernen.domain.merge.needsBundledUpdate
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.ImportedDeck
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import kotlinx.coroutines.flow.first
import kotlin.coroutines.cancellation.CancellationException

/** A deck file shipped with the app; [name] identifies it in reports. */
data class BundledDeckFile(
    val name: String,
    val json: String,
)

/** Provides the deck files shipped with the app (the assets in production). */
fun interface BundledDeckSource {
    suspend fun files(): List<BundledDeckFile>
}

/**
 * What [SyncBundledDecks] did; decks that were already up to date are not listed. [assetIds] lists every valid
 * bundled deck, installed or not: these ids are reserved, a user import must not take them.
 */
data class BundledDeckSyncReport(
    val updated: List<DeckId> = emptyList(),
    val invalidFiles: List<String> = emptyList(),
    val blockedByUserDeck: List<DeckId> = emptyList(),
    val failed: List<DeckId> = emptyList(),
    val assetIds: List<DeckId> = emptyList(),
)

/**
 * Updates the stored bundled decks whose bundled version is newer (strategy
 * UPDATE in one transaction: progress is kept, author cards missing from the asset are archived, cards the user
 * added stay). A bundled deck that is not stored is never installed: the user adds it from the catalog
 * ([AddCatalogDeck]), and one they removed stays removed. A USER deck with the same id is never touched.
 *
 * A stored bundled deck that is no longer shipped becomes the user's own, with its cards and progress: from then on it
 * takes updates from a deck file. With an invalid file nothing counts as no longer shipped (it may be that deck).
 *
 * Invalid files and decks that fail to sync are skipped and reported. With [failOnInvalidFile] (debug builds,
 * tests) they are programming errors instead: an invalid file throws before anything is written, a failing deck
 * rethrows.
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
        val outcomes = mutableMapOf<Outcome, MutableList<DeckId>>()
        val assets = parsed.mapNotNull { (it.second as? DeckParseResult.Success)?.deck }
        for (asset in assets) {
            outcomes.getOrPut(attempt { sync(asset) }, ::mutableListOf) += asset.id
        }
        if (invalid.isEmpty()) {
            val shipped = assets.map { it.id }.toSet()
            for (deck in decks.observeSummaries().first().filter { it.origin == Deck.Origin.BUNDLED && it.id !in shipped }) {
                outcomes.getOrPut(attempt { handOver(deck.id) }, ::mutableListOf) += deck.id
            }
        }
        return BundledDeckSyncReport(
            updated = outcomes[Outcome.UPDATED].orEmpty(),
            invalidFiles = invalid.map { it.first },
            blockedByUserDeck = outcomes[Outcome.BLOCKED_BY_USER_DECK].orEmpty(),
            failed = outcomes[Outcome.FAILED].orEmpty(),
            assetIds = assets.map { it.id },
        )
    }

    private suspend fun attempt(write: suspend () -> Outcome): Outcome =
        try {
            write()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (failOnInvalidFile) throw e
            Outcome.FAILED
        }

    /** Makes the no longer shipped deck [id] the user's own; its cards stay as they are. */
    private suspend fun handOver(id: DeckId): Outcome {
        decks.update(id) { stored -> MergeResult(stored.copy(origin = Deck.Origin.USER), stored.cards.map(CardChange::Unchanged)) }
        return Outcome.HANDED_OVER
    }

    private suspend fun sync(asset: ImportedDeck): Outcome {
        var outcome: Outcome? = null
        decks.update(asset.id) { stored ->
            val decided = decide(stored, asset).also { outcome = it }
            if (decided ==
                Outcome.UPDATED
            ) {
                mergeDeck(stored, asset, ImportStrategy.UPDATE, asset.version) { it.provenance == Provenance.AUTHOR }
            } else {
                null
            }
        }
        return outcome ?: Outcome.NOT_INSTALLED
    }

    private fun decide(
        stored: Deck,
        asset: ImportedDeck,
    ): Outcome =
        when {
            stored.origin == Deck.Origin.USER -> Outcome.BLOCKED_BY_USER_DECK
            needsBundledUpdate(stored.version, asset.version) -> Outcome.UPDATED
            else -> Outcome.UP_TO_DATE
        }

    private enum class Outcome { NOT_INSTALLED, UPDATED, UP_TO_DATE, BLOCKED_BY_USER_DECK, HANDED_OVER, FAILED }
}
