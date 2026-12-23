package de.vikueb.dlrglernen.ui.exam

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.exam.ExamAnswer
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.ui.components.BackTopAppBar
import de.vikueb.dlrglernen.ui.components.Banner
import de.vikueb.dlrglernen.ui.components.ButtonPair
import de.vikueb.dlrglernen.ui.components.ConfirmDeleteDialog
import de.vikueb.dlrglernen.ui.components.ContentFlagBanners
import de.vikueb.dlrglernen.ui.components.ErrorState
import de.vikueb.dlrglernen.ui.components.LabeledProgress
import de.vikueb.dlrglernen.ui.components.ProgressBar
import de.vikueb.dlrglernen.ui.components.SessionStatus
import de.vikueb.dlrglernen.ui.components.SessionStatusView
import de.vikueb.dlrglernen.ui.components.SourceReference
import de.vikueb.dlrglernen.ui.components.StateAction
import de.vikueb.dlrglernen.ui.components.contentPadding
import de.vikueb.dlrglernen.ui.components.contentWidth
import de.vikueb.dlrglernen.ui.exam.ExamUiState.Answering
import de.vikueb.dlrglernen.ui.study.MultipleChoiceQuestion
import de.vikueb.dlrglernen.ui.study.StudyPhase
import de.vikueb.dlrglernen.ui.theme.Spacing

/**
 * The exam simulation: one question after another without feedback, then the result with the wrong answers.
 * Leaving an exam in progress asks first; [onPracticeWrong] practises the wrong answers.
 */
@Composable
fun ExamScreen(
    state: ExamUiState,
    actions: ExamActions,
    onBack: () -> Unit,
    onPracticeWrong: (List<CardId>) -> Unit,
) {
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    var confirmSubmit by rememberSaveable { mutableStateOf(false) }
    val answering = state as? Answering
    BackHandler(enabled = answering != null) { confirmDiscard = true }
    Scaffold(
        topBar = {
            Column {
                BackTopAppBar(
                    stringResource(R.string.exam_top_title),
                    onBack = { if (answering != null) confirmDiscard = true else onBack() },
                    subtitle = state.deckTitle,
                ) {
                    // On the last question the bottom bar offers it already.
                    if (answering != null && !answering.isLast) {
                        TextButton(onClick = { confirmSubmit = true }) { Text(stringResource(R.string.exam_submit)) }
                    }
                }
                answering?.let { ExamProgress(it) }
            }
        },
        bottomBar = { answering?.let { ExamActionBar(it, actions, onSubmit = { confirmSubmit = true }) } },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        val back = StateAction(stringResource(R.string.navigate_back), onBack)
        when (state) {
            ExamUiState.Loading -> SessionStatusView(SessionStatus.LOADING, onBack, modifier)
            ExamUiState.NotFound -> SessionStatusView(SessionStatus.NOT_FOUND, onBack, modifier)
            ExamUiState.LoadFailed -> SessionStatusView(SessionStatus.LOAD_FAILED, onBack, modifier)
            ExamUiState.NoQuestions -> ErrorState(stringResource(R.string.exam_no_questions), modifier, action = back)
            ExamUiState.Gone -> ErrorState(stringResource(R.string.exam_gone), modifier, action = back)
            is Answering -> key(state.index) { Question(state, actions, modifier) }
            is ExamUiState.Result -> Result(state, onBack, onPracticeWrong, modifier)
        }
    }
    if (confirmDiscard && answering != null) {
        ConfirmDeleteDialog(
            stringResource(R.string.exam_discard_title),
            stringResource(R.string.exam_discard_body),
            onConfirm = onBack,
            onDismiss = { confirmDiscard = false },
            confirm = stringResource(R.string.exam_discard_confirm),
            dismiss = stringResource(R.string.exam_discard_keep),
        )
    }
    if (confirmSubmit && answering != null) SubmitDialog(answering.unanswered, actions, onDismiss = { confirmSubmit = false })
}

private val ExamUiState.deckTitle: String?
    get() =
        when (this) {
            is Answering -> deckTitle
            is ExamUiState.Result -> deckTitle
            else -> null
        }

@Composable
private fun ExamProgress(state: Answering) {
    LabeledProgress(state.index, state.total, label = stringResource(R.string.exam_progress, state.index + 1, state.total))
}

@Composable
private fun Question(
    state: Answering,
    actions: ExamActions,
    modifier: Modifier,
) = Column(
    modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .contentWidth()
        .padding(Spacing.l),
    verticalArrangement = Arrangement.spacedBy(Spacing.m),
) {
    // Keyboard and TalkBack users land on the new question, read as a heading.
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    MultipleChoiceQuestion(
        state.content,
        StudyPhase.Choosing(state.selected),
        actions::toggle,
        questionModifier = Modifier.focusRequester(focus).focusable().semantics { heading() },
        severalAnswersNote = stringResource(R.string.exam_mc_multiple),
    )
}

@Composable
private fun ExamActionBar(
    state: Answering,
    actions: ExamActions,
    onSubmit: () -> Unit,
) = Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
    ButtonPair(
        first = {
            OutlinedButton(onClick = actions::previous, it, enabled = state.index > 0) { Text(stringResource(R.string.exam_previous)) }
        },
        second = {
            if (state.isLast) {
                Button(onClick = onSubmit, it) { Text(stringResource(R.string.exam_submit)) }
            } else {
                Button(onClick = actions::next, it) { Text(stringResource(R.string.exam_next)) }
            }
        },
        modifier = Modifier.navigationBarsPadding().contentWidth().padding(Spacing.l),
    )
}

@Composable
private fun SubmitDialog(
    unanswered: Int,
    actions: ExamActions,
    onDismiss: () -> Unit,
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.exam_submit_title)) },
    text = {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Text(stringResource(R.string.exam_submit_body))
            if (unanswered > 0) Text(pluralStringResource(R.plurals.exam_submit_unanswered, unanswered, unanswered))
        }
    },
    confirmButton = {
        TextButton(onClick = {
            onDismiss()
            actions.submit()
        }) { Text(stringResource(R.string.exam_submit)) }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
)

@Composable
private fun Result(
    state: ExamUiState.Result,
    onBack: () -> Unit,
    onPracticeWrong: (List<CardId>) -> Unit,
    modifier: Modifier,
) {
    val result = state.result
    BoxWithConstraints(modifier.fillMaxSize()) {
        val horizontal = contentPadding(maxWidth)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal, Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            item {
                // Keyboard and TalkBack users land on the score once the exam is submitted.
                // With a pass mark, the verdict comes first and gets the focus instead.
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                val focusTarget = Modifier.focusRequester(focus).focusable()
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    state.passPercent?.let { mark -> PassVerdict(state.passed == true, mark, focusTarget) }
                    Text(
                        stringResource(R.string.exam_score, result.correct, result.total, result.percent),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = (if (state.passPercent == null) focusTarget else Modifier).semantics { heading() },
                    )
                    Text(
                        stringResource(R.string.exam_not_counted),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (result.wrong.isEmpty()) {
                item { Text(stringResource(R.string.exam_all_correct), style = MaterialTheme.typography.bodyLarge) }
            } else {
                item {
                    Button(onClick = { onPracticeWrong(result.wrong.map { it.card.id }) }, Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.exam_practice_wrong, result.wrong.size))
                    }
                }
                item {
                    Text(
                        stringResource(R.string.exam_wrong_heading),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = Spacing.s).semantics { heading() },
                    )
                }
                items(result.wrong, key = { it.card.id.value }) { WrongAnswer(it) }
            }
            item { OutlinedButton(onClick = onBack, Modifier.fillMaxWidth()) { Text(stringResource(R.string.study_back_to_overview)) } }
        }
    }
}

/**
 * „Bestanden“/„Nicht bestanden“ with the deck's pass mark, said in words and icon, not only in color; read as one
 * heading („Bestanden, Bestehensgrenze: 70 %“).
 */
@Composable
private fun PassVerdict(
    passed: Boolean,
    passPercent: Int,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Banner(
        icon = if (passed) R.drawable.ic_check else R.drawable.ic_close,
        containerColor = if (passed) colors.secondaryContainer else colors.errorContainer,
        modifier = modifier.semantics(mergeDescendants = true) { heading() },
    ) {
        Text(
            stringResource(if (passed) R.string.exam_passed else R.string.exam_failed),
            style = MaterialTheme.typography.titleLarge,
        )
        Text(stringResource(R.string.exam_pass_mark, passPercent), style = MaterialTheme.typography.bodyMedium)
    }
}

/** A wrong or unanswered question marked as after „Prüfen“, with its explanation, flags and source. */
@Composable
private fun WrongAnswer(answer: ExamAnswer) =
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            if (!answer.answered) {
                Text(
                    stringResource(R.string.exam_unanswered),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            MultipleChoiceQuestion(
                answer.content,
                StudyPhase.Checked(answer.selected),
                onToggle = {},
                questionModifier = Modifier.semantics { heading() },
                showVerdict = false,
            )
            ContentFlagBanners(answer.card.contentFlags)
            answer.card.sourceReference?.let { SourceReference(it) }
        }
    }
