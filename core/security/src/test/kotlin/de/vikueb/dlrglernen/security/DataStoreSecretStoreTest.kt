package de.vikueb.dlrglernen.security

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.StandardTestDispatcher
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

    private fun TestScope.dataStore(): DataStore<Preferences> = DataStoreSecretStore.preferences(backgroundScope) { file }

    @Test
    fun hasNoKeyInitially() =
        runTest {
            val store = DataStoreSecretStore(dataStore(), testEncryptor(), StandardTestDispatcher(testScheduler))

            assertThat(store.apiKey()).isNull()
            store.hasApiKey.test { assertThat(awaitItem()).isFalse() }
        }

    @Test
    fun savesReportsAndClearsTheKey() =
        runTest {
            val store = DataStoreSecretStore(dataStore(), testEncryptor(), StandardTestDispatcher(testScheduler))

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
    fun storesOnlyCiphertext() =
        runTest {
            DataStoreSecretStore(dataStore(), testEncryptor(), StandardTestDispatcher(testScheduler)).saveApiKey(key)

            assertThat(String(file.readBytes(), Charsets.ISO_8859_1)).doesNotContain("secret")
        }

    @Test
    fun startsEmptyWhenTheFileIsCorrupt() =
        runTest {
            file.writeBytes(byteArrayOf(1, 2, 3, 4))

            assertThat(DataStoreSecretStore(dataStore(), testEncryptor(), StandardTestDispatcher(testScheduler)).apiKey()).isNull()
        }

    @Test
    fun treatsAnUndecryptableKeyAsAbsentAndRemovesIt() =
        runTest {
            val dataStore = dataStore()
            DataStoreSecretStore(dataStore, testEncryptor(), StandardTestDispatcher(testScheduler)).saveApiKey(key)
            val storeWithNewKeyset = DataStoreSecretStore(dataStore, testEncryptor(), StandardTestDispatcher(testScheduler))

            assertThat(storeWithNewKeyset.apiKey()).isNull()
            storeWithNewKeyset.hasApiKey.test { assertThat(awaitItem()).isFalse() }
        }
}
