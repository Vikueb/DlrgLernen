package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.generation.PendingUploads
import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.CoroutineDispatcher
import java.time.Clock
import java.time.Duration

/** The documents uploaded to Google's Files API ([RestUploads]); only file names are ever deleted. */
internal class GeminiUploads(
    secretStore: SecretStore,
    http: GeminiHttp,
    pending: PendingUploads,
    io: CoroutineDispatcher,
    clock: Clock,
) : RestUploads(AiProvider.GEMINI, secretStore, pending, io, clock, EXPIRY, GeminiHttp::isFileName, http::deleteFile) {
    companion object {
        /** "Files are automatically deleted after 48 hours." (aistudio.google.com/docs/files) */
        val EXPIRY: Duration = Duration.ofHours(48)
    }
}
