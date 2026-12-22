package de.vikueb.dlrglernen.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import de.vikueb.dlrglernen.ui.theme.Spacing

/**
 * The progress of a session under its top bar: a bar and a short [label]. The bar shows [done] of [total], counting
 * the cards finished before the current one (so the first card starts empty); TalkBack reads [description].
 */
@Composable
fun LabeledProgress(
    done: Int,
    total: Int,
    label: String,
    description: String = label,
) = Row(
    Modifier.padding(horizontal = Spacing.l, vertical = Spacing.xs),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(Spacing.m),
) {
    ProgressBar(if (total > 0) done.toFloat() / total else 0f, Modifier.weight(1f), description = description)
    Text(label, style = MaterialTheme.typography.labelMedium)
}
