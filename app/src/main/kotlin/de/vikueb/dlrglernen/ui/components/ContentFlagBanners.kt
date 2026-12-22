package de.vikueb.dlrglernen.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.ContentFlag.Severity
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.ui.theme.Spacing

/** An AI-written flag without source links has nothing that backs it, so it asks the reader to check it. */
private val ContentFlag.isUnchecked get() = provenance == Provenance.AI && links.isEmpty()

/** One banner per flag, warnings first. Notes and references are untrusted plain text; links show only their host. */
@Composable
fun ContentFlagBanners(
    flags: List<ContentFlag>,
    modifier: Modifier = Modifier,
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
    flags.sortedByDescending { it.severity == Severity.WARNING }.forEach { ContentFlagBanner(it) }
}

@Composable
private fun ContentFlagBanner(flag: ContentFlag) {
    val warning = flag.severity == Severity.WARNING
    Banner(
        icon = if (warning) R.drawable.ic_warning else R.drawable.ic_info,
        containerColor = if (warning) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer,
        title = stringResource(if (warning) R.string.flag_warning else R.string.flag_info),
        modifier = Modifier.semantics(mergeDescendants = true) {},
    ) {
        Text(flag.note, style = MaterialTheme.typography.bodyMedium)
        flag.reference?.let { Text(stringResource(R.string.source_reference, it), style = MaterialTheme.typography.bodySmall) }
        if (flag.isUnchecked) Text(stringResource(R.string.flag_ai_generated), style = MaterialTheme.typography.bodySmall)
        flag.links.forEach { SourceLinkButton(it) }
    }
}
