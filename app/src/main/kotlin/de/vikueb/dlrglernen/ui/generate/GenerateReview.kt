package de.vikueb.dlrglernen.ui.generate

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.domain.model.TextField
import de.vikueb.dlrglernen.ui.components.Banner
import de.vikueb.dlrglernen.ui.components.contentWidth
import de.vikueb.dlrglernen.ui.importing.SaveState
import de.vikueb.dlrglernen.ui.importing.SaveStatus
import de.vikueb.dlrglernen.ui.theme.Spacing

@Composable
internal fun SelectAllAction(
    state: GenerateUiState.Review,
    actions: GenerateActions,
) {
    val all = state.selected.size == state.cards.size
    TextButton(onClick = { actions.selectAll(!all) }, enabled = state.save != SaveState.SAVING) {
        Text(stringResource(if (all) R.string.review_select_none else R.string.review_select_all))
    }
}

@Composable
internal fun ReviewContent(
    state: GenerateUiState.Review,
    actions: GenerateActions,
    modifier: Modifier,
) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(Spacing.l),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        item { ReviewSummary(state, Modifier.contentWidth()) }
        items(state.cards, key = { it.id.value }) { card ->
            ReviewCard(card, card.id in state.selected, { actions.toggle(card.id) }, { editing = card.id.value }, Modifier.contentWidth())
        }
    }
    state.cards.firstOrNull { it.id.value == editing }?.let { card ->
        EditDialog(card, onApply = { question, answer -> actions.edit(card.id, question, answer) }, onDismiss = { editing = null })
    }
    state.confirmation?.let { ConfirmAddDialog(it, actions) }
}

@Composable
private fun ReviewSummary(
    state: GenerateUiState.Review,
    modifier: Modifier,
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
    Text(
        pluralStringResource(R.plurals.review_count, state.cards.size, state.cards.size, state.multipleChoice),
        style = MaterialTheme.typography.titleMedium,
    )
    val dropped =
        listOfNotNull(
            state.rejected.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.review_rejected, it, it) },
            state.duplicates.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.review_duplicates, it, it) },
        ) + state.skipped.map { stringResource(R.string.review_skipped, it.first, it.last) } +
            listOfNotNull(
                state.skippedSections.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.review_skipped_sections, it, it) },
                state.incomplete.takeIf { it.isNotEmpty() }?.let {
                    pluralStringResource(R.plurals.review_incomplete, it.size, it.joinToString(", "))
                },
            )
    if (dropped.isNotEmpty()) Text(dropped.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
    if (state.limitReached) Text(stringResource(R.string.review_limit), style = MaterialTheme.typography.bodyMedium)
    Banner(R.drawable.ic_warning, MaterialTheme.colorScheme.tertiaryContainer) {
        Text(stringResource(R.string.review_warning), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ReviewCard(
    card: Card,
    selected: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier,
) = Surface(modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f).toggleable(selected, role = Role.Checkbox, onValueChange = { onToggle() }).padding(Spacing.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                Checkbox(checked = selected, onCheckedChange = null)
                Column(Modifier.weight(1f)) {
                    Text(
                        card.question,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = if (expanded) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(if (card.content is MultipleChoice) R.string.review_type_mc else R.string.review_type_qa),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = { expanded = !expanded }) {
                Icon(
                    painterResource(if (expanded) R.drawable.ic_expand_less else R.drawable.ic_expand_more),
                    contentDescription = stringResource(if (expanded) R.string.review_hide else R.string.review_show),
                )
            }
        }
        if (expanded) {
            HorizontalDivider()
            Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                CardBody(card)
                TextButton(onClick = onEdit, modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.review_edit)) }
            }
        }
    }
}

@Composable
private fun CardBody(card: Card) =
    when (val content = card.content) {
        is QuestionAnswer -> {
            Text(content.answer, style = MaterialTheme.typography.bodyMedium)
        }

        is MultipleChoice -> {
            content.options.forEachIndexed { index, option ->
                Text("${if (index in content.correctIndices) "✓" else "–"} $option", style = MaterialTheme.typography.bodyMedium)
            }
            content.explanation?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }

/** The editable second text: the answer, or the explanation of a multiple-choice card. */
private val Card.secondText: String
    get() =
        when (val content = content) {
            is QuestionAnswer -> content.answer
            is MultipleChoice -> content.explanation.orEmpty()
        }

@Composable
private fun EditDialog(
    card: Card,
    onApply: (String, String) -> Unit,
    onDismiss: () -> Unit,
) = Dialog(onDismissRequest = onDismiss) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        EditCardForm(card, onApply, onDismiss, Modifier.padding(Spacing.xl))
    }
}

/** The content of the edit dialog, kept separate so it can be tested (Robolectric never idles with a text field in a dialog window). */
@Composable
internal fun EditCardForm(
    card: Card,
    onApply: (String, String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
    var question by rememberSaveable(card.id.value) { mutableStateOf(card.question) }
    var answer by rememberSaveable(card.id.value) { mutableStateOf(card.secondText) }
    val questionValid = TextField.QUESTION.violation(question.trim()) == null
    val answerValid =
        if (card.content is QuestionAnswer) {
            TextField.ANSWER.violation(answer.trim()) == null
        } else {
            answer.isBlank() || TextField.EXPLANATION.violation(answer.trim()) == null
        }
    Text(stringResource(R.string.review_edit), style = MaterialTheme.typography.headlineSmall)
    OutlinedTextField(
        question,
        { question = it },
        label = { Text(stringResource(R.string.field_question)) },
        isError = !questionValid,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        answer,
        { answer = it },
        label = { Text(stringResource(if (card.content is QuestionAnswer) R.string.field_answer else R.string.field_explanation)) },
        isError = !answerValid,
        modifier = Modifier.fillMaxWidth(),
    )
    Row(Modifier.align(Alignment.End)) {
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        TextButton(onClick = {
            onDismiss()
            onApply(question, answer)
        }, enabled = questionValid && answerValid) { Text(stringResource(R.string.review_edit_apply)) }
    }
}

@Composable
private fun ConfirmAddDialog(
    confirmation: AddConfirmation,
    actions: GenerateActions,
) = AlertDialog(
    onDismissRequest = actions::cancelAdd,
    title = { Text(stringResource(R.string.review_add_title)) },
    text = {
        Text(
            pluralStringResource(
                R.plurals.review_add_confirm,
                confirmation.added,
                confirmation.added,
                confirmation.deckTitle,
                confirmation.existing,
            ),
        )
    },
    confirmButton = { TextButton(onClick = actions::confirmAdd) { Text(stringResource(R.string.review_add)) } },
    dismissButton = { TextButton(onClick = actions::cancelAdd) { Text(stringResource(R.string.action_cancel)) } },
)

@Composable
internal fun ReviewSaveBar(
    state: GenerateUiState.Review,
    actions: GenerateActions,
) = Surface(tonalElevation = 3.dp) {
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(Spacing.m),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.contentWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            SaveStatus(state.save, R.string.review_save_failed)
            val count = state.selected.size
            Button(onClick = actions::save, enabled = count > 0 && state.save != SaveState.SAVING, modifier = Modifier.fillMaxWidth()) {
                Text(pluralStringResource(R.plurals.review_save, count, count))
            }
        }
    }
}
