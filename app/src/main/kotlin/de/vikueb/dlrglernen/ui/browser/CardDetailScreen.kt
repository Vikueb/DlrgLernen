package de.vikueb.dlrglernen.ui.browser

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.ui.components.BackTopAppBar
import de.vikueb.dlrglernen.ui.components.CardLabel
import de.vikueb.dlrglernen.ui.components.ContentFlagBanners
import de.vikueb.dlrglernen.ui.components.ErrorState
import de.vikueb.dlrglernen.ui.components.LoadingState
import de.vikueb.dlrglernen.ui.components.SourceReference
import de.vikueb.dlrglernen.ui.components.StateAction
import de.vikueb.dlrglernen.ui.components.contentWidth
import de.vikueb.dlrglernen.ui.theme.Spacing
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private val DATE_FORMAT = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.GERMAN)

/** A card read-only: content, flags (shown right away), source, topics and learning state. */
@Composable
fun CardDetailScreen(
    state: CardDetailUiState,
    onBack: () -> Unit,
    onOpenChat: () -> Unit,
) = Scaffold(topBar = { BackTopAppBar(stringResource(R.string.card_detail_title), onBack) }) { padding ->
    val modifier = Modifier.padding(padding)
    val back = StateAction(stringResource(R.string.navigate_back), onBack)
    when (state) {
        CardDetailUiState.Loading -> LoadingState(stringResource(R.string.card_loading), modifier)
        CardDetailUiState.NotFound -> ErrorState(stringResource(R.string.card_not_found), modifier, action = back)
        CardDetailUiState.LoadFailed -> ErrorState(stringResource(R.string.card_load_failed), modifier, action = back)
        is CardDetailUiState.Content -> Detail(state, onOpenChat, modifier)
    }
}

@Composable
private fun Detail(
    state: CardDetailUiState.Content,
    onOpenChat: () -> Unit,
    modifier: Modifier,
) = Column(
    modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .contentWidth()
        .padding(Spacing.l),
    verticalArrangement = Arrangement.spacedBy(Spacing.m),
) {
    val card = state.card
    CardLabel(R.string.study_question)
    Text(card.question, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
    when (val content = card.content) {
        is QuestionAnswer -> {
            CardLabel(R.string.study_answer)
            Text(content.answer, style = MaterialTheme.typography.bodyLarge)
        }

        is MultipleChoice -> {
            Options(content)
            content.explanation?.let {
                CardLabel(R.string.study_explanation)
                Text(it, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
    ContentFlagBanners(card.contentFlags)
    card.sourceReference?.let { SourceReference(it) }
    if (card.tags.isNotEmpty()) {
        Text(stringResource(R.string.card_topics, card.tags.joinToString(", ")), style = MaterialTheme.typography.bodyMedium)
    }
    HorizontalDivider()
    LearningSection(state.learning)
    ChatEntry(state.chatMessages, onOpenChat)
}

/** "Frage zur Karte", or "Chat fortsetzen" with the number of messages once a chat exists. */
@Composable
private fun ChatEntry(
    messages: Int,
    onOpenChat: () -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
    OutlinedButton(onClick = onOpenChat) {
        Icon(painterResource(R.drawable.ic_chat), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(stringResource(if (messages > 0) R.string.chat_continue else R.string.chat_title))
    }
    if (messages > 0) {
        Text(
            pluralStringResource(R.plurals.chat_message_count, messages, messages),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Options(content: MultipleChoice) =
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        content.options.forEachIndexed { index, option ->
            Row(
                Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(option, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                if (index in content.correctIndices) {
                    Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    Text(stringResource(R.string.card_correct_option), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }

@Composable
private fun LearningSection(learning: LearningState) {
    Text(
        stringResource(R.string.card_learning_state),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { heading() },
    )
    val body = MaterialTheme.typography.bodyMedium
    when (learning) {
        LearningState.New -> {
            Text(stringResource(R.string.card_state_new), style = body)
        }

        is LearningState.Learned -> {
            Text(stringResource(R.string.card_state_next, learning.nextReview.format(DATE_FORMAT)), style = body)
            Text(stringResource(R.string.card_state_reps, learning.reps), style = body)
            Text(stringResource(R.string.card_state_lapses, learning.lapses), style = body)
        }
    }
}
