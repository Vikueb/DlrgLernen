package de.vikueb.dlrglernen.ui.importing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.merge.ImportStrategy
import de.vikueb.dlrglernen.ui.components.IconNote
import de.vikueb.dlrglernen.ui.theme.Spacing

/** The merge choice (5.4): three options with their exact consequences, none preselected. */
@Composable
internal fun ColumnScope.MergeStep(
    state: ImportUiState.Merging,
    actions: ImportActions,
) {
    val file = state.preview
    val saving = state.save == SaveState.SAVING
    Text(
        stringResource(R.string.merge_title, state.stored.title),
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.semantics { heading() },
    )
    Text(
        stringResource(R.string.merge_compare, state.stored.activeCards, state.stored.version, file.stats.cards, file.deck.version),
        style = MaterialTheme.typography.bodyMedium,
    )
    if (file.deck.version < state.stored.version) IconNote(R.drawable.ic_info, stringResource(R.string.merge_older))
    Column(Modifier.selectableGroup()) {
        state.options.forEach { option ->
            MergeOptionRow(
                option,
                selected = option.strategy == state.selected,
                enabled = !saving,
            ) { actions.selectStrategy(option.strategy) }
        }
    }
    Text(
        stringResource(R.string.merge_archived_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    SaveStatus(state.save)
    val option = state.selectedOption
    val replaces = option?.strategy == ImportStrategy.REPLACE && option.summary.removed > 0
    val label =
        when {
            state.save == SaveState.FAILED -> R.string.retry
            option?.changes == false -> R.string.merge_done
            replaces -> R.string.merge_replace
            else -> R.string.merge_confirm
        }
    DangerButton(stringResource(label), actions::merge, enabled = option != null && !saving, danger = replaces)
}

@Composable
private fun MergeOptionRow(
    option: MergeOption,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
) = Row(
    Modifier
        .fillMaxWidth()
        .heightIn(min = 56.dp)
        .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
        .padding(vertical = Spacing.s),
    horizontalArrangement = Arrangement.spacedBy(Spacing.m),
) {
    RadioButton(selected = selected, onClick = null, enabled = enabled)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        val (title, body) =
            when (option.strategy) {
                ImportStrategy.EXTEND -> R.string.merge_extend to R.string.merge_extend_body
                ImportStrategy.UPDATE -> R.string.merge_update to R.string.merge_update_body
                ImportStrategy.REPLACE -> R.string.merge_replace to R.string.merge_replace_body
            }
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        MergeSummaryText(option)
    }
}

@Composable
private fun MergeSummaryText(option: MergeOption) {
    val summary = option.summary
    if (!option.changes) {
        Text(stringResource(R.string.merge_no_changes), style = MaterialTheme.typography.bodyMedium)
        return
    }
    when (option.strategy) {
        ImportStrategy.EXTEND -> {
            Text(
                stringResource(R.string.merge_summary_extend, summary.added, summary.updated, summary.unchanged),
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        ImportStrategy.UPDATE -> {
            Text(
                stringResource(R.string.merge_summary, summary.added, summary.updated, summary.archived, summary.unchanged),
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        ImportStrategy.REPLACE -> {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painterResource(R.drawable.ic_warning),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    stringResource(R.string.merge_summary_replace, summary.removed, summary.added),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
