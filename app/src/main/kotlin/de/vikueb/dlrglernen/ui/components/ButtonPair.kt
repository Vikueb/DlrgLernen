package de.vikueb.dlrglernen.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import de.vikueb.dlrglernen.ui.theme.Spacing

/** From this font scale on, buttons side by side are stacked or wrapped. */
internal const val LARGE_FONT_SCALE = 1.5f

/**
 * Two equally wide buttons side by side, stacked (second on top, the main action first in reach) with large fonts.
 * Each slot receives the modifier for its button.
 */
@Composable
fun ButtonPair(
    first: @Composable (Modifier) -> Unit,
    second: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (LocalDensity.current.fontScale >= LARGE_FONT_SCALE) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            second(Modifier.fillMaxWidth())
            first(Modifier.fillMaxWidth())
        }
    } else {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            val weighted: RowScope.() -> Modifier = { Modifier.weight(1f) }
            first(weighted())
            second(weighted())
        }
    }
}
