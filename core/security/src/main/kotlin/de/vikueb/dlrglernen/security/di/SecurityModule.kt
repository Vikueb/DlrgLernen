package de.vikueb.dlrglernen.security.di

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import de.vikueb.dlrglernen.security.DataStoreSecretStore
import de.vikueb.dlrglernen.security.Encryptor
import de.vikueb.dlrglernen.security.KeystoreAead
import de.vikueb.dlrglernen.security.SecretStore
import de.vikueb.dlrglernen.security.TinkEncryptor
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object SecurityModule {
    @Provides
    @Singleton
    fun encryptor(
        @ApplicationContext context: Context,
    ): Encryptor = TinkEncryptor(KeystoreAead.create(context))

    @Provides
    @Singleton
    fun secretStore(
        @ApplicationContext context: Context,
        encryptor: Encryptor,
    ): SecretStore = DataStoreSecretStore(PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("secrets") }, encryptor)
}
