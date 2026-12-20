package de.vikueb.dlrglernen.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.Modifier
import de.vikueb.dlrglernen.ui.theme.Spacing

/** Full width up to [Spacing.maxContentWidth], centred horizontally. */
fun Modifier.contentWidth(): Modifier = fillMaxWidth().wrapContentWidth().widthIn(max = Spacing.maxContentWidth).fillMaxWidth()
