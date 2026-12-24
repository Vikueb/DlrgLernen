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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.ui.decks.deckMessageText
import de.vikueb.dlrglernen.ui.theme.Spacing

/**
 * The dialogs for a file received by „Öffnen mit“ or „Teilen“, above whatever screen is open. [onCreate] opens the
 * generation with the document; it is not offered while a generation is open ([generationOpen]) or one was interrupted,
 * since starting a new one would replace it. A deck file needs no dialog (the root opens the import).
 */
@Composable
fun IncomingFileDialogs(
    state: IncomingUiState,
    generationOpen: Boolean,
    actions: IncomingFileActions,
    onCreate: (String) -> Unit,
) {
    when (state) {
        is IncomingUiState.OpenDeckFile -> {
            // The root opens the import; no dialog.
        }

        is IncomingUiState.ChooseAction -> {
            ChooseAction(state, generationOpen, actions, onCreate)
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
    actions: IncomingFileActions,
    onCreate: (String) -> Unit,
) {
    val blocked =
        when {
            generationOpen -> R.string.incoming_generation_open
            state.interruptedJob -> R.string.incoming_job_interrupted
            else -> null
        }
    AlertDialog(
        onDismissRequest = actions::dismiss,
        title = { Title(R.string.incoming_title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                Text(stringResource(R.string.incoming_body), style = MaterialTheme.typography.bodyMedium)
                // Blocked, the way is not offered at all: a disabled button would be unreadable (contrast) and unexplained.
                if (blocked == null) {
                    Button(onClick = { onCreate(state.uri) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.incoming_create))
                    }
                } else {
                    Text(
                        stringResource(blocked),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
        }
