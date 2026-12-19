package de.vikueb.dlrglernen.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DlrgRed = Color(0xFFE30613)
private val DlrgYellow = Color(0xFFFFED00)
private val DlrgBlue = Color(0xFF003F8A)

private val LightColors = lightColorScheme(primary = DlrgRed, secondary = DlrgBlue, tertiary = DlrgYellow)
private val DarkColors = darkColorScheme(primary = Color(0xFFFF8A80), secondary = Color(0xFF90B4FF), tertiary = DlrgYellow)

@Composable
fun DlrgTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors, content = content)
}
