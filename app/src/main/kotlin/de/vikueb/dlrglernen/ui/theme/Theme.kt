package de.vikueb.dlrglernen.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** Material 3 with the DLRG colours, the default type scale and shapes; light/dark follows the system unless set. */
@Composable
fun DlrgTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) { context.prefersReducedMotion() }
    CompositionLocalProvider(
        LocalReducedMotion provides reducedMotion,
        LocalKnownColors provides if (darkTheme) DarkKnownColors else LightKnownColors,
    ) {
        MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors, content = content)
    }
}
