package de.vikueb.dlrglernen.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ColorsTest {
    @Test
    fun lightSchemeUsesTheSpecifiedRoles() =
        assertRoles(
            LightColors,
            "C8000F FFFFFF FFDAD6 410002 003F8A FFFFFF D8E2FF 001A41 685F00 FFFFFF FFED00 1F1C00 " +
                "BA1A1A FFFFFF FFDAD6 410002 FFFBFF 201A19 FFFBFF 201A19 F7ECEA 534341 857371",
        )

    @Test
    fun darkSchemeUsesTheSpecifiedRoles() =
        assertRoles(
            DarkColors,
            "FFB4AB 690005 93000A FFDAD6 ADC6FF 002E69 004494 D8E2FF E6D300 363100 4F4800 FFED00 " +
                "FFB4AB 690005 93000A FFDAD6 201A19 EDE0DE 201A19 EDE0DE 2D2625 D8C2BF A08C8A",
        )

    // Text buttons and links use primary on every container a card or banner has (found by the ATF check: #E30613
    // had 4.22 on surfaceContainer and 3.78 on secondaryContainer).
    @Test
    fun primaryTextIsReadableOnEveryLightContainer() =
        with(LightColors) {
            listOf(surface, surfaceContainer, primaryContainer, secondaryContainer, tertiaryContainer, errorContainer).forEach {
                assertThat(contrast(primary, it)).isAtLeast(4.5)
            }
        }

    @Test
    fun theGreenForKnownCardsIsReadableInBothThemes() {
        assertThat(contrast(LightKnownColors.color, LightKnownColors.onColor)).isAtLeast(4.5)
        assertThat(contrast(DarkKnownColors.color, DarkKnownColors.onColor)).isAtLeast(4.5)
    }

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

private fun contrast(
    a: Color,
    b: Color,
): Double {
    val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
    return (light + 0.05) / (dark + 0.05)
}

private fun Color.hex() = "%06X".format(toArgb() and 0xFFFFFF)
