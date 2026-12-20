package de.vikueb.dlrglernen.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.File
import java.io.IOException

/** [AiSettings] in a plain (unencrypted) DataStore: the model choice is no secret. */
internal class DataStoreAiSettings(
    private val dataStore: DataStore<Preferences>,
) : AiSettings {
    override val model: Flow<AiModelChoice> =
        dataStore.data
            .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
            .map { AiModelChoice.fromStored(it[MODEL]) }
            .distinctUntilChanged()

    override suspend fun setModel(choice: AiModelChoice) {
        dataStore.edit { it[MODEL] = choice.name }
    }

    companion object {
        private val MODEL = stringPreferencesKey("model")

        /** A corrupt file is replaced by an empty one: the settings fall back to their defaults. */
        fun preferences(
            scope: CoroutineScope,
            file: () -> File,
        ): DataStore<Preferences> =
            PreferenceDataStoreFactory.create(
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                scope = scope,
                produceFile = file,
            )
    }
}
