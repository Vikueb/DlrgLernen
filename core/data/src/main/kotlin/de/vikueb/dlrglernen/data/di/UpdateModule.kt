package de.vikueb.dlrglernen.data.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import de.vikueb.dlrglernen.data.update.DefaultAppUpdates
import de.vikueb.dlrglernen.data.update.GitHubReleases
import de.vikueb.dlrglernen.domain.update.AppUpdates
import kotlinx.coroutines.Dispatchers
import java.time.Clock

@Module
@InstallIn(SingletonComponent::class)
internal object UpdateModule {
    @Provides
    fun appUpdates(
        @AppPreferences preferences: DataStore<Preferences>,
        clock: Clock,
    ): AppUpdates = DefaultAppUpdates(preferences, GitHubReleases()::newest, clock::instant, Dispatchers.IO)
}
