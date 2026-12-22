package de.vikueb.dlrglernen.ui.chat

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.document.PassageRef
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.ui.components.Banner
import de.vikueb.dlrglernen.ui.components.IconNote
import de.vikueb.dlrglernen.ui.theme.LocalReducedMotion
import de.vikueb.dlrglernen.ui.theme.Spacing

/**
 * Right-aligned bubble, hugging short text, at most [USER_BUBBLE_WIDTH] of the width; plain text. With [onEdit] (the
 * last question only) an edit button sits before it.
 */
@Composable
internal fun UserMessage(
    text: String,
    modifier: Modifier,
    onEdit: (() -> Unit)? = null,
) = BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
    val description = stringResource(R.string.chat_sender_user, text)
    val bubbleWidth = maxWidth * USER_BUBBLE_WIDTH
    Row(verticalAlignment = Alignment.CenterVertically) {
        onEdit?.let { edit ->
            IconButton(onClick = edit) {
                Icon(
                    painterResource(R.drawable.ic_edit),
                    contentDescription = stringResource(R.string.chat_edit_last),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.widthIn(max = bubbleWidth).clearAndSetSemantics { contentDescription = description },
        ) {
            Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(Spacing.m))
        }
    }
}

@Composable
internal fun AiMessage(
    text: String,
    note: Int?,
    modifier: Modifier,
    noteIcon: Int = R.drawable.ic_info,
    passages: List<PassageRef>? = null,
) = Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        AiLabel()
        ChatMarkdownText(text)
        note?.let { IconNote(noteIcon, stringResource(it)) }
    }
    passages?.let { UsedPassages(it) }
}

/**
 * The document passages that went with the question: a collapsed line of their citations that expands to document
 * names and excerpts, or a note if the search found nothing.
 */
@Composable
private fun UsedPassages(passages: List<PassageRef>) {
    if (passages.isEmpty()) return IconNote(R.drawable.ic_info, stringResource(R.string.chat_passages_none))
    var expanded by rememberSaveable { mutableStateOf(false) }
    val state = stringResource(if (expanded) R.string.chat_passages_expanded else R.string.chat_passages_collapsed)
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(
                    onClickLabel = stringResource(if (expanded) R.string.chat_passages_collapse else R.string.chat_passages_expand),
                ) {
                    expanded = !expanded
                }.semantics(mergeDescendants = true) { stateDescription = state },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            Icon(painterResource(R.drawable.ic_description), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
                stringResource(R.string.chat_passages, passages.map { it.citation }.distinct().joinToString(", ")),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            Icon(painterResource(if (expanded) R.drawable.ic_expand_less else R.drawable.ic_expand_more), contentDescription = null)
        }
        if (expanded) {
            Column(Modifier.padding(start = Spacing.xl), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                passages.forEach { passage ->
                    Column(Modifier.semantics(mergeDescendants = true) {}) {
                        val source =
                            if (passage.documentName.isEmpty()) {
                                passage.citation
                            } else {
                                stringResource(R.string.chat_passage_source, passage.citation, passage.documentName)
                            }
                        Text(source, style = MaterialTheme.typography.labelMedium)
                        if (passage.excerpt.isNotEmpty()) {
                            Text(
                                passage.excerpt,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiLabel() =
    Text(stringResource(R.string.chat_ai_label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)

internal val ChatMessage.Status.note: Int?
    get() =
        when (this) {
            ChatMessage.Status.COMPLETE -> null
            ChatMessage.Status.STOPPED -> R.string.chat_stopped
            ChatMessage.Status.TRUNCATED -> R.string.chat_truncated
        }

@Composable
internal fun PendingAnswer(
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
            AiMessage(pending.answer, null, modifier, passages = pending.passages)
        }

        AnswerState.TRUNCATED -> {
            AiMessage(pending.answer, R.string.chat_truncated, modifier, passages = pending.passages)
        }

        AnswerState.STOPPED -> {
            AiMessage(pending.answer, R.string.chat_stopped, modifier, passages = pending.passages)
        }

        AnswerState.INCOMPLETE -> {
            AiMessage(pending.answer, R.string.chat_incomplete, modifier, R.drawable.ic_warning, pending.passages)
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
internal fun ErrorBanner(
    error: ChatError,
    provider: AiProvider,
    onRetry: () -> Unit,
    navigation: ErrorNavigation,
    modifier: Modifier,
) = Banner(
    R.drawable.ic_error,
    MaterialTheme.colorScheme.errorContainer,
    modifier.semantics(mergeDescendants = true) {},
    title = error.error.title(),
) {
    Text(error.error.body(provider), style = MaterialTheme.typography.bodyMedium)
    when (error.error.action) {
        ErrorAction.RETRY -> {
            Button(onClick = onRetry, enabled = error.retryEnabled, modifier = Modifier.align(Alignment.End)) {
                Text(retryLabel(error.retryInSeconds))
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

private const val USER_BUBBLE_WIDTH = 0.85f
private const val DOTS = 3
private const val PULSE_MILLIS = 600
private const val MIN_DOT_ALPHA = 0.3f

/** Where error actions lead: the API key screen or the model choice. */
internal class ErrorNavigation(
    val apiKey: () -> Unit,
    val modelChoice: () -> Unit,
)
