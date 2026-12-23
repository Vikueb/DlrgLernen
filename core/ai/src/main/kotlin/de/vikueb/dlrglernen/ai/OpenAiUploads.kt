package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.generation.PendingUploads
import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.CoroutineDispatcher
import java.time.Clock
import java.time.Duration

/** The documents uploaded to OpenAI's Files API ([RestUploads]); only file ids are ever deleted. */
internal class OpenAiUploads(
    secretStore: SecretStore,
    http: OpenAiHttp,
    pending: PendingUploads,
    io: CoroutineDispatcher,
    clock: Clock,
) : RestUploads(AiProvider.OPENAI, secretStore, pending, io, clock, EXPIRY, OpenAiHttp::isFileId, http::deleteFile) {
    companion object {
        /**
         * Sent as `expires_after` with every upload (without it a file is kept "until manually deleted"): far longer
         * than a run, and a resumed run uploads again. Older ids are gone at OpenAI and only forgotten.
         */
        val EXPIRY: Duration = Duration.ofHours(2)
    }
}
