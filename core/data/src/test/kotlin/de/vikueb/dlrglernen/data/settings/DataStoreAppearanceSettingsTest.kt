package de.vikueb.dlrglernen.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.settings.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class DataStoreAppearanceSettingsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file get() = File(folder.root, "app_settings.preferences_pb")

    private fun TestScope.settings() = DataStoreAppearanceSettings(DataStoreAiSettings.preferences(backgroundScope) { file })

    @Test
    fun followsTheSystemUntilAModeIsChosen() =
        runTest {
            settings().themeMode.test { assertThat(awaitItem()).isEqualTo(ThemeMode.SYSTEM) }
        }

    @Test
    fun storesTheChosenModeByName() =
        runTest {
            val settings = settings()
            settings.themeMode.test {
                assertThat(awaitItem()).isEqualTo(ThemeMode.SYSTEM)
                settings.setThemeMode(ThemeMode.DARK)
                assertThat(awaitItem()).isEqualTo(ThemeMode.DARK)
            }
            assertThat(String(file.readBytes(), Charsets.ISO_8859_1)).contains("DARK")
        }

    @Test
    fun anUnreadableStoreFollowsTheSystem() =
        runTest {
            val unreadable =
                object : DataStore<Preferences> {
                    override val data: Flow<Preferences> = flow { throw IOException("disk unreadable") }

                    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences = error("read only")
                }

            DataStoreAppearanceSettings(unreadable).themeMode.test {
                assertThat(awaitItem()).isEqualTo(ThemeMode.SYSTEM)
                awaitComplete()
            }
        }
}
