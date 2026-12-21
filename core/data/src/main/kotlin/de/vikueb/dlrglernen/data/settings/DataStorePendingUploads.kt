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

/** [PendingUploads] in the plain AI settings store: file ids are no secret. */
internal class DataStorePendingUploads(
    private val dataStore: DataStore<Preferences>,
) : PendingUploads {
    override suspend fun all(): Set<String> =
        dataStore.data
            .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
            .first()[IDS]
            .orEmpty()

    override suspend fun add(id: String) {
        dataStore.edit { it[IDS] = it[IDS].orEmpty() + id }
    }

    override suspend fun remove(id: String) {
        dataStore.edit { it[IDS] = it[IDS].orEmpty() - id }
    }

    private companion object {
        val IDS = stringSetPreferencesKey("pending_upload_ids")
    }
}
