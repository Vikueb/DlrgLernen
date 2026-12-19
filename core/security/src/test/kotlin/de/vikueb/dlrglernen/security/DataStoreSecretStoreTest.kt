package de.vikueb.dlrglernen.security

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DataStoreSecretStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val key = checkNotNull(ApiKey.parse("sk-ant-api03-secret"))
    private val file get() = File(folder.root, "secrets.preferences_pb")

    private fun TestScope.dataStore(): DataStore<Preferences> = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }

    @Test
    fun `has no key initially`() =
        runTest {
            val store = DataStoreSecretStore(dataStore(), testEncryptor())

            assertThat(store.apiKey()).isNull()
            store.hasApiKey.test { assertThat(awaitItem()).isFalse() }
        }

    @Test
    fun `saves, reports and clears the key`() =
        runTest {
            val store = DataStoreSecretStore(dataStore(), testEncryptor())

            store.hasApiKey.test {
                assertThat(awaitItem()).isFalse()
                store.saveApiKey(key)
                assertThat(awaitItem()).isTrue()
                assertThat(store.apiKey()).isEqualTo(key)
                store.clearApiKey()
                assertThat(awaitItem()).isFalse()
            }
            assertThat(store.apiKey()).isNull()
        }

    @Test
    fun `stores only ciphertext`() =
        runTest {
            DataStoreSecretStore(dataStore(), testEncryptor()).saveApiKey(key)

            assertThat(String(file.readBytes(), Charsets.ISO_8859_1)).doesNotContain("secret")
        }

    @Test
    fun `treats an undecryptable key as absent and removes it`() =
        runTest {
            val dataStore = dataStore()
            DataStoreSecretStore(dataStore, testEncryptor()).saveApiKey(key)
            val storeWithNewKeyset = DataStoreSecretStore(dataStore, testEncryptor())

            assertThat(storeWithNewKeyset.apiKey()).isNull()
            storeWithNewKeyset.hasApiKey.test { assertThat(awaitItem()).isFalse() }
        }
}
