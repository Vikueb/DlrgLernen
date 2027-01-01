package de.vikueb.dlrglernen.ui.decks

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import de.vikueb.dlrglernen.ui.ai.GenerationAccess
import de.vikueb.dlrglernen.ui.components.Banner
import de.vikueb.dlrglernen.ui.components.Disclaimer
import de.vikueb.dlrglernen.ui.components.EmptyState
import de.vikueb.dlrglernen.ui.components.ErrorState
import de.vikueb.dlrglernen.ui.components.IconNote
import de.vikueb.dlrglernen.ui.components.LoadingState
import de.vikueb.dlrglernen.ui.components.StateAction
import de.vikueb.dlrglernen.ui.components.TopLevelScaffold
import de.vikueb.dlrglernen.ui.components.contentPadding
import de.vikueb.dlrglernen.ui.format.label
import de.vikueb.dlrglernen.ui.generate.DiscardJobDialog
import de.vikueb.dlrglernen.ui.generate.text
import de.vikueb.dlrglernen.ui.importing.AttachResult
import de.vikueb.dlrglernen.ui.theme.Spacing
import de.vikueb.dlrglernen.ui.tutorial.AddDeckTutorial
import de.vikueb.dlrglernen.ui.tutorial.TutorialStop
import de.vikueb.dlrglernen.ui.tutorial.TutorialTarget
import de.vikueb.dlrglernen.ui.tutorial.tutorialSheetState
import de.vikueb.dlrglernen.ui.tutorial.tutorialTarget

/**
 * The deck list. Without shipped decks [onDiscover] is null and the catalog is not offered. "Deck hinzufügen" (the "+" in the top bar, and a button in the empty list) opens a sheet whose
 * import entry calls [onImportFile] (the file picker);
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
    onManageDocuments: (DeckId) -> Unit = {},
    job: JobSummary? = null,
    onResumeJob: () -> Unit = {},
    onDiscardJob: () -> Unit = {},
    onDiscover: (() -> Unit)? = null,
    generation: GenerationAccess = GenerationAccess.AVAILABLE,
) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var discardingJob by rememberSaveable { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<DeckDialog?>(null) }
    val snackbar = remember { SnackbarHostState() }
    MessageSnackbar(message, snackbar, onMessageShown)
    val list = rememberLazyListState()
    TopLevelScaffold(
        stringResource(R.string.app_name),
        snackbarHost = { SnackbarHost(snackbar) },
        // F.14: in the pinned top bar, so it stays reachable with many decks and covers no deck.
        actions = {
            IconButton(onClick = { adding = true }, modifier = Modifier.tutorialTarget(TutorialTarget.ADD_DECK)) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = stringResource(R.string.decks_add))
            }
        },
    ) { padding ->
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

                            override fun manageDocuments(deck: DeckItem) = onManageDocuments(deck.id)
                        },
                ),
                KeyLossActions(onAcknowledgeKeyLoss, onOpenApiKey),
                onRetry,
                onDiscover,
                onImportFile,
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
            onDiscover =
                onDiscover?.let {
                    {
                        adding = false
                        it()
                    }
                },
            onImportFile = {
                adding = false
                onImportFile()
            },
            onGenerateFile = {
                adding = false
                onGenerateFile()
            },
            generation = generation,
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
    onDiscover: (() -> Unit)?,
    onImportFile: () -> Unit,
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
                stringResource(if (onDiscover != null) R.string.decks_empty_body else R.string.decks_empty_body_no_catalog),
                modifier,
                action =
                    if (onDiscover != null) {
                        StateAction(stringResource(R.string.catalog_title), onDiscover)
                    } else {
                        StateAction(stringResource(R.string.add_import_title), onImportFile)
                    },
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
    if (message == null) return
    val text = deckMessageText(message)
    LaunchedEffect(message) {
        snackbar.showSnackbar(text)
        onShown(message)
    }
}

/** The text of [message], as the snackbar of the deck list shows it (also used for files shared with the app). */
@Composable
internal fun deckMessageText(message: DeckMessage): String =
    when (message) {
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

/**
 * The ways to add a deck: a shipped one from the catalog (if there are any), import a deck file, or create one from a document with the AI.
 * Without [generation] the last is greyed out, with the reason below it at full contrast.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddDeckSheet(
    onDiscover: (() -> Unit)?,
    onImportFile: () -> Unit,
    onGenerateFile: () -> Unit,
    generation: GenerationAccess,
    onDismiss: () -> Unit,
) = ModalBottomSheet(
    onDismissRequest = onDismiss,
    // The tutorial's text on top must not leave the import below the fold.
    sheetState = tutorialSheetState(TutorialStop.ADD_DECK),
) {
    AddDeckTutorial(generation, onClose = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState())) { AddDeckEntries(onDiscover, onImportFile, onGenerateFile, generation) }
    }
}

@Composable
private fun AddDeckEntries(
    onDiscover: (() -> Unit)?,
    onImportFile: () -> Unit,
    onGenerateFile: () -> Unit,
    generation: GenerationAccess,
) {
    onDiscover?.let {
        ListItem(
            onClick = it,
            supportingContent = { Text(stringResource(R.string.add_discover_body)) },
            leadingContent = { Icon(painterResource(R.drawable.ic_decks), contentDescription = null) },
        ) { Text(stringResource(R.string.add_discover_title)) }
    }
    ListItem(
        onClick = onImportFile,
        supportingContent = { Text(stringResource(R.string.add_import_body)) },
        leadingContent = { Icon(painterResource(R.drawable.ic_upload_file), contentDescription = null) },
        modifier = Modifier.tutorialTarget(TutorialTarget.IMPORT_FILE),
    ) { Text(stringResource(R.string.add_import_title)) }
    val missing =
        when (generation) {
            GenerationAccess.AVAILABLE -> null
            GenerationAccess.NEEDS_KEY -> R.string.add_generate_needs_key
            GenerationAccess.NOT_WITH_PROVIDER -> R.string.add_generate_not_on_device
        }
    ListItem(
        onClick = onGenerateFile,
        enabled = missing == null,
        supportingContent = { Text(stringResource(R.string.add_generate_body)) },
        leadingContent = { Icon(painterResource(R.drawable.ic_auto_awesome), contentDescription = null) },
        modifier =
            Modifier
                .tutorialTarget(TutorialTarget.GENERATE_FILE, enabled = missing == null)
                .padding(bottom = if (missing == null) Spacing.l else 0.dp),
    ) { Text(stringResource(R.string.add_generate_title)) }
    missing?.let {
        IconNote(R.drawable.ic_info, stringResource(it), Modifier.padding(start = Spacing.l, end = Spacing.l, bottom = Spacing.l))
    }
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
            DeckItems(
                state,
                sections.filter { filter == null || it.category == filter },
                actions,
                keyLoss,
                list,
                PaddingValues(horizontal, Spacing.l),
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
) {
    val decks = sections.flatMap { it.decks }
    val tutorialDeck = (decks.firstOrNull { it.canStudy } ?: decks.firstOrNull { it.cardCount > 0 })?.id
    LazyColumn(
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
                    inTutorial = deck.id == tutorialDeck,
                )
            }
        }
        item { Disclaimer(Modifier.padding(vertical = Spacing.s)) }
    }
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
