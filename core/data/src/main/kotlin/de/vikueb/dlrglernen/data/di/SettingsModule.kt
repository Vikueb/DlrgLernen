package de.vikueb.dlrglernen.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import de.vikueb.dlrglernen.data.settings.DataStoreAiSettings
import de.vikueb.dlrglernen.data.settings.DataStorePendingUploads
import de.vikueb.dlrglernen.domain.ai.AiSettings
import de.vikueb.dlrglernen.domain.generation.PendingUploads
import kotlinx.coroutines.CoroutineScope
import javax.inject.Qualifier
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object SettingsModule {
    /** One instance per file, as DataStore requires; shared by the AI settings and the pending uploads. */
    @Provides
    @Singleton
    @AiPreferences
    fun aiPreferences(
        @ApplicationContext context: Context,
        @ApplicationScope scope: CoroutineScope,
    ): DataStore<Preferences> = DataStoreAiSettings.preferences(scope) { context.preferencesDataStoreFile("ai_settings") }

    @Provides
    fun aiSettings(
        @AiPreferences preferences: DataStore<Preferences>,
    ): AiSettings = DataStoreAiSettings(preferences)

    @Provides
    fun pendingUploads(
        @AiPreferences preferences: DataStore<Preferences>,
    ): PendingUploads = DataStorePendingUploads(preferences)
}

@Qualifier
@Retention(AnnotationRetention.BINARY)
internal annotation class AiPreferences
