package de.vikueb.dlrglernen.ui.update

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.update.ReleaseVersion
import de.vikueb.dlrglernen.ui.components.rememberLinkOpener

/**
 * The update question (once, until answered) and the offer of a newer release (F.23). „Aktualisieren“ opens the
 * release on GitHub, where the user downloads and installs it; closing a dialog without a choice shows it again at
 * the next start. [onOpenGuide] shows how to install it; the offer comes again too.
 */
@Composable
fun UpdateDialogs(
    prompt: UpdatePrompt?,
    installed: ReleaseVersion,
    actions: UpdateActions,
    onOpenGuide: () -> Unit,
) {
    when (prompt) {
        null, UpdatePrompt.None -> {}

        UpdatePrompt.AskToCheck -> {
            UpdateDialog(
                R.string.update_ask_title,
                stringResource(R.string.update_ask_body),
                actions::postpone,
                confirm = R.string.update_ask_yes to { actions.answer(check = true) },
                dismiss = R.string.update_ask_no to { actions.answer(check = false) },
            )
        }

        is UpdatePrompt.Offer -> {
            val open = rememberLinkOpener()
            val version = prompt.version
            UpdateDialog(
                R.string.update_offer_title,
                stringResource(R.string.update_offer_body, version.toString(), installed.toString()),
                actions::postpone,
                confirm =
                    R.string.update_offer_open to {
                        open(version.releasePage)
                        actions.notNow(version)
                    },
                dismiss = R.string.update_offer_later to { actions.notNow(version) },
            ) {
                TextButton(
                    onClick = {
                        actions.postpone()
                        onOpenGuide()
                    },
                ) { Text(stringResource(R.string.update_guide_title)) }
            }
        }
    }
}

@Composable
private fun UpdateDialog(
    @StringRes title: Int,
    body: String,
    onClose: () -> Unit,
    confirm: Pair<Int, () -> Unit>,
    dismiss: Pair<Int, () -> Unit>,
    more: @Composable () -> Unit = {},
) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(title), modifier = Modifier.semantics { heading() }) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(body, style = MaterialTheme.typography.bodyMedium)
            more()
        }
    },
    confirmButton = { TextButton(onClick = confirm.second) { Text(stringResource(confirm.first)) } },
    dismissButton = { TextButton(onClick = dismiss.second) { Text(stringResource(dismiss.first)) } },
)
