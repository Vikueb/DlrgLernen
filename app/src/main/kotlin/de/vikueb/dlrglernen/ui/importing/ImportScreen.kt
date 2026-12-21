package de.vikueb.dlrglernen.ui.importing

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.importing.ImportTarget
import de.vikueb.dlrglernen.ui.components.BackTopAppBar
import de.vikueb.dlrglernen.ui.components.Banner
import de.vikueb.dlrglernen.ui.components.CategoryDropdown
import de.vikueb.dlrglernen.ui.components.ErrorState
import de.vikueb.dlrglernen.ui.components.IconNote
import de.vikueb.dlrglernen.ui.components.LoadingState
import de.vikueb.dlrglernen.ui.components.StateAction
import de.vikueb.dlrglernen.ui.components.contentWidth
import de.vikueb.dlrglernen.ui.theme.Spacing

/**
 * Imports a deck file: reading, errors, preview and (for the user's own deck of the same id) the merge choice.
 * [onChooseOther] opens the file picker again; [onDone] closes the screen after saving.
 */
@Composable
fun ImportScreen(
    state: ImportUiState,
    actions: ImportActions,
    onChooseOther: () -> Unit,
    onBack: () -> Unit,
    onDone: () -> Unit,
) {
    if (state is ImportUiState.Done) LaunchedEffect(Unit) { onDone() }
    val merging = state is ImportUiState.Merging
    BackHandler(enabled = merging) { actions.backToPreview() }
    Scaffold(
        topBar = { BackTopAppBar(stringResource(R.string.import_title), if (merging) actions::backToPreview else onBack) },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        val chooseOther = StateAction(stringResource(R.string.file_choose_other), onChooseOther)
        when (state) {
            ImportUiState.Reading, ImportUiState.Done -> {
                LoadingState(stringResource(R.string.import_reading), modifier)
            }

            ImportUiState.TooLarge -> {
                ErrorState(
                    stringResource(R.string.import_too_large_title),
                    modifier,
                    stringResource(R.string.import_too_large_body),
                    chooseOther,
                )
            }

            ImportUiState.NotText -> {
                ErrorState(
                    stringResource(R.string.import_not_text_title),
                    modifier,
                    stringResource(R.string.import_not_text_body),
                    chooseOther,
                )
            }

            ImportUiState.Unreadable -> {
                ErrorState(
                    stringResource(R.string.file_unreadable_title),
                    modifier,
                    stringResource(R.string.file_unreadable_body),
                    chooseOther,
                )
            }

            ImportUiState.BundledUnavailable -> {
                ErrorState(
                    stringResource(R.string.import_bundled_unavailable_title),
                    modifier,
                    stringResource(R.string.import_bundled_unavailable_body),
                )
            }

            is ImportUiState.Invalid -> {
                ValidationErrors(state, onChooseOther, modifier)
            }

            is ImportUiState.Preview -> {
                StepColumn(modifier) { PreviewStep(state, actions) }
            }

            is ImportUiState.Merging -> {
                StepColumn(modifier) { MergeStep(state, actions) }
            }
        }
    }
}

/** A scrolling step, at most [Spacing.maxContentWidth] wide. */
@Composable
private fun StepColumn(
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) = Column(
    modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .contentWidth()
        .padding(Spacing.l),
    verticalArrangement = Arrangement.spacedBy(Spacing.m),
    content = content,
)

@Composable
private fun ColumnScope.PreviewStep(
    state: ImportUiState.Preview,
    actions: ImportActions,
) {
    val saving = state.save == SaveState.SAVING
    DeckPreview(state)
    CategoryDropdown(state.category, actions::selectCategory, Modifier.fillMaxWidth(), enabled = !saving)
    if (state.target is ImportTarget.Copy) {
        Banner(R.drawable.ic_info, MaterialTheme.colorScheme.secondaryContainer, title = stringResource(R.string.import_bundled_title)) {
            Text(stringResource(R.string.import_bundled_body), style = MaterialTheme.typography.bodyMedium)
        }
    }
    SaveStatus(state.save)
    val label =
        when {
            state.save == SaveState.FAILED -> R.string.retry
            state.target is ImportTarget.Merge -> R.string.import_continue
            state.target is ImportTarget.Copy -> R.string.import_as_copy
            else -> R.string.import_action
        }
    Button(onClick = actions::confirm, enabled = !saving, modifier = Modifier.fillMaxWidth()) { Text(stringResource(label)) }
}

@Composable
private fun DeckPreview(state: ImportUiState.Preview) =
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Text(state.deck.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            if (state.deck.description.isNotBlank()) ExpandableText(state.deck.description)
            val stats = state.stats
            Text(
                pluralStringResource(R.plurals.import_card_count, stats.cards, stats.cards, stats.multipleChoice),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (stats.flagged > 0) {
                IconNote(R.drawable.ic_warning, pluralStringResource(R.plurals.import_flag_count, stats.flagged, stats.flagged))
            }
            if (stats.byAi > 0) {
                IconNote(R.drawable.ic_auto_awesome, pluralStringResource(R.plurals.import_ai_count, stats.byAi, stats.byAi))
            }
            Text(
                stringResource(R.string.import_version, state.deck.version),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

/** At most four lines with "Mehr"/"Weniger" when the text is longer. */
@Composable
private fun ExpandableText(text: String) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var overflows by rememberSaveable { mutableStateOf(false) }
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        maxLines = if (expanded) Int.MAX_VALUE else COLLAPSED_LINES,
        onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
    )
    if (overflows) {
        TextButton(onClick = { expanded = !expanded }) {
            Text(stringResource(if (expanded) R.string.import_less else R.string.import_more))
        }
    }
}

/** Saving progress or the failure banner; announced politely. */
@Composable
internal fun SaveStatus(
    save: SaveState,
    @StringRes failedTitle: Int = R.string.import_save_failed_title,
) =
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        when (save) {
            SaveState.IDLE -> {}

            SaveState.SAVING -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(stringResource(R.string.import_saving), style = MaterialTheme.typography.bodyMedium)
            }

            SaveState.FAILED -> {
                Banner(
                    R.drawable.ic_error,
                    MaterialTheme.colorScheme.errorContainer,
                    title = stringResource(failedTitle),
                ) {
                    Text(stringResource(R.string.import_save_failed_body), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }

/** The primary button in the error colour, for an irreversible choice. */
@Composable
internal fun DangerButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean,
    danger: Boolean,
) = Button(
    onClick = onClick,
    enabled = enabled,
    modifier = Modifier.fillMaxWidth(),
    colors =
        if (danger) {
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
            )
        } else {
            ButtonDefaults.buttonColors()
        },
) { Text(text) }

private const val COLLAPSED_LINES = 4
