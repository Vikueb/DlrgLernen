package de.vikueb.dlrglernen.ui.chat

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.ui.components.Banner
import de.vikueb.dlrglernen.ui.components.IconNote
import de.vikueb.dlrglernen.ui.theme.LocalReducedMotion
import de.vikueb.dlrglernen.ui.theme.Spacing

/** Right-aligned bubble, hugging short text, at most [USER_BUBBLE_WIDTH] of the width; plain text. */
@Composable
internal fun UserMessage(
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
internal fun AiMessage(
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
