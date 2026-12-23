package de.vikueb.dlrglernen.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.ai.EuroRange
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.ui.components.euros
import de.vikueb.dlrglernen.ui.components.germanNumber
import de.vikueb.dlrglernen.ui.components.pricesAsOf
import de.vikueb.dlrglernen.ui.settings.text
import de.vikueb.dlrglernen.ui.theme.Spacing

/**
 * Asks before every question takes the whole document along: what goes to whom and what it costs; or explains that
 * the document is too large for one request.
 */
@Composable
internal fun WholeDocumentDialog(
    offer: WholeDocumentOffer,
    onAccept: () -> Unit,
    onDismiss: () -> Unit,
) = when (offer) {
    is WholeDocumentOffer.Ready -> {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.chat_whole_title)) },
            text = { OfferText(offer) },
            confirmButton = { TextButton(onClick = onAccept) { Text(stringResource(R.string.chat_whole_confirm)) } },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    is WholeDocumentOffer.TooLarge -> {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.chat_whole_too_large_title)) },
            text = { Text(stringResource(R.string.chat_whole_too_large_body, germanNumber(offer.tokens), germanNumber(offer.maxTokens))) },
            confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.chat_whole_ok)) } },
        )
    }
}

@Composable
private fun OfferText(offer: WholeDocumentOffer.Ready) =
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        val documents = pluralStringResource(R.plurals.chat_whole_documents, offer.documents, offer.documents)
        Text(
            stringResource(
                R.string.chat_whole_body,
                documents,
                germanNumber(offer.chars),
                stringResource(offer.selection.provider.text.organization),
            ),
        )
        val cacheWindow = offer.selection.provider.text.cacheWindow
        Text(
            if (cacheWindow != null) {
                stringResource(R.string.chat_whole_cost_cached, cost(offer.first), cost(offer.followUp), stringResource(cacheWindow))
            } else {
                stringResource(R.string.chat_whole_cost, cost(offer.first))
            },
        )
        if (offer.selection.provider == AiProvider.GEMINI) {
            Text(stringResource(R.string.chat_whole_gemini_free), style = MaterialTheme.typography.bodySmall)
        }
        Text(stringResource(R.string.chat_whole_cost_note, pricesAsOf()), style = MaterialTheme.typography.bodySmall)
    }

/** "0,20–0,40 €", or "0,10 € oder weniger" if both ends are at the 10-cent floor. */
@Composable
private fun cost(range: EuroRange): String =
    if (range.minCents == range.maxCents) {
        stringResource(R.string.chat_cost_tiny, euros(range.maxCents))
    } else {
        stringResource(R.string.chat_cost_range, euros(range.minCents), euros(range.maxCents))
    }
