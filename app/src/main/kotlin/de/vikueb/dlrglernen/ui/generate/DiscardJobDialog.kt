package de.vikueb.dlrglernen.ui.generate

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import de.vikueb.dlrglernen.R

/** Asks before a stored generation job (its cards and its document copy) is deleted: in the deck list and on resuming. */
@Composable
internal fun DiscardJobDialog(
    onDiscard: () -> Unit,
    onDismiss: () -> Unit,
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.decks_job_discard_title)) },
    text = { Text(stringResource(R.string.decks_job_discard_body)) },
    confirmButton = { TextButton(onClick = onDiscard) { Text(stringResource(R.string.generate_discard)) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
)
