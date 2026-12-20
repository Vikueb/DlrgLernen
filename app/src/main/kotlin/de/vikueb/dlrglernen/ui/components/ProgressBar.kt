package de.vikueb.dlrglernen.ui.components

import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription

/**
 * A determinate progress bar without the M3 stop dot, on a neutral track (the default track dominates in the dark
 * theme). [description] is what TalkBack reads instead of a bare percentage, e.g. "3 von 10 Karten".
 */
@Composable
fun ProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    description: String? = null,
) = LinearProgressIndicator(
    progress = { progress },
    modifier = modifier.semantics { description?.let { stateDescription = it } },
    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    drawStopIndicator = {},
)
