package de.vikueb.dlrglernen.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ColorsTest {
    @Test
    fun lightSchemeUsesTheSpecifiedRoles() =
        assertRoles(
            LightColors,
            "E30613 FFFFFF FFDAD6 410002 003F8A FFFFFF D8E2FF 001A41 685F00 FFFFFF FFED00 1F1C00 " +
                "BA1A1A FFFFFF FFDAD6 410002 FFFBFF 201A19 FFFBFF 201A19 F7ECEA 534341 857371",
        )

    @Test
    fun darkSchemeUsesTheSpecifiedRoles() =
        assertRoles(
            DarkColors,
            "FFB4AB 690005 93000A FFDAD6 ADC6FF 002E69 004494 D8E2FF E6D300 363100 4F4800 FFED00 " +
                "FFB4AB 690005 93000A FFDAD6 201A19 EDE0DE 201A19 EDE0DE 2D2625 D8C2BF A08C8A",
        )

    private fun assertRoles(
        scheme: ColorScheme,
        expected: String,
    ) {
        val actual =
            with(scheme) {
                listOf(
                    primary,
                    onPrimary,
                    primaryContainer,
                    onPrimaryContainer,
                    secondary,
                    onSecondary,
                    secondaryContainer,
                    onSecondaryContainer,
                    tertiary,
                    onTertiary,
                    tertiaryContainer,
                    onTertiaryContainer,
                    error,
                    onError,
                    errorContainer,
                    onErrorContainer,
                    surface,
                    onSurface,
                    background,
                    onBackground,
                    surfaceContainer,
                    onSurfaceVariant,
                    outline,
                )
            }
        assertThat(actual.map(Color::hex)).containsExactlyElementsIn(expected.split(" ")).inOrder()
    }
}

private fun Color.hex() = "%06X".format(toArgb() and 0xFFFFFF)
