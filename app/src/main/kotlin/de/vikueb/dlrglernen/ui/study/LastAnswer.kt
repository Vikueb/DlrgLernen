package de.vikueb.dlrglernen.ui.study

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import de.vikueb.dlrglernen.R

/**
 * The answer just given, which can be undone for a moment; [number] makes every answer a new event. [undoFailed]:
 * undoing it did not work and is offered again.
 */
data class LastAnswer(
    val knew: Boolean,
    val number: Int,
    val undoFailed: Boolean = false,
)

/** Offers to undo [answer] in the snackbar; [onShown] when it went away unused. */
@Composable
fun UndoSnackbar(
    answer: LastAnswer?,
    snackbar: SnackbarHostState,
    onUndo: () -> Unit,
    onShown: () -> Unit,
) {
    answer ?: return
    val message =
        when {
            answer.undoFailed -> R.string.answer_undo_failed
            answer.knew -> R.string.answer_counted_known
            else -> R.string.answer_counted_not_known
        }
    val text = stringResource(message)
    val action = stringResource(if (answer.undoFailed) R.string.retry else R.string.answer_undo)
    LaunchedEffect(answer) {
        val result = snackbar.showSnackbar(text, action, duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) onUndo() else onShown()
    }
}
