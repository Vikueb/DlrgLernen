package de.vikueb.dlrglernen.security.di

import android.content.Context
import androidx.datastore.preferences.preferencesDataStoreFile
import com.google.crypto.tink.Aead
import dagger.Lazy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import de.vikueb.dlrglernen.security.AndroidKeystoreMasterKey
import de.vikueb.dlrglernen.security.DataStoreSecretStore
import de.vikueb.dlrglernen.security.Encryptor
import de.vikueb.dlrglernen.security.KeyLossSignal
import de.vikueb.dlrglernen.security.KeysetAead
import de.vikueb.dlrglernen.security.PreferencesKeyLossSignal
import de.vikueb.dlrglernen.security.SecretStore
import de.vikueb.dlrglernen.security.TinkEncryptor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object SecurityModule {
    @Provides
    @Singleton
    fun keyLossSignal(
        @ApplicationContext context: Context,
    ): KeyLossSignal = PreferencesKeyLossSignal(context.getSharedPreferences("dlrg_key_loss", Context.MODE_PRIVATE))

    /** Resolved lazily by [TinkEncryptor], whose callers run off the main thread. */
    @Provides
    @Singleton
    fun aead(
        @ApplicationContext context: Context,
        keyLoss: KeyLossSignal,
    ): Aead =
        KeysetAead(
            AndroidKeystoreMasterKey("dlrg_master_key"),
            context.getSharedPreferences("dlrg_keyset", Context.MODE_PRIVATE),
            keyLoss,
        ).load()

    @Provides
    @Singleton
    fun encryptor(aead: Lazy<Aead>): Encryptor = TinkEncryptor(aead)

    @Provides
    @Singleton
    fun secretStore(
        @ApplicationContext context: Context,
        encryptor: Encryptor,
    ): SecretStore =
        DataStoreSecretStore(
            DataStoreSecretStore.preferences(
                CoroutineScope(Dispatchers.IO + SupervisorJob()),
            ) { context.preferencesDataStoreFile("secrets") },
            encryptor,
            Dispatchers.IO,
        )
}
