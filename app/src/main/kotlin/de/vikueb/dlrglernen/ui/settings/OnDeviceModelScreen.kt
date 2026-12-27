package de.vikueb.dlrglernen.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.ai.DownloadFailure
import de.vikueb.dlrglernen.domain.ai.OnDeviceModel
import de.vikueb.dlrglernen.domain.ai.OnDeviceModelState
import de.vikueb.dlrglernen.ui.components.BackTopAppBar
import de.vikueb.dlrglernen.ui.components.Banner
import de.vikueb.dlrglernen.ui.components.ConfirmDeleteDialog
import de.vikueb.dlrglernen.ui.components.IconNote
import de.vikueb.dlrglernen.ui.components.ProgressBar
import de.vikueb.dlrglernen.ui.components.contentWidth
import de.vikueb.dlrglernen.ui.theme.Spacing
import java.util.Locale

/**
 * „Modell auf dem Gerät“ (docs/design/phase9-on-device.md §4): what the on-device model is, whether the device can
 * run it, and its download, check and removal. The download runs in the system's download service, so leaving the
 * screen does not stop it.
 */
@Composable
fun OnDeviceModelScreen(
    state: OnDeviceModelUiState,
    actions: OnDeviceModelActions,
    onBack: () -> Unit,
) = Scaffold(topBar = { BackTopAppBar(stringResource(R.string.on_device_title), onBack) }) { padding ->
    Column(
        Modifier
            .padding(padding)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .contentWidth()
            .padding(Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        Text(stringResource(R.string.on_device_intro), style = MaterialTheme.typography.bodyLarge)
        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            when (val model = state.model) {
                null -> Unit
                OnDeviceModelState.Unsupported -> Unsupported()
                is OnDeviceModelState.Absent -> Offer(model.model, state, actions)
                is OnDeviceModelState.Downloading -> Downloading(model, actions::cancel)
                is OnDeviceModelState.Verifying -> Verifying(model.model)
                is OnDeviceModelState.Installed -> Installed(model.model, actions::delete)
                is OnDeviceModelState.Failed -> Failed(model, state, actions)
            }
        }
        state.alternatives.forEach { other ->
            TextButton(onClick = { actions.download(other) }) {
                Text(stringResource(R.string.on_device_use_other, other.displayName, gigabytes(other.bytes), stringResource(other.trait)))
            }
        }
        if (state.model != OnDeviceModelState.Unsupported) {
            IconNote(R.drawable.ic_info, stringResource(R.string.on_device_battery_note))
            IconNote(R.drawable.ic_info, stringResource(R.string.on_device_privacy_note))
        }
    }
}

@Composable
private fun Unsupported() =
    Banner(R.drawable.ic_info, MaterialTheme.colorScheme.secondaryContainer, title = stringResource(R.string.chat_unsupported_title)) {
        Text(stringResource(R.string.on_device_unsupported_body), style = MaterialTheme.typography.bodyMedium)
    }

/** [model] can be downloaded: its size, licence, the Wi-Fi switch and the button. */
@Composable
private fun Offer(
    model: OnDeviceModel,
    state: OnDeviceModelUiState,
    actions: OnDeviceModelActions,
) {
    ModelLine(model)
    WifiSwitch(state.wifiOnly, actions::setWifiOnly)
    Button(onClick = { actions.download(model) }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.on_device_download, gigabytes(model.bytes)))
    }
}

@Composable
private fun ModelLine(model: OnDeviceModel) =
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(model.displayName, style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.on_device_model_line, gigabytes(model.bytes), stringResource(model.trait)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

@Composable
private fun WifiSwitch(
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) = Row(
    Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(stringResource(R.string.on_device_wifi_only), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    // The row toggles; the switch only shows the state (one TalkBack stop).
    Switch(checked = checked, onCheckedChange = null)
}

@Composable
private fun Downloading(
    state: OnDeviceModelState.Downloading,
    onCancel: () -> Unit,
) {
    ModelLine(state.model)
    val progress = stringResource(R.string.on_device_progress, gigabytes(state.bytes), gigabytes(state.model.bytes))
    ProgressBar(state.bytes.toFloat() / state.model.bytes, Modifier.fillMaxWidth(), description = progress)
    Text(
        if (state.waitingForWifi) stringResource(R.string.on_device_waiting_for_wifi) else progress,
        style = MaterialTheme.typography.bodyMedium,
    )
    OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.on_device_cancel)) }
}

@Composable
private fun Verifying(model: OnDeviceModel) {
    ModelLine(model)
    LinearProgressIndicator(Modifier.fillMaxWidth())
    Text(stringResource(R.string.on_device_verifying), style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun Installed(
    model: OnDeviceModel,
    onDelete: () -> Unit,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    ModelLine(model)
    Text(stringResource(R.string.on_device_installed), style = MaterialTheme.typography.bodyLarge)
    OutlinedButton(onClick = { confirming = true }) { Text(stringResource(R.string.on_device_delete)) }
    if (confirming) {
        ConfirmDeleteDialog(
            stringResource(R.string.on_device_delete_title),
            stringResource(R.string.on_device_delete_body, gigabytes(model.bytes)),
            onConfirm = onDelete,
            onDismiss = { confirming = false },
        )
    }
}

@Composable
private fun Failed(
    state: OnDeviceModelState.Failed,
    ui: OnDeviceModelUiState,
    actions: OnDeviceModelActions,
) {
    Banner(R.drawable.ic_info, MaterialTheme.colorScheme.errorContainer, title = stringResource(R.string.on_device_failed_title)) {
        Text(stringResource(state.reason.message), style = MaterialTheme.typography.bodyMedium)
    }
    ModelLine(state.model)
    WifiSwitch(ui.wifiOnly, actions::setWifiOnly)
    Button(onClick = { actions.download(state.model) }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.on_device_retry))
    }
}

private val DownloadFailure.message
    get() =
        when (this) {
            DownloadFailure.NO_SPACE -> R.string.on_device_failed_space
            DownloadFailure.NETWORK -> R.string.on_device_failed_network
            DownloadFailure.CHECKSUM -> R.string.on_device_failed_checksum
        }

/** What sets the model apart, for the choice between them. */
private val OnDeviceModel.trait
    get() =
        when (this) {
            OnDeviceModel.E4B -> R.string.on_device_trait_e4b
            OnDeviceModel.E2B -> R.string.on_device_trait_e2b
        }

/** "3,5 GB" (decimal gigabytes, as storage settings show them). */
internal fun gigabytes(bytes: Long): String = String.format(Locale.GERMAN, "%.1f GB", bytes / 1e9)
