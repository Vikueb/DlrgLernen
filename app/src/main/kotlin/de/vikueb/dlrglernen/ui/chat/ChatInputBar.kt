package de.vikueb.dlrglernen.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.ChatLimits
import de.vikueb.dlrglernen.domain.ai.UntrustedText
import de.vikueb.dlrglernen.ui.chat.CardChatUiState.Content
import de.vikueb.dlrglernen.ui.components.Banner
import de.vikueb.dlrglernen.ui.components.IconNote
import de.vikueb.dlrglernen.ui.components.contentWidth
import de.vikueb.dlrglernen.ui.settings.text
import de.vikueb.dlrglernen.ui.theme.Spacing

@Composable
internal fun BottomBar(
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
            NoKeyBanner(state.provider, onOpenSettings)
        } else {
            if (state.messages.isEmpty() || state.useDocument || state.wholeDocument) {
                val note =
                    when {
                        state.wholeDocument -> R.string.chat_privacy_note_whole
                        state.useDocument -> R.string.chat_privacy_note_document
                        else -> R.string.chat_privacy_note
                    }
                IconNote(R.drawable.ic_info, stringResource(note, stringResource(state.provider.text.organization)))
            }
            state.stopNote?.let { StopNoteBanner(it) }
            if (state.wholeDocument) WholeDocumentChip(actions::stopWholeDocument) else DocumentChip(state, actions::setUseDocument)
            InputRow(input, state.streaming, actions)
        }
    }
}

/**
 * Turns the deck's document on for the next questions (off by default). Without a document it is disabled and says
 * where to add one.
 */
@Composable
private fun DocumentChip(
    state: Content,
    onUse: (Boolean) -> Unit,
) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
    val description = stringResource(if (state.useDocument) R.string.chat_document_on else R.string.chat_document_off)
    FilterChip(
        selected = state.useDocument,
        onClick = { onUse(!state.useDocument) },
        enabled = state.hasDocument,
        label = { Text(stringResource(R.string.chat_document_chip)) },
        leadingIcon = {
            Icon(
                painterResource(if (state.useDocument) R.drawable.ic_check else R.drawable.ic_description),
                contentDescription = null,
                modifier = Modifier.size(FilterChipDefaults.IconSize),
            )
        },
        // A toggle button, as the concept asks: TalkBack reads "Unterlage, Schaltfläche, An/Aus".
        modifier =
            Modifier.semantics {
                role = Role.Button
                selected = state.useDocument
                stateDescription = description
            },
    )
    if (!state.hasDocument) {
        Text(
            stringResource(R.string.chat_document_none),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Shows that every question takes the whole document; tapping it goes back to questions without. */
@Composable
private fun WholeDocumentChip(onStop: () -> Unit) {
    val end = stringResource(R.string.chat_whole_chip_end)
    InputChip(
        selected = true,
        onClick = onStop,
        // A button that ends the mode: TalkBack reads "Ganze Unterlage, Schaltfläche, zum Beenden doppeltippen".
        modifier =
            Modifier.semantics {
                role = Role.Button
                onClick(label = end) {
                    onStop()
                    true
                }
            },
        label = { Text(stringResource(R.string.chat_whole_chip)) },
        leadingIcon = {
            Icon(
                painterResource(R.drawable.ic_description),
                contentDescription = null,
                Modifier.size(InputChipDefaults.IconSize),
            )
        },
        trailingIcon = {
            Icon(
                painterResource(R.drawable.ic_close),
                contentDescription = stringResource(R.string.chat_whole_chip_remove),
                modifier = Modifier.size(InputChipDefaults.IconSize),
            )
        },
    )
}

/** Confirms a stopped answer right at the input, for a few seconds; it announces itself (and replaces the status). */
@Composable
private fun StopNoteBanner(note: StopNote) =
    Banner(
        R.drawable.ic_stop,
        MaterialTheme.colorScheme.tertiaryContainer,
        title = stringResource(R.string.chat_stopped),
        modifier =
            Modifier.semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
            },
    ) {
        Text(
            stringResource(if (note == StopNote.ANSWER_KEPT) R.string.chat_stopped_kept else R.string.chat_stopped_returned),
            style = MaterialTheme.typography.bodyMedium,
        )
    }

@Composable
private fun NoKeyBanner(
    provider: AiProvider,
    onOpenSettings: () -> Unit,
) = Banner(R.drawable.ic_key, MaterialTheme.colorScheme.secondaryContainer, title = stringResource(R.string.chat_no_key_title)) {
    Text(
        stringResource(R.string.chat_no_key_body, stringResource(provider.text.organization)),
        style = MaterialTheme.typography.bodyMedium,
    )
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

/** The input counter appears from this length on. */
private const val COUNTER_FROM = 800
