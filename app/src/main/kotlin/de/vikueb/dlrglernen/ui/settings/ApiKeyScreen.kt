package de.vikueb.dlrglernen.ui.settings

import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.platform.PlatformTextInputSession
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isSensitiveData
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.security.ApiKey
import de.vikueb.dlrglernen.ui.components.BackTopAppBar
import de.vikueb.dlrglernen.ui.components.Banner
import de.vikueb.dlrglernen.ui.components.ConfirmDeleteDialog
import de.vikueb.dlrglernen.ui.components.GeminiTermsCheckbox
import de.vikueb.dlrglernen.ui.components.SecureWindow
import de.vikueb.dlrglernen.ui.components.SourceLinkButton
import de.vikueb.dlrglernen.ui.components.contentWidth
import de.vikueb.dlrglernen.ui.theme.Spacing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * Stores, checks, replaces and deletes the active provider's API key; only texts and links differ per provider. The window is secure (no screenshots) while shown. A typed key
 * lives only in the entry field: not saveable, gone on recreation, cleared when the field leaves.
 */
@Composable
fun ApiKeyScreen(
    state: ApiKeyUiState,
    actions: ApiKeyActions,
    onBack: () -> Unit,
) {
    SecureWindow()
    val snackbar = remember { SnackbarHostState() }
    val text = state.provider.text
    Messages(state.message, stringResource(text.organization), snackbar, rememberCoroutineScope(), actions)
    Scaffold(
        topBar = {
            // The provider is not known yet while loading; naming the default one would flash a wrong title.
            val title =
                if (state.loading) {
                    stringResource(
                        R.string.api_key_title_loading,
                    )
                } else {
                    stringResource(R.string.api_key_title, stringResource(text.name))
                }
            BackTopAppBar(title, onBack)
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        // While loading (a moment) nothing is shown, so the entry does not flash up before a stored key.
        if (!state.loading) {
            Column(
                Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .contentWidth()
                    .padding(Spacing.l),
                verticalArrangement = Arrangement.spacedBy(Spacing.l),
            ) {
                StatusCard(state, actions)
                if (state.entryVisible) KeyEntryField(state, actions)
                HowTo(state.provider.keyText)
                Banner(
                    R.drawable.ic_info,
                    MaterialTheme.colorScheme.secondaryContainer,
                    title = stringResource(R.string.api_key_cost_title),
                ) {
                    Text(stringResource(state.provider.keyText.cost), style = MaterialTheme.typography.bodyMedium)
                }
                Banner(
                    R.drawable.ic_info,
                    MaterialTheme.colorScheme.secondaryContainer,
                    title = stringResource(R.string.api_key_privacy_title),
                ) {
                    Text(stringResource(state.provider.keyText.privacy), style = MaterialTheme.typography.bodyMedium)
                    text.terms?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
    }
}

@Composable
private fun Messages(
    message: ApiKeyMessage?,
    organization: String,
    snackbar: SnackbarHostState,
    scope: CoroutineScope,
    actions: ApiKeyActions,
) {
    message ?: return
    val text =
        stringResource(
            when (message) {
                ApiKeyMessage.DELETED -> R.string.api_key_deleted
                ApiKeyMessage.CHECK_FAILED_NETWORK -> R.string.api_key_error_network
                ApiKeyMessage.CHECK_FAILED_SERVER -> R.string.api_key_error_server
                ApiKeyMessage.CHECK_NOT_ALLOWED -> R.string.api_key_check_not_allowed
                ApiKeyMessage.CLIPBOARD_CLEARED -> R.string.api_key_saved_clipboard_cleared
            },
            organization,
        )
    // Shown from the screen's scope: this composable leaves as soon as the message is marked as shown.
    LaunchedEffect(message) {
        scope.launch { snackbar.showSnackbar(text) }
        actions.messageShown()
    }
}

/** Far more than any key; keeps pasted junk from flooding the field. */
private const val MAX_INPUT_CHARS = 512

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatusCard(
    state: ApiKeyUiState,
    actions: ApiKeyActions,
) {
    val invalid = state.keySuffix != null && state.check == StoredKeyCheck.INVALID
    val colors =
        if (invalid) {
            CardDefaults.outlinedCardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
        } else {
            CardDefaults.outlinedCardColors()
        }
    OutlinedCard(Modifier.fillMaxWidth(), colors = colors) {
        Row(Modifier.padding(Spacing.l), horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            Icon(painterResource(R.drawable.ic_key), contentDescription = null)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                val suffix = state.keySuffix
                if (suffix == null) {
                    Text(stringResource(R.string.api_key_none_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.api_key_none_body), style = MaterialTheme.typography.bodyMedium)
                } else {
                    StoredKey(state.provider, suffix, state.check)
                }
                if (state.entry == KeyEntry.Verifying || (suffix != null && state.check == StoredKeyCheck.VERIFYING)) Verifying()
                if (suffix != null) StoredKeyActions(state, actions)
            }
        }
    }
}

@Composable
private fun StoredKey(
    provider: AiProvider,
    suffix: String,
    check: StoredKeyCheck,
) {
    val description = stringResource(R.string.api_key_masked_description, suffix.toList().joinToString(" "))
    Text(
        maskedKey(provider, suffix),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { contentDescription = description },
    )
    when (check) {
        StoredKeyCheck.UNCHECKED, StoredKeyCheck.VERIFYING -> {
            Text(stringResource(R.string.api_key_unchecked), style = MaterialTheme.typography.bodyMedium)
        }

        StoredKeyCheck.VALID -> {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                Text(stringResource(R.string.api_key_valid), style = MaterialTheme.typography.bodyMedium)
            }
        }

        StoredKeyCheck.INVALID -> {
            Text(
                stringResource(R.string.api_key_invalid_title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.api_key_invalid_body, stringResource(provider.text.organization)),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun Verifying() {
    val verifying = stringResource(R.string.api_key_verifying)
    LinearProgressIndicator(Modifier.fillMaxWidth())
    Text(verifying, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StoredKeyActions(
    state: ApiKeyUiState,
    actions: ApiKeyActions,
) {
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    val enabled = state.check != StoredKeyCheck.VERIFYING && state.entry != KeyEntry.Verifying
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        if (state.check != StoredKeyCheck.INVALID) {
            TextButton(onClick = actions::verifyStored, enabled = enabled) { Text(stringResource(R.string.api_key_verify)) }
        }
        if (!state.replacing) {
            TextButton(onClick = actions::startReplacing, enabled = enabled) { Text(stringResource(R.string.api_key_replace)) }
        }
        TextButton(onClick = { confirmingDelete = true }, enabled = enabled) { Text(stringResource(R.string.action_delete)) }
    }
    if (confirmingDelete) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.api_key_delete_title),
            body = stringResource(R.string.api_key_delete_body),
            onConfirm = actions::delete,
            onDismiss = { confirmingDelete = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeyEntryField(
    state: ApiKeyUiState,
    actions: ApiKeyActions,
) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
    val provider = state.provider
    val entry = state.entry
    // Deliberately not saveable: the key must not end up in the saved instance state.
    val field = remember { TextFieldState() }
    var visible by remember { mutableStateOf(false) }
    var formatError by remember { mutableStateOf(false) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    DisposableEffect(field) { onDispose { field.clearText() } }
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.drop(1).collect {
            formatError = false
            actions.entryEdited()
        }
    }
    val verifying = entry == KeyEntry.Verifying
    val failure = (entry as? KeyEntry.Failed)?.reason

    fun submit() {
        val key = ApiKey.parseInput(field.text.toString(), provider)
        if (key == null) formatError = true else actions.verifyAndSave(key)
    }

    val text = provider.text
    val keyText = provider.keyText
    val error =
        when {
            formatError && ApiKey.isAdminKey(field.text.toString(), provider) -> stringResource(R.string.api_key_error_admin)
            formatError -> stringResource(keyText.keyFormatError)
            failure != null -> stringResource(failure.message(keyText), stringResource(text.organization))
            else -> null
        }
    InterceptPlatformTextInput(NoPersonalizedLearning) {
        OutlinedSecureTextField(
            state = field,
            // SecureWindow hides the screen's content, but Compose's text events carry what is typed: mark them, too.
            modifier = Modifier.fillMaxWidth().semantics { isSensitiveData = true },
            enabled = !verifying,
            inputTransformation = InputTransformation.maxLengthTrim(MAX_INPUT_CHARS),
            label = { Text(stringResource(R.string.api_key_field_label)) },
            placeholder = { Text(stringResource(keyText.keyPlaceholder)) },
            trailingIcon = {
                IconButton(onClick = { visible = !visible }) {
                    Icon(
                        painterResource(if (visible) R.drawable.ic_visibility_off else R.drawable.ic_visibility),
                        contentDescription = stringResource(if (visible) R.string.api_key_hide else R.string.api_key_show),
                    )
                }
            },
            supportingText = error?.let { { Text(it) } },
            isError = error != null,
            textObfuscationMode = if (visible) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Done),
            onKeyboardAction = { submit() },
        )
    }
    // Gemini's terms are confirmed once, with the first key: saving stays disabled until the box is ticked.
    if (state.termsRequired) GeminiTermsCheckbox(state.termsAccepted, actions::acceptTerms)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Button(onClick = ::submit, enabled = field.text.isNotBlank() && !verifying && state.canSave) {
            Text(stringResource(R.string.api_key_verify_and_save))
        }
        TextButton(
            onClick = {
                scope.launch {
                    clipboard.getClipEntry()?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.let {
                        field.setTextAndPlaceCursorAtEnd(it.toString())
                    }
                }
            },
            enabled = !verifying,
        ) { Text(stringResource(R.string.api_key_paste)) }
        if (state.replacing) TextButton(onClick = actions::cancelReplacing) { Text(stringResource(R.string.action_cancel)) }
    }
    if (failure?.canSaveUnchecked == true) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            OutlinedButton(onClick = ::submit, enabled = state.canSave) { Text(stringResource(R.string.retry)) }
            OutlinedButton(
                onClick = { ApiKey.parseInput(field.text.toString(), provider)?.let(actions::saveUnchecked) },
                enabled = state.canSave,
            ) {
                Text(stringResource(R.string.api_key_save_unchecked))
            }
        }
    }
}

/** Asks the keyboard not to learn from the typed key; Compose's KeyboardOptions have no flag for it. */
private object NoPersonalizedLearning : PlatformTextInputInterceptor {
    override suspend fun interceptStartInputMethod(
        request: PlatformTextInputMethodRequest,
        nextHandler: PlatformTextInputSession,
    ): Nothing =
        nextHandler.startInputMethod(
            object : PlatformTextInputMethodRequest {
                override fun createInputConnection(outAttributes: EditorInfo): InputConnection =
                    request.createInputConnection(outAttributes).also {
                        outAttributes.imeOptions = outAttributes.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                    }
            },
        )
}

/** The message for this error; texts with a `%1$s` take the provider's organization. */
private fun EntryError.message(text: KeyText): Int =
    when (this) {
        EntryError.REJECTED -> text.keyRejected
        EntryError.NETWORK -> R.string.api_key_error_network
        EntryError.SERVER -> R.string.api_key_error_server
        EntryError.SAVE_FAILED -> R.string.api_key_error_save
    }

@Composable
private fun HowTo(text: KeyText) =
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(
            stringResource(R.string.api_key_howto_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(stringResource(text.howTo), style = MaterialTheme.typography.bodyMedium)
        SourceLinkButton(text.keysPage)
    }
