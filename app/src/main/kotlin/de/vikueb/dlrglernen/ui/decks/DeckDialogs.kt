package de.vikueb.dlrglernen.ui.decks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.TextField
import de.vikueb.dlrglernen.ui.components.ConfirmDeleteDialog
import de.vikueb.dlrglernen.ui.format.label
import de.vikueb.dlrglernen.ui.theme.Spacing

/** Which management dialog is open, for which deck. */
sealed interface DeckDialog {
    val deck: DeckItem

    data class Rename(
        override val deck: DeckItem,
    ) : DeckDialog

    data class Category(
        override val deck: DeckItem,
    ) : DeckDialog

    data class Delete(
        override val deck: DeckItem,
    ) : DeckDialog
}

@Composable
fun DeckDialogHost(
    dialog: DeckDialog,
    management: DeckManagement,
    onDismiss: () -> Unit,
) = when (dialog) {
    is DeckDialog.Rename -> {
        RenameDialog(dialog.deck.title, onSave = { management.rename(dialog.deck, it) }, onDismiss)
    }

    is DeckDialog.Category -> {
        CategoryDialog(dialog.deck.category, onSave = { management.changeCategory(dialog.deck, it) }, onDismiss)
    }

    is DeckDialog.Delete -> {
        ConfirmDeleteDialog(
            stringResource(R.string.deck_delete_title),
            stringResource(
                if (dialog.deck.origin == Deck.Origin.BUNDLED) R.string.deck_delete_body_bundled else R.string.deck_delete_body,
                dialog.deck.title,
            ),
            onConfirm = { management.delete(dialog.deck) },
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun RenameDialog(
    title: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) = Dialog(onDismissRequest = onDismiss) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        RenameForm(title, onSave, onDismiss, Modifier.padding(Spacing.xl))
    }
}

/**
 * The content of the rename dialog, kept separate so it can be tested (Robolectric never idles with a text field in
 * a dialog window).
 */
@Composable
internal fun RenameForm(
    title: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
    var text by rememberSaveable { mutableStateOf(title) }
    val valid = TextField.TITLE.violation(text.trim()) == null
    Text(stringResource(R.string.deck_rename), style = MaterialTheme.typography.headlineSmall)
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text(stringResource(R.string.field_title)) },
        isError = !valid,
        supportingText = if (valid) null else ({ Text(stringResource(R.string.deck_title_invalid)) }),
        modifier = Modifier.fillMaxWidth(),
    )
    Text(stringResource(R.string.deck_rename_note), style = MaterialTheme.typography.bodySmall)
    Row(Modifier.align(Alignment.End)) {
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        TextButton(
            onClick = {
                onDismiss()
                onSave(text)
            },
            enabled = valid,
        ) { Text(stringResource(R.string.action_save)) }
    }
}

@Composable
private fun CategoryDialog(
    current: DeckCategory,
    onSave: (DeckCategory) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by rememberSaveable { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.deck_change_category)) },
        text = {
            Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                DeckCategory.entries.forEach { category ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(category == selected, role = Role.RadioButton) { selected = category },
                        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = category == selected, onClick = null)
                        Text(stringResource(category.label), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onSave(selected)
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
