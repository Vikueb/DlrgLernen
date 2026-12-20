package de.vikueb.dlrglernen.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.unit.Density
import de.vikueb.dlrglernen.ui.theme.DlrgTheme
import de.vikueb.dlrglernen.ui.theme.LocalReducedMotion

/** Sets [content] in the app theme, optionally with a larger font scale or reduced motion. */
fun ComposeContentTestRule.setThemed(
    fontScale: Float = 1f,
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit,
) = setContent {
    DlrgTheme {
        val density = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(density.density, fontScale),
            LocalReducedMotion provides reducedMotion,
            content = content,
        )
    }
}
