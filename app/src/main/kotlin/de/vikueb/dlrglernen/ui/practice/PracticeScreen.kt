package de.vikueb.dlrglernen.ui.practice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.ui.components.BackTopAppBar
import de.vikueb.dlrglernen.ui.components.Banner
import de.vikueb.dlrglernen.ui.components.ButtonPair
import de.vikueb.dlrglernen.ui.components.CenteredState
import de.vikueb.dlrglernen.ui.components.ErrorState
import de.vikueb.dlrglernen.ui.components.LoadingState
import de.vikueb.dlrglernen.ui.components.ProgressBar
import de.vikueb.dlrglernen.ui.components.StateAction
import de.vikueb.dlrglernen.ui.components.contentWidth
import de.vikueb.dlrglernen.ui.practice.PracticeUiState.Practicing
import de.vikueb.dlrglernen.ui.study.ChatAction
import de.vikueb.dlrglernen.ui.study.RevealButton
import de.vikueb.dlrglernen.ui.study.StudyCardContent
import de.vikueb.dlrglernen.ui.study.StudyPhase
import de.vikueb.dlrglernen.ui.theme.Spacing

/** Free practice: the study card without ratings, under a banner saying it does not count for the schedule. */
@Composable
fun PracticeScreen(
    state: PracticeUiState,
    actions: PracticeActions,
    onBack: () -> Unit,
    onOpenChat: (CardId) -> Unit,
) = Scaffold(
    topBar = {
        Column {
            BackTopAppBar(state.title.orEmpty(), onBack) {
                if (state is Practicing && state.phase.revealed) ChatAction(state.hasChat) { onOpenChat(state.card.id) }
            }
            if (state is Practicing) RoundProgress(state)
            if (state is Practicing || state is PracticeUiState.RoundFinished) PracticeBanner()
        }
    },
    bottomBar = { if (state is Practicing) PracticeActionBar(state, actions) },
) { padding ->
    val modifier = Modifier.padding(padding)
    val back = StateAction(stringResource(R.string.navigate_back), onBack)
    when (state) {
        PracticeUiState.Loading -> {
            LoadingState(stringResource(R.string.study_loading), modifier)
        }

        PracticeUiState.NotFound -> {
            ErrorState(stringResource(R.string.study_not_found), modifier, action = back)
        }

        PracticeUiState.LoadFailed -> {
            ErrorState(stringResource(R.string.study_load_failed), modifier, action = back)
        }

        // A new card (also the same card coming back) starts unturned at the top.
        is Practicing -> {
            key(state.card.id, state.position) {
                StudyCardContent(state.card, state.phase, actions::reveal, actions::toggle, modifier)
            }
        }

        is PracticeUiState.RoundFinished -> {
            RoundFinished(state, actions, onBack, modifier)
        }
    }
}

private val PracticeUiState.title: String?
    get() =
        when (this) {
            is Practicing -> deckTitle
            is PracticeUiState.RoundFinished -> deckTitle
            else -> null
        }

@Composable
private fun PracticeBanner() =
    Banner(
        R.drawable.ic_info,
        MaterialTheme.colorScheme.secondaryContainer,
        Modifier.contentWidth().padding(horizontal = Spacing.l, vertical = Spacing.xs),
    ) {
        Text(stringResource(R.string.practice_banner), style = MaterialTheme.typography.bodyMedium)
    }

@Composable
private fun RoundProgress(state: Practicing) {
    val progress = stringResource(R.string.practice_progress, state.position, state.roundSize)
    Row(
        Modifier.padding(horizontal = Spacing.l, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        ProgressBar((state.position - 1).toFloat() / state.roundSize, Modifier.weight(1f), description = progress)
        Text(
            if (state.retry) progress + " · " + stringResource(R.string.practice_retry) else progress,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun PracticeActionBar(
    state: Practicing,
    actions: PracticeActions,
) = Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
    val modifier = Modifier.navigationBarsPadding().contentWidth().padding(Spacing.l)
    when (state.phase) {
        StudyPhase.Answer -> {
            ButtonPair(
                first = {
                    OutlinedButton(
                        onClick = { actions.answer(knew = false) },
                        it,
                    ) { Text(stringResource(R.string.practice_not_knew)) }
                },
                second = { Button(onClick = { actions.answer(knew = true) }, it) { Text(stringResource(R.string.practice_knew)) } },
                modifier = modifier,
            )
        }

        is StudyPhase.Checked -> {
            Button(onClick = actions::next, modifier.fillMaxWidth()) { Text(stringResource(R.string.practice_next)) }
        }

        else -> {
            RevealButton(state.phase, actions::reveal, modifier)
        }
    }
}

@Composable
private fun RoundFinished(
    state: PracticeUiState.RoundFinished,
    actions: PracticeActions,
    onBack: () -> Unit,
    modifier: Modifier,
) = CenteredState(modifier) {
    if (state.total == 0) {
        Text(stringResource(R.string.practice_nothing), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    } else {
        Text(
            stringResource(R.string.practice_round_title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            stringResource(R.string.practice_round_result, state.known, state.total),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
    }
    if (state.hasMore) Button(onClick = actions::nextRound) { Text(stringResource(R.string.practice_continue)) }
    OutlinedButton(onClick = onBack) { Text(stringResource(R.string.study_back_to_overview)) }
}
