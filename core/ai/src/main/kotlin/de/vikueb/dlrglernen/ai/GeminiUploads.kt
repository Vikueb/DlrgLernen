package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.generation.PendingUploads
import de.vikueb.dlrglernen.domain.generation.UploadCleaner
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import de.vikueb.dlrglernen.security.ApiKey
import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.CoroutineDispatcher
import java.time.Clock
import java.time.Duration

/**
 * The bookkeeping of documents uploaded to Google's Files API ([UploadBook]). [clean] deletes what runs left behind
 * (at app start, and before each run) with the Gemini key; ids older than Google's automatic deletion (48 h) are only
 * forgotten, and so are stored ids that are not file names (they never go into a URL).
 */
internal class GeminiUploads(
    private val secretStore: SecretStore,
    private val http: GeminiHttp,
    pending: PendingUploads,
    private val io: CoroutineDispatcher,
    clock: Clock,
) : UploadCleaner {
    private val book = UploadBook(AiProvider.GEMINI, pending, clock, EXPIRY, GeminiHttp::isFileName)

    override suspend fun clean() {
        if (book.leftovers().isEmpty()) return
        val key = secretStore.keyOrNull(AiProvider.GEMINI) ?: return
        deleteLeftovers(key)
    }

    suspend fun deleteLeftovers(key: ApiKey) = book.deleteLeftovers { deleteRemote(key, it) }

    suspend fun record(name: String) = book.record(name)

    /** Deletes file [name] and forgets it (also if Google has it no longer); on failure it stays recorded. */
    suspend fun delete(
        key: ApiKey,
        name: String,
    ) = book.delete(name) { deleteRemote(key, it) }

    private suspend fun deleteRemote(
        key: ApiKey,
        name: String,
    ): Boolean =
        suspendRunCatching { http.deleteFile(key, name).await(io) { it.isSuccessful || it.code == NOT_FOUND } }
            .getOrDefault(false)

    companion object {
        /** "Files are automatically deleted after 48 hours." (aistudio.google.com/docs/files) */
        val EXPIRY: Duration = Duration.ofHours(48)

        private const val NOT_FOUND = 404
    }
}
