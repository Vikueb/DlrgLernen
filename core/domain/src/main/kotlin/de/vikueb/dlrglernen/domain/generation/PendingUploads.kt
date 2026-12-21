package de.vikueb.dlrglernen.domain.generation

import java.time.Instant

/**
 * Ids of documents uploaded to the AI provider for a generation and not yet deleted there, with their upload time.
 * A run records its upload here and removes it after deleting the file; ids left behind (the app was killed) are
 * deleted at the next start or run, or forgotten once the provider has expired them. The ids are no secret, but
 * they are never logged.
 */
interface PendingUploads {
    /** Every recorded id with its upload time; null for an entry stored without one. */
    suspend fun all(): Map<String, Instant?>

    suspend fun add(
        id: String,
        uploadedAt: Instant,
    )

    suspend fun remove(id: String)
}

/** Deletes documents that runs left at the AI provider; does nothing without an API key. Never throws. */
fun interface UploadCleaner {
    suspend fun clean()
}
