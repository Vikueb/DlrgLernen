package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.generation.PendingUploads
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import java.time.Clock
import java.time.Duration

/**
 * One provider's share of [PendingUploads]: ids are recorded with their upload time right after the upload and
 * forgotten after deleting them. [leftovers] are the ids a run left behind that the provider has not yet expired
 * ([expiry]); expired ids, and stored ids that are not [valid] for the provider (never put into a URL), are forgotten
 * on the way. The store failing never stops a run: an id then stays (or is not deleted this time). The provider's own
 * deletion is passed in as `deleteRemote`: true if the file is gone (also if it already was), false on failure.
 */
internal class UploadBook(
    private val provider: AiProvider,
    private val pending: PendingUploads,
    private val clock: Clock,
    private val expiry: Duration,
    private val valid: (String) -> Boolean = { true },
) {
    suspend fun record(id: String) = storing { pending.add(provider, id, clock.instant()) }

    /** Deletes [id] with [deleteRemote] and forgets it; on failure it stays recorded for the next clean-up. */
    suspend fun delete(
        id: String,
        deleteRemote: suspend (String) -> Boolean,
    ) {
        if (deleteRemote(id)) forget(id)
    }

    /** [delete]s every one of the [leftovers]. */
    suspend fun deleteLeftovers(deleteRemote: suspend (String) -> Boolean) = leftovers().forEach { delete(it, deleteRemote) }

    suspend fun leftovers(): List<String> {
        val all = storing { pending.all(provider) }.orEmpty()
        val expiredBefore = clock.instant().minus(expiry)
        val (gone, alive) = all.entries.partition { (id, at) -> !valid(id) || (at != null && !at.isAfter(expiredBefore)) }
        gone.forEach { forget(it.key) }
        return alive.map { it.key }
    }

    private suspend fun forget(id: String) = storing { pending.remove(provider, id) }

    private inline fun <T> storing(block: () -> T): T? = suspendRunCatching(block).getOrNull()
}
