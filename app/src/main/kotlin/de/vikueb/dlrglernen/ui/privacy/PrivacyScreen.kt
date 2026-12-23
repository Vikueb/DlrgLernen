package de.vikueb.dlrglernen.ui.privacy

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.ai.ChatBlock
import de.vikueb.dlrglernen.domain.ai.parseTrustedMarkdown
import de.vikueb.dlrglernen.ui.chat.MarkdownBlock
import de.vikueb.dlrglernen.ui.components.BackTopAppBar
import de.vikueb.dlrglernen.ui.components.SourceLinkButton
import de.vikueb.dlrglernen.ui.components.contentWidth
import de.vikueb.dlrglernen.ui.theme.Spacing

/** The asset generated from `docs/datenschutz.md` (build-logic `bundlePrivacyNotice`). */
private const val PRIVACY_NOTICE_ASSET = "datenschutz.md"

/** Reads the bundled privacy notice; blocking, call it off the main thread. */
fun readPrivacyNotice(context: Context): String =
    context.assets
        .open(PRIVACY_NOTICE_ASSET)
        .bufferedReader()
        .use { it.readText() }

/**
 * The privacy notice, rendered from the Markdown shipped with the app ([text], null while it loads), so it works offline
 * and says exactly what the repository's `docs/datenschutz.md` says. Links appear as buttons below their paragraph.
 * Information only: nothing to confirm.
 */
@Composable
fun PrivacyScreen(
    text: String?,
    onBack: () -> Unit,
) {
    val blocks = remember(text) { text?.let(::parseTrustedMarkdown).orEmpty() }
    Scaffold(topBar = { BackTopAppBar(stringResource(R.string.privacy_title), onBack) }) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .contentWidth()
                .padding(Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            blocks.forEachIndexed { index, (block, links) ->
                // Air above each section, so the small headings still separate it from the previous one.
                if (index > 0 && block is ChatBlock.Heading) Spacer(Modifier.height(Spacing.m))
                MarkdownBlock(block)
                links.forEach { SourceLinkButton(it.link, title = it.label) }
            }
        }
    }
}
