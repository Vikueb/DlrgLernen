package de.vikueb.dlrglernen.domain.generation

import de.vikueb.dlrglernen.domain.ai.AiProvider
import java.time.Instant

/**
 * Ids of documents uploaded to an AI provider for a generation and not yet deleted there, with their upload time,
 * kept per [AiProvider] (each provider's files can only be deleted with its own key). A run records its upload here
 * and removes it after deleting the file; ids left behind (the app was killed) are deleted at the next start or run,
 * or forgotten once the provider has expired them. The ids are no secret, but they are never logged.
 */
interface PendingUploads {
    /** Every id recorded for [provider] with its upload time; null for an entry stored without one. */
    suspend fun all(provider: AiProvider): Map<String, Instant?>

    suspend fun add(
        provider: AiProvider,
        id: String,
        uploadedAt: Instant,
    )

    suspend fun remove(
        provider: AiProvider,
        id: String,
    )
}

/** Deletes documents that runs left at the AI providers, each with its own key (none: skipped). Never throws. */
fun interface UploadCleaner {
    suspend fun clean()
}
