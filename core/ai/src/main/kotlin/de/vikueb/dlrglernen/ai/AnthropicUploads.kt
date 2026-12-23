package de.vikueb.dlrglernen.ai

import com.anthropic.client.AnthropicClient
import com.anthropic.errors.NotFoundException
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.generation.PendingUploads
import de.vikueb.dlrglernen.domain.generation.UploadCleaner
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.runInterruptible
import java.time.Clock
import java.time.Duration

/**
 * The bookkeeping of documents uploaded to Anthropic ([UploadBook]). [clean] deletes what runs left behind (at app
 * start, and before each run); ids older than the upload expiry are only forgotten, Anthropic has removed those files
 * already.
 */
internal class AnthropicUploads(
    private val secretStore: SecretStore,
    private val clients: AnthropicClients,
    pending: PendingUploads,
    private val io: CoroutineDispatcher,
    clock: Clock,
) : UploadCleaner {
    private val book = UploadBook(AiProvider.ANTHROPIC, pending, clock, EXPIRY)

    override suspend fun clean() {
        if (book.leftovers().isEmpty()) return
        val key = secretStore.keyOrNull(AiProvider.ANTHROPIC) ?: return
        val client = clients.create(key)
        try {
            deleteLeftovers(client)
        } finally {
            client.close()
        }
    }

    suspend fun deleteLeftovers(client: AnthropicClient) = book.deleteLeftovers { deleteRemote(client, it) }

    suspend fun record(fileId: String) = book.record(fileId)

    /** Deletes [fileId] and forgets it; on failure it stays recorded for the next clean-up. */
    suspend fun delete(
        client: AnthropicClient,
        fileId: String,
    ) = book.delete(fileId) { deleteRemote(client, it) }

    /** Whether [fileId] is gone: deleted now, or already unknown to Anthropic. */
    private suspend fun deleteRemote(
        client: AnthropicClient,
        fileId: String,
    ): Boolean =
        suspendRunCatching { runInterruptible(io) { client.files().delete(fileId) } }
            .fold(onSuccess = { true }, onFailure = { it is NotFoundException })

    private companion object {
        val EXPIRY: Duration = Duration.ofSeconds(AnthropicDeckGenerator.UPLOAD_EXPIRY_SECONDS)
    }
}
