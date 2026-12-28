package de.vikueb.dlrglernen.security

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.edit
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.AiProvider.ANTHROPIC
import de.vikueb.dlrglernen.domain.ai.AiProvider.GEMINI
import de.vikueb.dlrglernen.domain.ai.AiProvider.OPENAI
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DataStoreSecretStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val key = checkNotNull(ApiKey.parse("sk-ant-api03-secret", ANTHROPIC))
    private val geminiKey = checkNotNull(ApiKey.parse("AIzaTEST000secret", GEMINI))
    private val openAiKey = checkNotNull(ApiKey.parse("sk-proj-TEST000secret", OPENAI))
    private val file get() = File(folder.root, "secrets.preferences_pb")

    private fun TestScope.dataStore(): DataStore<Preferences> = DataStoreSecretStore.preferences(backgroundScope) { file }

    @Test
    fun hasNoKeyInitially() =
        runTest {
            val store = DataStoreSecretStore(dataStore(), testEncryptor(), StandardTestDispatcher(testScheduler))

            assertThat(store.apiKey(ANTHROPIC)).isNull()
            store.hasApiKey(ANTHROPIC).test { assertThat(awaitItem()).isFalse() }
        }

    @Test
    fun savesReportsAndClearsTheKey() =
        runTest {
            val store = DataStoreSecretStore(dataStore(), testEncryptor(), StandardTestDispatcher(testScheduler))

            store.hasApiKey(ANTHROPIC).test {
                assertThat(awaitItem()).isFalse()
                store.saveApiKey(ANTHROPIC, key)
                assertThat(awaitItem()).isTrue()
                assertThat(store.apiKey(ANTHROPIC)).isEqualTo(key)
                store.clearApiKey(ANTHROPIC)
                assertThat(awaitItem()).isFalse()
            }
            assertThat(store.apiKey(ANTHROPIC)).isNull()
        }

    @Test
    fun storesOnlyCiphertext() =
        runTest {
            DataStoreSecretStore(dataStore(), testEncryptor(), StandardTestDispatcher(testScheduler)).saveApiKey(ANTHROPIC, key)

            assertThat(String(file.readBytes(), Charsets.ISO_8859_1)).doesNotContain("secret")
        }

    @Test
    fun startsEmptyWhenTheFileIsCorrupt() =
        runTest {
            file.writeBytes(byteArrayOf(1, 2, 3, 4))

            assertThat(DataStoreSecretStore(dataStore(), testEncryptor(), StandardTestDispatcher(testScheduler)).apiKey(ANTHROPIC)).isNull()
        }

    @Test
    fun treatsAnUndecryptableKeyAsAbsentAndRemovesIt() =
        runTest {
            val dataStore = dataStore()
            DataStoreSecretStore(dataStore, testEncryptor(), StandardTestDispatcher(testScheduler)).saveApiKey(ANTHROPIC, key)
            val storeWithNewKeyset = DataStoreSecretStore(dataStore, testEncryptor(), StandardTestDispatcher(testScheduler))

            assertThat(storeWithNewKeyset.apiKey(ANTHROPIC)).isNull()
            storeWithNewKeyset.hasApiKey(ANTHROPIC).test { assertThat(awaitItem()).isFalse() }
        }

    @Test
    fun theOnDeviceModelHasNoKeyAndTakesNone() =
        runTest {
            val store = DataStoreSecretStore(dataStore(), testEncryptor(), StandardTestDispatcher(testScheduler))

            assertThat(store.hasApiKey(AiProvider.ON_DEVICE).first()).isFalse()
            assertThat(store.apiKey(AiProvider.ON_DEVICE)).isNull()
            assertThrows(IllegalArgumentException::class.java) { runBlocking { store.saveApiKey(AiProvider.ON_DEVICE, key) } }
            store.clearApiKey(AiProvider.ON_DEVICE)
        }

    @Test
    fun keepsOneKeyPerProvider() =
        runTest {
            val store = DataStoreSecretStore(dataStore(), testEncryptor(), StandardTestDispatcher(testScheduler))
            store.saveApiKey(ANTHROPIC, key)
            store.saveApiKey(GEMINI, geminiKey)
            store.saveApiKey(OPENAI, openAiKey)

            assertThat(store.apiKey(ANTHROPIC)).isEqualTo(key)
            assertThat(store.apiKey(GEMINI)).isEqualTo(geminiKey)
            assertThat(store.apiKey(OPENAI)).isEqualTo(openAiKey)
            store.clearApiKey(GEMINI)
            assertThat(store.hasApiKey(GEMINI).first()).isFalse()
            assertThat(store.apiKey(ANTHROPIC)).isEqualTo(key)
            assertThat(store.apiKey(OPENAI)).isEqualTo(openAiKey)
        }

    @Test
    fun aKeyThatDoesNotFitItsProviderCountsAsAbsentAndIsRemoved() =
        runTest {
            val store = DataStoreSecretStore(dataStore(), testEncryptor(), StandardTestDispatcher(testScheduler))
            store.saveApiKey(GEMINI, key)

            assertThat(store.apiKey(GEMINI)).isNull()
            assertThat(store.hasApiKey(GEMINI).first()).isFalse()
        }

    @Test
    fun aCiphertextCopiedToTheOtherProviderCannotBeDecrypted() =
        runTest {
            val dataStore = dataStore()
            val store = DataStoreSecretStore(dataStore, testEncryptor(), StandardTestDispatcher(testScheduler))
            store.saveApiKey(ANTHROPIC, key)
            store.saveApiKey(OPENAI, openAiKey)
            dataStore.edit {
                it[byteArrayPreferencesKey("api_key_gemini")] = checkNotNull(it[byteArrayPreferencesKey("api_key")])
                it[byteArrayPreferencesKey("api_key")] = checkNotNull(it[byteArrayPreferencesKey("api_key_openai")])
            }

            assertThat(store.apiKey(GEMINI)).isNull()
            assertThat(store.apiKey(ANTHROPIC)).isNull()
            assertThat(store.apiKey(OPENAI)).isEqualTo(openAiKey)
        }
}
