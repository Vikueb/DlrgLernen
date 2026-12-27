package de.vikueb.dlrglernen.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.AiSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.File
import java.io.IOException

/**
 * [AiSettings] in a plain (unencrypted) DataStore: provider and model choice are no secret. Anthropic's tier keeps
 * the entry name from before the provider choice, and a missing provider means Anthropic, so older settings are read
 * unchanged without a migration.
 */
internal class DataStoreAiSettings(
    private val dataStore: DataStore<Preferences>,
) : AiSettings {
    private val preferences = dataStore.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    override val provider: Flow<AiProvider> = preferences.map { AiProvider.fromStored(it[PROVIDER]) }.distinctUntilChanged()

    override fun model(provider: AiProvider): Flow<AiModelChoice> =
        preferences.map { AiModelChoice.fromStored(it[provider.modelKey]) }.distinctUntilChanged()

    override suspend fun setProvider(provider: AiProvider) {
        dataStore.edit { it[PROVIDER] = provider.name }
    }

    override suspend fun setModel(
        provider: AiProvider,
        choice: AiModelChoice,
    ) {
        dataStore.edit { it[provider.modelKey] = choice.name }
    }

    companion object {
        private val PROVIDER = stringPreferencesKey("provider")

        private val AiProvider.modelKey
            get() =
                when (this) {
                    AiProvider.ANTHROPIC -> stringPreferencesKey("model")

                    AiProvider.GEMINI -> stringPreferencesKey("model_gemini")

                    AiProvider.OPENAI -> stringPreferencesKey("model_openai")

                    // The on-device model is picked by the device, not by tier; the entry stays for a uniform API.
                    AiProvider.ON_DEVICE -> stringPreferencesKey("model_on_device")
                }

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
