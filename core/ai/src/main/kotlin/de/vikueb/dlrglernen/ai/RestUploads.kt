package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.generation.PendingUploads
import de.vikueb.dlrglernen.domain.generation.UploadCleaner
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import de.vikueb.dlrglernen.security.ApiKey
import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.CoroutineDispatcher
import okhttp3.Call
import java.time.Clock
import java.time.Duration

/**
 * The bookkeeping of documents uploaded to a REST provider's file store ([UploadBook]). [clean] deletes what runs
 * left behind (at app start, and before each run) with [provider]'s key; ids older than the provider's own deletion
 * ([expiry]) are only forgotten, and so are stored ids that are not [valid] (they never go into a URL). [deleteCall]
 * deletes one file; 200 or 404 means it is gone.
 */
internal open class RestUploads(
    private val provider: AiProvider,
    private val secretStore: SecretStore,
    pending: PendingUploads,
    private val io: CoroutineDispatcher,
    clock: Clock,
    expiry: Duration,
    valid: (String) -> Boolean,
    private val deleteCall: (ApiKey, String) -> Call,
) : UploadCleaner {
    private val book = UploadBook(provider, pending, clock, expiry, valid)

    override suspend fun clean() {
        if (book.leftovers().isEmpty()) return
        val key = secretStore.keyOrNull(provider) ?: return
        deleteLeftovers(key)
    }

    suspend fun deleteLeftovers(key: ApiKey) = book.deleteLeftovers { deleteRemote(key, it) }

    suspend fun record(id: String) = book.record(id)

    /** Deletes file [id] and forgets it (also if the provider has it no longer); on failure it stays recorded. */
    suspend fun delete(
        key: ApiKey,
        id: String,
    ) = book.delete(id) { deleteRemote(key, it) }

    private suspend fun deleteRemote(
        key: ApiKey,
        id: String,
    ): Boolean =
        suspendRunCatching { deleteCall(key, id).await(io) { it.isSuccessful || it.code == NOT_FOUND } }
            .getOrDefault(false)

    private companion object {
        const val NOT_FOUND = 404
    }
}
