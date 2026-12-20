package de.vikueb.dlrglernen.ui.chat

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.ai.ChatLimits
import de.vikueb.dlrglernen.domain.ai.UntrustedText
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.ui.chat.CardChatUiState.Content
import de.vikueb.dlrglernen.ui.components.BackTopAppBar
import de.vikueb.dlrglernen.ui.components.Banner
import de.vikueb.dlrglernen.ui.components.CardLabel
import de.vikueb.dlrglernen.ui.components.ConfirmDeleteDialog
import de.vikueb.dlrglernen.ui.components.ErrorState
import de.vikueb.dlrglernen.ui.components.IconNote
import de.vikueb.dlrglernen.ui.components.LoadingState
import de.vikueb.dlrglernen.ui.components.SourceReference
import de.vikueb.dlrglernen.ui.components.StateAction
import de.vikueb.dlrglernen.ui.components.contentWidth
import de.vikueb.dlrglernen.ui.theme.LocalReducedMotion
import de.vikueb.dlrglernen.ui.theme.Spacing
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The input counter appears from this length on. */
private const val COUNTER_FROM = 800

/**
 * Questions about one card, answered by the AI. Full screen: the input bar sits right above the keyboard and the
 * list shrinks. AI text is untrusted and rendered only through [ChatMarkdownText].
 */
@Composable
fun CardChatScreen(
    state: CardChatUiState,
    input: String,
    actions: CardChatActions,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenModelChoice: () -> Unit = onOpenSettings,
) {
    val snackbar = remember { SnackbarHostState() }
    val content = state as? Content
    // Shown from this scope, which outlives the menu that asked for it (it leaves with the history).
    val scope = rememberCoroutineScope()
    content?.notice?.let { notice ->
        val text = stringResource(if (notice == ChatNotice.HISTORY_CLEARED) R.string.chat_cleared else R.string.chat_clear_failed)
        LaunchedEffect(notice) {
            scope.launch { snackbar.showSnackbar(text) }
            actions.noticeShown()
        }
    }
    Scaffold(
        topBar = {
            BackTopAppBar(stringResource(R.string.chat_title), onBack) {
                if (content != null && content.messages.isNotEmpty()) ClearHistoryMenu(content.streaming, actions::clearHistory)
            }
        },
        bottomBar = { content?.let { BottomBar(it, input, actions, onOpenSettings) } },
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (state) {
            CardChatUiState.Loading -> {
                LoadingState(stringResource(R.string.chat_loading), modifier)
            }

            CardChatUiState.NotFound -> {
                ErrorState(
                    stringResource(R.string.card_not_found),
                    modifier,
                    action = StateAction(stringResource(R.string.navigate_back), onBack),
                )
            }

            CardChatUiState.LoadFailed -> {
                ErrorState(
                    stringResource(R.string.chat_load_failed),
                    modifier,
                    action = StateAction(stringResource(R.string.retry), actions::retryLoading),
                )
            }

            is Content -> {
                ChatList(state, actions, ErrorNavigation(onOpenSettings, onOpenModelChoice), modifier)
            }
        }
    }
}

@Composable
private fun ClearHistoryMenu(
    streaming: Boolean,
    onClear: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.chat_more_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.chat_clear)) },
                enabled = !streaming,
                onClick = {
                    expanded = false
                    confirming = true
                },
            )
        }
    }
    if (confirming) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.chat_clear_title),
            body = stringResource(R.string.chat_clear_body),
            onConfirm = onClear,
            onDismiss = { confirming = false },
        )
    }
}

@Composable
private fun ChatList(
    state: Content,
    actions: CardChatActions,
    navigation: ErrorNavigation,
    modifier: Modifier,
) = Box(modifier.fillMaxSize()) {
    val list = rememberLazyListState()
    val reducedMotion = LocalReducedMotion.current
    // Follows new text only while the reader is at the end; touching the list stops that until they come back.
    var followEnd by remember { mutableStateOf(true) }
    LaunchedEffect(list) {
        list.interactionSource.interactions.collect { if (it is DragInteraction.Start) followEnd = false }
    }
    LaunchedEffect(list) {
        // After each scroll (not before the first): following again once the reader is back at the end.
        var scrolling = false
        snapshotFlow { list.isScrollInProgress }.collect { inProgress ->
            if (scrolling && !inProgress) followEnd = !list.canScrollForward
            scrolling = inProgress
        }
    }
    val scope = rememberCoroutineScope()
    val scrollToEnd: suspend (Boolean) -> Unit = { animate ->
        val last = list.layoutInfo.totalItemsCount - 1
        if (last >= 0) {
            if (animate && !reducedMotion) list.animateScrollToItem(last) else list.scrollToItem(last)
            list.scrollBy(TO_END_PX)
        }
    }
    LaunchedEffect(state.messages.size, state.pending, state.error) {
        snapshotFlow { list.layoutInfo.totalItemsCount }.first { it > 0 }
        if (followEnd && !list.isScrollInProgress) scrollToEnd(!state.streaming)
    }
    StatusAnnouncement(state)
    LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        chatItems(state, actions, navigation)
    }
    if (!followEnd && list.canScrollForward) {
        SmallFloatingActionButton(
            onClick = { scope.launch { scrollToEnd(true) } },
            modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.l),
        ) { Icon(painterResource(R.drawable.ic_expand_more), contentDescription = stringResource(R.string.chat_scroll_to_end)) }
    }
}

private fun LazyListScope.chatItems(
    state: Content,
    actions: CardChatActions,
    navigation: ErrorNavigation,
) {
    val item = Modifier.contentWidth().padding(horizontal = Spacing.l)
    item(key = "disclaimer") { IconNote(R.drawable.ic_info, stringResource(R.string.chat_disclaimer), item) }
    item(key = "card") { CardContext(state.card, item) }
    if (state.messages.isEmpty() && state.pending == null && state.hasKey) {
        item(key = "suggestions") { Suggestions(actions::send, item) }
    }
    items(state.messages.size) { index ->
        val message = state.messages[index]
        if (message.role == ChatMessage.Role.USER) UserMessage(message.text, item) else AiMessage(message.text, message.status.note, item)
    }
    state.pending?.let { pending ->
        item(key = "pending question") { UserMessage(pending.question, item) }
        item(key = "pending answer") { PendingAnswer(pending, item) }
    }
    state.error?.let { error -> item(key = "error") { ErrorBanner(error, actions::retry, navigation, item) } }
}

/** A hidden, polite live region: what happened to the last question. */
@Composable
private fun StatusAnnouncement(state: Content) {
    val text =
        when (state.status) {
            ChatStatus.IDLE -> {
                ""
            }

            ChatStatus.TYPING -> {
                stringResource(R.string.chat_typing)
            }

            ChatStatus.DONE -> {
                stringResource(R.string.chat_done)
            }

            ChatStatus.STOPPED -> {
                stringResource(R.string.chat_stopped)
            }

            ChatStatus.FAILED -> {
                state.error
                    ?.error
                    ?.title()
                    .orEmpty()
            }
        }
    // Draws nothing; no alpha(0f), which would hide it from TalkBack too.
    Box(
        Modifier.size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = text
        },
    )
}

@Composable
private fun CardContext(
    card: Card,
    modifier: Modifier,
) = OutlinedCard(modifier.fillMaxWidth()) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val state = stringResource(if (expanded) R.string.chat_card_expanded else R.string.chat_card_collapsed)
    val fontScale = LocalDensity.current.fontScale
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(if (expanded) R.string.chat_card_collapse else R.string.chat_card_expand)) {
                expanded = !expanded
            }.semantics { stateDescription = state }
            .padding(Spacing.m),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            CardLabel(R.string.chat_card_label)
            Text(
                card.question,
                style = MaterialTheme.typography.bodyLarge,
                maxLines =
                    if (expanded) {
                        Int.MAX_VALUE
                    } else if (fontScale >= LARGE_FONT) {
                        2
                    } else {
                        3
                    },
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(painterResource(if (expanded) R.drawable.ic_expand_less else R.drawable.ic_expand_more), contentDescription = null)
    }
    if (expanded) {
        Column(
            Modifier.padding(start = Spacing.m, end = Spacing.m, bottom = Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            when (val content = card.content) {
                is QuestionAnswer -> {
                    CardLabel(R.string.study_answer)
                    Text(content.answer, style = MaterialTheme.typography.bodyMedium)
                }

                is MultipleChoice -> {
                    CardLabel(R.string.card_correct_option)
                    content.correctIndices.sorted().forEach { index ->
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                painterResource(R.drawable.ic_check),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                            Text(content.options[index], style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            card.sourceReference?.let { SourceReference(it) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Suggestions(
    onSend: (String) -> Unit,
    modifier: Modifier,
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
    Text(stringResource(R.string.chat_suggestions_intro), style = MaterialTheme.typography.bodyMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        listOf(R.string.chat_suggestion_explain, R.string.chat_suggestion_why, R.string.chat_suggestion_current).forEach {
            val text = stringResource(it)
            SuggestionChip(onClick = { onSend(text) }, label = { Text(text) })
        }
    }
}

/** Right-aligned bubble, hugging short text, at most [USER_BUBBLE_WIDTH] of the width; plain text. */
@Composable
private fun UserMessage(
    text: String,
    modifier: Modifier,
) = BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
    val description = stringResource(R.string.chat_sender_user, text)
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.widthIn(max = maxWidth * USER_BUBBLE_WIDTH).clearAndSetSemantics { contentDescription = description },
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(Spacing.m))
    }
}

@Composable
private fun AiMessage(
    text: String,
    note: Int?,
    modifier: Modifier,
    noteIcon: Int = R.drawable.ic_info,
) = Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
    AiLabel()
    ChatMarkdownText(text)
    note?.let { IconNote(noteIcon, stringResource(it)) }
}

@Composable
private fun AiLabel() =
    Text(stringResource(R.string.chat_ai_label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)

private val ChatMessage.Status.note: Int?
    get() =
        when (this) {
            ChatMessage.Status.COMPLETE -> null
            ChatMessage.Status.STOPPED -> R.string.chat_stopped
            ChatMessage.Status.TRUNCATED -> R.string.chat_truncated
        }

@Composable
private fun PendingAnswer(
    pending: PendingExchange,
    modifier: Modifier,
) {
    when (pending.state) {
        AnswerState.STREAMING -> {
            val typing = stringResource(R.string.chat_typing)
            // While streaming, swiping reads only "AI schreibt …", never half sentences.
            val streaming = modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = typing }
            if (pending.answer.isEmpty()) {
                TypingIndicator(streaming)
            } else {
                Column(streaming, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    AiLabel()
                    ChatMarkdownText(pending.answer)
                }
            }
        }

        AnswerState.DONE -> {
            AiMessage(pending.answer, null, modifier)
        }

        AnswerState.TRUNCATED -> {
            AiMessage(pending.answer, R.string.chat_truncated, modifier)
        }

        AnswerState.STOPPED -> {
            AiMessage(pending.answer, R.string.chat_stopped, modifier)
        }

        AnswerState.INCOMPLETE -> {
            AiMessage(pending.answer, R.string.chat_incomplete, modifier, R.drawable.ic_warning)
        }

        // Only the question stays; the error banner below explains.
        AnswerState.FAILED -> {}
    }
}

@Composable
private fun TypingIndicator(modifier: Modifier) =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        AiLabel()
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.CenterVertically) {
            if (LocalReducedMotion.current) {
                Text("…", style = MaterialTheme.typography.titleLarge)
            } else {
                PulsingDots()
            }
            Text(
                stringResource(R.string.chat_typing),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

@Composable
private fun PulsingDots() {
    val transition = rememberInfiniteTransition(label = "typing")
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        repeat(DOTS) { index ->
            val alpha by transition.animateFloat(
                initialValue = MIN_DOT_ALPHA,
                targetValue = 1f,
                animationSpec =
                    infiniteRepeatable(
                        tween(PULSE_MILLIS / 2, delayMillis = index * PULSE_MILLIS / (2 * DOTS)),
                        RepeatMode.Reverse,
                    ),
                label = "dot $index",
            )
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(8.dp).alpha(alpha),
            ) {}
        }
    }
}

@Composable
private fun ErrorBanner(
    error: ChatError,
    onRetry: () -> Unit,
    navigation: ErrorNavigation,
    modifier: Modifier,
) = Banner(
    R.drawable.ic_error,
    MaterialTheme.colorScheme.errorContainer,
    modifier.semantics(mergeDescendants = true) {},
    title = error.error.title(),
) {
    Text(error.error.body(), style = MaterialTheme.typography.bodyMedium)
    when (error.error.action) {
        ErrorAction.RETRY -> {
            Button(onClick = onRetry, enabled = error.retryEnabled, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.retry))
            }
        }

        ErrorAction.SETTINGS -> {
            Button(
                onClick = navigation.apiKey,
                modifier = Modifier.align(Alignment.End),
            ) { Text(stringResource(R.string.chat_to_settings)) }
        }

        ErrorAction.MODEL_CHOICE -> {
            Button(
                onClick = navigation.modelChoice,
                modifier = Modifier.align(Alignment.End),
            ) { Text(stringResource(R.string.chat_to_settings)) }
        }

        ErrorAction.NONE -> {}
    }
}

@Composable
private fun BottomBar(
    state: Content,
    input: String,
    actions: CardChatActions,
    onOpenSettings: () -> Unit,
) = Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
    Column(
        Modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .contentWidth()
            .padding(horizontal = Spacing.l, vertical = Spacing.s),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        // A running answer can always be stopped, even if the key was deleted meanwhile.
        if (!state.hasKey && !state.streaming) {
            NoKeyBanner(onOpenSettings)
        } else {
            if (state.messages.isEmpty()) IconNote(R.drawable.ic_info, stringResource(R.string.chat_privacy_note))
            InputRow(input, state.streaming, actions)
        }
    }
}

@Composable
private fun NoKeyBanner(onOpenSettings: () -> Unit) =
    Banner(R.drawable.ic_key, MaterialTheme.colorScheme.secondaryContainer, title = stringResource(R.string.chat_no_key_title)) {
        Text(stringResource(R.string.chat_no_key_body), style = MaterialTheme.typography.bodyMedium)
        Button(onClick = onOpenSettings, modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.chat_to_settings)) }
    }

@Composable
private fun InputRow(
    input: String,
    streaming: Boolean,
    actions: CardChatActions,
) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
    val large = LocalDensity.current.fontScale >= LARGE_FONT
    OutlinedTextField(
        value = input,
        onValueChange = actions::editInput,
        modifier = Modifier.weight(1f),
        placeholder = { Text(stringResource(R.string.chat_input_placeholder)) },
        supportingText =
            if (input.length >= COUNTER_FROM) {
                { Text(stringResource(R.string.chat_input_counter, input.length, ChatLimits.MAX_QUESTION_CHARS)) }
            } else {
                null
            },
        minLines = 1,
        maxLines = if (large) 3 else 5,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )
    if (streaming) {
        FilledTonalIconButton(onClick = actions::stop, modifier = Modifier.size(48.dp)) {
            Icon(painterResource(R.drawable.ic_stop), contentDescription = stringResource(R.string.chat_stop))
        }
    } else {
        FilledIconButton(onClick = actions::sendInput, enabled = !UntrustedText.isBlank(input), modifier = Modifier.size(48.dp)) {
            Icon(painterResource(R.drawable.ic_send), contentDescription = stringResource(R.string.chat_send))
        }
    }
}

private const val USER_BUBBLE_WIDTH = 0.85f

/** More than any answer is tall; scrolling is clamped at the end. */
private const val TO_END_PX = 1_000_000f
private const val LARGE_FONT = 1.5f
private const val DOTS = 3
private const val PULSE_MILLIS = 600
private const val MIN_DOT_ALPHA = 0.3f

/** Where error actions lead: the API key screen or the model choice. */
private class ErrorNavigation(
    val apiKey: () -> Unit,
    val modelChoice: () -> Unit,
)
