package de.vikueb.dlrglernen.ui.decks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.exam.ExamSettings
import de.vikueb.dlrglernen.domain.exam.examSizes
import de.vikueb.dlrglernen.domain.exam.initialExamSettings
import de.vikueb.dlrglernen.domain.exam.parseExamQuestions
import de.vikueb.dlrglernen.domain.exam.parsePassPercent
import de.vikueb.dlrglernen.ui.theme.Spacing

/** Longest input of the number fields: enough for any deck, short enough not to overflow. */
private const val MAX_DIGITS = 4

/**
 * The exam part of „Lernoptionen“: the number of questions (presets 20 / 30 / 50 / Alle or an own number up to
 * [available]) and the pass mark in percent, starting with [initial] (the last values of this deck or the defaults).
 * Invalid input is explained under its field and blocks the start.
 */
@Composable
internal fun ExamOptions(
    available: Int,
    initial: ExamSettings?,
    onStart: (DeckStart) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
    Text(stringResource(R.string.exam_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
    if (available == 0) {
        Supporting(stringResource(R.string.exam_no_questions))
        return@Column
    }
    Supporting(stringResource(R.string.exam_body))
    val start = initial ?: initialExamSettings(null, null, available)
    val sizes = examSizes(available)
    // A preset or an own number, never both: choosing one clears the other.
    var preset by rememberSaveable { mutableStateOf(start.questions.takeIf { it in sizes }) }
    var custom by rememberSaveable { mutableStateOf(if (start.questions in sizes) "" else start.questions.toString()) }
    var mark by rememberSaveable { mutableStateOf(start.passPercent.toString()) }
    val questions = if (custom.isEmpty()) preset else parseExamQuestions(custom, available)
    val passPercent = parsePassPercent(mark)
    val focus = LocalFocusManager.current

    Text(stringResource(R.string.exam_size_label, available), style = MaterialTheme.typography.labelLarge)
    // Single choice: segmented buttons are radio buttons for accessibility services (filter chips would be checkboxes).
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        sizes.forEachIndexed { index, size ->
            SegmentedButton(
                selected = custom.isEmpty() && size == preset,
                onClick = {
                    preset = size
                    custom = ""
                },
                shape = SegmentedButtonDefaults.itemShape(index, sizes.size),
                label = { Text(if (size == available) stringResource(R.string.exam_size_all) else size.toString()) },
            )
        }
    }
    NumberField(
        value = custom,
        onValueChange = {
            custom = it
            if (it.isNotEmpty()) preset = null
        },
        label = stringResource(R.string.exam_custom_size),
        hint = stringResource(R.string.exam_custom_size_hint, available),
        error = stringResource(R.string.exam_size_error, available).takeIf { questions == null },
        imeAction = ImeAction.Next,
    )
    NumberField(
        value = mark,
        onValueChange = { mark = it },
        label = stringResource(R.string.exam_pass_mark_label),
        hint = stringResource(R.string.exam_pass_mark_hint),
        error = stringResource(R.string.exam_pass_mark_error).takeIf { passPercent == null },
        imeAction = ImeAction.Done,
        onDone = { focus.clearFocus() },
    )
    OutlinedButton(
        onClick = { if (questions != null && passPercent != null) onStart(DeckStart.Exam(questions, passPercent)) },
        enabled = questions != null && passPercent != null,
        modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(R.string.exam_start)) }
}

/** A digits-only field with the number keyboard; [error] replaces the [hint] and is announced as the field's error. */
@Composable
private fun NumberField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    hint: String,
    error: String?,
    imeAction: ImeAction,
    onDone: () -> Unit = {},
) = OutlinedTextField(
    value = value,
    onValueChange = { onValueChange(it.filter { c -> c in '0'..'9' }.take(MAX_DIGITS)) },
    label = { Text(label) },
    supportingText = { Text(error ?: hint) },
    isError = error != null,
    singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = imeAction),
    keyboardActions = KeyboardActions(onDone = { onDone() }),
    modifier = Modifier.fillMaxWidth().semantics { if (error != null) error(error) },
)
