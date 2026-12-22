package de.vikueb.dlrglernen.ui.study

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.ui.components.CardLabel
import de.vikueb.dlrglernen.ui.theme.Spacing

/**
 * The question with its options: radio buttons for one correct answer, checkboxes for several ([severalAnswersNote]
 * above them); marked once checked. The verdict line is a persistent live region, so TalkBack reads it when it
 * appears; [showVerdict] false leaves it out (in a list of wrong answers it would say the same everywhere).
 */
@Composable
fun MultipleChoiceQuestion(
    content: MultipleChoice,
    phase: StudyPhase,
    onToggle: (Int) -> Unit,
    modifier: Modifier = Modifier,
    questionModifier: Modifier = Modifier,
    showVerdict: Boolean = true,
    severalAnswersNote: String = stringResource(R.string.study_mc_multiple),
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
    Text(content.question, style = MaterialTheme.typography.titleLarge, modifier = questionModifier)
    if (content.hasSeveralAnswers) Text(severalAnswersNote, style = MaterialTheme.typography.bodyMedium)
    val selected =
        when (phase) {
            is StudyPhase.Choosing -> phase.selected
            is StudyPhase.Checked -> phase.selected
            else -> emptySet()
        }
    if (showVerdict) {
        Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            if (phase.revealed) {
                Text(
                    stringResource(if (content.isAnsweredBy(selected)) R.string.study_mc_correct else R.string.study_mc_wrong),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        content.options.forEachIndexed { index, option ->
            val mark = if (phase.revealed) OptionMark.of(index in content.correctIndices, index in selected) else null
            OptionRow(option, index in selected, content.hasSeveralAnswers, !phase.revealed, mark) { onToggle(index) }
        }
    }
    if (phase.revealed) {
        content.explanation?.let {
            CardLabel(R.string.study_explanation)
            Text(it, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun OptionRow(
    text: String,
    selected: Boolean,
    checkbox: Boolean,
    enabled: Boolean,
    mark: OptionMark?,
    onToggle: () -> Unit,
) = Surface(
    color = mark?.container() ?: Color.Transparent,
    contentColor = mark?.let { contentColorFor(it.container()) } ?: LocalContentColor.current,
    shape = MaterialTheme.shapes.small,
) {
    val role = if (checkbox) Role.Checkbox else Role.RadioButton
    val interaction =
        when {
            // Locked once checked: no click, but not announced as disabled either.
            !enabled -> {
                Modifier.semantics(mergeDescendants = true) {
                    this.role = role
                    if (checkbox) toggleableState = ToggleableState(selected) else this.selected = selected
                }
            }

            checkbox -> {
                Modifier.toggleable(value = selected, role = role, onValueChange = { onToggle() })
            }

            else -> {
                Modifier.selectable(selected = selected, role = role, onClick = onToggle)
            }
        }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(interaction)
            .padding(horizontal = Spacing.s, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        // Only the row is disabled once checked; the controls keep full colour so the choice stays legible.
        if (checkbox) Checkbox(checked = selected, onCheckedChange = null) else RadioButton(selected, onClick = null)
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        mark?.let {
            Icon(painterResource(it.icon), contentDescription = null)
            Text(stringResource(it.label), style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** How a checked option is marked: always icon and label, the colour only supports them. */
private enum class OptionMark(
    @param:DrawableRes val icon: Int,
    @param:StringRes val label: Int,
) {
    CORRECT(R.drawable.ic_check, R.string.study_option_correct),
    MISSED(R.drawable.ic_check, R.string.study_option_missed),
    WRONG(R.drawable.ic_close, R.string.study_option_wrong),
    ;

    @Composable
    fun container(): Color = if (this == WRONG) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer

    companion object {
        fun of(
            correct: Boolean,
            selected: Boolean,
        ): OptionMark? =
            when {
                correct && selected -> CORRECT
                correct -> MISSED
                selected -> WRONG
                else -> null
            }
    }
}
