package de.vikueb.dlrglernen.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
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
import de.vikueb.dlrglernen.ui.ai.AiReadiness
import de.vikueb.dlrglernen.ui.chat.CardChatUiState.Content
import de.vikueb.dlrglernen.ui.components.Banner
import de.vikueb.dlrglernen.ui.components.GeminiTermsCard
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
    onAddDocument: () -> Unit,
) = Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
    Column(
        Modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .contentWidth()
            .padding(horizontal = Spacing.l, vertical = Spacing.s),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        // A running answer can always be stopped, even if the key was deleted meanwhile.
        if (!state.readiness.ready && !state.streaming) {
            NotReadyBanner(state.provider, state.readiness, onOpenSettings)
        } else if (state.termsRequired && !state.streaming) {
            // A key stored before the confirmation existed: nothing goes to Google until it is given.
            // At most about 60 % of the window (its text is long at 200 % font size), the rest scrolls.
            val maxHeight = with(LocalDensity.current) { (LocalWindowInfo.current.containerSize.height * TERMS_MAX_HEIGHT).toDp() }
            GeminiTermsCard(actions::confirmTerms, Modifier.heightIn(max = maxHeight).verticalScroll(rememberScrollState()))
        } else {
            DocumentScopeSelector(state.scope, actions::selectDocumentScope, wholeAvailable = state.provider.capabilities.wholeDocument)
            when {
                state.addingDocument -> AddingDocument()
                state.hasDocument -> ScopeNote(state)
                else -> NoDocument(state, onAddDocument)
            }
            state.stopNote?.let { StopNoteBanner(it) }
            if (state.editing) EditBanner(actions::cancelEdit)
            InputRow(input, state.streaming, actions)
        }
    }
}

/** Without a document: what goes where, and the way to add one right here. */
@Composable
private fun NoDocument(
    state: Content,
    onAddDocument: () -> Unit,
) = Column {
    if (state.messages.isEmpty()) {
        val note =
            if (state.provider.usesKey) {
                stringResource(R.string.chat_privacy_note, stringResource(state.provider.text.organization))
            } else {
                stringResource(R.string.chat_privacy_note_on_device)
            }
        IconNote(R.drawable.ic_info, note)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(
            stringResource(R.string.chat_document_none),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onAddDocument) { Text(stringResource(R.string.chat_add_document)) }
    }
}

/** A picked document is being read; announced once. */
@Composable
private fun AddingDocument() =
    Column(
        Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(stringResource(R.string.chat_adding_document), style = MaterialTheme.typography.bodySmall)
        LinearProgressIndicator(Modifier.fillMaxWidth())
    }

/** Says that the input holds the last question being edited; cancelling keeps the chat as it was. */
@Composable
private fun EditBanner(onCancel: () -> Unit) =
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Icon(painterResource(R.drawable.ic_edit), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            Text(stringResource(R.string.chat_edit_title), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(R.string.chat_edit_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onCancel) { Text(stringResource(R.string.chat_edit_cancel)) }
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

/** Why [provider] cannot answer ([readiness]) and the way to the settings, where it is fixed. */
@Composable
private fun NotReadyBanner(
    provider: AiProvider,
    readiness: AiReadiness,
    onOpenSettings: () -> Unit,
) {
    val (icon, title, body) =
        when (readiness) {
            AiReadiness.NEEDS_MODEL -> {
                Triple(R.drawable.ic_download, R.string.chat_no_model_title, stringResource(R.string.chat_no_model_body))
            }

            AiReadiness.UNSUPPORTED -> {
                Triple(R.drawable.ic_info, R.string.chat_unsupported_title, stringResource(R.string.chat_unsupported_body))
            }

            AiReadiness.NEEDS_KEY, AiReadiness.READY -> {
                Triple(
                    R.drawable.ic_key,
                    R.string.chat_no_key_title,
                    stringResource(R.string.chat_no_key_body, stringResource(provider.text.organization)),
                )
            }
        }
    Banner(icon, MaterialTheme.colorScheme.secondaryContainer, title = stringResource(title)) {
        Text(body, style = MaterialTheme.typography.bodyMedium)
        Button(onClick = onOpenSettings, modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.chat_to_settings)) }
    }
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

/** Share of the window the Gemini terms may take above the keyboard area. */
private const val TERMS_MAX_HEIGHT = 0.6f
