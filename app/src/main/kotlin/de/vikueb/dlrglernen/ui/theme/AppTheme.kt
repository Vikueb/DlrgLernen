package de.vikueb.dlrglernen.ui.theme

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.vikueb.dlrglernen.domain.settings.AppearanceSettings
import de.vikueb.dlrglernen.domain.settings.ThemeMode
import kotlinx.coroutines.flow.catch

/**
 * [DlrgTheme] in the design chosen in [settings], applied as soon as it changes. Draws nothing until the choice is
 * read (a few milliseconds), so a fixed design never flashes in the other one. The system bars' icons follow it.
 */
@Composable
fun AppTheme(
    settings: AppearanceSettings,
    content: @Composable () -> Unit,
) {
    val modes = remember(settings) { settings.themeMode.catch { emit(ThemeMode.DEFAULT) } }
    val mode by modes.collectAsStateWithLifecycle(initialValue = null)
    val dark = mode?.isDark(isSystemInDarkTheme()) ?: return
    val activity = LocalActivity.current as? ComponentActivity
    LaunchedEffect(activity, dark) {
        activity?.enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
            navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { dark },
        )
    }
    DlrgTheme(darkTheme = dark, content = content)
}

/** The scrims [enableEdgeToEdge] uses by default behind three-button navigation. */
private val LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
