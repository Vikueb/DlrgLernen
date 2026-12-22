package de.vikueb.dlrglernen.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.settings.ThemeMode
import de.vikueb.dlrglernen.testing.FakeAppearanceSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class AppThemeTest {
    @get:Rule
    val compose = createComposeRule()

    private val settings = FakeAppearanceSettings()
    private var scheme: ColorScheme? = null

    private fun show() = compose.setContent { AppTheme(settings) { scheme = MaterialTheme.colorScheme } }

    @Test
    fun aChosenModeAppliesAtOnce() {
        show()
        settings.themeMode.value = ThemeMode.DARK
        compose.waitForIdle()
        assertThat(scheme).isEqualTo(DarkColors)

        settings.themeMode.value = ThemeMode.LIGHT
        compose.waitForIdle()
        assertThat(scheme).isEqualTo(LightColors)
    }

    @Test
    @Config(qualifiers = "night")
    fun theSystemModeFollowsTheDevice() {
        show()
        compose.waitForIdle()
        assertThat(scheme).isEqualTo(DarkColors)

        settings.themeMode.value = ThemeMode.LIGHT
        compose.waitForIdle()
        assertThat(scheme).isEqualTo(LightColors)
    }
}
