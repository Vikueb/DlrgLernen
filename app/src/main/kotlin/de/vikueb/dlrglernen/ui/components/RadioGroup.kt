package de.vikueb.dlrglernen.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.ui.theme.Spacing

/** Material's opacity of disabled content. */
internal const val DISABLED_ALPHA = 0.38f

class RadioOption(
    val title: String,
    val description: String?,
    val selected: Boolean,
    val enabled: Boolean = true,
    val onSelect: () -> Unit,
)

/** A titled group of [RadioRows] on a screen. */
@Composable
fun RadioGroup(
    @StringRes title: Int,
    options: List<RadioOption>,
) {
    Text(
        stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(start = Spacing.l, end = Spacing.l, top = Spacing.m).semantics { heading() },
    )
    RadioRows(options, PaddingValues(horizontal = Spacing.l, vertical = Spacing.s))
}

/** Radio rows, each selectable as a whole (at least 56 dp high). */
@Composable
fun RadioRows(
    options: List<RadioOption>,
    rowPadding: PaddingValues,
) = Column(Modifier.selectableGroup()) {
    options.forEach { option ->
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .selectable(selected = option.selected, enabled = option.enabled, role = Role.RadioButton, onClick = option.onSelect)
                .padding(rowPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            RadioButton(selected = option.selected, onClick = null, enabled = option.enabled)
            val alpha = if (option.enabled) 1f else DISABLED_ALPHA
            Column(Modifier.weight(1f).alpha(alpha)) {
                Text(option.title, style = MaterialTheme.typography.bodyLarge)
                option.description?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
