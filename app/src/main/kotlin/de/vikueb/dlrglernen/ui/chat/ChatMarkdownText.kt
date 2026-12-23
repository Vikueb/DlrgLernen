package de.vikueb.dlrglernen.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.ai.ChatBlock
import de.vikueb.dlrglernen.domain.ai.ChatSpan
import de.vikueb.dlrglernen.domain.ai.parseChatMarkdown
import de.vikueb.dlrglernen.ui.components.Banner
import de.vikueb.dlrglernen.ui.components.SourceLinkButton
import de.vikueb.dlrglernen.ui.theme.Spacing

/**
 * An AI answer in the chat's Markdown subset. Untrusted: styles only, no inline links (no LinkAnnotation, no
 * autolinks); validated links appear below the text as [SourceLinkButton]s marked as unchecked AI suggestions.
 */
@Composable
fun ChatMarkdownText(
    text: String,
    modifier: Modifier = Modifier,
) {
    val markdown = remember(text) { parseChatMarkdown(text) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Blocks(markdown.blocks)
        markdown.links.forEach { SourceLinkButton(it, aiSuggested = true) }
    }
}

@Composable
private fun Blocks(blocks: List<ChatBlock>) = blocks.forEach { MarkdownBlock(it) }

/** One block of the chat's Markdown subset; also renders trusted texts bundled with the app. */
@Composable
internal fun MarkdownBlock(block: ChatBlock) {
    when (block) {
        is ChatBlock.Paragraph -> {
            Text(block.spans.annotated(), style = MaterialTheme.typography.bodyLarge)
        }

        is ChatBlock.Heading -> {
            Text(
                block.spans.annotated(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() },
            )
        }

        is ChatBlock.ListItem -> {
            // One node, so TalkBack reads the number with the entry.
            Row(
                Modifier.padding(start = Spacing.l).semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                Text(block.marker, style = MaterialTheme.typography.bodyLarge)
                Text(block.spans.annotated(), style = MaterialTheme.typography.bodyLarge)
            }
        }

        is ChatBlock.Code -> {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = MaterialTheme.shapes.small) {
                Text(
                    block.text,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.fillMaxWidth().padding(Spacing.s),
                )
            }
        }

        is ChatBlock.Deviation -> {
            Banner(
                icon = R.drawable.ic_warning,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                title = stringResource(R.string.chat_deviation_title),
                modifier = Modifier.semantics(mergeDescendants = true) {},
            ) {
                Blocks(block.blocks)
                Text(stringResource(R.string.flag_ai_generated), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun List<ChatSpan>.annotated(): AnnotatedString =
    buildAnnotatedString {
        forEach { span ->
            val style =
                SpanStyle(
                    fontWeight = if (span.bold) FontWeight.Bold else null,
                    fontStyle = if (span.italic) FontStyle.Italic else null,
                    fontFamily = if (span.code) FontFamily.Monospace else null,
                )
            withStyle(style) { append(span.text) }
        }
    }
