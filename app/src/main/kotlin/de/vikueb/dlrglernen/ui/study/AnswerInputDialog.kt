package de.vikueb.dlrglernen.ui.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.settings.AnswerInput
import de.vikueb.dlrglernen.ui.components.RadioOption
import de.vikueb.dlrglernen.ui.components.RadioRows
import de.vikueb.dlrglernen.ui.theme.Spacing

/** The ways to answer a card, for the settings and the one-time question. */
@Composable
fun answerInputOptions(
    selected: AnswerInput,
    onSelect: (AnswerInput) -> Unit,
): List<RadioOption> =
    AnswerInput.entries.map { input ->
        val (title, description) =
            when (input) {
                AnswerInput.BOTH -> R.string.answer_input_both to R.string.answer_input_both_body
                AnswerInput.SWIPE -> R.string.answer_input_swipe to R.string.answer_input_swipe_body
                AnswerInput.BUTTONS -> R.string.answer_input_buttons to R.string.answer_input_buttons_body
            }
        RadioOption(stringResource(title), stringResource(description), input == selected) { onSelect(input) }
    }

/** Asks once how to answer cards; dismissing it keeps the default. */
@Composable
fun AnswerInputDialog(onChoose: (AnswerInput) -> Unit) {
    var selected by rememberSaveable { mutableStateOf(AnswerInput.DEFAULT) }
    AlertDialog(
        onDismissRequest = { onChoose(AnswerInput.DEFAULT) },
        title = { Text(stringResource(R.string.answer_input_question)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Text(stringResource(R.string.answer_input_explanation))
                RadioRows(answerInputOptions(selected) { selected = it }, PaddingValues(vertical = Spacing.s))
                Text(stringResource(R.string.answer_input_settings_note))
            }
        },
        confirmButton = { TextButton(onClick = { onChoose(selected) }) { Text(stringResource(R.string.answer_input_confirm)) } },
    )
}
