package de.vikueb.dlrglernen.ui.update

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.ui.components.BackTopAppBar
import de.vikueb.dlrglernen.ui.components.Banner
import de.vikueb.dlrglernen.ui.components.contentWidth
import de.vikueb.dlrglernen.ui.components.rememberLinkOpener
import de.vikueb.dlrglernen.ui.theme.Spacing

private class GuideStep(
    @param:StringRes val title: Int,
    @param:StringRes val body: Int,
    val illustration: @Composable () -> Unit,
)

private val STEPS =
    listOf(
        GuideStep(R.string.update_guide_page_title, R.string.update_guide_page_body) { ReleasePageIllustration() },
        GuideStep(R.string.update_guide_file_title, R.string.update_guide_file_body) { AssetsIllustration() },
        GuideStep(R.string.update_guide_open_title, R.string.update_guide_open_body) { DownloadedIllustration() },
        GuideStep(R.string.update_guide_allow_title, R.string.update_guide_allow_body) { AllowSourceIllustration(allowed = true) },
        GuideStep(R.string.update_guide_install_title, R.string.update_guide_install_body) { InstallIllustration() },
        GuideStep(R.string.update_guide_revoke_title, R.string.update_guide_revoke_body) { AllowSourceIllustration(allowed = false) },
    )

private val PROBLEMS =
    listOf(
        R.string.update_guide_not_installed_title to R.string.update_guide_not_installed_body,
        R.string.update_guide_play_protect_title to R.string.update_guide_play_protect_body,
        R.string.update_guide_no_files_title to R.string.update_guide_no_files_body,
    )

/**
 * How to install an update from GitHub, for people who never installed an app from outside the Play Store: every step
 * with a drawing of what the browser or Android shows. Works offline; only [downloadPage] opens in the browser.
 */
@Composable
fun UpdateGuideScreen(
    downloadPage: String,
    onBack: () -> Unit,
) = Scaffold(topBar = { BackTopAppBar(stringResource(R.string.update_guide_title), onBack) }) { padding ->
    val open = rememberLinkOpener()
    Column(
        Modifier
            .padding(padding)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .contentWidth()
            .padding(Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.xl),
    ) {
        Banner(
            R.drawable.ic_warning,
            MaterialTheme.colorScheme.secondaryContainer,
            title = stringResource(R.string.update_guide_keep_title),
        ) { Text(stringResource(R.string.update_guide_keep_body), style = MaterialTheme.typography.bodyMedium) }
        Text(stringResource(R.string.update_guide_names_differ), style = MaterialTheme.typography.bodyMedium)
        STEPS.forEachIndexed { index, step ->
            Section(stringResource(R.string.update_guide_step, index + 1, stringResource(step.title)), stringResource(step.body)) {
                step.illustration()
                if (index == 0) {
                    Button(onClick = { open(downloadPage) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.update_guide_open_page))
                    }
                }
            }
        }
        Text(
            stringResource(R.string.update_guide_problems),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        PROBLEMS.forEach { (title, body) -> Section(stringResource(title), stringResource(body)) }
    }
}

@Composable
private fun Section(
    title: String,
    body: String,
    content: @Composable () -> Unit = {},
) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
    Text(body, style = MaterialTheme.typography.bodyLarge)
    content()
}
