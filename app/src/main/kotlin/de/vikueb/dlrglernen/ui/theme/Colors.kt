package de.vikueb.dlrglernen.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * The DLRG colour roles (no dynamic colour: the brand colours and the meaning of the containers, yellow = important
 * note, must stay recognisable). Every text/background pair is checked for WCAG contrast in docs/design/phase3-ui.md.
 */
internal val LightColors =
    lightColorScheme(
        primary = Color(0xFFC8000F),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFFFDAD6),
        onPrimaryContainer = Color(0xFF410002),
        secondary = Color(0xFF003F8A),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFD8E2FF),
        onSecondaryContainer = Color(0xFF001A41),
        tertiary = Color(0xFF685F00),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFFFED00),
        onTertiaryContainer = Color(0xFF1F1C00),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        surface = Color(0xFFFFFBFF),
        onSurface = Color(0xFF201A19),
        background = Color(0xFFFFFBFF),
        onBackground = Color(0xFF201A19),
        surfaceContainer = Color(0xFFF7ECEA),
        onSurfaceVariant = Color(0xFF534341),
        outline = Color(0xFF857371),
    )

internal val DarkColors =
    darkColorScheme(
        primary = Color(0xFFFFB4AB),
        onPrimary = Color(0xFF690005),
        primaryContainer = Color(0xFF93000A),
        onPrimaryContainer = Color(0xFFFFDAD6),
        secondary = Color(0xFFADC6FF),
        onSecondary = Color(0xFF002E69),
        secondaryContainer = Color(0xFF004494),
        onSecondaryContainer = Color(0xFFD8E2FF),
        tertiary = Color(0xFFE6D300),
        onTertiary = Color(0xFF363100),
        tertiaryContainer = Color(0xFF4F4800),
        onTertiaryContainer = Color(0xFFFFED00),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        surface = Color(0xFF201A19),
        onSurface = Color(0xFFEDE0DE),
        background = Color(0xFF201A19),
        onBackground = Color(0xFFEDE0DE),
        surfaceContainer = Color(0xFF2D2625),
        onSurfaceVariant = Color(0xFFD8C2BF),
        outline = Color(0xFFA08C8A),
    )

/** Green for a known card: its button and swiping it away (Material 3 has no such role); its counterpart is `error`. */
data class KnownColors(
    val color: Color,
    val onColor: Color,
)

internal val LightKnownColors = KnownColors(color = Color(0xFF1B6E2D), onColor = Color(0xFFFFFFFF))
internal val DarkKnownColors = KnownColors(color = Color(0xFF8BD99A), onColor = Color(0xFF00390F))

/** Provided by [DlrgTheme]. */
val LocalKnownColors = staticCompositionLocalOf { LightKnownColors }
