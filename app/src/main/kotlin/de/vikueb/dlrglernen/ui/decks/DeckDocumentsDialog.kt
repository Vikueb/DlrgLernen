package de.vikueb.dlrglernen.ui.decks

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.document.SourceDocumentInfo
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.ui.components.ConfirmDeleteDialog
import de.vikueb.dlrglernen.ui.importing.AttachResult
import de.vikueb.dlrglernen.ui.theme.Spacing
import timber.log.Timber
import java.text.NumberFormat
import java.util.Locale

/** „Unterlage entfernen“: the deck's documents, each with its own remove button. */
@Composable
fun DeckDocumentsDialog(
    state: DeckDocumentsState,
    onRemove: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var confirming by rememberSaveable { mutableStateOf<Long?>(null) }
    DocumentsList(state, onRemove = { confirming = it }, onDismiss)
    state.documents.find { it.id == confirming }?.let { document ->
        ConfirmDeleteDialog(
            title = stringResource(R.string.documents_remove_title, document.name),
            body = stringResource(R.string.documents_remove_body),
            onConfirm = { onRemove(document.id) },
            onDismiss = { confirming = null },
            confirm = stringResource(R.string.documents_remove),
        )
    }
}

@Composable
private fun DocumentsList(
    state: DeckDocumentsState,
    onRemove: (Long) -> Unit,
    onDismiss: () -> Unit,
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.documents_title)) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            Text(state.deck.title, style = MaterialTheme.typography.titleSmall)
            if (state.documents.isEmpty()) {
                Text(stringResource(R.string.documents_empty), style = MaterialTheme.typography.bodyMedium)
            } else {
                state.documents.forEach { DocumentRow(it, onRemove) }
            }
            Text(
                stringResource(R.string.documents_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.documents_close)) } },
)

@Composable
private fun DocumentRow(
    document: SourceDocumentInfo,
    onRemove: (Long) -> Unit,
) = Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
        Text(document.name, style = MaterialTheme.typography.bodyLarge)
        Text(
            document.pageCount?.let { pluralStringResource(R.plurals.documents_pages, it, it) }
                ?: stringResource(R.string.documents_chars, NumberFormat.getIntegerInstance(Locale.GERMANY).format(document.charCount)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    val description = stringResource(R.string.documents_remove_description, document.name)
    TextButton(onClick = { onRemove(document.id) }, modifier = Modifier.semantics { contentDescription = description }) {
        Text(stringResource(R.string.documents_remove))
    }
}

/** The sentence that says what became of a document kept for the chat. */
val AttachResult.text: Int
    get() =
        when (this) {
            AttachResult.ATTACHED -> R.string.document_kept
            AttachResult.NEEDS_ANDROID_15 -> R.string.document_needs_android_15
            AttachResult.NO_TEXT -> R.string.document_no_text
            AttachResult.TOO_LONG -> R.string.document_too_long
            AttachResult.TOO_MANY_PAGES -> R.string.document_too_many_pages
            AttachResult.TOO_SLOW -> R.string.document_too_slow
            AttachResult.TOO_MANY_DOCUMENTS -> R.string.document_too_many_documents
            AttachResult.DECK_FULL -> R.string.document_deck_full
            AttachResult.FAILED -> R.string.document_failed
        }

/**
 * Opens the system file picker (SAF) for a document to keep as an "Unterlage" of a deck and passes the deck and the
 * picked URI to [onPicked]; the deck survives the activity being recreated while the picker is open.
 */
@Composable
fun rememberDocumentAttachPicker(onPicked: (DeckId, String) -> Unit): (DeckId) -> Unit {
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val deck = pending
            pending = null
            if (uri != null && deck != null) onPicked(DeckId(deck), uri.toString())
        }
    return { id ->
        pending = id.value
        try {
            launcher.launch(DOCUMENT_TYPES)
        } catch (e: ActivityNotFoundException) {
            pending = null
            Timber.w(e, "No document picker available")
        }
    }
}

private val DOCUMENT_TYPES = arrayOf("application/pdf", "text/plain", "text/markdown", "text/x-markdown")
