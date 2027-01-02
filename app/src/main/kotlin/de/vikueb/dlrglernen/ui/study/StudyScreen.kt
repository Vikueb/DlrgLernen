package de.vikueb.dlrglernen.ui.study

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.LifecycleStartEffect
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.domain.settings.AnswerInput
import de.vikueb.dlrglernen.ui.components.AnswerBar
import de.vikueb.dlrglernen.ui.components.BackTopAppBar
import de.vikueb.dlrglernen.ui.components.CenteredState
import de.vikueb.dlrglernen.ui.components.ContentFlagBanners
import de.vikueb.dlrglernen.ui.components.ErrorState
import de.vikueb.dlrglernen.ui.components.FlipCard
import de.vikueb.dlrglernen.ui.components.IconNote
import de.vikueb.dlrglernen.ui.components.LabeledProgress
import de.vikueb.dlrglernen.ui.components.ProgressBar
import de.vikueb.dlrglernen.ui.components.SessionStatus
import de.vikueb.dlrglernen.ui.components.SessionStatusView
import de.vikueb.dlrglernen.ui.components.SourceReference
import de.vikueb.dlrglernen.ui.components.StateAction
import de.vikueb.dlrglernen.ui.components.contentWidth
import de.vikueb.dlrglernen.ui.format.text
import de.vikueb.dlrglernen.ui.study.StudyUiState.Studying
import de.vikueb.dlrglernen.ui.theme.Spacing
import de.vikueb.dlrglernen.ui.tutorial.ReportToTutorial
import de.vikueb.dlrglernen.ui.tutorial.StudyMoment
import de.vikueb.dlrglernen.ui.tutorial.TutorialTarget
import de.vikueb.dlrglernen.ui.tutorial.tutorialTarget

/** What the study screen can ask its view model to do. */
interface StudyActions {
    fun reveal()

    /** Turns a revealed question card back, see [StudyPhase.hide]. */
    fun hide()

    fun toggle(option: Int)

    /** Self-assessment of the revealed card; a wrong multiple-choice answer cannot be known. */
    fun answer(knew: Boolean)

    fun saveErrorShown()

    /** Takes back the last answer and shows its card again. */
    fun undo()

    fun lastAnswerShown()

    /** The screen came to the front or left it: the thinking time only runs in front. */
    fun questionVisible()

    fun questionHidden()
}

@Composable
fun StudyScreen(
    state: StudyUiState,
    actions: StudyActions,
    onBack: () -> Unit,
    onOpenChat: (CardId) -> Unit,
    answerInput: AnswerInputState = AnswerInputState(),
    onChooseInput: (AnswerInput) -> Unit = {},
) {
    if (answerInput.ask && state is Studying && state.phase.revealed) AnswerInputDialog(onChooseInput)
    when (state) {
        is Studying -> {
            val moment =
                when {
                    state.phase.revealed -> StudyMoment.REVEALED
                    state.answerSeen -> StudyMoment.TURNED_BACK
                    else -> StudyMoment.QUESTION
                }
            ReportToTutorial(moment)
        }

        is StudyUiState.Finished -> {
            ReportToTutorial(StudyMoment.ANSWERED)
        }

        else -> {}
    }
    val snackbar = remember { SnackbarHostState() }
    SaveErrorSnackbar(state, snackbar, actions)
    UndoSnackbar(state.lastAnswer, snackbar, onUndo = actions::undo, onShown = actions::lastAnswerShown)
    LifecycleStartEffect(actions) {
        actions.questionVisible()
        onStopOrDispose { actions.questionHidden() }
    }
    Scaffold(
        topBar = {
            Column {
                val filter = stringResource(R.string.study_multiple_choice_only).takeIf { state.multipleChoiceOnly }
                BackTopAppBar(state.title.orEmpty(), onBack, subtitle = filter) {
                    if (state is Studying && state.phase.revealed) ChatAction(state.hasChat) { onOpenChat(state.card.id) }
                }
                if (state is Studying) SessionProgress(state)
            }
        },
        bottomBar = { if (state is Studying) StudyActionBar(state, actions, answerInput.input) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (state) {
            StudyUiState.Loading -> {
                SessionStatusView(SessionStatus.LOADING, onBack, modifier)
            }

            StudyUiState.NotFound -> {
                SessionStatusView(SessionStatus.NOT_FOUND, onBack, modifier)
            }

            StudyUiState.LoadFailed -> {
                SessionStatusView(SessionStatus.LOAD_FAILED, onBack, modifier)
            }

            // A new card (also the same card coming back) starts at the top, with fresh scroll and animation state.
            is Studying -> {
                key(state.card.id, state.reviewed) {
                    StudyCardContent(
                        state.card,
                        state.phase,
                        actions::reveal,
                        actions::toggle,
                        actions::answer,
                        modifier,
                        state.saving,
                        state.failedSave,
                        answerInput.input.swipe,
                        actions::hide,
                    )
                }
            }

            is StudyUiState.Finished -> {
                Finished(state, onBack, modifier)
            }
        }
    }
}

private val StudyUiState.multipleChoiceOnly: Boolean
    get() = (this as? Studying)?.multipleChoiceOnly ?: (this as? StudyUiState.Finished)?.multipleChoiceOnly ?: false

private val StudyUiState.title: String?
    get() =
        when (this) {
            is Studying -> deckTitle
            is StudyUiState.Finished -> deckTitle
            else -> null
        }

@Composable
private fun SaveErrorSnackbar(
    state: StudyUiState,
    snackbar: SnackbarHostState,
    actions: StudyActions,
) {
    val failed = (state as? Studying)?.failedSave ?: return
    val message = stringResource(R.string.study_save_failed)
    val retry = stringResource(R.string.retry)
    LaunchedEffect(failed) {
        val result = snackbar.showSnackbar(message, retry, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) actions.answer(failed.knew) else actions.saveErrorShown()
    }
}

@Composable
private fun SessionProgress(state: Studying) {
    LabeledProgress(
        state.reviewed,
        state.total,
        label = stringResource(R.string.study_remaining, state.remaining),
        description = pluralStringResource(R.plurals.study_progress, state.total, state.reviewed, state.total),
    )
}

@Composable
private fun StudyActionBar(
    state: Studying,
    actions: StudyActions,
    input: AnswerInput,
) = Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.tutorialTarget(TutorialTarget.STUDY_ANSWERS)) {
    val modifier = Modifier.navigationBarsPadding().contentWidth().padding(Spacing.l)
    if (state.phase.revealed) {
        AnswerBar(
            state.canBeKnown,
            enabled = !state.saving,
            onAnswer = actions::answer,
            modifier = modifier,
            notKnownInterval = state.intervals?.notKnown,
            knownInterval = state.intervals?.known,
            input = input,
        )
    } else {
        RevealButton(state.phase, actions::reveal, modifier, input)
    }
}

@Composable
private fun Finished(
    state: StudyUiState.Finished,
    onBack: () -> Unit,
    modifier: Modifier,
) = CenteredState(modifier) {
    Text(
        stringResource(R.string.study_finished_title),
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.semantics { heading() },
    )
    Text(
        if (state.reviewed > 0) {
            pluralStringResource(R.plurals.study_finished_reviewed, state.reviewed, state.reviewed)
        } else {
            stringResource(R.string.study_finished_nothing)
        },
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
    )
    Text(state.nextDue.text(), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    if (state.othersDue) {
        Text(stringResource(R.string.study_finished_others_due), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    }
    Button(onClick = onBack) { Text(stringResource(R.string.study_back_to_overview)) }
}
