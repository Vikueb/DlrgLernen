package de.vikueb.dlrglernen.ui.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.ui.chat.CardChatUiState.Content
import de.vikueb.dlrglernen.ui.components.BackTopAppBar
import de.vikueb.dlrglernen.ui.components.CardLabel
import de.vikueb.dlrglernen.ui.components.ConfirmDeleteDialog
import de.vikueb.dlrglernen.ui.components.ErrorState
import de.vikueb.dlrglernen.ui.components.IconNote
import de.vikueb.dlrglernen.ui.components.LoadingState
import de.vikueb.dlrglernen.ui.components.SourceReference
import de.vikueb.dlrglernen.ui.components.StateAction
import de.vikueb.dlrglernen.ui.components.contentWidth
import de.vikueb.dlrglernen.ui.decks.deckMessageText
import de.vikueb.dlrglernen.ui.theme.LocalReducedMotion
import de.vikueb.dlrglernen.ui.theme.Spacing
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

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
    onAddDocument: () -> Unit = {},
    onManageDocuments: () -> Unit = {},
) {
    val snackbar = remember { SnackbarHostState() }
    val content = state as? Content
    // Shown from this scope, which outlives the menu that asked for it (it leaves with the history).
    val scope = rememberCoroutineScope()
    content?.notice?.let { notice ->
        val text =
            stringResource(
                when (notice) {
                    ChatNotice.HISTORY_CLEARED -> R.string.chat_cleared
                    ChatNotice.CLEAR_FAILED -> R.string.chat_clear_failed
                    ChatNotice.DOCUMENT_FAILED -> R.string.chat_document_failed
                    ChatNotice.EDIT_FAILED -> R.string.chat_edit_failed
                },
            )
        LaunchedEffect(notice) {
            scope.launch { snackbar.showSnackbar(text) }
            actions.noticeShown()
        }
    }
    content?.documentResult?.let { result ->
        val text = deckMessageText(result)
        LaunchedEffect(result) {
            scope.launch { snackbar.showSnackbar(text) }
            actions.documentResultShown()
        }
    }
    content?.wholeDocumentOffer?.let { WholeDocumentDialog(it, actions::acceptWholeDocument, actions::dismissWholeDocumentOffer) }
    if (content?.documentNeeded == true) {
        DocumentNeededDialog(
            onAdd = {
                actions.dismissDocumentNeeded()
                onAddDocument()
            },
            onDismiss = actions::dismissDocumentNeeded,
        )
    }
    Scaffold(
        topBar = {
            BackTopAppBar(stringResource(R.string.chat_title), onBack) {
                if (content != null && (content.messages.isNotEmpty() || content.hasDocument)) ChatMenu(content, actions, onManageDocuments)
            }
        },
        bottomBar = { content?.let { BottomBar(it, input, actions, onOpenSettings, onAddDocument) } },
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

/** "Weitere Unterlage hinzufügen" (with a document) and "Verlauf löschen" (with a confirmation). */
@Composable
private fun ChatMenu(
    state: Content,
    actions: CardChatActions,
    onManageDocuments: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.chat_more_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (state.hasDocument) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.documents_manage)) },
                    onClick = {
                        expanded = false
                        onManageDocuments()
                    },
                )
            }
            if (state.messages.isNotEmpty()) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.chat_clear)) },
                    enabled = !state.streaming,
                    onClick = {
                        expanded = false
                        confirming = true
                    },
                )
            }
        }
    }
    if (confirming) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.chat_clear_title),
            body = stringResource(R.string.chat_clear_body),
            onConfirm = actions::clearHistory,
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
    LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        chatItems(state, actions, navigation)
    }
    // After the list: Compose leaves nodes that a later sibling fully covers out of the accessibility tree.
    StatusAnnouncement(state)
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
    if (!state.provider.usesKey) {
        // A small model errs more often than the cloud ones (docs/design/local-llm.md); said once, above the chat.
        item(key = "local") { IconNote(R.drawable.ic_info, stringResource(R.string.chat_local_model_note), item) }
    }
    item(key = "card") { CardContext(state.card, item) }
    if (state.messages.isEmpty() && state.pending == null && state.readiness.ready && !state.termsRequired) {
        item(key = "suggestions") { Suggestions(actions::send, item, askCurrency = state.provider.usesKey) }
    }
    items(state.messages.size) { index ->
        val message = state.messages[index]
        if (message.role == ChatMessage.Role.USER) {
            val last = state.canEditLastQuestion && index == state.messages.size - 2
            UserMessage(message.text, item, onEdit = if (last) actions::editLastQuestion else null)
        } else {
            AiMessage(message.text, message.status.note, item, passages = message.passages)
        }
    }
    state.pending?.let { pending ->
        item(key = "pending question") { UserMessage(pending.question, item) }
        item(key = "pending answer") { PendingAnswer(pending, item) }
    }
    state.error?.let { error -> item(key = "error") { ErrorBanner(error, state.provider, actions::retry, navigation, item) } }
}

/** A hidden, polite live region: what happened to the last question. */
@Composable
private fun StatusAnnouncement(state: Content) {
    val text =
        when (state.status) {
            // A stop is announced by the note at the input.
            ChatStatus.IDLE, ChatStatus.STOPPED -> {
                ""
            }

            ChatStatus.TYPING -> {
                stringResource(R.string.chat_typing)
            }

            ChatStatus.DONE -> {
                stringResource(R.string.chat_done)
            }

            ChatStatus.FAILED -> {
                state.error
                    ?.error
                    ?.title()
                    .orEmpty()
            }
        }
    // Draws nothing; no alpha(0f), which would hide it from TalkBack too. Without a status it has no label at all:
    // an empty one would be a nameless focus stop.
    Box(
        Modifier.size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            if (text.isNotEmpty()) contentDescription = text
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
    askCurrency: Boolean,
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
    Text(stringResource(R.string.chat_suggestions_intro), style = MaterialTheme.typography.bodyMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        // "Ist das noch aktuell?" only for the cloud: the on-device model knows no current guidelines.
        val suggestions =
            listOf(R.string.chat_suggestion_explain, R.string.chat_suggestion_why) +
                if (askCurrency) listOf(R.string.chat_suggestion_current) else emptyList()
        suggestions.forEach {
            val text = stringResource(it)
            SuggestionChip(onClick = { onSend(text) }, label = { Text(text) })
        }
    }
}

/** More than any answer is tall; scrolling is clamped at the end. */
private const val TO_END_PX = 1_000_000f

/** From this font scale on, multi-line elements show fewer lines. */
internal const val LARGE_FONT = 1.5f
