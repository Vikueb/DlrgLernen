package de.vikueb.dlrglernen.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.AiSelection
import de.vikueb.dlrglernen.domain.ai.selection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class DataStoreAiSettingsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file get() = File(folder.root, "ai_settings.preferences_pb")

    private fun TestScope.settings() = DataStoreAiSettings(DataStoreAiSettings.preferences(backgroundScope) { file })

    @Test
    fun defaultsToTheBalancedModel() =
        runTest {
            assertThat(AiModelChoice.DEFAULT).isEqualTo(AiModelChoice.BALANCED)
            settings().model(AiProvider.ANTHROPIC).test { assertThat(awaitItem()).isEqualTo(AiModelChoice.BALANCED) }
        }

    @Test
    fun storesTheChoiceByName() =
        runTest {
            val settings = settings()
            settings.model(AiProvider.ANTHROPIC).test {
                assertThat(awaitItem()).isEqualTo(AiModelChoice.BALANCED)
                settings.setModel(AiProvider.ANTHROPIC, AiModelChoice.FAST)
                assertThat(awaitItem()).isEqualTo(AiModelChoice.FAST)
            }
            assertThat(String(file.readBytes(), Charsets.ISO_8859_1)).contains("FAST")
        }

    @Test
    fun aCorruptFileFallsBackToTheDefault() =
        runTest {
            file.writeBytes(byteArrayOf(1, 2, 3, 4))

            settings().selection().test { assertThat(awaitItem()).isEqualTo(AiSelection(AiProvider.DEFAULT, AiModelChoice.DEFAULT)) }
        }

    @Test
    fun anUnreadableStoreFallsBackToTheDefault() =
        runTest {
            val unreadable =
                object : DataStore<Preferences> {
                    override val data: Flow<Preferences> = flow { throw IOException("disk unreadable") }

                    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences = error("read only")
                }

            DataStoreAiSettings(unreadable).selection().test {
                assertThat(awaitItem()).isEqualTo(AiSelection(AiProvider.DEFAULT, AiModelChoice.DEFAULT))
                awaitComplete()
            }
        }

    @Test
    fun defaultsToAnthropic() =
        runTest {
            settings().provider.test { assertThat(awaitItem()).isEqualTo(AiProvider.ANTHROPIC) }
        }

    @Test
    fun aChoiceStoredBeforeProvidersExistedStaysAnthropicsChoice() =
        runTest {
            // The format of versions before the provider choice: only the model tier, under "model".
            val legacy = DataStoreAiSettings.preferences(backgroundScope) { file }
            legacy.edit { it[stringPreferencesKey("model")] = "THOROUGH" }

            DataStoreAiSettings(legacy).selection().test {
                assertThat(awaitItem()).isEqualTo(AiSelection(AiProvider.ANTHROPIC, AiModelChoice.THOROUGH))
            }
        }

    @Test
    fun eachProviderKeepsItsOwnModel() =
        runTest {
            val settings = settings()
            settings.setModel(AiProvider.ANTHROPIC, AiModelChoice.THOROUGH)
            settings.setModel(AiProvider.GEMINI, AiModelChoice.FAST)
            settings.setModel(AiProvider.OPENAI, AiModelChoice.BALANCED)

            settings.selection().test {
                assertThat(awaitItem()).isEqualTo(AiSelection(AiProvider.ANTHROPIC, AiModelChoice.THOROUGH))
                settings.setProvider(AiProvider.GEMINI)
                assertThat(awaitItem()).isEqualTo(AiSelection(AiProvider.GEMINI, AiModelChoice.FAST))
                settings.setProvider(AiProvider.OPENAI)
                assertThat(awaitItem()).isEqualTo(AiSelection(AiProvider.OPENAI, AiModelChoice.BALANCED))
            }
            assertThat(String(file.readBytes(), Charsets.ISO_8859_1)).contains("model_openai")
            assertThat(String(file.readBytes(), Charsets.ISO_8859_1)).contains("OPENAI")
        }

    @Test
    fun aNewProviderStartsWithTheDefaultModel() =
        runTest {
            val settings = settings()
            settings.setModel(AiProvider.ANTHROPIC, AiModelChoice.FAST)

            settings.model(AiProvider.GEMINI).test { assertThat(awaitItem()).isEqualTo(AiModelChoice.DEFAULT) }
        }
}
