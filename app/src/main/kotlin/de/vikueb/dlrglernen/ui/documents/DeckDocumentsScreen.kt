package de.vikueb.dlrglernen.ui.documents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.document.SourceDocumentInfo
import de.vikueb.dlrglernen.domain.document.SourceKind
import de.vikueb.dlrglernen.ui.components.BackTopAppBar
import de.vikueb.dlrglernen.ui.components.ConfirmDeleteDialog
import de.vikueb.dlrglernen.ui.components.ErrorState
import de.vikueb.dlrglernen.ui.components.LoadingState
import de.vikueb.dlrglernen.ui.components.StateAction
import de.vikueb.dlrglernen.ui.components.contentWidth
import de.vikueb.dlrglernen.ui.components.germanNumber
import de.vikueb.dlrglernen.ui.decks.deckMessageText
import de.vikueb.dlrglernen.ui.theme.Spacing
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * „Unterlagen verwalten“ (F.21): a deck's documents, each with what it is and when it was added, to remove one
 * (asked first) or add another through [onAdd] (the document picker).
 */
@Composable
fun DeckDocumentsScreen(
    state: DeckDocumentsUiState,
    actions: DeckDocumentsActions,
    onAdd: () -> Unit,
    onBack: () -> Unit,
) {
    val snackbar = remember { SnackbarHostState() }
    (state as? DeckDocumentsUiState.Content)?.message?.let { message ->
        val text = deckMessageText(message)
        LaunchedEffect(message) {
            actions.messageShown()
            snackbar.showSnackbar(text)
        }
    }
    var confirming by rememberSaveable { mutableStateOf<Long?>(null) }
    Scaffold(
        topBar = {
            BackTopAppBar(
                stringResource(R.string.documents_title),
                onBack,
                subtitle = (state as? DeckDocumentsUiState.Content)?.deckTitle,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (state) {
            DeckDocumentsUiState.Loading -> {
                LoadingState(stringResource(R.string.documents_loading), modifier)
            }

            DeckDocumentsUiState.LoadFailed -> {
                ErrorState(
                    stringResource(R.string.documents_load_failed),
                    modifier,
                    action = StateAction(stringResource(R.string.retry), actions::retry),
                )
            }

            DeckDocumentsUiState.Missing -> {
                ErrorState(
                    stringResource(R.string.study_not_found),
                    modifier,
                    action = StateAction(stringResource(R.string.navigate_back), onBack),
                )
            }

            is DeckDocumentsUiState.Content -> {
                DocumentList(state, onAdd, onRemove = { confirming = it }, modifier)
            }
        }
    }
    (state as? DeckDocumentsUiState.Content)?.documents?.find { it.id == confirming }?.let { document ->
        RemoveDocumentDialog(document.name, onConfirm = { actions.remove(document.id) }, onDismiss = { confirming = null })
    }
}

/** Asks before the document [name] is deleted from the device. */
@Composable
internal fun RemoveDocumentDialog(
    name: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) = ConfirmDeleteDialog(
    title = stringResource(R.string.documents_remove_title, name),
    body = stringResource(R.string.documents_remove_body),
    onConfirm = onConfirm,
    onDismiss = onDismiss,
    confirm = stringResource(R.string.documents_remove),
)

@Composable
private fun DocumentList(
    state: DeckDocumentsUiState.Content,
    onAdd: () -> Unit,
    onRemove: (Long) -> Unit,
    modifier: Modifier,
) = LazyColumn(
    modifier.fillMaxSize(),
    contentPadding = PaddingValues(vertical = Spacing.l),
    verticalArrangement = Arrangement.spacedBy(Spacing.m),
) {
    val inset = Modifier.contentWidth().padding(horizontal = Spacing.l)
    if (state.documents.isEmpty()) {
        item { Text(stringResource(R.string.documents_empty), style = MaterialTheme.typography.bodyLarge, modifier = inset) }
    }
    items(state.documents, key = { it.id }) { DocumentEntry(it, onRemove, inset) }
    item {
        // While adding, and when full, a text instead of a disabled button: readable (contrast) and it says why.
        when {
            state.adding -> AddingNote(inset)
            state.full -> Note(stringResource(R.string.documents_full), inset)
            else -> AddButton(onAdd, inset)
        }
    }
    item { Note(stringResource(R.string.documents_note), inset) }
}

@Composable
private fun DocumentEntry(
    document: SourceDocumentInfo,
    onRemove: (Long) -> Unit,
    modifier: Modifier,
) = ElevatedCard(modifier, colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
    Row(
        Modifier.padding(start = Spacing.l, top = Spacing.m, bottom = Spacing.m, end = Spacing.s).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(document.name, style = MaterialTheme.typography.titleMedium)
            Text(
                details(document),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val description = stringResource(R.string.documents_remove_description, document.name)
        TextButton(onClick = { onRemove(document.id) }, modifier = Modifier.semantics { contentDescription = description }) {
            Text(stringResource(R.string.documents_remove))
        }
    }
}

/** „PDF · 82 Seiten · hinzugefügt am 20.12.2026“ */
@Composable
private fun details(document: SourceDocumentInfo): String {
    val kind = stringResource(if (document.kind == SourceKind.PDF) R.string.documents_kind_pdf else R.string.documents_kind_text)
    val size =
        document.pageCount?.let { pluralStringResource(R.plurals.documents_pages, it, it) }
            ?: stringResource(R.string.documents_chars, germanNumber(document.charCount.toLong()))
    val date = document.createdAt.atZone(ZoneId.systemDefault()).format(DATE)
    return stringResource(R.string.documents_details, kind, size, date)
}

private val DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.GERMAN)

@Composable
private fun AddButton(
    onAdd: () -> Unit,
    modifier: Modifier,
) = Row(modifier) {
    FilledTonalButton(onClick = onAdd) {
        Icon(painterResource(R.drawable.ic_upload_file), contentDescription = null, modifier = Modifier.size(18.dp))
        Text(stringResource(R.string.documents_add), Modifier.padding(start = Spacing.s))
    }
}

/** Shown while a picked document is read and stored (a big PDF takes a moment); announced politely. */
@Composable
private fun AddingNote(modifier: Modifier) =
    Row(
        modifier.heightIn(min = 48.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
        Text(stringResource(R.string.document_adding), style = MaterialTheme.typography.bodyMedium)
    }

@Composable
private fun Note(
    text: String,
    modifier: Modifier,
) = Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
