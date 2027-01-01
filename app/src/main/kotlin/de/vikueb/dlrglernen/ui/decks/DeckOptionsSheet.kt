package de.vikueb.dlrglernen.ui.decks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.exam.ExamSettings
import de.vikueb.dlrglernen.domain.session.StudyOptions
import de.vikueb.dlrglernen.ui.theme.Spacing
import de.vikueb.dlrglernen.ui.tutorial.DeckOptionsTutorial
import de.vikueb.dlrglernen.ui.tutorial.TutorialStop
import de.vikueb.dlrglernen.ui.tutorial.tutorialSheetState

/** The sheet „Lernoptionen“ of a deck; choosing a way to start reports it via [onStart]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeckOptionsSheet(
    state: DeckOptionsState,
    onStart: (DeckStart) -> Unit,
    onDismiss: () -> Unit,
) = ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = tutorialSheetState(TutorialStop.OPTIONS),
) {
    DeckOptionsTutorial(onClose = onDismiss) { DeckOptionsContent(state, onStart) }
}

/**
 * The content of the sheet: the filter „Nur Multiple Choice“ (only for decks that mix card types), regular study
 * with today's counts, free practice, and the exam simulation with its number of questions and pass mark.
 */
@Composable
fun DeckOptionsContent(
    state: DeckOptionsState,
    onStart: (DeckStart) -> Unit,
    modifier: Modifier = Modifier,
) = Column(
    modifier
        .verticalScroll(rememberScrollState())
        .padding(start = Spacing.l, end = Spacing.l, bottom = Spacing.xl),
    verticalArrangement = Arrangement.spacedBy(Spacing.m),
) {
    Column {
        Text(
            stringResource(R.string.deck_options),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        Text(state.deck.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    when (state) {
        is DeckOptionsState.Loading -> {
            val loading = stringResource(R.string.options_loading)
            LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = loading })
        }

        is DeckOptionsState.Failed -> {
            Text(stringResource(R.string.options_load_failed), color = MaterialTheme.colorScheme.error)
        }

        is DeckOptionsState.Loaded -> {
            // Saved per deck, so the choices survive rotation but do not carry over to another deck.
            key(state.deck.id) { LoadedOptions(state.options, state.exam, onStart) }
        }
    }
}

@Composable
private fun LoadedOptions(
    options: StudyOptions,
    exam: ExamSettings?,
    onStart: (DeckStart) -> Unit,
) {
    var multipleChoiceOnly by rememberSaveable { mutableStateOf(false) }
    val filtered = multipleChoiceOnly && options.offersMultipleChoiceFilter
    val counts = if (filtered) options.multipleChoice else options.all
    if (options.offersMultipleChoiceFilter) {
        MultipleChoiceSwitch(options.multipleChoiceCards, multipleChoiceOnly) { multipleChoiceOnly = it }
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Button(
            onClick = { onStart(DeckStart.Study(filtered)) },
            enabled = counts.due + counts.new > 0,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.deck_study)) }
        Supporting(
            if (counts.due + counts.new > 0) {
                stringResource(R.string.deck_due_new, counts.due, counts.new)
            } else {
                stringResource(R.string.deck_done_today)
            },
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        FilledTonalButton(
            onClick = { onStart(DeckStart.Practice(filtered)) },
            enabled = options.activeCards > 0,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.deck_practice)) }
        Supporting(stringResource(R.string.practice_banner))
    }
    HorizontalDivider()
    ExamOptions(options.multipleChoiceCards, exam, onStart)
}

@Composable
private fun MultipleChoiceSwitch(
    count: Int,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) = Row(
    Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(Spacing.m),
) {
    Column(Modifier.weight(1f)) {
        Text(stringResource(R.string.options_multiple_choice_only, count), style = MaterialTheme.typography.bodyLarge)
        Supporting(stringResource(R.string.options_multiple_choice_only_body))
    }
    Switch(checked = checked, onCheckedChange = null)
}

@Composable
internal fun Supporting(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
