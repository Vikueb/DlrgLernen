package de.vikueb.dlrglernen.ui.generate

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.ai.EuroRange
import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.generation.CardMix
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.ui.chat.ErrorAction
import de.vikueb.dlrglernen.ui.chat.action
import de.vikueb.dlrglernen.ui.chat.body
import de.vikueb.dlrglernen.ui.chat.retryLabel
import de.vikueb.dlrglernen.ui.chat.retryWaitSeconds
import de.vikueb.dlrglernen.ui.chat.title
import de.vikueb.dlrglernen.ui.components.BackTopAppBar
import de.vikueb.dlrglernen.ui.components.Banner
import de.vikueb.dlrglernen.ui.components.CategoryDropdown
import de.vikueb.dlrglernen.ui.components.ErrorState
import de.vikueb.dlrglernen.ui.components.GeminiTermsCard
import de.vikueb.dlrglernen.ui.components.IconNote
import de.vikueb.dlrglernen.ui.components.LoadingState
import de.vikueb.dlrglernen.ui.components.StateAction
import de.vikueb.dlrglernen.ui.components.ValueDropdown
import de.vikueb.dlrglernen.ui.components.contentWidth
import de.vikueb.dlrglernen.ui.components.euros
import de.vikueb.dlrglernen.ui.components.germanNumber
import de.vikueb.dlrglernen.ui.components.pricesAsOf
import de.vikueb.dlrglernen.ui.settings.description
import de.vikueb.dlrglernen.ui.settings.generationText
import de.vikueb.dlrglernen.ui.settings.text
import de.vikueb.dlrglernen.ui.settings.title
import de.vikueb.dlrglernen.ui.theme.Spacing
import kotlinx.coroutines.delay

/** Where the generation screen leads. */
class GenerateNavigation(
    val onBack: () -> Unit,
    val onDone: () -> Unit,
    val onOpenApiKey: () -> Unit,
    val onOpenModelChoice: () -> Unit,
    val onChooseOther: () -> Unit,
)

/**
 * Creating cards from a document (docs/design/phase5-import-ui.md §3): setup with a local cost estimate, progress
 * with cancel, pauses on retryable errors, and the review before saving. Back during a run or the review asks first.
 */
@Composable
fun GenerateScreen(
    state: GenerateUiState,
    actions: GenerateActions,
    navigation: GenerateNavigation,
) {
    var asking by rememberSaveable { mutableStateOf(false) }
    val running = state is GenerateUiState.Uploading || state is GenerateUiState.Running
    // Leaving drops the cards made so far: in the review, and after a pause or failure with cards, ask first.
    val reviewing =
        state is GenerateUiState.Review ||
            (state as? GenerateUiState.Paused)?.cards?.let { it > 0 } == true ||
            (state as? GenerateUiState.Failed)?.cards?.let { it > 0 } == true
    val back = { if (running || reviewing) asking = true else navigation.onBack() }
    BackHandler(enabled = running || reviewing) { asking = true }
    if (state == GenerateUiState.Done) LaunchedEffect(Unit) { navigation.onDone() }
    Scaffold(
        topBar = {
            BackTopAppBar(stringResource(R.string.generate_title), back, actions = {
                if (state is GenerateUiState.Review) SelectAllAction(state, actions)
            })
        },
        bottomBar = { if (state is GenerateUiState.Review) ReviewSaveBar(state, actions) },
        // With the keyboard: edge-to-edge, adjustResize no longer shrinks the window, so the setup's end (the title
        // is edited at its top) could not be scrolled above the keyboard.
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (state) {
            GenerateUiState.Reading, GenerateUiState.Done -> LoadingState(stringResource(R.string.generate_reading), modifier)
            is GenerateUiState.Unusable -> Unusable(state.problem, navigation, modifier)
            is GenerateUiState.Setup -> SetupContent(state, actions, navigation, modifier)
            is GenerateUiState.Resume -> ResumeContent(state, actions, navigation, modifier)
            GenerateUiState.Uploading -> Progress(null, onCancel = { asking = true }, modifier)
            is GenerateUiState.Running -> Progress(state, onCancel = { asking = true }, modifier)
            is GenerateUiState.Paused -> PausedContent(state, actions, modifier)
            is GenerateUiState.Failed -> FailedContent(state, actions, navigation, modifier)
            is GenerateUiState.Review -> ReviewContent(state, actions, modifier)
        }
    }
    if (asking && running) CancelDialog(actions, onDismiss = { asking = false })
    if (asking && reviewing) DiscardDialog(onDiscard = actions::discard, onDismiss = { asking = false })
}

@Composable
private fun Unusable(
    problem: SourceProblem,
    navigation: GenerateNavigation,
    modifier: Modifier,
) = ErrorState(
    stringResource(R.string.generate_unusable_title),
    modifier,
    body = stringResource(problem.text),
    action = StateAction(stringResource(R.string.file_choose_other), navigation.onChooseOther),
)

@Composable
private fun SetupContent(
    state: GenerateUiState.Setup,
    actions: GenerateActions,
    navigation: GenerateNavigation,
    modifier: Modifier,
) = Column(
    modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.l),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Column(Modifier.contentWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
        DocumentSection(state.document, navigation.onChooseOther)
        TargetSection(state, actions)
        CardMixSection(state.cardMix, actions::setCardMix)
        if (!state.provider.capabilities.deckGeneration) {
            NoGenerationBanner(navigation.onOpenModelChoice)
        } else if (state.hasKey) {
            ModelSection(state.provider, state.model, actions::setModel)
            val text = state.provider.text
            CostBanner(state.cost, state.chunks, state.provider)
            IconNote(R.drawable.ic_info, stringResource(state.provider.generationText.privacy))
            text.terms?.let { IconNote(R.drawable.ic_info, stringResource(it)) }
            if (state.termsRequired) GeminiTermsCard(actions::confirmTerms)
            Button(onClick = actions::start, enabled = state.canStart, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.generate_start))
            }
        } else {
            ModelSection(state.provider, state.model, actions::setModel)
            NoKeyBanner(state.provider, navigation.onOpenApiKey)
        }
    }
}

@Composable
private fun DocumentSection(
    document: DocumentInfo,
    onChooseOther: (() -> Unit)?,
) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
    Text(document.name, style = MaterialTheme.typography.titleMedium)
    val size =
        document.pages?.let { pluralStringResource(R.plurals.generate_doc_pdf, it, it) }
            ?: stringResource(R.string.generate_doc_text, germanNumber((document.chars ?: 0).toLong()))
    Text(size, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    onChooseOther?.let { TextButton(onClick = it) { Text(stringResource(R.string.file_choose_other)) } }
}

/** A stored job with the settings it was started with (fixed) and the cost of its remaining chunks. */
@Composable
private fun ResumeContent(
    state: GenerateUiState.Resume,
    actions: GenerateActions,
    navigation: GenerateNavigation,
    modifier: Modifier,
) = Column(
    modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.l),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Column(Modifier.contentWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
        Text(
            stringResource(R.string.generate_resume_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        DocumentSection(state.document, onChooseOther = null)
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            val target = if (state.existingDeck) R.string.generate_resume_existing else R.string.generate_resume_new
            Text(stringResource(target, state.deckTitle), style = MaterialTheme.typography.bodyLarge)
            Text(
                pluralStringResource(R.plurals.generate_resume_progress, state.cards, state.nextChunk, state.chunks, state.cards),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                stringResource(
                    R.string.generate_resume_settings,
                    stringResource(state.model.title(state.provider)),
                    stringResource(state.cardMix.label),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.hasKey) {
            val text = state.provider.text
            CostBanner(state.cost, state.chunks - state.nextChunk, state.provider)
            if (state.document.pages != null) IconNote(R.drawable.ic_info, stringResource(R.string.generate_resume_reupload))
            IconNote(R.drawable.ic_info, stringResource(state.provider.generationText.privacy))
            text.terms?.let { IconNote(R.drawable.ic_info, stringResource(it)) }
            if (state.termsRequired) GeminiTermsCard(actions::confirmTerms)
        } else {
            NoKeyBanner(state.provider, navigation.onOpenApiKey)
        }
        Column(Modifier.align(Alignment.End), horizontalAlignment = Alignment.End) {
            if (state.hasKey) {
                Button(
                    onClick = actions::resume,
                    enabled = state.canResume,
                ) { Text(stringResource(R.string.generate_resume)) }
            }
            if (state.cards > 0) TextButton(onClick = actions::reviewSoFar) { Text(stringResource(R.string.generate_continue_with_cards)) }
            var discarding by rememberSaveable { mutableStateOf(false) }
            TextButton(onClick = { discarding = true }) { Text(stringResource(R.string.generate_discard)) }
            if (discarding) {
                DiscardJobDialog(
                    onDiscard = {
                        discarding = false
                        actions.discard()
                    },
                    onDismiss = { discarding = false },
                )
            }
        }
    }
}

@Composable
private fun TargetSection(
    state: GenerateUiState.Setup,
    actions: GenerateActions,
) = Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
    RadioRow(
        stringResource(R.string.generate_target_new),
        state.target == GenerateTarget.NewDeck,
    ) { actions.setTarget(GenerateTarget.NewDeck) }
    if (state.target == GenerateTarget.NewDeck) {
        OutlinedTextField(
            value = state.title,
            onValueChange = actions::setTitle,
            label = { Text(stringResource(R.string.field_title)) },
            isError = !state.titleValid,
            supportingText = if (state.titleValid) null else ({ Text(stringResource(R.string.deck_title_invalid)) }),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        CategoryDropdown(state.category, actions::setCategory, Modifier.fillMaxWidth())
    }
    val existing = state.target as? GenerateTarget.Existing
    if (state.decks.isNotEmpty()) {
        RadioRow(stringResource(R.string.generate_target_existing), existing != null) {
            actions.setTarget(GenerateTarget.Existing(state.decks.first()))
        }
    }
    if (existing != null) {
        ValueDropdown(
            stringResource(R.string.generate_choose_deck),
            existing.deck,
            state.decks,
            { deckLabel(it) },
            { actions.setTarget(GenerateTarget.Existing(it)) },
            Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun deckLabel(deck: DeckChoice): String {
    val origin = stringResource(if (deck.origin == Deck.Origin.BUNDLED) R.string.deck_bundled_label else R.string.deck_user_label)
    return "${deck.title} ($origin)"
}

@Composable
private fun CardMixSection(
    mix: CardMix,
    onSelect: (CardMix) -> Unit,
) = Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
    Text(stringResource(R.string.generate_card_mix), style = MaterialTheme.typography.titleSmall)
    CardMix.entries.forEach { choice ->
        RadioRow(stringResource(choice.label), choice == mix) { onSelect(choice) }
    }
}

private val CardMix.label: Int
    @StringRes get() =
        when (this) {
            CardMix.MIXED -> R.string.generate_card_mix_mixed
            CardMix.MOSTLY_MC -> R.string.generate_card_mix_mostly_mc
            CardMix.ONLY_MC -> R.string.generate_card_mix_only_mc
            CardMix.ONLY_QA -> R.string.generate_card_mix_only_qa
        }

@Composable
private fun ModelSection(
    provider: AiProvider,
    model: AiModelChoice,
    onSelect: (AiModelChoice) -> Unit,
) = Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
    Text(stringResource(R.string.generate_model), style = MaterialTheme.typography.titleSmall)
    AiModelChoice.entries.forEach { choice ->
        RadioRow(
            stringResource(choice.title(provider)),
            choice == model,
            stringResource(choice.description(provider)),
        ) {
            onSelect(choice)
        }
    }
}

@Composable
private fun RadioRow(
    label: String,
    selected: Boolean,
    supporting: String? = null,
    onClick: () -> Unit,
) = Row(
    Modifier
        .fillMaxWidth()
        .heightIn(min = 56.dp)
        .selectable(selected, role = Role.RadioButton, onClick = onClick),
    horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    verticalAlignment = Alignment.CenterVertically,
) {
    RadioButton(selected = selected, onClick = null)
    Column {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        supporting?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun CostBanner(
    cost: EuroRange,
    chunks: Int,
    provider: AiProvider,
) = Banner(R.drawable.ic_info, MaterialTheme.colorScheme.secondaryContainer) {
    val organization = stringResource(provider.text.organization)
    val text =
        if (cost.minCents == cost.maxCents) {
            // Both ends at the 10-cent floor: the run costs less than that.
            pluralStringResource(R.plurals.generate_cost_tiny, chunks, euros(cost.maxCents), chunks, organization)
        } else {
            pluralStringResource(R.plurals.generate_cost, chunks, euros(cost.minCents), euros(cost.maxCents), chunks, organization)
        }
    Text(text, style = MaterialTheme.typography.bodyMedium)
    Text(stringResource(provider.generationText.costNote, pricesAsOf()), style = MaterialTheme.typography.bodySmall)
}

/** The active provider (the on-device model) cannot generate decks; a cloud provider is chosen in the settings. */
@Composable
private fun NoGenerationBanner(onOpenSettings: () -> Unit) =
    Banner(R.drawable.ic_info, MaterialTheme.colorScheme.secondaryContainer, title = stringResource(R.string.generate_on_device_title)) {
        Text(stringResource(R.string.generate_on_device_body), style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = onOpenSettings, modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.chat_to_settings)) }
    }

@Composable
private fun NoKeyBanner(
    provider: AiProvider,
    onOpenApiKey: () -> Unit,
) = Banner(R.drawable.ic_key, MaterialTheme.colorScheme.secondaryContainer, title = stringResource(R.string.chat_no_key_title)) {
    Text(stringResource(R.string.generate_no_key_body, stringResource(provider.text.name)), style = MaterialTheme.typography.bodyMedium)
    TextButton(onClick = onOpenApiKey, modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.chat_to_settings)) }
}

@Composable
private fun Progress(
    running: GenerateUiState.Running?,
    onCancel: () -> Unit,
    modifier: Modifier,
) = Column(
    modifier.fillMaxSize().padding(Spacing.l),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
) {
    Column(Modifier.contentWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        val status =
            if (running == null) {
                stringResource(R.string.generate_uploading)
            } else {
                pluralStringResource(R.plurals.generate_progress, running.cards, running.chunk, running.count, running.cards)
            }
        if (running == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(progress = { (running.chunk - 1).toFloat() / running.count }, modifier = Modifier.fillMaxWidth())
        }
        // One status node announces chunk changes, not every card.
        Text(status, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        running?.pages?.let {
            Text(
                stringResource(R.string.generate_pages, it.first, it.last),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        running?.retry?.let { RetryCountdown(it) }
        Text(stringResource(R.string.generate_keep_open), style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = onCancel, modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.generate_cancel)) }
    }
}

/** The wait before an automatic retry, counted down (announced once, not every second). */
@Composable
private fun RetryCountdown(retry: AutoRetry) {
    var left by remember(retry) { mutableLongStateOf(retry.seconds) }
    LaunchedEffect(retry) {
        while (left > 1) {
            delay(SECOND_MILLIS)
            left--
        }
    }
    val text =
        when (retry.error) {
            is AiError.RateLimited -> R.string.generate_retry_rate_limited
            AiError.Offline -> R.string.generate_retry_offline
            else -> R.string.generate_retry_overloaded
        }
    // The reason is announced once; the ticking seconds are not (they would interrupt every second).
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            stringResource(text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Text(
            stringResource(R.string.generate_retry_countdown, left),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PausedContent(
    state: GenerateUiState.Paused,
    actions: GenerateActions,
    modifier: Modifier,
) = Column(
    modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.l),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Banner(
        R.drawable.ic_warning,
        MaterialTheme.colorScheme.errorContainer,
        Modifier.contentWidth().semantics { liveRegion = LiveRegionMode.Polite },
        title = state.error.title(),
    ) {
        Text(state.error.body(state.provider), style = MaterialTheme.typography.bodyMedium)
        if (state.reupload) Text(stringResource(R.string.generate_retry_reupload), style = MaterialTheme.typography.bodySmall)
        PauseActions(state, actions)
    }
}

@Composable
private fun ColumnScope.PauseActions(
    state: GenerateUiState.Paused,
    actions: GenerateActions,
) {
    var waiting by rememberSaveable(state) { mutableLongStateOf(state.error.retryWaitSeconds) }
    LaunchedEffect(state) {
        while (waiting > 0) {
            delay(SECOND_MILLIS)
            waiting--
        }
    }
    Column(Modifier.align(Alignment.End), horizontalAlignment = Alignment.End) {
        TextButton(onClick = actions::retry, enabled = waiting <= 0) { Text(retryLabel(waiting)) }
        if (state.cards > 0) TextButton(onClick = actions::reviewSoFar) { Text(stringResource(R.string.generate_continue_with_cards)) }
        TextButton(onClick = actions::discard) { Text(stringResource(R.string.generate_discard)) }
    }
}

private const val SECOND_MILLIS = 1_000L

@Composable
private fun FailedContent(
    state: GenerateUiState.Failed,
    actions: GenerateActions,
    navigation: GenerateNavigation,
    modifier: Modifier,
) = Column(modifier.fillMaxSize()) {
    val toSettings =
        when (state.error.action) {
            ErrorAction.SETTINGS -> navigation.onOpenApiKey
            ErrorAction.MODEL_CHOICE -> navigation.onOpenModelChoice
            ErrorAction.NONE, ErrorAction.RETRY -> null
        }
    ErrorState(
        state.error.title(),
        Modifier.weight(1f),
        body = state.error.body(state.provider),
        action = toSettings?.let { StateAction(stringResource(R.string.chat_to_settings), it) },
    )
    if (state.cards > 0) {
        TextButton(onClick = actions::reviewSoFar, modifier = Modifier.align(Alignment.CenterHorizontally).padding(Spacing.l)) {
            Text(stringResource(R.string.generate_continue_with_cards))
        }
    }
}

@Composable
private fun CancelDialog(
    actions: GenerateActions,
    onDismiss: () -> Unit,
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.generate_cancel_title)) },
    text = { Text(stringResource(R.string.generate_cancel_body)) },
    confirmButton = {
        Column(horizontalAlignment = Alignment.End) {
            TextButton(onClick = {
                onDismiss()
                actions.reviewSoFar()
            }) { Text(stringResource(R.string.generate_cancel_review)) }
            TextButton(onClick = {
                onDismiss()
                actions.discard()
            }) { Text(stringResource(R.string.generate_discard)) }
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.generate_cancel_keep)) }
        }
    },
)

@Composable
private fun DiscardDialog(
    onDiscard: () -> Unit,
    onDismiss: () -> Unit,
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.review_discard_title)) },
    text = { Text(stringResource(R.string.review_discard_body)) },
    confirmButton = {
        TextButton(onClick = {
            onDismiss()
            onDiscard()
        }) { Text(stringResource(R.string.generate_discard)) }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
)
