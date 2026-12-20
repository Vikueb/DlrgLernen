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
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.domain.model.Rating
import de.vikueb.dlrglernen.ui.components.BackTopAppBar
import de.vikueb.dlrglernen.ui.components.CenteredState
import de.vikueb.dlrglernen.ui.components.ContentFlagBanners
import de.vikueb.dlrglernen.ui.components.ErrorState
import de.vikueb.dlrglernen.ui.components.FlipCard
import de.vikueb.dlrglernen.ui.components.IconNote
import de.vikueb.dlrglernen.ui.components.LoadingState
import de.vikueb.dlrglernen.ui.components.ProgressBar
import de.vikueb.dlrglernen.ui.components.RatingBar
import de.vikueb.dlrglernen.ui.components.SourceReference
import de.vikueb.dlrglernen.ui.components.StateAction
import de.vikueb.dlrglernen.ui.components.contentWidth
import de.vikueb.dlrglernen.ui.format.text
import de.vikueb.dlrglernen.ui.study.StudyUiState.Studying
import de.vikueb.dlrglernen.ui.theme.Spacing

/** What the study screen can ask its view model to do. */
interface StudyActions {
    fun reveal()

    fun toggle(option: Int)

    fun rate(rating: Rating)

    fun saveErrorShown()
}

@Composable
fun StudyScreen(
    state: StudyUiState,
    actions: StudyActions,
    onBack: () -> Unit,
    onOpenChat: (CardId) -> Unit,
) {
    val snackbar = remember { SnackbarHostState() }
    SaveErrorSnackbar(state, snackbar, actions)
    Scaffold(
        topBar = {
            Column {
                BackTopAppBar(state.title.orEmpty(), onBack) {
                    if (state is Studying && state.phase.revealed) ChatAction(state.hasChat) { onOpenChat(state.card.id) }
                }
                if (state is Studying) SessionProgress(state)
            }
        },
        bottomBar = { if (state is Studying) StudyActionBar(state, actions) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        val back = StateAction(stringResource(R.string.navigate_back), onBack)
        when (state) {
            StudyUiState.Loading -> LoadingState(stringResource(R.string.study_loading), modifier)

            StudyUiState.NotFound -> ErrorState(stringResource(R.string.study_not_found), modifier, action = back)

            StudyUiState.LoadFailed -> ErrorState(stringResource(R.string.study_load_failed), modifier, action = back)

            // A new card starts unturned at the top, with fresh scroll and animation state.
            is Studying -> key(state.card.id) { CardContent(state, actions, modifier) }

            is StudyUiState.Finished -> Finished(state, onBack, modifier)
        }
    }
}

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
        if (result == SnackbarResult.ActionPerformed) actions.rate(failed.rating) else actions.saveErrorShown()
    }
}

/** Opens the card chat; a dot marks an existing chat. */
@Composable
private fun ChatAction(
    hasChat: Boolean,
    onClick: () -> Unit,
) = IconButton(onClick = onClick) {
    val description = stringResource(if (hasChat) R.string.chat_open_has_history else R.string.chat_title)
    BadgedBox(badge = { if (hasChat) Badge() }) {
        Icon(painterResource(R.drawable.ic_chat), contentDescription = description)
    }
}

@Composable
private fun SessionProgress(state: Studying) {
    val progress = pluralStringResource(R.plurals.study_progress, state.total, state.reviewed, state.total)
    Row(
        Modifier.padding(horizontal = Spacing.l, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        ProgressBar(state.reviewed.toFloat() / state.total, Modifier.weight(1f), description = progress)
        Text(stringResource(R.string.study_remaining, state.remaining), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun CardContent(
    state: Studying,
    actions: StudyActions,
    modifier: Modifier,
) = Column(
    modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .contentWidth()
        .padding(Spacing.l),
    verticalArrangement = Arrangement.spacedBy(Spacing.m),
) {
    val card = state.card
    // Keyboard and TalkBack users land on the new question, read as a heading.
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val question = Modifier.focusRequester(focus).focusable().semantics { heading() }
    when (val content = card.content) {
        is QuestionAnswer -> FlipCard(content.question, content.answer, state.phase.revealed, actions::reveal, questionModifier = question)
        is MultipleChoice -> MultipleChoiceQuestion(content, state.phase, actions::toggle, questionModifier = question)
    }
    if (state.phase.revealed) {
        ContentFlagBanners(card.contentFlags)
        card.sourceReference?.let { SourceReference(it) }
    } else if (card.contentFlags.any { it.severity == ContentFlag.Severity.WARNING }) {
        IconNote(R.drawable.ic_warning, stringResource(R.string.study_flag_teaser))
    }
}

@Composable
private fun StudyActionBar(
    state: Studying,
    actions: StudyActions,
) = Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
    val modifier = Modifier.navigationBarsPadding().contentWidth().padding(Spacing.l)
    if (state.phase.revealed) {
        RatingBar(state.intervals, enabled = !state.saving, onRate = actions::rate, modifier = modifier)
    } else {
        val multipleChoice = state.phase is StudyPhase.Choosing
        Button(
            onClick = actions::reveal,
            enabled = (state.phase as? StudyPhase.Choosing)?.selected?.isNotEmpty() ?: true,
            modifier = modifier.fillMaxWidth(),
        ) {
            Text(stringResource(if (multipleChoice) R.string.study_check else R.string.study_show_answer))
        }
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
    Button(onClick = onBack) { Text(stringResource(R.string.study_back_to_overview)) }
}
