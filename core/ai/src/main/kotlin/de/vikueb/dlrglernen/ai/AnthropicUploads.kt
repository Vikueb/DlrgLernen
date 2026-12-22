package de.vikueb.dlrglernen.ai

import com.anthropic.client.AnthropicClient
import com.anthropic.errors.NotFoundException
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.generation.PendingUploads
import de.vikueb.dlrglernen.domain.generation.UploadCleaner
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.runInterruptible
import java.time.Clock
import java.time.Duration

/**
 * The bookkeeping of uploaded generation documents: recorded in [pending] with their upload time right after the
 * upload, removed after deleting them at Anthropic. [clean] deletes what runs left behind (at app start, and before
 * each run); ids older than the upload expiry are only forgotten, Anthropic has removed those files already.
 */
internal class AnthropicUploads(
    private val secretStore: SecretStore,
    private val clients: AnthropicClients,
    private val pending: PendingUploads,
    private val io: CoroutineDispatcher,
    private val clock: Clock,
) : UploadCleaner {
    override suspend fun clean() {
        if (leftovers().isEmpty()) return
        val key = suspendRunCatching { secretStore.apiKey(AiProvider.ANTHROPIC) }.getOrNull() ?: return
        val client = clients.create(key)
        try {
            deleteLeftovers(client)
        } finally {
            client.close()
        }
    }

    suspend fun deleteLeftovers(client: AnthropicClient) = leftovers().forEach { delete(client, it) }

    suspend fun record(fileId: String) = storing { pending.add(fileId, clock.instant()) }

    /** Deletes [fileId] and forgets it; on failure it stays recorded for the next clean-up. */
    suspend fun delete(
        client: AnthropicClient,
        fileId: String,
    ) {
        val deleted =
            try {
                runInterruptible(io) { client.files().delete(fileId) }
                true
            } catch (_: NotFoundException) {
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
        if (deleted) storing { pending.remove(fileId) }
    }

    /** The recorded ids still alive at Anthropic; expired ones are forgotten on the way. */
    private suspend fun leftovers(): List<String> {
        val all = storing { pending.all() }.orEmpty()
        val expiredBefore = clock.instant().minus(EXPIRY)
        val (expired, alive) = all.entries.partition { (_, at) -> at != null && !at.isAfter(expiredBefore) }
        expired.forEach { storing { pending.remove(it.key) } }
        return alive.map { it.key }
    }

    /** The store failing must not stop a run; an id then stays (or is not deleted this time). */
    private inline fun <T> storing(block: () -> T): T? = suspendRunCatching(block).getOrNull()

    private companion object {
        val EXPIRY: Duration = Duration.ofSeconds(AnthropicDeckGenerator.UPLOAD_EXPIRY_SECONDS)
    }
}
