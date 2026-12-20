package de.vikueb.dlrglernen.data.di

import android.content.Context
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import de.vikueb.dlrglernen.data.settings.DataStoreAiSettings
import de.vikueb.dlrglernen.domain.ai.AiSettings
import kotlinx.coroutines.CoroutineScope
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object SettingsModule {
    /** One instance per file, as DataStore requires. */
    @Provides
    @Singleton
    fun aiSettings(
        @ApplicationContext context: Context,
        @ApplicationScope scope: CoroutineScope,
    ): AiSettings = DataStoreAiSettings(DataStoreAiSettings.preferences(scope) { context.preferencesDataStoreFile("ai_settings") })
}
