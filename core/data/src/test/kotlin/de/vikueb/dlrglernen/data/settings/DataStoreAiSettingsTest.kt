package de.vikueb.dlrglernen.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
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
            settings().model.test { assertThat(awaitItem()).isEqualTo(AiModelChoice.BALANCED) }
        }

    @Test
    fun storesTheChoiceByName() =
        runTest {
            val settings = settings()
            settings.model.test {
                assertThat(awaitItem()).isEqualTo(AiModelChoice.BALANCED)
                settings.setModel(AiModelChoice.FAST)
                assertThat(awaitItem()).isEqualTo(AiModelChoice.FAST)
            }
            assertThat(String(file.readBytes(), Charsets.ISO_8859_1)).contains("FAST")
        }

    @Test
    fun aCorruptFileFallsBackToTheDefault() =
        runTest {
            file.writeBytes(byteArrayOf(1, 2, 3, 4))

            settings().model.test { assertThat(awaitItem()).isEqualTo(AiModelChoice.DEFAULT) }
        }

    @Test
    fun anUnreadableStoreFallsBackToTheDefault() =
        runTest {
            val unreadable =
                object : DataStore<Preferences> {
                    override val data: Flow<Preferences> = flow { throw IOException("disk unreadable") }

                    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences = error("read only")
                }

            DataStoreAiSettings(unreadable).model.test {
                assertThat(awaitItem()).isEqualTo(AiModelChoice.DEFAULT)
                awaitComplete()
            }
        }
}
