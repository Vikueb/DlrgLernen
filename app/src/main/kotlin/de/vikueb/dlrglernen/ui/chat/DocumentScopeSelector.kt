package de.vikueb.dlrglernen.ui.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.ui.components.germanNumber
import de.vikueb.dlrglernen.ui.settings.text

/** Label and icon of each [DocumentScope] segment, in order. */
private val SEGMENTS =
    listOf(
        Triple(DocumentScope.CARD, R.string.chat_scope_card, R.drawable.ic_cards),
        Triple(DocumentScope.PASSAGES, R.string.chat_scope_passages, R.drawable.ic_search),
        Triple(DocumentScope.WHOLE, R.string.chat_scope_whole, R.drawable.ic_description),
    )

/**
 * The choice what of the deck's document goes with a question: a single-choice segmented row (a radio group for
 * TalkBack: "Passende Stellen, ausgewählt, 2 von 3"). From [LARGE_FONT] on the segments show their icon only; their
 * name stays the content description. Without [wholeAvailable] (the on-device model) the whole document is shown but
 * disabled, so it is clear what the setting cannot do.
 */
@OptIn(ExperimentalMaterial3Api::class) // SegmentedButton is still experimental in Material 3
@Composable
internal fun DocumentScopeSelector(
    selected: DocumentScope,
    onSelect: (DocumentScope) -> Unit,
    wholeAvailable: Boolean = true,
) {
    val iconOnly = LocalDensity.current.fontScale >= LARGE_FONT
    SingleChoiceSegmentedButtonRow(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).semantics {
            collectionInfo =
                CollectionInfo(1, SEGMENTS.size)
        },
    ) {
        SEGMENTS.forEachIndexed { index, (scope, label, icon) ->
            val name = stringResource(label)
            SegmentedButton(
                selected = scope == selected,
                onClick = { onSelect(scope) },
                enabled = wholeAvailable || scope != DocumentScope.WHOLE,
                shape = SegmentedButtonDefaults.itemShape(index, SEGMENTS.size),
                // Equal heights even when one label wraps and another does not.
                modifier =
                    Modifier.fillMaxHeight().semantics {
                        contentDescription = name
                        collectionItemInfo = CollectionItemInfo(0, 1, index, 1)
                    },
                // The segment's own icon above its name instead of the default check mark beside it: three names fit.
                icon = {},
                label = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(painterResource(icon), contentDescription = null, Modifier.size(SegmentedButtonDefaults.IconSize))
                        if (!iconOnly) Text(name, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                    }
                },
            )
        }
    }
}

/**
 * What the chosen scope changes about the answer, then (smaller, always visible for transparency) what goes to which
 * provider. None of the scopes searches the internet; the passage search runs on the device.
 */
@Composable
internal fun ScopeNote(state: CardChatUiState.Content) {
    val provider = stringResource(state.provider.text.organization)
    val local = !state.provider.usesKey
    val (effect, sent) =
        when (state.scope) {
            DocumentScope.CARD -> {
                stringResource(R.string.chat_effect_card) to R.string.chat_sent_card
            }

            DocumentScope.PASSAGES -> {
                stringResource(R.string.chat_effect_passages) to R.string.chat_sent_passages
            }

            DocumentScope.WHOLE -> {
                stringResource(R.string.chat_effect_whole, germanNumber(state.wholeDocumentTokens ?: 0)) to R.string.chat_sent_whole
            }
        }
    Column {
        Text(effect, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // Secondary: smaller, regular weight (labelSmall alone is medium and would stand out more than the effect).
        Text(
            if (local) stringResource(R.string.chat_sent_on_device) else stringResource(sent, provider),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
