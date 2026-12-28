package de.vikueb.dlrglernen.ui.incoming

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.generation.JobSummary
import de.vikueb.dlrglernen.ui.ai.GenerationAccess
import de.vikueb.dlrglernen.ui.decks.deckMessageText
import de.vikueb.dlrglernen.ui.generate.DiscardJobDialog
import de.vikueb.dlrglernen.ui.theme.Spacing

/**
 * The dialogs for a file received by „Öffnen mit“ or „Teilen“, above whatever screen is open. [onCreate] opens the
 * generation with the document. With an interrupted generation the dialog offers to resume it or (asked first) discard
 * it for the document; while one is open ([generationOpen]) neither, since only the generation screen can stop it.
 * Without [generation] (no key, or the on-device model) the dialog says why instead. A deck file needs no dialog (the
 * root opens the import).
 */
@Composable
fun IncomingFileDialogs(
    state: IncomingUiState,
    generationOpen: Boolean,
    generation: GenerationAccess,
    actions: IncomingFileActions,
    onCreate: (String) -> Unit,
) {
    when (state) {
        is IncomingUiState.OpenDeckFile -> {
            // The root opens the import; no dialog.
        }

        is IncomingUiState.ChooseAction -> {
            ChooseAction(state, generationOpen, generation, actions, onCreate)
        }

        IncomingUiState.ConfirmDiscard -> {
            DiscardJobDialog(onDiscard = actions::discardAndCreate, onDismiss = actions::cancelDiscard)
        }

        is IncomingUiState.OpenGenerate, IncomingUiState.OpenResume -> {
            // The root opens the generation; no dialog.
        }

        is IncomingUiState.ChooseDeck -> {
            ChooseDeck(state, actions)
        }

        IncomingUiState.Attaching -> {
            Attaching()
        }

        is IncomingUiState.Done -> {
            Message(deckMessageText(state.message), actions::dismiss)
        }

        is IncomingUiState.Problem -> {
            Message(stringResource(state.problem.text), actions::dismiss)
        }
    }
}

@Composable
private fun ChooseAction(
    state: IncomingUiState.ChooseAction,
    generationOpen: Boolean,
    generation: GenerationAccess,
    actions: IncomingFileActions,
    onCreate: (String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = actions::dismiss,
        title = { Title(R.string.incoming_title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                Text(stringResource(R.string.incoming_body), style = MaterialTheme.typography.bodyMedium)
                // No disabled buttons (unreadable at their contrast, and unexplained): the text says why a way is missing.
                when {
                    generationOpen -> {
                        Note(stringResource(R.string.incoming_generation_open))
                    }

                    generation == GenerationAccess.NEEDS_KEY -> {
                        Note(stringResource(R.string.add_generate_needs_key))
                    }

                    generation == GenerationAccess.NOT_WITH_PROVIDER -> {
                        Note(stringResource(R.string.add_generate_not_on_device))
                    }

                    state.job is PendingJob.Interrupted -> {
                        PendingJobWays(jobText(state.job.summary), actions)
                    }

                    state.job == PendingJob.Unknown -> {
                        PendingJobWays(stringResource(R.string.incoming_job_unknown), actions)
                    }

                    else -> {
                        Button(onClick = { onCreate(state.uri) }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.incoming_create))
                        }
                    }
                }
                OutlinedButton(onClick = actions::chooseDeck, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.incoming_attach))
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = actions::dismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun jobText(job: JobSummary) =
    pluralStringResource(R.plurals.incoming_job_interrupted, job.chunks, job.deckTitle, job.nextChunk, job.chunks)

/** There can only be one generation: continue the interrupted one, or discard it (asked first) for this document. */
@Composable
private fun PendingJobWays(
    text: String,
    actions: IncomingFileActions,
) {
    Note(text)
    Button(onClick = actions::resumeJob, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.incoming_resume_job)) }
    OutlinedButton(onClick = actions::askDiscard, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.incoming_discard_job))
    }
}

@Composable
private fun Note(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun ChooseDeck(
    state: IncomingUiState.ChooseDeck,
    actions: IncomingFileActions,
) = AlertDialog(
    onDismissRequest = actions::dismiss,
    title = { Title(R.string.incoming_choose_deck) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (state.decks.isEmpty()) {
                Text(stringResource(R.string.incoming_no_decks), style = MaterialTheme.typography.bodyMedium)
            }
            state.decks.forEach { deck ->
                ListItem(
                    onClick = { actions.attach(deck.id) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(deck.title) }
            }
        }
    },
    confirmButton = {},
    dismissButton = { TextButton(onClick = actions::dismiss) { Text(stringResource(R.string.action_cancel)) } },
)

@Composable
private fun Attaching() {
    val text = stringResource(R.string.incoming_attaching)
    AlertDialog(
        onDismissRequest = {},
        title = { Title(R.string.incoming_attaching) },
        text = { LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = text }) },
        confirmButton = {},
    )
}

@Composable
private fun Message(
    text: String,
    onDismiss: () -> Unit,
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Title(R.string.incoming_title) },
    text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
    confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.incoming_ok)) } },
)

@Composable
private fun Title(
    @StringRes text: Int,
) = Text(stringResource(text), modifier = Modifier.semantics { heading() })

private val IncomingProblem.text: Int
    get() =
        when (this) {
            IncomingProblem.NOT_SUPPORTED -> R.string.incoming_not_supported
            IncomingProblem.UNREADABLE -> R.string.incoming_unreadable
            IncomingProblem.DISCARD_FAILED -> R.string.incoming_discard_failed
        }
