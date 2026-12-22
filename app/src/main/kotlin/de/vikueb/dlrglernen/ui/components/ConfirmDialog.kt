package de.vikueb.dlrglernen.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import de.vikueb.dlrglernen.R

/**
 * Asks before deleting or discarding something: [confirm] (in the error colour) runs [onConfirm], [dismiss]
 * ("Abbrechen" by default) only dismisses.
 */
@Composable
fun ConfirmDeleteDialog(
    title: String,
    body: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirm: String = stringResource(R.string.action_delete),
    dismiss: String = stringResource(R.string.action_cancel),
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = { Text(body) },
    confirmButton = {
        TextButton(
            onClick = {
                onDismiss()
                onConfirm()
            },
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) { Text(confirm) }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(dismiss) } },
)
