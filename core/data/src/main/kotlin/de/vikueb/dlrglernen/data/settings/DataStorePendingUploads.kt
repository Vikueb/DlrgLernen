package de.vikueb.dlrglernen.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringSetPreferencesKey
import de.vikueb.dlrglernen.domain.generation.PendingUploads
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import java.io.IOException
import java.time.Instant

/** [PendingUploads] in the plain AI settings store as `id@epochSeconds` entries: file ids are no secret. */
internal class DataStorePendingUploads(
    private val dataStore: DataStore<Preferences>,
) : PendingUploads {
    override suspend fun all(): Map<String, Instant?> =
        dataStore.data
            .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
            .first()[IDS]
            .orEmpty()
            .associate { entry -> entry.substringBefore(SEPARATOR) to entry.uploadTime() }

    override suspend fun add(
        id: String,
        uploadedAt: Instant,
    ) {
        dataStore.edit { it[IDS] = it[IDS].orEmpty() + "$id$SEPARATOR${uploadedAt.epochSecond}" }
    }

    override suspend fun remove(id: String) {
        dataStore.edit { preferences ->
            preferences[IDS] =
                preferences[IDS].orEmpty().filterNot { it.substringBefore(SEPARATOR) == id }.toSet()
        }
    }

    /** Entries from before the time was stored have none. */
    private fun String.uploadTime(): Instant? = substringAfter(SEPARATOR, "").toLongOrNull()?.let(Instant::ofEpochSecond)

    private companion object {
        val IDS = stringSetPreferencesKey("pending_upload_ids")

        /** Not part of Anthropic file ids (letters, digits, underscores). */
        const val SEPARATOR = '@'
    }
}
