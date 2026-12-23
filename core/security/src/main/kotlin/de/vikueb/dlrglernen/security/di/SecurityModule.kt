package de.vikueb.dlrglernen.security.di

import android.content.Context
import androidx.datastore.preferences.preferencesDataStoreFile
import com.google.crypto.tink.Aead
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.streamingaead.PredefinedStreamingAeadParameters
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
import de.vikueb.dlrglernen.security.StreamEncryptor
import de.vikueb.dlrglernen.security.TinkEncryptor
import de.vikueb.dlrglernen.security.TinkStreamEncryptor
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

    /**
     * Its own keyset and Keystore key, for large files (the document of a resumable generation job). Losing it only
     * loses that file, which its owner notices on its own, so no [KeyLossSignal] is raised. Resolved lazily like [aead].
     */
    @Provides
    @Singleton
    fun streamingAead(
        @ApplicationContext context: Context,
    ): StreamingAead =
        KeysetAead(
            AndroidKeystoreMasterKey("dlrg_stream_master_key"),
            context.getSharedPreferences("dlrg_stream_keyset", Context.MODE_PRIVATE),
            keyLoss = null,
            PredefinedStreamingAeadParameters.AES256_GCM_HKDF_1MB,
        ).load(StreamingAead::class.java)

    @Provides
    @Singleton
    fun streamEncryptor(streamingAead: Lazy<StreamingAead>): StreamEncryptor = TinkStreamEncryptor(streamingAead)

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
