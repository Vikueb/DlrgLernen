package de.vikueb.dlrglernen.domain.generation

/**
 * Ids of documents uploaded to the AI provider for a generation and not yet deleted there. A run records its upload
 * here and removes it after deleting the file; ids left behind (the app was killed) are deleted by the next run.
 * The ids are no secret, but they are never logged.
 */
interface PendingUploads {
    suspend fun all(): Set<String>

    suspend fun add(id: String)

    suspend fun remove(id: String)
}
