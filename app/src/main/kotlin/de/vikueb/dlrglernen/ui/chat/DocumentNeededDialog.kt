package de.vikueb.dlrglernen.ui.chat

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import de.vikueb.dlrglernen.R

/** „Passende Stellen“ or „Ganze Unterlage“ was chosen, but the deck has no document: add one instead of a dead end. */
@Composable
internal fun DocumentNeededDialog(
    onAdd: () -> Unit,
    onDismiss: () -> Unit,
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.chat_document_needed_title), Modifier.semantics { heading() }) },
    text = { Text(stringResource(R.string.chat_document_needed_body)) },
    confirmButton = { TextButton(onClick = onAdd) { Text(stringResource(R.string.chat_add_document)) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
)
