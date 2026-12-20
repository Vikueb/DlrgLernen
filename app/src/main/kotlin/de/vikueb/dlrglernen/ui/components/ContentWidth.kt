package de.vikueb.dlrglernen.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.max
import de.vikueb.dlrglernen.ui.theme.Spacing

/** Full width up to [Spacing.maxContentWidth], centred horizontally. */
fun Modifier.contentWidth(): Modifier = fillMaxWidth().wrapContentWidth().widthIn(max = Spacing.maxContentWidth).fillMaxWidth()

/**
 * The horizontal padding that centres content of at most [Spacing.maxContentWidth] in [maxWidth], at least the screen
 * margin; for lists that should scroll across the whole width.
 */
fun contentPadding(maxWidth: Dp): Dp = Spacing.l + max(Dp(0f), (maxWidth - Spacing.maxContentWidth) / 2)
