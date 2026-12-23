package de.vikueb.dlrglernen.ui.decks

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.generation.JobSummary
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.security.KeyLoss
import de.vikueb.dlrglernen.ui.components.Banner
import de.vikueb.dlrglernen.ui.components.Disclaimer
import de.vikueb.dlrglernen.ui.components.EmptyState
import de.vikueb.dlrglernen.ui.components.ErrorState
import de.vikueb.dlrglernen.ui.components.LoadingState
import de.vikueb.dlrglernen.ui.components.StateAction
import de.vikueb.dlrglernen.ui.components.TopLevelScaffold
import de.vikueb.dlrglernen.ui.components.contentPadding
import de.vikueb.dlrglernen.ui.format.label
import de.vikueb.dlrglernen.ui.generate.text
import de.vikueb.dlrglernen.ui.importing.AttachResult
import de.vikueb.dlrglernen.ui.theme.Spacing

/**
 * The deck list. "Deck hinzufügen" opens a sheet whose import entry calls [onImportFile] (the file picker);
 * "Exportieren" in a deck's menu calls [onExport] (the document creator); [message] is shown once as a snackbar, then reported via [onMessageShown].
 */
@Composable
fun DecksScreen(
    state: DecksUiState,
    onStart: (DeckId, DeckStart) -> Unit,
    onBrowse: ((DeckId) -> Unit)?,
    onAcknowledgeKeyLoss: () -> Unit,
    onRetry: () -> Unit,
    onOpenApiKey: () -> Unit,
    onImportFile: () -> Unit,
    onGenerateFile: () -> Unit,
    onExport: (DeckId) -> Unit,
    message: DeckMessage?,
    onMessageShown: (DeckMessage) -> Unit,
    management: DeckManagement,
    options: DeckOptionsState?,
    optionsActions: DeckOptionsActions,
    documents: DeckDocumentsState? = null,
    documentActions: DeckDocumentActions? = null,
    onAddDocument: (DeckId) -> Unit = {},
    addingDocument: Boolean = false,
    job: JobSummary? = null,
    onResumeJob: () -> Unit = {},
    onDiscardJob: () -> Unit = {},
) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var discardingJob by rememberSaveable { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<DeckDialog?>(null) }
    val snackbar = remember { SnackbarHostState() }
    MessageSnackbar(message, snackbar, onMessageShown)
    val list = rememberLazyListState()
    // Shown only where nothing lies below it: at the end of the list (or when it does not scroll), whose bottom
    // padding keeps the last deck clear of it. Anywhere else it would cover the buttons of a deck.
    val showAdd by remember { derivedStateOf { !list.canScrollForward } }
    TopLevelScaffold(
        stringResource(R.string.app_name),
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (showAdd) {
                // The content overload: the text/icon overload hides its label from accessibility services.
                ExtendedFloatingActionButton(onClick = { adding = true }) {
                    Icon(painterResource(R.drawable.ic_add), contentDescription = null)
                    Spacer(Modifier.width(Spacing.m))
                    Text(stringResource(R.string.decks_add))
                }
            }
        },
    ) { padding ->
        if (addingDocument) AddingDocumentNote(Modifier.padding(padding))
        Column(Modifier.padding(padding)) {
            job?.let { JobOffer(it, onResumeJob, onDiscard = { discardingJob = true }) }
            DecksContent(
                state,
                DeckActions(
                    onStart,
                    optionsActions::openOptions,
                    onBrowse,
                    menu =
                        object : DeckMenu {
                            override fun open(opened: DeckDialog) {
                                dialog = opened
                            }

                            override fun export(deck: DeckItem) = onExport(deck.id)

                            override val addingDocument = addingDocument

                            override fun addDocument(deck: DeckItem) {
                                if (!addingDocument) onAddDocument(deck.id)
                            }

                            override fun openDocuments(deck: DeckItem) {
                                documentActions?.openDocuments(deck)
                            }
                        },
                ),
                KeyLossActions(onAcknowledgeKeyLoss, onOpenApiKey),
                onRetry,
                onAdd = { adding = true },
                list,
                Modifier.weight(1f),
            )
        }
    }
    if (discardingJob) {
        DiscardJobDialog(
            onDiscard = {
                discardingJob = false
                onDiscardJob()
            },
            onDismiss = { discardingJob = false },
        )
    }
    dialog?.let { DeckDialogHost(it, management, onDismiss = { dialog = null }) }
    if (documents != null && documentActions != null) {
        DeckDocumentsDialog(documents, documentActions::removeDocument, documentActions::closeDocuments)
    }
    options?.let { opened ->
        DeckOptionsSheet(
            opened,
            onStart = {
                optionsActions.closeOptions()
                onStart(opened.deck.id, it)
            },
            onDismiss = optionsActions::closeOptions,
        )
    }
    if (adding) {
        AddDeckSheet(
            onImportFile = {
                adding = false
                onImportFile()
            },
            onGenerateFile = {
                adding = false
                onGenerateFile()
            },
            onDismiss = { adding = false },
        )
    }
}

@Composable
private fun DecksContent(
    state: DecksUiState,
    actions: DeckActions,
    keyLoss: KeyLossActions,
    onRetry: () -> Unit,
    onAdd: () -> Unit,
    list: LazyListState,
    modifier: Modifier,
) {
    when (state) {
        DecksUiState.SettingUp -> {
            LoadingState(stringResource(R.string.decks_setting_up), modifier)
        }

        DecksUiState.Failed -> {
            ErrorState(
                stringResource(R.string.decks_sync_failed_title),
                modifier,
                body = stringResource(R.string.decks_sync_failed_body),
            )
        }

        DecksUiState.LoadFailed -> {
            ErrorState(
                stringResource(R.string.decks_load_failed_title),
                modifier,
                body = stringResource(R.string.decks_load_failed_body),
                action = StateAction(stringResource(R.string.retry), onRetry),
            )
        }

        DecksUiState.Empty -> {
            EmptyState(
                stringResource(R.string.decks_empty_title),
                stringResource(R.string.decks_empty_body),
                modifier,
                action = StateAction(stringResource(R.string.decks_add), onAdd),
            )
        }

        is DecksUiState.Content -> {
            DeckList(state, actions, keyLoss, list, modifier)
        }
    }
}

@Composable
private fun MessageSnackbar(
    message: DeckMessage?,
    snackbar: SnackbarHostState,
    onShown: (DeckMessage) -> Unit,
) {
    val text =
        when (message) {
            null -> {
                return
            }

            is DeckMessage.Imported -> {
                stringResource(R.string.import_done, message.title)
            }

            is DeckMessage.Updated -> {
                stringResource(R.string.import_updated, message.title)
            }

            is DeckMessage.Deleted -> {
                stringResource(R.string.deck_deleted)
            }

            is DeckMessage.Generated -> {
                val saved = pluralStringResource(R.plurals.review_saved, message.count, message.count)
                message.document?.let { stringResource(R.string.generated_with_document, saved, stringResource(it.text)) } ?: saved
            }

            is DeckMessage.DocumentAdded -> {
                stringResource(if (message.result == AttachResult.ATTACHED) R.string.document_added else message.result.text)
            }

            is DeckMessage.DocumentUnusable -> {
                stringResource(message.problem.text)
            }

            is DeckMessage.DocumentRemoved -> {
                stringResource(R.string.document_removed)
            }

            is DeckMessage.DocumentRemoveFailed -> {
                stringResource(R.string.document_remove_failed)
            }

            is DeckMessage.ChangeFailed -> {
                stringResource(R.string.deck_change_failed)
            }

            is DeckMessage.DeleteFailed -> {
                stringResource(R.string.deck_delete_failed)
            }

            is DeckMessage.Exported -> {
                stringResource(R.string.deck_exported)
            }

            is DeckMessage.ExportTooLarge -> {
                stringResource(R.string.deck_export_too_large)
            }

            is DeckMessage.ExportFailed -> {
                stringResource(R.string.deck_export_failed)
            }
        }
    LaunchedEffect(message) {
        snackbar.showSnackbar(text)
        onShown(message)
    }
}

/** The ways to add a deck: import a deck file, or create one from a document with the AI. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddDeckSheet(
    onImportFile: () -> Unit,
    onGenerateFile: () -> Unit,
    onDismiss: () -> Unit,
) = ModalBottomSheet(onDismissRequest = onDismiss) {
    ListItem(
        onClick = onImportFile,
        supportingContent = { Text(stringResource(R.string.add_import_body)) },
        leadingContent = { Icon(painterResource(R.drawable.ic_upload_file), contentDescription = null) },
    ) { Text(stringResource(R.string.add_import_title)) }
    ListItem(
        onClick = onGenerateFile,
        supportingContent = { Text(stringResource(R.string.add_generate_body)) },
        leadingContent = { Icon(painterResource(R.drawable.ic_auto_awesome), contentDescription = null) },
        modifier = Modifier.padding(bottom = Spacing.l),
    ) { Text(stringResource(R.string.add_generate_title)) }
}

@Composable
private fun DeckList(
    state: DecksUiState.Content,
    actions: DeckActions,
    keyLoss: KeyLossActions,
    list: LazyListState,
    modifier: Modifier,
) = Column(modifier.fillMaxSize()) {
    if (state.syncing) {
        val syncing = stringResource(R.string.decks_syncing)
        LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = syncing })
    }
    val sections = state.sections
    // Saved, so the chosen category survives rotation; a category that has no decks any more falls back to "Alle".
    var chosen by rememberSaveable { mutableStateOf<DeckCategory?>(null) }
    val filter = chosen?.takeIf { category -> sections.any { it.category == category } }
    // Full width, so the list also scrolls beside the centred cards on wide screens.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val horizontal = contentPadding(maxWidth)
        Column(Modifier.fillMaxSize()) {
            if (sections.size >= 2) {
                CategoryFilter(sections.map { it.category }, filter, onChoose = { chosen = it }, horizontal)
            }
            // The bottom padding keeps the last item clear of the floating action button.
            DeckItems(
                state,
                sections.filter { filter == null || it.category == filter },
                actions,
                keyLoss,
                list,
                PaddingValues(horizontal, Spacing.l, horizontal, FAB_CLEARANCE),
            )
        }
    }
}

/** "Alle" and one chip per present category; stays above the list, so it does not scroll away. */
@Composable
private fun CategoryFilter(
    categories: List<DeckCategory>,
    chosen: DeckCategory?,
    onChoose: (DeckCategory?) -> Unit,
    horizontal: Dp,
) = Row(
    Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(start = horizontal, end = horizontal, top = Spacing.s)
        .selectableGroup(),
    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
) {
    FilterChip(chosen == null, onClick = { onChoose(null) }, label = { Text(stringResource(R.string.decks_filter_all)) })
    categories.forEach { category ->
        FilterChip(chosen == category, onClick = { onChoose(category) }, label = { Text(stringResource(category.label)) })
    }
}

@Composable
private fun DeckItems(
    state: DecksUiState.Content,
    sections: List<DeckSection>,
    actions: DeckActions,
    keyLoss: KeyLossActions,
    list: LazyListState,
    padding: PaddingValues,
) = LazyColumn(
    modifier = Modifier.fillMaxSize(),
    state = list,
    contentPadding = padding,
    verticalArrangement = Arrangement.spacedBy(Spacing.m),
) {
    if (state.keyLosses.isNotEmpty()) item { KeyLossBanner(state.keyLosses, keyLoss) }
    if (state.syncPartiallyFailed) item { SyncPartialBanner() }
    sections.forEach { section ->
        // No key: the list keeps its first visible item by key, so a keyed heading at the top would scroll a
        // category added above it (e.g. after an import) out of view.
        item { SectionHeading(section.category) }
        items(section.decks, key = { it.id.value }) { deck ->
            DeckCard(
                deck,
                onStudy = { actions.start(deck.id, DeckStart.Study()) },
                onPractice = { actions.start(deck.id, DeckStart.Practice()) },
                onOptions = { actions.options(deck) },
                onBrowse = actions.browse?.let { { it(deck.id) } },
                menu = actions.menu,
            )
        }
    }
    item { Disclaimer(Modifier.padding(vertical = Spacing.s)) }
}

@Composable
private fun SectionHeading(category: DeckCategory) =
    Text(
        stringResource(category.label),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = Spacing.s).semantics { heading() },
    )

@Composable
private fun KeyLossBanner(
    losses: Set<KeyLoss>,
    actions: KeyLossActions,
) = Banner(
    icon = R.drawable.ic_warning,
    containerColor = MaterialTheme.colorScheme.errorContainer,
    title = stringResource(R.string.key_loss_title),
) {
    if (KeyLoss.DATABASE in losses) Text(stringResource(R.string.key_loss_database), style = MaterialTheme.typography.bodyMedium)
    if (KeyLoss.KEYSET in losses) Text(stringResource(R.string.key_loss_keyset), style = MaterialTheme.typography.bodyMedium)
    Row(Modifier.align(Alignment.End)) {
        if (KeyLoss.KEYSET in losses) TextButton(onClick = actions.openApiKey) { Text(stringResource(R.string.key_loss_to_settings)) }
        TextButton(onClick = actions.acknowledge) { Text(stringResource(R.string.key_loss_ack)) }
    }
}

@Composable
private fun SyncPartialBanner() =
    Banner(icon = R.drawable.ic_error, containerColor = MaterialTheme.colorScheme.errorContainer) {
        Text(stringResource(R.string.decks_sync_partial), style = MaterialTheme.typography.bodyMedium)
    }

private val FAB_CLEARANCE = 88.dp

private class DeckActions(
    val start: (DeckId, DeckStart) -> Unit,
    val options: (DeckItem) -> Unit,
    val browse: ((DeckId) -> Unit)?,
    val menu: DeckMenu,
)

private class KeyLossActions(
    val acknowledge: () -> Unit,
    val openApiKey: () -> Unit,
)

/** A card generation that stopped (failure, closed app) and can be continued (F.13). */
@Composable
private fun JobOffer(
    job: JobSummary,
    onResume: () -> Unit,
    onDiscard: () -> Unit,
) = Banner(
    R.drawable.ic_auto_awesome,
    MaterialTheme.colorScheme.secondaryContainer,
    Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s),
    title = stringResource(R.string.decks_job_title),
) {
    Text(
        pluralStringResource(R.plurals.decks_job_body, job.cards, job.deckTitle, job.nextChunk, job.chunks, job.cards),
        style = MaterialTheme.typography.bodyMedium,
    )
    Row(Modifier.align(Alignment.End)) {
        TextButton(onClick = onDiscard) { Text(stringResource(R.string.generate_discard)) }
        TextButton(onClick = onResume) { Text(stringResource(R.string.generate_resume)) }
    }
}

@Composable
private fun DiscardJobDialog(
    onDiscard: () -> Unit,
    onDismiss: () -> Unit,
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.decks_job_discard_title)) },
    text = { Text(stringResource(R.string.decks_job_discard_body)) },
    confirmButton = { TextButton(onClick = onDiscard) { Text(stringResource(R.string.generate_discard)) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
)

/** Shown while a picked document is read and stored (a big PDF takes a moment); announced politely. */
@Composable
private fun AddingDocumentNote(modifier: Modifier) =
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.l)
                .zIndex(1f)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(
            Modifier.padding(Spacing.m),
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
            Text(stringResource(R.string.document_adding), style = MaterialTheme.typography.bodyMedium)
        }
    }
