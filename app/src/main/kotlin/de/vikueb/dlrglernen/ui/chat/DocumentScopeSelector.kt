package de.vikueb.dlrglernen.ui.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.ui.settings.text
import java.text.NumberFormat
import java.util.Locale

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
 * name stays the content description.
 */
@OptIn(ExperimentalMaterial3Api::class) // SegmentedButton is still experimental in Material 3
@Composable
internal fun DocumentScopeSelector(
    selected: DocumentScope,
    onSelect: (DocumentScope) -> Unit,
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
 * What the chosen scope changes about the answer, and (one tap on the info button) what goes to which provider. None
 * of the scopes searches the internet; the passage search runs on the device.
 */
@Composable
internal fun ScopeNote(state: CardChatUiState.Content) {
    var open by rememberSaveable { mutableStateOf(false) }
    val provider = stringResource(state.provider.text.organization)
    val stateText = stringResource(if (open) R.string.chat_passages_expanded else R.string.chat_passages_collapsed)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                effectText(state),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            val toggle = stringResource(R.string.chat_sent_toggle, provider)
            IconButton(
                onClick = { open = !open },
                modifier =
                    Modifier.semantics {
                        contentDescription = toggle
                        stateDescription = stateText
                    },
            ) {
                Icon(painterResource(R.drawable.ic_info), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (open) {
            val sent =
                when (state.scope) {
                    DocumentScope.CARD -> R.string.chat_sent_card
                    DocumentScope.PASSAGES -> R.string.chat_sent_passages
                    DocumentScope.WHOLE -> R.string.chat_sent_whole
                }
            Text(
                stringResource(sent, provider),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun effectText(state: CardChatUiState.Content): String =
    when (state.scope) {
        DocumentScope.CARD -> {
            stringResource(R.string.chat_effect_card)
        }

        DocumentScope.PASSAGES -> {
            stringResource(R.string.chat_effect_passages)
        }

        DocumentScope.WHOLE -> {
            val tokens = NumberFormat.getIntegerInstance(Locale.GERMAN).format(state.wholeDocumentTokens ?: 0)
            stringResource(R.string.chat_effect_whole, tokens)
        }
    }
