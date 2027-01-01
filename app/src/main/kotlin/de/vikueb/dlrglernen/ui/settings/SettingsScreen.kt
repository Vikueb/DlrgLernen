package de.vikueb.dlrglernen.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.OnDeviceModelState
import de.vikueb.dlrglernen.domain.settings.ThemeMode
import de.vikueb.dlrglernen.domain.update.ReleaseVersion
import de.vikueb.dlrglernen.ui.components.Banner
import de.vikueb.dlrglernen.ui.components.ConfirmDeleteDialog
import de.vikueb.dlrglernen.ui.components.DISABLED_ALPHA
import de.vikueb.dlrglernen.ui.components.RadioGroup
import de.vikueb.dlrglernen.ui.components.RadioOption
import de.vikueb.dlrglernen.ui.components.TopLevelScaffold
import de.vikueb.dlrglernen.ui.components.contentWidth
import de.vikueb.dlrglernen.ui.components.rememberLinkOpener
import de.vikueb.dlrglernen.ui.study.answerInputOptions
import de.vikueb.dlrglernen.ui.theme.Spacing
import de.vikueb.dlrglernen.ui.tutorial.TutorialTarget
import de.vikueb.dlrglernen.ui.tutorial.tutorialTarget
import kotlinx.coroutines.launch

/**
 * The settings overview: AI provider with its key status, the active provider's key and model, deleting all chats,
 * how cards are answered, theme, the tutorial, the privacy notice, updates, version and disclaimer.
 */
@Composable
fun SettingsScreen(
    versionName: String,
    state: SettingsUiState,
    actions: SettingsActions,
    onOpenApiKey: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenOnDeviceModel: () -> Unit,
    onOpenUpdateGuide: () -> Unit,
    onStartTutorial: () -> Unit,
) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    state.notice?.let { notice ->
        val text = stringResource(if (notice == SettingsNotice.CHATS_DELETED) R.string.chats_deleted_all else R.string.chats_delete_failed)
        LaunchedEffect(notice) {
            scope.launch { snackbar.showSnackbar(text) }
            actions.noticeShown()
        }
    }
    TopLevelScaffold(stringResource(R.string.nav_settings), snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .contentWidth(),
        ) {
            Section(R.string.settings_section_ai)
            Column(Modifier.tutorialTarget(TutorialTarget.AI_PROVIDERS)) { ProviderChoice(state, actions::selectProvider) }
            state.provider.text.dataUse?.let { notice ->
                Banner(
                    R.drawable.ic_info,
                    MaterialTheme.colorScheme.secondaryContainer,
                    Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s),
                    title = stringResource(notice.title),
                ) {
                    notice.lines.forEach { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
                }
            }
            if (state.provider.usesKey) {
                ApiKeyItem(state.provider, state.keySuffix, onOpenApiKey)
                ModelChoice(state.provider, state.model, actions::selectModel)
            } else {
                OnDeviceItem(state.onDevice, onOpenOnDeviceModel)
            }
            DeleteAllChatsItem(state.chatCount, actions::deleteAllChats)
            Section(R.string.settings_section_learning)
            RadioGroup(R.string.answer_input_title, answerInputOptions(state.answerInput, actions::selectAnswerInput))
            Section(R.string.settings_section_appearance)
            ThemeChoice(state.themeMode, actions::selectThemeMode)
            Section(R.string.settings_section_about)
            LinkItem(
                R.string.settings_tutorial,
                R.string.settings_tutorial_supporting,
                onStartTutorial,
                Modifier.tutorialTarget(TutorialTarget.TUTORIAL),
            )
            LinkItem(R.string.settings_privacy, R.string.settings_privacy_supporting, onOpenPrivacy)
            UpdateSwitch(state.updateCheck, actions::setUpdateCheck)
            LinkItem(
                R.string.update_guide_title,
                R.string.settings_update_guide_supporting,
                onOpenUpdateGuide,
                Modifier.tutorialTarget(TutorialTarget.UPDATE_GUIDE),
            )
            VersionItem(versionName, state.update)
            Text(
                stringResource(R.string.disclaimer_long),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s),
            )
        }
    }
}

/** A stored key as the UI shows it, e.g. "sk-ant-…AB12". */
@Composable
fun maskedKey(
    provider: AiProvider,
    suffix: String,
): String = stringResource(provider.keyText.maskedKey, suffix)

@Composable
private fun ApiKeyItem(
    provider: AiProvider,
    keySuffix: String?,
    onOpen: () -> Unit,
) = ListItem(
    supportingContent = {
        Text(
            keySuffix?.let { stringResource(R.string.settings_api_key_stored, maskedKey(provider, it)) }
                ?: stringResource(R.string.settings_api_key_none),
        )
    },
    trailingContent = { Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null) },
    modifier = Modifier.tutorialTarget(TutorialTarget.API_KEY).clickable(role = Role.Button, onClick = onOpen),
) { Text(stringResource(R.string.settings_api_key_for, stringResource(provider.text.name))) }

@Composable
private fun ProviderChoice(
    state: SettingsUiState,
    onSelect: (AiProvider) -> Unit,
) = RadioGroup(
    R.string.settings_provider_title,
    AiProvider.entries.map { provider ->
        val suffix = state.keySuffixes[provider]
        RadioOption(
            stringResource(provider.text.name),
            if (provider.usesKey) {
                suffix?.let { stringResource(R.string.settings_provider_key_stored, maskedKey(provider, it)) }
                    ?: stringResource(R.string.settings_provider_key_none)
            } else {
                onDeviceStatus(state.onDevice)
            },
            provider == state.provider,
            // A device that cannot run the model shows the provider greyed out, with the reason.
            enabled = provider.usesKey || state.onDevice != OnDeviceModelState.Unsupported || provider == state.provider,
        ) { onSelect(provider) }
    },
)

/** The on-device model in a few words, for the provider choice and the settings item. */
@Composable
private fun onDeviceStatus(state: OnDeviceModelState?): String =
    when (state) {
        is OnDeviceModelState.Installed -> stringResource(R.string.settings_on_device_installed, state.model.displayName)
        is OnDeviceModelState.Downloading, is OnDeviceModelState.Verifying -> stringResource(R.string.settings_on_device_loading)
        OnDeviceModelState.Unsupported -> stringResource(R.string.chat_unsupported_title)
        is OnDeviceModelState.Absent, is OnDeviceModelState.Failed, null -> stringResource(R.string.settings_on_device_absent)
    }

@Composable
private fun OnDeviceItem(
    state: OnDeviceModelState?,
    onOpen: () -> Unit,
) = ListItem(
    supportingContent = { Text(onDeviceStatus(state)) },
    trailingContent = { Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null) },
    modifier = Modifier.tutorialTarget(TutorialTarget.ON_DEVICE_MODEL).clickable(role = Role.Button, onClick = onOpen),
) { Text(stringResource(R.string.on_device_title)) }

@Composable
private fun ModelChoice(
    provider: AiProvider,
    selected: AiModelChoice,
    onSelect: (AiModelChoice) -> Unit,
) = RadioGroup(
    R.string.settings_model_title,
    AiModelChoice.entries.map { choice ->
        RadioOption(stringResource(choice.title(provider)), stringResource(choice.description(provider)), choice == selected) {
            onSelect(choice)
        }
    },
)

@Composable
private fun ThemeChoice(
    selected: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
) = RadioGroup(
    R.string.settings_theme,
    ThemeMode.entries.map { mode ->
        val (title, description) =
            when (mode) {
                ThemeMode.SYSTEM -> R.string.settings_theme_system to R.string.settings_theme_system_body
                ThemeMode.LIGHT -> R.string.settings_theme_light to null
                ThemeMode.DARK -> R.string.settings_theme_dark to null
            }
        RadioOption(stringResource(title), description?.let { stringResource(it) }, mode == selected) { onSelect(mode) }
    },
)

@Composable
private fun DeleteAllChatsItem(
    chatCount: Int,
    onDelete: () -> Unit,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    val enabled = chatCount > 0
    val disabled = MaterialTheme.colorScheme.onSurface.copy(alpha = DISABLED_ALPHA)
    ListItem(
        supportingContent = {
            Text(
                if (enabled) {
                    pluralStringResource(
                        R.plurals.settings_chats_count,
                        chatCount,
                        chatCount,
                    )
                } else {
                    stringResource(R.string.settings_chats_none)
                },
            )
        },
        colors =
            if (enabled) {
                ListItemDefaults.colors()
            } else {
                ListItemDefaults.colors(headlineColor = disabled, supportingColor = disabled)
            },
        modifier = Modifier.clickable(enabled = enabled, role = Role.Button) { confirming = true },
    ) { Text(stringResource(R.string.settings_chats_delete_all)) }
    if (confirming) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.chats_delete_all_title),
            body = stringResource(R.string.chats_delete_all_body),
            confirm = stringResource(R.string.chats_delete_all_confirm),
            onConfirm = onDelete,
            onDismiss = { confirming = false },
        )
    }
}

@Composable
private fun Section(
    @StringRes title: Int,
) = Text(
    stringResource(title),
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(start = Spacing.l, end = Spacing.l, top = Spacing.xl, bottom = Spacing.xs).semantics { heading() },
)

/** Opens another screen. */
@Composable
private fun LinkItem(
    @StringRes title: Int,
    @StringRes supporting: Int,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) = ListItem(
    supportingContent = { Text(stringResource(supporting)) },
    trailingContent = { Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null) },
    modifier = modifier.clickable(role = Role.Button, onClick = onOpen),
) { Text(stringResource(title)) }

@Composable
private fun Item(
    headline: String,
    supporting: String,
) = ListItem(
    supportingContent = { Text(supporting) },
    modifier = Modifier.semantics(mergeDescendants = true) {},
) { Text(headline) }

@Composable
private fun UpdateSwitch(
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) = ListItem(
    supportingContent = { Text(stringResource(R.string.settings_update_check_supporting)) },
    // The item toggles; the switch only shows the state (one TalkBack stop).
    trailingContent = { Switch(checked = checked, onCheckedChange = null) },
    modifier =
        Modifier
            .tutorialTarget(TutorialTarget.UPDATE_CHECK)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
) { Text(stringResource(R.string.settings_update_check)) }

/** The installed version; with a newer [update] it says so and opens that release on GitHub. */
@Composable
private fun VersionItem(
    versionName: String,
    update: ReleaseVersion?,
) {
    if (update == null) return Item(stringResource(R.string.settings_version), versionName)
    val open = rememberLinkOpener()
    val description = stringResource(R.string.settings_version_update_description, update.toString())
    ListItem(
        supportingContent = { Text(stringResource(R.string.settings_version_update, versionName, update.toString())) },
        trailingContent = { Icon(painterResource(R.drawable.ic_open_in_new), contentDescription = null) },
        modifier =
            Modifier.clickable(role = Role.Button, onClickLabel = description) { open(update.releasePage) },
    ) { Text(stringResource(R.string.settings_version)) }
}
